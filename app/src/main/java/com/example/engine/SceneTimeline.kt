package com.example.engine

import com.example.model.LayerKeyframeTracks
import com.example.viewmodel.WorkspaceUiState

/** All frame-addressed data is remapped together. -1 drops a frame. */
object SceneTimeline {
    fun remap(state: WorkspaceUiState, count: Int, current: Int, mapping: (Int) -> Int): WorkspaceUiState {
        fun Set<Int>.mapped() = map(mapping).filter { it in 0 until count }.toSet()
        return state.copy(frameCount = count, currentFrame = current.coerceIn(0, count - 1),
            strokes = state.strokes.mapNotNull { s -> mapping(s.frameIndex).takeIf { it in 0 until count }?.let { s.copy(frameIndex = it) } },
            videoFrames = state.videoFrames.entries.mapNotNull { (f, b) -> mapping(f).takeIf { it in 0 until count }?.let { it to b } }.toMap(),
            anchors = state.anchors.map { a -> a.copy(framePositions = a.framePositions.entries.mapNotNull { (f, p) -> mapping(f).takeIf { it in 0 until count }?.let { it to p } }.toMap()) },
            layers = state.layers.map { l -> val k = l.keyframeTracks; l.copy(keyframeTracks = LayerKeyframeTracks(k.transformFrames.mapped(), k.opacityFrames.mapped(), k.fxFrames.mapped())) },
            copiedFrameStrokes = emptyList(), redoStack = emptyList())
    }
    fun insert(state: WorkspaceUiState, at: Int, duplicate: Boolean = false): WorkspaceUiState {
        if (state.frameCount >= 600) return state.copy(statusBanner = "600 frame limit reached.")
        val index = at.coerceIn(0, state.frameCount)
        val source = state.currentFrame
        var next = remap(state, state.frameCount + 1, index) { if (it >= index) it + 1 else it }
        if (duplicate) {
            next = next.copy(strokes = next.strokes + state.strokes.filter { it.frameIndex == source }.map { it.copy(id = java.util.UUID.randomUUID().toString(), frameIndex = index) },
                videoFrames = next.videoFrames + state.videoFrames[source]?.let { mapOf(index to it) }.orEmpty(),
                anchors = next.anchors.map { a -> val p = state.anchors.first { it.id == a.id }.framePositions[source]; if (p == null) a else a.copy(framePositions = a.framePositions + (index to p)) })
        }
        return next.copy(statusBanner = if (duplicate) "Duplicated frame." else "Inserted blank frame at playhead.")
    }
    fun delete(state: WorkspaceUiState): WorkspaceUiState {
        if (state.frameCount <= 1) return state.copy(statusBanner = "Cannot delete the last frame.")
        val at = state.currentFrame
        return remap(state, state.frameCount - 1, at) { if (it == at) -1 else if (it > at) it - 1 else it }.copy(statusBanner = "Deleted frame. Undo restores all its data.")
    }
}
