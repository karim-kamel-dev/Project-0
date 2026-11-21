package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.StudioRepository
import com.example.engine.StudioEngine
import com.example.model.AiTaskState
import com.example.model.CanvasStroke
import com.example.model.LocalUiState
import com.example.model.ColorGradingSettings
import com.example.model.DefaultStudioSwatches
import com.example.model.ExportFormat
import com.example.model.ExportState
import com.example.model.FrameComment
import com.example.model.FxEffectItem
import com.example.model.FxType
import com.example.model.InspectorTab
import com.example.model.LayerType
import com.example.model.LutPreset
import com.example.model.OnionSkinSettings
import com.example.model.ProjectDocument
import com.example.model.ResolutionPreset
import com.example.model.StrokePoint
import com.example.model.StudioBlendMode
import com.example.model.StudioLayer
import com.example.model.StudioTool
import com.example.model.ToolOptions
import com.example.model.TrackedAnchor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class WorkspaceUiState(
    val projectId: String? = null,
    val memberUids: List<String> = emptyList(),
    val projectTitle: String = "Cel Scene 01",
    val resolutionPreset: ResolutionPreset = ResolutionPreset.UHD_4K,
    val fps: Int = 24,
    val frameCount: Int = 16,
    val currentFrame: Int = 0,
    val isPlaying: Boolean = false,
    val zoomScale: Float = 1f,
    val showGrid: Boolean = true,
    val showSafeMargins: Boolean = false,
    val showCheckerboard: Boolean = false,
    val showToolBarOptions: Boolean = true,
    val showInspectorDock: Boolean = true,
    val showTimelineDock: Boolean = true,
    val activeTool: StudioTool = StudioTool.RASTER_BRUSH,
    val toolOptions: ToolOptions = ToolOptions(),
    val savedColorSwatches: List<Long> = DefaultStudioSwatches,
    val activeInspectorTab: InspectorTab = InspectorTab.LAYERS,
    val layers: List<StudioLayer> = defaultStudioLayers(),
    val selectedLayerId: String = "layer_ink",
    val strokes: List<CanvasStroke> = emptyList(),
    val redoStack: List<CanvasStroke> = emptyList(),
    val copiedFrameStrokes: List<CanvasStroke> = emptyList(),
    val videoFrames: Map<Int, Bitmap> = emptyMap(),
    val importedImages: Map<String, Bitmap> = emptyMap(),
    val onionSkin: OnionSkinSettings = OnionSkinSettings(),
    val grading: ColorGradingSettings = ColorGradingSettings(),
    val fxStack: List<FxEffectItem> = emptyList(),
    val anchors: List<TrackedAnchor> = emptyList(),
    val statusBanner: String? = null,
    val localSaveBusy: Boolean = false,
    val isGuestMode: Boolean = false
)

private fun defaultStudioLayers(): List<StudioLayer> = listOf(
    StudioLayer(
        id = "layer_adj",
        name = "Master Color Grade",
        type = LayerType.ADJUSTMENT,
        colorTagArgb = 0xFF0F766E
    ),
    StudioLayer(
        id = "layer_vector",
        name = "Clean Vector Ink",
        type = LayerType.VECTOR,
        colorTagArgb = 0xFF1E40AF
    ),
    StudioLayer(
        id = "layer_ink",
        name = "Rough Cel Animation",
        type = LayerType.RASTER,
        colorTagArgb = 0xFFDC2626
    ),
    StudioLayer(
        id = "layer_video",
        name = "Rotoscope Video Track",
        type = LayerType.VIDEO,
        colorTagArgb = 0xFFD97706
    )
)

class StudioViewModel(
    private val repository: StudioRepository?,
    val currentUserId: String,
    val isGuestMode: Boolean = false
) : ViewModel() {

    private val _workspace = MutableStateFlow(
        WorkspaceUiState(
            memberUids = listOf(currentUserId),
            isGuestMode = isGuestMode
        )
    )
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _aiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiState: StateFlow<AiTaskState> = _aiState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    val localProjects: StateFlow<LocalUiState<List<ProjectDocument>>> =
        if (isGuestMode || repository == null) {
            MutableStateFlow<LocalUiState<List<ProjectDocument>>>(LocalUiState.Success(emptyList())).asStateFlow()
        } else {
            repository.observeProjects(currentUserId)
                .map<List<ProjectDocument>, LocalUiState<List<ProjectDocument>>> { LocalUiState.Success(it) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    val root = error
                    Log.w(TAG, "Error observing local projects", root)
                    emit(LocalUiState.Error(root.message ?: "Failed to load local projects"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = LocalUiState.Loading
                )
        }

    @Suppress("OPT_IN_USAGE")
    val frameComments: StateFlow<LocalUiState<List<FrameComment>>> =
        if (isGuestMode || repository == null) {
            MutableStateFlow<LocalUiState<List<FrameComment>>>(LocalUiState.Success(emptyList())).asStateFlow()
        } else {
            _workspace.map { it.projectId }
                .flatMapLatest { projId ->
                    if (projId.isNullOrBlank()) {
                        flowOf(LocalUiState.Success(emptyList()))
                    } else {
                        repository.observeFrameComments(projId, currentUserId)
                            .map<List<FrameComment>, LocalUiState<List<FrameComment>>> { LocalUiState.Success(it) }
                            .catch { error ->
                                if (error is CancellationException) throw error
                                val root = error
                                emit(LocalUiState.Error(root.message ?: "Failed to load comments"))
                            }
                    }
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = LocalUiState.Success(emptyList())
                )
        }

    private var playbackJob: Job? = null
    private var sceneGeneration = 0L

    fun selectTool(tool: StudioTool) {
        _workspace.update { it.copy(activeTool = tool) }
    }

    fun updateToolOptions(transform: (ToolOptions) -> ToolOptions) {
        _workspace.update { it.copy(toolOptions = transform(it.toolOptions)) }
    }

    fun selectColor(colorArgb: Long) {
        val opaqueColor = colorArgb or 0xFF000000L
        _workspace.update { state ->
            val nextTool = if (state.activeTool == StudioTool.ERASER) {
                StudioTool.RASTER_BRUSH
            } else {
                state.activeTool
            }
            state.copy(
                activeTool = nextTool,
                toolOptions = state.toolOptions.copy(activeColorArgb = opaqueColor)
            )
        }
    }

    fun saveCustomColorSwatch(colorArgb: Long) {
        val opaqueColor = colorArgb or 0xFF000000L
        _workspace.update { state ->
            val alreadySaved = opaqueColor in state.savedColorSwatches
            val updated = if (alreadySaved) state.savedColorSwatches else state.savedColorSwatches + opaqueColor
            val nextTool = if (state.activeTool == StudioTool.ERASER) {
                StudioTool.RASTER_BRUSH
            } else {
                state.activeTool
            }
            val hex = String.format("#%06X", (opaqueColor and 0xFFFFFFL).toInt())
            state.copy(
                activeTool = nextTool,
                toolOptions = state.toolOptions.copy(activeColorArgb = opaqueColor),
                savedColorSwatches = updated,
                statusBanner = if (alreadySaved) "Selected swatch $hex" else "Saved custom swatch $hex"
            )
        }
    }

    fun removeCustomColorSwatch(colorArgb: Long) {
        _workspace.update { state ->
            if (state.savedColorSwatches.size <= 1) {
                return@update state.copy(statusBanner = "At least one swatch must remain.")
            }
            val updated = state.savedColorSwatches.filterNot { it == colorArgb }
            if (updated.isEmpty()) return@update state
            val nextColor = if (state.toolOptions.activeColorArgb == colorArgb) {
                updated.first()
            } else {
                state.toolOptions.activeColorArgb
            }
            state.copy(
                savedColorSwatches = updated,
                toolOptions = state.toolOptions.copy(activeColorArgb = nextColor)
            )
        }
    }

    fun setSavedColorSwatches(swatches: List<Long>) {
        if (swatches.isEmpty()) return
        val normalized = swatches.map { it or 0xFF000000L }.distinct()
        _workspace.update { state ->
            state.copy(savedColorSwatches = normalized)
        }
    }

    fun selectInspectorTab(tab: InspectorTab) {
        _workspace.update { it.copy(activeInspectorTab = tab, showInspectorDock = true) }
    }

    fun togglePanelVisibility(
        toolOptions: Boolean? = null,
        inspector: Boolean? = null,
        timeline: Boolean? = null
    ) {
        _workspace.update { state ->
            state.copy(
                showToolBarOptions = toolOptions ?: state.showToolBarOptions,
                showInspectorDock = inspector ?: state.showInspectorDock,
                showTimelineDock = timeline ?: state.showTimelineDock
            )
        }
    }

    fun resetWorkspaceLayout() {
        _workspace.update {
            it.copy(
                zoomScale = 1f,
                showToolBarOptions = true,
                showInspectorDock = true,
                showTimelineDock = true,
                statusBanner = "Workspace layout restored."
            )
        }
    }

    fun setZoom(scale: Float) {
        _workspace.update { it.copy(zoomScale = scale.coerceIn(0.5f, 4f)) }
    }

    fun toggleGrid() = _workspace.update { it.copy(showGrid = !it.showGrid) }
    fun toggleSafeMargins() = _workspace.update { it.copy(showSafeMargins = !it.showSafeMargins) }
    fun toggleCheckerboard() = _workspace.update { it.copy(showCheckerboard = !it.showCheckerboard) }

    fun setResolutionPreset(preset: ResolutionPreset) {
        _workspace.update { it.copy(resolutionPreset = preset, statusBanner = "Canvas set to ${preset.label}") }
    }

    fun setFps(fps: Int) {
        val clamped = fps.coerceIn(12, 120)
        _workspace.update { it.copy(fps = clamped, statusBanner = "Timeline rate: $clamped fps") }
    }

    fun updateProjectTitle(title: String) {
        _workspace.update { it.copy(projectTitle = title.take(80)) }
    }

    fun addStroke(points: List<StrokePoint>) {
        if (points.isEmpty()) return
        val state = _workspace.value
        val layer = state.layers.firstOrNull { it.id == state.selectedLayerId } ?: return
        if (layer.lockPixels || layer.lockPosition) {
            _workspace.update { it.copy(statusBanner = "Layer '${layer.name}' is locked.") }
            return
        }
        if (layer.type == LayerType.AUDIO || layer.type == LayerType.ADJUSTMENT || layer.type == LayerType.GROUP) {
            _workspace.update { it.copy(statusBanner = "Select a Raster or Vector layer to draw.") }
            return
        }

        val stroke = CanvasStroke(
            id = "str_${UUID.randomUUID().toString().take(8)}",
            layerId = layer.id,
            frameIndex = state.currentFrame,
            isVector = (state.activeTool == StudioTool.VECTOR_PEN) || (layer.type == LayerType.VECTOR),
            isEraser = state.activeTool == StudioTool.ERASER,
            colorArgb = state.toolOptions.activeColorArgb,
            baseWidth = state.toolOptions.strokeWidth,
            opacity = state.toolOptions.opacity,
            feathering = state.toolOptions.feathering,
            blendMode = state.toolOptions.blendMode,
            points = points
        )
        _workspace.update {
            it.copy(
                strokes = it.strokes + stroke,
                redoStack = emptyList()
            )
        }
    }

    fun fillCurrentFrame() {
        val state = _workspace.value
        val layer = state.layers.firstOrNull { it.id == state.selectedLayerId } ?: return
        if (layer.lockPixels) {
            _workspace.update { it.copy(statusBanner = "Layer '${layer.name}' pixels are locked.") }
            return
        }
        val fillStroke = CanvasStroke(
            id = "fill_${UUID.randomUUID().toString().take(8)}",
            layerId = layer.id,
            frameIndex = state.currentFrame,
            isVector = false,
            isEraser = false,
            colorArgb = state.toolOptions.activeColorArgb,
            baseWidth = 650f,
            opacity = state.toolOptions.opacity * 0.4f,
            feathering = 0f,
            blendMode = state.toolOptions.blendMode,
            points = listOf(StrokePoint(0.15f, 0.5f, 1f), StrokePoint(0.85f, 0.5f, 1f))
        )
        _workspace.update {
            it.copy(
                strokes = it.strokes + fillStroke,
                redoStack = emptyList(),
                statusBanner = "Filled frame ${state.currentFrame + 1} on ${layer.name}"
            )
        }
    }

    fun offsetActiveLayer(dx: Float, dy: Float) {
        _workspace.update { state ->
            val updated = state.layers.map { layer ->
                if (layer.id == state.selectedLayerId && !layer.lockPosition) {
                    layer.copy(
                        offsetX = (layer.offsetX + dx).coerceIn(-0.8f, 0.8f),
                        offsetY = (layer.offsetY + dy).coerceIn(-0.8f, 0.8f)
                    )
                } else layer
            }
            state.copy(layers = updated)
        }
    }

    fun undoStroke() {
        _workspace.update { state ->
            val last = state.strokes.lastOrNull() ?: return@update state
            state.copy(
                strokes = state.strokes.dropLast(1),
                redoStack = state.redoStack + last
            )
        }
    }

    fun redoStroke() {
        _workspace.update { state ->
            val restored = state.redoStack.lastOrNull() ?: return@update state
            state.copy(
                strokes = state.strokes + restored,
                redoStack = state.redoStack.dropLast(1)
            )
        }
    }

    fun clearCurrentFrame() {
        _workspace.update { state ->
            val remaining = state.strokes.filterNot {
                it.frameIndex == state.currentFrame && it.layerId == state.selectedLayerId
            }
            state.copy(strokes = remaining, statusBanner = "Cleared frame ${state.currentFrame + 1}")
        }
    }

    fun copyCurrentFrame() {
        _workspace.update { state ->
            val copied = state.strokes.filter { it.frameIndex == state.currentFrame }
            state.copy(copiedFrameStrokes = copied, statusBanner = "Copied ${copied.size} strokes from frame ${state.currentFrame + 1}")
        }
    }

    fun pasteToCurrentFrame() {
        _workspace.update { state ->
            if (state.copiedFrameStrokes.isEmpty()) return@update state.copy(statusBanner = "Clipboard is empty.")
            val pasted = state.copiedFrameStrokes.map {
                it.copy(
                    id = "pst_${UUID.randomUUID().toString().take(8)}",
                    frameIndex = state.currentFrame
                )
            }
            state.copy(strokes = state.strokes + pasted, statusBanner = "Pasted ${pasted.size} strokes to frame ${state.currentFrame + 1}")
        }
    }

    fun selectLayer(layerId: String) {
        _workspace.update { it.copy(selectedLayerId = layerId) }
    }

    fun addLayer(type: LayerType) {
        _workspace.update { state ->
            val newId = "layer_${UUID.randomUUID().toString().take(6)}"
            val count = state.layers.count { it.type == type } + 1
            val newLayer = StudioLayer(
                id = newId,
                name = "${type.label} $count",
                type = type,
                colorTagArgb = when (type) {
                    LayerType.RASTER -> 0xFFDC2626
                    LayerType.VECTOR -> 0xFF1E40AF
                    LayerType.VIDEO -> 0xFFD97706
                    LayerType.AUDIO -> 0xFF7C3AED
                    LayerType.ADJUSTMENT -> 0xFF0F766E
                    LayerType.GROUP -> 0xFF4B5565
                }
            )
            state.copy(
                layers = listOf(newLayer) + state.layers,
                selectedLayerId = newId,
                statusBanner = "Added ${newLayer.name}"
            )
        }
    }

    fun updateLayer(layerId: String, transform: (StudioLayer) -> StudioLayer) {
        _workspace.update { state ->
            state.copy(layers = state.layers.map { if (it.id == layerId) transform(it) else it })
        }
    }

    fun moveLayer(layerId: String, delta: Int) {
        _workspace.update { state ->
            val list = state.layers.toMutableList()
            val idx = list.indexOfFirst { it.id == layerId }
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (idx >= 0 && target != idx) {
                val item = list.removeAt(idx)
                list.add(target, item)
            }
            state.copy(layers = list)
        }
    }

    fun deleteLayer(layerId: String) {
        _workspace.update { state ->
            if (state.layers.size <= 1) return@update state.copy(statusBanner = "At least one layer is required.")
            val filtered = state.layers.filterNot { it.id == layerId }
            val nextSelected = if (state.selectedLayerId == layerId) filtered.first().id else state.selectedLayerId
            state.copy(
                layers = filtered,
                selectedLayerId = nextSelected,
                strokes = state.strokes.filterNot { it.layerId == layerId }
            )
        }
    }

    fun toggleKeyframe(layerId: String, track: String) {
        _workspace.update { state ->
            val frame = state.currentFrame
            val updated = state.layers.map { layer ->
                if (layer.id != layerId) layer
                else {
                    val kt = layer.keyframeTracks
                    val nextTracks = when (track) {
                        "transform" -> kt.copy(
                            transformFrames = if (frame in kt.transformFrames) kt.transformFrames - frame else kt.transformFrames + frame
                        )
                        "opacity" -> kt.copy(
                            opacityFrames = if (frame in kt.opacityFrames) kt.opacityFrames - frame else kt.opacityFrames + frame
                        )
                        else -> kt.copy(
                            fxFrames = if (frame in kt.fxFrames) kt.fxFrames - frame else kt.fxFrames + frame
                        )
                    }
                    layer.copy(keyframeTracks = nextTracks)
                }
            }
            state.copy(layers = updated)
        }
    }

    fun seekFrame(index: Int) {
        _workspace.update { state ->
            state.copy(currentFrame = index.coerceIn(0, (state.frameCount - 1).coerceAtLeast(0)))
        }
    }

    fun stepPreviousFrame() {
        pausePlayback()
        _workspace.update { state ->
            state.copy(currentFrame = (state.currentFrame - 1).coerceAtLeast(0))
        }
    }

    fun stepNextFrame() {
        pausePlayback()
        _workspace.update { state ->
            state.copy(currentFrame = (state.currentFrame + 1).coerceAtMost((state.frameCount - 1).coerceAtLeast(0)))
        }
    }

    fun insertKeyframeFrame() {
        _workspace.update { state ->
            val nextCount = (state.frameCount + 1).coerceAtMost(600)
            state.copy(
                frameCount = nextCount,
                currentFrame = state.frameCount,
                statusBanner = "Inserted frame ${state.frameCount + 1}"
            )
        }
    }

    fun duplicateCurrentFrame() {
        _workspace.update { state ->
            val nextCount = (state.frameCount + 1).coerceAtMost(600)
            val newIdx = state.currentFrame + 1
            val shifted = state.strokes.map { s ->
                if (s.frameIndex >= newIdx) s.copy(frameIndex = s.frameIndex + 1) else s
            }
            val clones = state.strokes.filter { it.frameIndex == state.currentFrame }.map { s ->
                s.copy(id = "dup_${UUID.randomUUID().toString().take(8)}", frameIndex = newIdx)
            }
            state.copy(
                frameCount = nextCount,
                currentFrame = newIdx.coerceAtMost(nextCount - 1),
                strokes = shifted + clones,
                statusBanner = "Duplicated frame ${state.currentFrame + 1}"
            )
        }
    }

    fun deleteCurrentFrame() {
        _workspace.update { state ->
            if (state.frameCount <= 1) return@update state.copy(statusBanner = "Cannot delete the last remaining frame.")
            val removed = state.currentFrame
            val adjusted = state.strokes
                .filterNot { it.frameIndex == removed }
                .map { if (it.frameIndex > removed) it.copy(frameIndex = it.frameIndex - 1) else it }
            val newCount = state.frameCount - 1
            state.copy(
                frameCount = newCount,
                currentFrame = removed.coerceAtMost(newCount - 1),
                strokes = adjusted,
                statusBanner = "Deleted frame ${removed + 1}"
            )
        }
    }

    fun startPlayback() {
        if (_workspace.value.isPlaying) return
        playbackJob?.cancel()
        _workspace.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            while (_workspace.value.isPlaying) {
                val fps = _workspace.value.fps.coerceIn(12, 120)
                delay((1000L / fps).coerceAtLeast(8L))
                _workspace.update { state ->
                    val count = state.frameCount.coerceAtLeast(1)
                    val next = (state.currentFrame + 1) % count
                    state.copy(currentFrame = next)
                }
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        if (_workspace.value.isPlaying) {
            _workspace.update { it.copy(isPlaying = false) }
        }
    }

    fun togglePlayback() {
        if (_workspace.value.isPlaying) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    fun updateOnionSkin(transform: (OnionSkinSettings) -> OnionSkinSettings) {
        _workspace.update { it.copy(onionSkin = transform(it.onionSkin)) }
    }

    fun updateGrading(transform: (ColorGradingSettings) -> ColorGradingSettings) {
        _workspace.update { it.copy(grading = transform(it.grading)) }
    }

    fun resetGrading() {
        _workspace.update { it.copy(grading = ColorGradingSettings(), statusBanner = "Color grading reset.") }
    }

    fun addFx(type: FxType) {
        _workspace.update { state ->
            val item = FxEffectItem(
                id = "fx_${UUID.randomUUID().toString().take(6)}",
                type = type
            )
            state.copy(fxStack = state.fxStack + item, statusBanner = "Added ${type.label}")
        }
    }

    fun updateFx(fxId: String, transform: (FxEffectItem) -> FxEffectItem) {
        _workspace.update { state ->
            state.copy(fxStack = state.fxStack.map { if (it.id == fxId) transform(it) else it })
        }
    }

    fun removeFx(fxId: String) {
        _workspace.update { state ->
            state.copy(fxStack = state.fxStack.filterNot { it.id == fxId })
        }
    }

    fun clearFx() {
        _workspace.update { it.copy(fxStack = emptyList(), statusBanner = "FX stack cleared.") }
    }

    fun placeTrackingPin(normX: Float, normY: Float) {
        _workspace.update { state ->
            val currentAnchor = state.anchors.firstOrNull()
            val updatedAnchors = if (currentAnchor == null) {
                listOf(
                    TrackedAnchor(
                        id = "trk_1",
                        label = "Motion Pin A",
                        framePositions = mapOf(state.currentFrame to (normX to normY)),
                        pinnedLayerId = state.selectedLayerId
                    )
                )
            } else {
                val updatedMap = currentAnchor.framePositions.toMutableMap().apply {
                    put(state.currentFrame, normX to normY)
                }
                listOf(currentAnchor.copy(framePositions = updatedMap, pinnedLayerId = state.selectedLayerId))
            }
            state.copy(
                anchors = updatedAnchors,
                statusBanner = "Pinned Motion Anchor at Frame ${state.currentFrame + 1}"
            )
        }
    }

    fun importVideoUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _workspace.update { it.copy(statusBanner = "Extracting video frames for rotoscoping...") }
            val result = StudioEngine.extractVideoFrames(context, uri, _workspace.value.frameCount)
            result.onSuccess { frames ->
                _workspace.update { state ->
                    val hasVideoLayer = state.layers.any { it.type == LayerType.VIDEO }
                    val updatedLayers = if (hasVideoLayer) state.layers else {
                        state.layers + StudioLayer("layer_video", "Rotoscope Video Track", LayerType.VIDEO, colorTagArgb = 0xFFD97706)
                    }
                    state.copy(
                        videoFrames = frames,
                        layers = updatedLayers,
                        statusBanner = "Imported ${frames.size} video frames onto Video Track."
                    )
                }
            }.onFailure { err ->
                _workspace.update { it.copy(statusBanner = "Video import failed: ${err.localizedMessage}") }
            }
        }
    }

    fun importImageUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = StudioEngine.decodeImageUri(context, uri)
            result.onSuccess { bmp ->
                _workspace.update { state ->
                    val targetId = state.selectedLayerId
                    val updatedMap = state.importedImages.toMutableMap().apply { put(targetId, bmp) }
                    state.copy(
                        importedImages = updatedMap,
                        statusBanner = "Imported reference image onto active layer."
                    )
                }
            }.onFailure { err ->
                _workspace.update { it.copy(statusBanner = "Image import failed: ${err.localizedMessage}") }
            }
        }
    }

    fun runAiRotoscope(generateIsolatedMatte: Boolean) {
        _aiState.value = AiTaskState.Error("Online AI is not included in this offline edition. Use video import and manual tracing.")
    }

    fun runAiInBetweening() {
        _aiState.value = AiTaskState.Error("Online AI is not included in this offline edition. Draw or duplicate frames manually.")
    }

    fun newBlankProject() {
        sceneGeneration += 1
        playbackJob?.cancel()
        val preservedSwatches = _workspace.value.savedColorSwatches
        _workspace.value = WorkspaceUiState(
            memberUids = listOf(currentUserId),
            isGuestMode = isGuestMode,
            savedColorSwatches = preservedSwatches,
            statusBanner = "Created fresh studio scene."
        )
    }

    fun saveProjectLocally() {
        val repo = repository ?: return
        if (_workspace.value.localSaveBusy) return
        val generation = sceneGeneration
        val snapshot = _workspace.value.copy(isPlaying = false, localSaveBusy = false, statusBanner = null)
        _workspace.update { it.copy(localSaveBusy = true) }
        viewModelScope.launch {
            try {
                val id = repo.saveWorkspace(snapshot)
                _workspace.update {
                    if (sceneGeneration == generation) it.copy(projectId = id, localSaveBusy = false,
                        statusBanner = "Saved locally. Changes made during saving need another save.")
                    else it.copy(localSaveBusy = false, statusBanner = "Previous scene saved locally.")
                }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _workspace.update { it.copy(localSaveBusy = false, statusBanner = "Local save failed: ${e.localizedMessage}") }
            } finally {
                _workspace.update { it.copy(localSaveBusy = false) }
            }
        }
    }

    fun loadLocalProject(doc: ProjectDocument) {
        if (_workspace.value.localSaveBusy) return
        val generation = sceneGeneration
        viewModelScope.launch {
            try {
                val saved = requireNotNull(repository).loadWorkspace(doc.id)
                if (sceneGeneration != generation) return@launch
                playbackJob?.cancel()
                sceneGeneration += 1
                _workspace.value = saved.copy(isPlaying = false, localSaveBusy = false,
                    isGuestMode = false, statusBanner = "Opened local project '${doc.title}'.")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _workspace.update { it.copy(statusBanner = "Could not open local project: ${e.localizedMessage}") }
            }
        }
    }

    fun inviteCollaborator(collaboratorUid: String) {
        _workspace.update { it.copy(statusBanner = "Collaboration is not available in the offline edition.") }
    }

    fun postFrameComment(body: String) {
        val state = _workspace.value
        val id = state.projectId
        if (id == null) {
            _workspace.update { it.copy(statusBanner = "Save the project locally before adding notes.") }
            return
        }
        viewModelScope.launch {
            requireNotNull(repository).addFrameComment(id, emptyList(), state.currentFrame + 1, body)
                .onSuccess { _workspace.update { it.copy(statusBanner = "Frame note saved on this device.") } }
                .onFailure { error -> _workspace.update { it.copy(statusBanner = error.localizedMessage ?: "Could not save note.") } }
        }
    }

    fun deleteLocalProject(projectId: String) {
        if (_workspace.value.localSaveBusy) return
        viewModelScope.launch {
            requireNotNull(repository).deleteProject(projectId)
                .onSuccess {
                    _workspace.update { state ->
                        if (state.projectId == projectId) state.copy(projectId = null, statusBanner = "Deleted local project.")
                        else state.copy(statusBanner = "Deleted local project.")
                    }
                }
                .onFailure { error -> _workspace.update { it.copy(statusBanner = error.localizedMessage ?: "Delete failed.") } }
        }
    }

    fun startExport(context: Context, format: ExportFormat, includeAlpha: Boolean = format.supportsAlpha) {
        val state = _workspace.value
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting(0, state.frameCount, "Initializing ${format.shortBadge} render pipeline...")
            val result = StudioEngine.exportProject(
                context = context,
                projectTitle = state.projectTitle,
                resolutionPreset = state.resolutionPreset,
                fps = state.fps,
                frameCount = state.frameCount,
                format = format,
                layers = state.layers,
                strokes = state.strokes,
                videoFrames = state.videoFrames,
                importedImages = state.importedImages,
                grading = state.grading,
                fxStack = state.fxStack,
                anchors = state.anchors,
                includeAlpha = includeAlpha,
                onProgress = { cur, total, stage ->
                    _exportState.value = ExportState.Exporting(cur, total, stage)
                }
            )
            result.onSuccess { (file, mime, summary) ->
                _exportState.value = ExportState.Completed(file.absolutePath, mime, summary)
            }.onFailure { err ->
                _exportState.value = ExportState.Error(err.localizedMessage ?: "Export failed.")
            }
        }
    }

    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }

    fun clearStatusBanner() {
        _workspace.update { it.copy(statusBanner = null) }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }

    companion object {
        private const val TAG = "StudioViewModel"

        fun provideFactory(): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                StudioViewModel(repository = StudioRepository(app), currentUserId = "local", isGuestMode = false)
            }
        }
    }
}
