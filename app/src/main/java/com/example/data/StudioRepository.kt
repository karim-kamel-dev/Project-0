package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CanvasStroke
import com.example.model.ColorGradingSettings
import com.example.model.FrameComment
import com.example.model.FxEffectItem
import com.example.model.ProjectDocument
import com.example.model.ResolutionPreset
import com.example.model.StudioLayer
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeProjects(userId: String): Flow<List<ProjectDocument>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "projects"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ProjectDocument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFrameComments(projectId: String, userId: String): Flow<List<FrameComment>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "projects/$projectId/comments"
        emitAll(
            db.collection("projects").document(projectId).collection("comments")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FrameComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.frameNumber }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProject(
        existingProjectId: String?,
        existingMemberUids: List<String>,
        title: String,
        resolutionPreset: ResolutionPreset,
        fps: Int,
        frameCount: Int,
        layers: List<StudioLayer>,
        strokes: List<CanvasStroke>,
        grading: ColorGradingSettings,
        fxStack: List<FxEffectItem>
    ): Result<String> {
        val cleanTitle = title.trim().ifEmpty { "Untitled Cel Scene" }.take(80)
        val clampedFps = fps.coerceIn(12, 120).toLong()
        val clampedFrames = frameCount.coerceIn(1, 600).toLong()
        val clampedLayerCount = layers.size.coerceIn(1, 48).toLong()
        val gradingMap = mapOf(
            "exposure" to grading.exposure.toDouble(),
            "contrast" to grading.contrast.toDouble(),
            "highlights" to grading.highlights.toDouble(),
            "shadows" to grading.shadows.toDouble(),
            "saturation" to grading.saturation.toDouble(),
            "temperature" to grading.temperature.toDouble(),
            "tint" to grading.tint.toDouble(),
            "vibrance" to grading.vibrance.toDouble(),
            "vignette" to grading.vignette.toDouble(),
            "sharpening" to grading.sharpening.toDouble(),
            "liftX" to grading.liftX.toDouble(),
            "gammaX" to grading.gammaX.toDouble(),
            "gainX" to grading.gainX.toDouble()
        )
        val fxNames = fxStack.filter { it.enabled }.take(12).map { it.type.name }
        val layerSummaries = layers.take(24).map { layer ->
            mapOf(
                "id" to layer.id,
                "name" to layer.name.take(40),
                "type" to layer.type.name,
                "visible" to layer.visible,
                "opacity" to layer.opacity.toDouble(),
                "blendMode" to layer.blendMode.name,
                "clippingMask" to layer.clippingMask
            )
        }
        val strokeSnapshot = strokes.take(200).map { stroke ->
            mapOf(
                "id" to stroke.id,
                "layerId" to stroke.layerId,
                "frameIndex" to stroke.frameIndex.toLong(),
                "isVector" to stroke.isVector,
                "isEraser" to stroke.isEraser,
                "colorArgb" to stroke.colorArgb,
                "baseWidth" to stroke.baseWidth.toDouble(),
                "opacity" to stroke.opacity.toDouble(),
                "points" to stroke.points.take(64).map { pt ->
                    mapOf(
                        "x" to pt.x.toDouble(),
                        "y" to pt.y.toDouble(),
                        "p" to pt.pressure.toDouble()
                    )
                }
            )
        }

        var docPath = "projects"
        return try {
            val uid = requireUserId()
            if (existingProjectId.isNullOrBlank()) {
                val docRef = db.collection("projects").document()
                docPath = docRef.path
                val payload = mapOf(
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "title" to cleanTitle,
                    "resolutionPreset" to resolutionPreset.name,
                    "fps" to clampedFps,
                    "frameCount" to clampedFrames,
                    "activeLayerCount" to clampedLayerCount,
                    "lutPreset" to grading.lutPreset.name,
                    "grading" to gradingMap,
                    "fxNames" to fxNames,
                    "layerSummaries" to layerSummaries,
                    "strokeSnapshot" to strokeSnapshot,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = db.collection("projects").document(existingProjectId)
                docPath = docRef.path
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "resolutionPreset" to resolutionPreset.name,
                    "fps" to clampedFps,
                    "frameCount" to clampedFrames,
                    "activeLayerCount" to clampedLayerCount,
                    "lutPreset" to grading.lutPreset.name,
                    "grading" to gradingMap,
                    "fxNames" to fxNames,
                    "layerSummaries" to layerSummaries,
                    "strokeSnapshot" to strokeSnapshot,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                // Only update memberUids if owner passed updated collaborators
                if (existingMemberUids.isNotEmpty() && existingMemberUids.contains(uid)) {
                    updatePayload["memberUids"] = existingMemberUids.distinct().take(20)
                }
                docRef.update(updatePayload).await()
                Result.success(existingProjectId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingProjectId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCollaborator(
        projectId: String,
        currentMembers: List<String>,
        collaboratorUid: String
    ): Result<Unit> {
        val cleanCollab = collaboratorUid.trim()
        val docPath = "projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            require(cleanCollab.matches(Regex("^[a-zA-Z0-9_\\-]{4,128}$"))) {
                "Collaborator Studio UID must be 4-128 alphanumeric characters."
            }
            val updated = (currentMembers + uid + cleanCollab).distinct().take(20)
            db.collection("projects").document(projectId)
                .update(
                    mapOf(
                        "memberUids" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addFrameComment(
        projectId: String,
        memberUids: List<String>,
        frameNumber: Int,
        body: String
    ): Result<Unit> {
        val cleanBody = body.trim()
        var docPath = "projects/$projectId/comments"
        return try {
            val uid = requireUserId()
            val displayName = (auth.currentUser?.displayName ?: auth.currentUser?.email ?: "Animator")
                .trim()
                .ifEmpty { "Animator" }
                .take(60)
            require(projectId.isNotBlank()) { "Project must be saved to Cloud before commenting." }
            require(cleanBody.isNotEmpty() && cleanBody.length <= 280) {
                "Comment must be 1 to 280 characters."
            }
            val docRef = db.collection("projects").document(projectId)
                .collection("comments").document()
            docPath = docRef.path
            val safeMembers = if (memberUids.contains(uid)) memberUids else (memberUids + uid).distinct()
            val payload = mapOf(
                "projectId" to projectId,
                "authorId" to uid,
                "authorName" to displayName,
                "memberUids" to safeMembers.take(20),
                "frameNumber" to frameNumber.coerceIn(1, 600).toLong(),
                "body" to cleanBody,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val docPath = "projects/$projectId"
        return try {
            requireUserId()
            require(projectId.isNotBlank()) { "Invalid project ID." }
            db.collection("projects").document(projectId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
