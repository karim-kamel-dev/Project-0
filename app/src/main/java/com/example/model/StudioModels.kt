package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioTool(val label: String, val shortcut: String) {
    SELECT("Select / Transform", "V"),
    RASTER_BRUSH("Raster Brush", "B"),
    VECTOR_PEN("Vector Pen", "P"),
    ERASER("Eraser", "E"),
    FILL("Paint Bucket", "G"),
    EYEDROPPER("Eyedropper", "I"),
    ROTOSCOPE_WAND("AI Rotoscope", "W"),
    TRACKER_PIN("Object Tracker", "T")
}

enum class LayerType(val label: String) {
    RASTER("Raster"),
    VECTOR("Vector"),
    VIDEO("Video"),
    AUDIO("Audio"),
    ADJUSTMENT("Adjustment"),
    GROUP("Group")
}

enum class StudioBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    ADD("Linear Dodge (Add)")
}

enum class PressureCurve(val label: String) {
    LINEAR("Linear"),
    SOFT("Soft Ease"),
    HARD("Firm Ink"),
    S_CURVE("S-Curve")
}

enum class ResolutionPreset(
    val label: String,
    val widthPx: Int,
    val heightPx: Int
) {
    HD_720("1280×720 (HD)", 1280, 720),
    FHD_1080("1920×1080 (FHD)", 1920, 1080),
    UHD_4K("3840×2160 (4K UHD)", 3840, 2160),
    DCI_8K("7680×4320 (8K Lossless)", 7680, 4320);

    companion object {
        fun fromRaw(raw: String?): ResolutionPreset =
            entries.firstOrNull { it.name == raw } ?: FHD_1080
    }
}

enum class ExportFormat(
    val label: String,
    val shortBadge: String,
    val extension: String,
    val supportsAlpha: Boolean
) {
    PNG_SEQUENCE("PNG Sequence (Lossless RGBA)", "PNG", "png", true),
    MP4_H264("MP4 Video (H.264 / H.265)", "MP4", "mp4", false),
    TRANSPARENT_GIF("Animated GIF Loop", "GIF", "gif", true),
    TIFF_EXR_SEQUENCE("TIFF / OpenEXR 16-bit Sequence", "EXR", "exr", true),
    PRORES_4444("ProRes 4444 Master Spec", "MOV", "mov", true),
    DESKTOP_PROJECT("Desktop Project (AE JSX / ToonBoom)", "JSX", "jsx", true)
}

enum class LutPreset(val label: String) {
    NEUTRAL("Neutral Linear"),
    KODAK_2383("Kodak 2383 Print"),
    FUJI_ETERNA("Fuji Eterna 250D"),
    TECHNICOLOR("Technicolor 2-Strip"),
    NOIR_MONO("Silver Noir Mono");

    companion object {
        fun fromRaw(raw: String?): LutPreset =
            entries.firstOrNull { it.name == raw } ?: NEUTRAL
    }
}

enum class FxType(val label: String) {
    GLOW("Optical Glow"),
    FILM_GRAIN("35mm Film Grain"),
    LIGHT_LEAK("Anamorphic Light Leak"),
    CHROMATIC_ABERRATION("Chromatic Aberration"),
    OPTICAL_FLOW_BLUR("Optical Flow Motion Blur")
}

enum class InspectorTab(val label: String) {
    LAYERS("Layers"),
    COLOR("Color"),
    FX("FX"),
    AI_ROTO("AI & Track")
}

enum class TopMenu(val label: String) {
    FILE("File"),
    EDIT("Edit"),
    CANVAS("Canvas"),
    LAYER("Layer"),
    FRAME("Frame"),
    EFFECTS("Effects"),
    COLOR("Color"),
    WINDOW("Window"),
    HELP("Help")
}

val DefaultStudioSwatches: List<Long> = listOf(
    0xFF111318L,
    0xFF1E40AFL,
    0xFFDC2626L,
    0xFF0F766EL,
    0xFFD97706L,
    0xFF7C3AEDL,
    0xFFEC4899L,
    0xFFFFFFFFL
)

data class ToolOptions(
    val strokeWidth: Float = 8f,
    val opacity: Float = 1f,
    val feathering: Float = 0.1f,
    val tolerance: Int = 32,
    val smoothing: Float = 0.45f,
    val pressureCurve: PressureCurve = PressureCurve.S_CURVE,
    val tiltSensitivity: Boolean = true,
    val snapping: Boolean = true,
    val blendMode: StudioBlendMode = StudioBlendMode.NORMAL,
    val activeColorArgb: Long = 0xFF111318
)

data class StrokePoint(
    val x: Float, // Normalized 0f..1f canvas coordinate
    val y: Float, // Normalized 0f..1f canvas coordinate
    val pressure: Float = 1f
)

data class CanvasStroke(
    val id: String,
    val layerId: String,
    val frameIndex: Int, // 0-based
    val isVector: Boolean,
    val isEraser: Boolean = false,
    val colorArgb: Long,
    val baseWidth: Float,
    val opacity: Float,
    val feathering: Float,
    val blendMode: StudioBlendMode = StudioBlendMode.NORMAL,
    val points: List<StrokePoint>
)

data class LayerKeyframeTracks(
    val transformFrames: Set<Int> = setOf(0),
    val opacityFrames: Set<Int> = setOf(0),
    val fxFrames: Set<Int> = emptySet()
)

data class StudioLayer(
    val id: String,
    val name: String,
    val type: LayerType,
    val visible: Boolean = true,
    val lockPosition: Boolean = false,
    val lockAlpha: Boolean = false,
    val lockPixels: Boolean = false,
    val clippingMask: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: StudioBlendMode = StudioBlendMode.NORMAL,
    val colorTagArgb: Long = 0xFF1E40AF,
    val groupExpanded: Boolean = true,
    val parentGroupId: String? = null,
    val keyframeTracks: LayerKeyframeTracks = LayerKeyframeTracks(),
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

data class ColorGradingSettings(
    val exposure: Float = 0f,        // -2f..2f
    val contrast: Float = 1f,        // 0.5f..1.8f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val whites: Float = 0f,          // -1f..1f
    val blacks: Float = 0f,          // -1f..1f
    val temperature: Float = 0f,     // -1f..1f (cool..warm)
    val tint: Float = 0f,            // -1f..1f (green..magenta)
    val saturation: Float = 1f,      // 0f..2f
    val vibrance: Float = 0f,        // -1f..1f
    val vignette: Float = 0f,        // 0f..1f
    val sharpening: Float = 0f,      // 0f..1f
    val liftX: Float = 0f,           // -1f..1f
    val liftY: Float = 0f,
    val gammaX: Float = 0f,
    val gammaY: Float = 0f,
    val gainX: Float = 0f,
    val gainY: Float = 0f,
    val curveMidLift: Float = 0f,    // -0.35f..0.35f
    val hslHueShift: Float = 0f,     // -180f..180f
    val lutPreset: LutPreset = LutPreset.NEUTRAL
)

data class FxEffectItem(
    val id: String,
    val type: FxType,
    val enabled: Boolean = true,
    val intensity: Float = 0.5f,
    val radius: Float = 0.4f
)

data class TrackedAnchor(
    val id: String,
    val label: String,
    val framePositions: Map<Int, Pair<Float, Float>> = emptyMap(),
    val pinnedLayerId: String? = null
)

data class OnionSkinSettings(
    val enabled: Boolean = true,
    val prevFrames: Int = 2,
    val nextFrames: Int = 1,
    val opacity: Float = 0.28f
)

data class RotoscopeResult(
    val subjectLabel: String,
    val matteDescription: String,
    val suggestedAction: String,
    val boundingBoxNormalized: List<Float>, // [left, top, right, bottom]
    val isolatedBitmap: Bitmap? = null
)

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val message: String) : AiTaskState
    data class Success(val message: String, val rotoscope: RotoscopeResult? = null) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val currentFrame: Int, val totalFrames: Int, val stage: String) : ExportState
    data class Completed(val filePath: String, val mimeType: String, val summary: String) : ExportState
    data class Error(val message: String) : ExportState
}

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class ProjectDocument(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "Untitled Cel Scene",
    val resolutionPreset: String = ResolutionPreset.FHD_1080.name,
    val fps: Long = 24L,
    val frameCount: Long = 16L,
    val activeLayerCount: Long = 3L,
    val lutPreset: String = LutPreset.NEUTRAL.name,
    val grading: Map<String, Double> = emptyMap(),
    val fxNames: List<String> = emptyList(),
    val layerSummaries: List<Map<String, Any>> = emptyList(),
    val strokeSnapshot: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FrameComment(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    val frameNumber: Long = 1L,
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
