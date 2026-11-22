package com.example.engine

import com.example.viewmodel.WorkspaceUiState

/** The edit boundary and every persistence boundary use the same scene limits. */
object SceneLimits {
    const val MEDIA_PIXELS = 32_000_000L
    const val SINGLE_IMAGE_PIXELS = 8_294_400L
    const val BACKUP_BYTES = 64_000_000L
    const val VIDEO_REFERENCE_FRAMES = 24

    fun error(state: WorkspaceUiState): String? {
        if (state.resolutionPreset == com.example.model.ResolutionPreset.DCI_8K) return "8K scenes are not supported in this build."
        if (state.layers.size !in 1..100 || state.frameCount !in 1..600 || state.fps !in 1..60) return "Scene limit: 100 layers, 600 frames, 1-60 fps."
        if (state.strokes.size > 100000 || state.strokes.sumOf { it.points.size.toLong() } > 2_000_000) return "Drawing point limit reached. Split the shot into smaller scenes."
        if (state.layers.map { it.id }.distinct().size != state.layers.size) return "Duplicate layer IDs."
        if (state.strokes.any { stroke -> stroke.frameIndex !in 0 until state.frameCount || !stroke.baseWidth.isFinite() || stroke.points.any { !it.x.isFinite() || !it.y.isFinite() || !it.pressure.isFinite() } }) return "Invalid drawing data."
        if ((state.videoFrames.values + state.importedImages.values).any { it.width.toLong() * it.height > SINGLE_IMAGE_PIXELS }) return "An embedded image exceeds the 4K pixel budget."
        if ((state.videoFrames.values + state.importedImages.values).sumOf { it.width.toLong() * it.height } > MEDIA_PIXELS) return "Embedded media would exceed 32 megapixels. Use a shorter reference clip or fewer images."
        return null
    }

    fun requireLoadable(state: WorkspaceUiState) { require(error(state) == null) { error(state) ?: "Invalid scene." } }
}
