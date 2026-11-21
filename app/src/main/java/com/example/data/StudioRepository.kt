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
            val bytes = Base64.decode(input.nextString(), Base64.DEFAULT)
            return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Damaged saved image." }
        }
    }).create()

    private data class SavedProject(val schemaVersion: Int = 1, val updatedAt: Long, val workspace: WorkspaceUiState)
    private val commentListType = object : TypeToken<List<FrameComment>>() {}.type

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
        mutex.withLock {
            val id = workspace.projectId ?: UUID.randomUUID().toString()
            val saved = workspace.copy(projectId = id, memberUids = listOf("local"), isGuestMode = false,
                isPlaying = false, localSaveBusy = false, statusBanner = null,
                redoStack = emptyList(), copiedFrameStrokes = emptyList())
            writeText(projectFile(id), gson.toJson(SavedProject(updatedAt = System.currentTimeMillis(), workspace = saved)))
            revision.value += 1
            id
        }
    }

    suspend fun loadWorkspace(id: String): WorkspaceUiState = withContext(Dispatchers.IO) {
        mutex.withLock {
            val root = JsonParser.parseString(readText(projectFile(id))).asJsonObject
            check(root["schemaVersion"].asInt == 1) { "Unsupported local project version." }
            val saved = gson.fromJson(root, SavedProject::class.java)
            check(saved.workspace.layers.isNotEmpty()) { "Saved project has no layers." }
            saved.workspace.copy(projectId = id, isPlaying = false, localSaveBusy = false)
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

    private suspend fun localResult(block: suspend () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        try { block(); Result.success(Unit) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }
}
