package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Base64
import com.example.model.FrameComment
import com.example.model.ProjectDocument
import com.example.viewmodel.WorkspaceUiState
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.google.gson.TypeAdapter
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Device-private, versioned local storage. No authentication or network client. */
class StudioRepository(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "studio-projects").apply {
        check(isDirectory || mkdirs()) { "Cannot create local project storage." }
    }
    private val mutex = Mutex()
    private val revision = MutableStateFlow(0L)
    private val decodeRemainingPixels = ThreadLocal<Long>()
    private val gson = GsonBuilder().registerTypeHierarchyAdapter(Bitmap::class.java, object : TypeAdapter<Bitmap>() {
        override fun write(out: JsonWriter, value: Bitmap?) {
            if (value == null) { out.nullValue(); return }
            val bytes = ByteArrayOutputStream().use { buffer ->
                check(value.compress(Bitmap.CompressFormat.PNG, 100, buffer)) { "Cannot save imported image." }
                buffer.toByteArray()
            }
            out.value(Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        override fun read(input: JsonReader): Bitmap {
            val encoded = input.nextString()
            require(encoded.length <= 48_000_000) { "Image is too large." }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            val pixels = options.outWidth.toLong() * options.outHeight
            require(pixels in 1..com.example.engine.SceneLimits.SINGLE_IMAGE_PIXELS) { "Image exceeds the import pixel budget." }
            val remaining = decodeRemainingPixels.get() ?: com.example.engine.SceneLimits.MEDIA_PIXELS
            require(pixels <= remaining) { "Embedded media exceeds the 32 megapixel scene budget." }
            decodeRemainingPixels.set(remaining - pixels)
            return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Damaged saved image." }
        }
    }).create()

    private data class SavedProject(val schemaVersion: Int = 1, val updatedAt: Long, val workspace: WorkspaceUiState)
    private val commentListType = object : TypeToken<List<FrameComment>>() {}.type

    private fun decodeSaved(root: com.google.gson.JsonObject): SavedProject {
        require(root["schemaVersion"].asInt == 1) { "Unsupported local project version." }
        decodeRemainingPixels.set(com.example.engine.SceneLimits.MEDIA_PIXELS)
        return try { gson.fromJson(root, SavedProject::class.java) } finally { decodeRemainingPixels.remove() }
    }

    private fun projectFile(id: String, suffix: String = ".json"): File {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) { "Invalid local project ID." }
        return File(directory, id + suffix)
    }

    private fun readText(file: File): String = AtomicFile(file).openRead().bufferedReader().use { it.readText() }

    private fun writeText(file: File, text: String) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(text.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (e: Throwable) {
            atomic.failWrite(stream)
            throw e
        }
    }

    fun observeProjects(userId: String): Flow<List<ProjectDocument>> = revision.map {
        mutex.withLock {
            // Include backup files so AtomicFile can recover after an interrupted save.
            val ids = directory.listFiles().orEmpty().mapNotNull { file ->
                when {
                    file.name.endsWith(".notes.json") || file.name.endsWith(".notes.json.bak") -> null
                    file.name.endsWith(".json.bak") -> file.name.removeSuffix(".json.bak")
                    file.name.endsWith(".json") -> file.name.removeSuffix(".json")
                    else -> null
                }
            }.distinct()
            ids.map { id ->
                val root = JsonParser.parseString(readText(projectFile(id))).asJsonObject
                check(root["schemaVersion"].asInt == 1) { "Unsupported project version: $id" }
                val w = root["workspace"].asJsonObject
                ProjectDocument(id = id, ownerId = "local", memberUids = listOf("local"),
                    title = w["projectTitle"].asString, resolutionPreset = w["resolutionPreset"].asString,
                    fps = w["fps"].asLong, frameCount = w["frameCount"].asLong,
                    updatedAt = root["updatedAt"].asLong)
            }.sortedByDescending { it.updatedAt }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun saveWorkspace(workspace: WorkspaceUiState): String = withContext(Dispatchers.IO) {
        validate(workspace)
        mutex.withLock {
            val id = workspace.projectId ?: UUID.randomUUID().toString()
            val saved = workspace.copy(projectId = id, memberUids = listOf("local"), isGuestMode = false,
                isPlaying = false, localSaveBusy = false, statusBanner = null,
                redoStack = emptyList(), copiedFrameStrokes = emptyList(), hasUnsavedChanges = false)
            writeText(projectFile(id), gson.toJson(SavedProject(updatedAt = System.currentTimeMillis(), workspace = saved)))
            revision.value += 1
            id
        }
    }

    suspend fun loadWorkspace(id: String): WorkspaceUiState = withContext(Dispatchers.IO) {
        mutex.withLock {
            val root = JsonParser.parseString(readText(projectFile(id))).asJsonObject
            check(root["schemaVersion"].asInt == 1) { "Unsupported local project version." }
            val saved = decodeSaved(root)
            check(saved.workspace.layers.isNotEmpty()) { "Saved project has no layers." }
            validate(saved.workspace).copy(projectId = id, isPlaying = false, localSaveBusy = false, hasUnsavedChanges = false)
        }
    }

    fun observeFrameComments(projectId: String, userId: String): Flow<List<FrameComment>> = revision.map {
        mutex.withLock { readNotes(projectId).sortedBy { note -> note.frameNumber } }
    }.flowOn(Dispatchers.IO)

    private fun readNotes(id: String): List<FrameComment> {
        val file = projectFile(id, ".notes.json")
        if (!file.exists() && !File(file.path + ".bak").exists()) return emptyList()
        return gson.fromJson(readText(file), commentListType)
    }

    suspend fun addFrameComment(projectId: String, memberUids: List<String>, frameNumber: Int, body: String): Result<Unit> = localResult {
        require(body.trim().length in 1..280) { "Note must be 1 to 280 characters." }
        mutex.withLock {
            require(projectFile(projectId).exists()) { "Save this project locally first." }
            val now = System.currentTimeMillis()
            val note = FrameComment(id = UUID.randomUUID().toString(), projectId = projectId,
                authorId = "local", authorName = "Local note", frameNumber = frameNumber.toLong(),
                body = body.trim(), createdAt = now, updatedAt = now)
            writeText(projectFile(projectId, ".notes.json"), gson.toJson(readNotes(projectId) + note))
            revision.value += 1
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = localResult {
        mutex.withLock {
            // Delete notes first so a partial failure never loses a project while retaining its notes.
            AtomicFile(projectFile(projectId, ".notes.json")).delete()
            check(!projectFile(projectId, ".notes.json").exists()) { "Could not delete project notes." }
            AtomicFile(projectFile(projectId)).delete()
            check(!projectFile(projectId).exists()) { "Could not delete local project." }
            revision.value += 1
        }
    }

    private val recoveryDirectory = File(context.applicationContext.filesDir, "studio-recovery").apply { mkdirs() }

    private fun validate(state: WorkspaceUiState): WorkspaceUiState {
        com.example.engine.SceneLimits.requireLoadable(state)
        val key = (state.documentKey as String?)?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{1,128}")) } ?: UUID.randomUUID().toString()
        return state.copy(documentKey = key, currentFrame = state.currentFrame.coerceIn(0, state.frameCount - 1), localSaveBusy = false, sceneChanging = false, isPlaying = false)
    }

    suspend fun saveRecovery(state: WorkspaceUiState) = withContext(Dispatchers.IO) {
        validate(state)
        // Do not create a recovery for a completely untouched blank scene.
        if (state.documentRevision == 0L && state.strokes.isEmpty() && state.importedImages.isEmpty() && state.videoFrames.isEmpty()) return@withContext
        mutex.withLock {
            require(state.documentKey.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
            writeText(File(recoveryDirectory, state.documentKey + ".json"), gson.toJson(SavedProject(updatedAt = System.currentTimeMillis(), workspace = state.copy(isPlaying = false, sceneChanging = false, localSaveBusy = false, redoStack = emptyList()))))
            revision.value++
        }
    }

    fun observeRecoveries(): Flow<List<ProjectDocument>> = revision.map {
        mutex.withLock {
            recoveryDirectory.listFiles().orEmpty().filter { it.name.endsWith(".json") }.mapNotNull { file ->
                // A damaged recovery must not hide every other scene.
                runCatching { val root = JsonParser.parseString(readText(file)).asJsonObject
                    val w = root["workspace"].asJsonObject
                    ProjectDocument(id = file.name.removeSuffix(".json"), title = w["projectTitle"].asString,
                        frameCount = w["frameCount"].asLong, updatedAt = root["updatedAt"].asLong)
                }.getOrNull()
            }.sortedByDescending { it.updatedAt }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun loadRecovery(id: String): WorkspaceUiState = withContext(Dispatchers.IO) {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        mutex.withLock { validate(decodeSaved(JsonParser.parseString(readText(File(recoveryDirectory, "$id.json"))).asJsonObject).workspace) }
    }

    suspend fun writeBackup(context: Context, state: WorkspaceUiState): File = withContext(Dispatchers.IO) {
        validate(state)
        mutex.withLock {
            val folder = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(folder, "kk-studio-${System.currentTimeMillis()}.kkstudio")
            try {
                val projectBytes = gson.toJson(SavedProject(updatedAt = System.currentTimeMillis(), workspace = state.copy(isPlaying = false, sceneChanging = false, redoStack = emptyList(), localSaveBusy = false))).toByteArray(Charsets.UTF_8)
                val noteBytes = gson.toJson(state.projectId?.let { readNotes(it) } ?: emptyList<FrameComment>()).toByteArray(Charsets.UTF_8)
                require(projectBytes.size.toLong() + noteBytes.size <= com.example.engine.SceneLimits.BACKUP_BYTES) { "Backup exceeds 64 MB uncompressed limit. Split this scene before making a portable backup." }
                java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
                    zip.putNextEntry(java.util.zip.ZipEntry("project.json"))
                    zip.write(projectBytes); zip.closeEntry()
                    zip.putNextEntry(java.util.zip.ZipEntry("notes.json"))
                    zip.write(noteBytes); zip.closeEntry()
                }
                file
            } catch (e: Exception) { file.delete(); throw e }
        }
    }

    suspend fun readBackup(context: Context, uri: android.net.Uri): WorkspaceUiState = withContext(Dispatchers.IO) {
        var project: String? = null
        var notes: String? = null
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { stream ->
            java.util.zip.ZipInputStream(stream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(entry.name in listOf("project.json", "notes.json")) { "Not a kk studio backup." }
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (true) {
                        val n = zip.read(chunk); if (n < 0) break
                        total += n; require(total <= com.example.engine.SceneLimits.BACKUP_BYTES) { "Backup exceeds 64 MB uncompressed limit." }; buffer.write(chunk, 0, n)
                    }
                    val text = buffer.toString("UTF-8")
                    if (entry.name == "project.json") { require(project == null); project = text }
                    else { require(notes == null); notes = text }
                    zip.closeEntry()
                }
            }
        } ?: error("Cannot open backup.")
        val root = JsonParser.parseString(requireNotNull(project) { "Project data missing." }).asJsonObject
        require(root["schemaVersion"].asInt == 1) { "Unsupported backup version." }
        val saved = decodeSaved(root)
        val key = UUID.randomUUID().toString()
        val imported = validate(saved.workspace).copy(projectId = key, documentKey = key, hasUnsavedChanges = true)
        val importedNotes: List<FrameComment> = notes?.let { gson.fromJson(it, commentListType) } ?: emptyList()
        require(importedNotes.size <= 10000 && importedNotes.all { it.body.length <= 280 }) { "Invalid notes." }
        mutex.withLock {
            // Imported projects always get a new ID. Existing files are never replaced.
            writeText(projectFile(key), gson.toJson(SavedProject(updatedAt = System.currentTimeMillis(), workspace = imported)))
            writeText(projectFile(key, ".notes.json"), gson.toJson(importedNotes.map { it.copy(projectId = key) }))
            revision.value++
        }
        imported
    }

    private suspend fun localResult(block: suspend () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        try { block(); Result.success(Unit) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }
}
