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
import com.example.data.AiStudioService
import com.example.data.StudioRepository
import com.example.engine.StudioEngine
import com.example.model.AiTaskState
import com.example.model.CanvasStroke
import com.example.model.CloudUiState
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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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
    val cloudSyncBusy: Boolean = false,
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
    private val aiService: AiStudioService,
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

    val cloudProjects: StateFlow<CloudUiState<List<ProjectDocument>>> =
        if (isGuestMode || repository == null) {
            MutableStateFlow<CloudUiState<List<ProjectDocument>>>(CloudUiState.Success(emptyList())).asStateFlow()
        } else {
            repository.observeProjects(currentUserId)
                .map<List<ProjectDocument>, CloudUiState<List<ProjectDocument>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing cloud projects", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load cloud projects"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = CloudUiState.Loading
                )
        }

    @Suppress("OPT_IN_USAGE")
    val frameComments: StateFlow<CloudUiState<List<FrameComment>>> =
        if (isGuestMode || repository == null) {
            MutableStateFlow<CloudUiState<List<FrameComment>>>(CloudUiState.Success(emptyList())).asStateFlow()
        } else {
            _workspace.map { it.projectId }
                .flatMapLatest { projId ->
                    if (projId.isNullOrBlank()) {
                        flowOf(CloudUiState.Success(emptyList()))
                    } else {
                        repository.observeFrameComments(projId, currentUserId)
                            .map<List<FrameComment>, CloudUiState<List<FrameComment>>> { CloudUiState.Success(it) }
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                val root = firestoreError ?: error
                                emit(CloudUiState.Error(root.message ?: "Failed to load comments"))
                            }
                    }
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = CloudUiState.Success(emptyList())
                )
        }

    private var playbackJob: Job? = null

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
        val state = _workspace.value
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running(
                if (generateIsolatedMatte) "Isolating foreground matte with Gemini Nano Banana 2.1..."
                else "Analyzing subject silhouette with Gemini 3.8 Flash..."
            )
            val composite = StudioEngine.renderFrameToBitmap(
                width = 960,
                height = 540,
                frameIndex = state.currentFrame,
                layers = state.layers,
                strokes = state.strokes,
                videoFrames = state.videoFrames,
                importedImages = state.importedImages,
                grading = state.grading,
                fxStack = state.fxStack,
                anchors = state.anchors,
                transparentBackground = false
            )
            val result = aiService.analyzeRotoscopeSubject(composite, generateIsolatedMatte)
            composite.recycle()
            result.onSuccess { roto ->
                if (roto.isolatedBitmap != null) {
                    val matteLayerId = "layer_roto_${UUID.randomUUID().toString().take(4)}"
                    _workspace.update { s ->
                        val newLayer = StudioLayer(
                            id = matteLayerId,
                            name = "AI Matte: ${roto.subjectLabel.take(18)}",
                            type = LayerType.RASTER,
                            colorTagArgb = 0xFF0F766E
                        )
                        val updatedImages = s.importedImages.toMutableMap().apply {
                            put(matteLayerId, roto.isolatedBitmap)
                        }
                        s.copy(
                            layers = listOf(newLayer) + s.layers,
                            selectedLayerId = matteLayerId,
                            importedImages = updatedImages,
                            statusBanner = "Isolated '${roto.subjectLabel}' into new layer."
                        )
                    }
                }
                _aiState.value = AiTaskState.Success(
                    message = "${roto.subjectLabel}: ${roto.matteDescription}",
                    rotoscope = roto
                )
            }.onFailure { err ->
                _aiState.value = AiTaskState.Error(err.localizedMessage ?: "AI rotoscoping failed.")
            }
        }
    }

    fun runAiInBetweening() {
        val state = _workspace.value
        val frameA = state.currentFrame
        val frameB = (frameA + 1).coerceAtMost(state.frameCount - 1)
        val layerId = state.selectedLayerId
        val strokesA = state.strokes.filter { it.layerId == layerId && it.frameIndex == frameA }
        val strokesB = state.strokes.filter { it.layerId == layerId && it.frameIndex == frameB }
        if (strokesA.isEmpty() && strokesB.isEmpty()) {
            _aiState.value = AiTaskState.Error("Draw strokes on Frame ${frameA + 1} and Frame ${frameB + 1} before generating an AI in-between.")
            return
        }

        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Synthesizing midpoint in-between cel with Gemini...")
            val bmpA = StudioEngine.renderFrameToBitmap(
                width = 640, height = 360, frameIndex = frameA,
                layers = state.layers, strokes = state.strokes,
                videoFrames = state.videoFrames, importedImages = state.importedImages,
                grading = state.grading, fxStack = emptyList(), anchors = state.anchors,
                transparentBackground = false
            )
            val bmpB = StudioEngine.renderFrameToBitmap(
                width = 640, height = 360, frameIndex = frameB,
                layers = state.layers, strokes = state.strokes,
                videoFrames = state.videoFrames, importedImages = state.importedImages,
                grading = state.grading, fxStack = emptyList(), anchors = state.anchors,
                transparentBackground = false
            )
            val insertFrameIndex = frameA + 1
            val result = aiService.generateAiInBetween(
                frameABitmap = bmpA,
                frameBBitmap = bmpB,
                frameAStrokes = strokesA,
                frameBStrokes = strokesB,
                targetLayerId = layerId,
                targetFrameIndex = insertFrameIndex,
                activeColorArgb = state.toolOptions.activeColorArgb,
                baseWidth = state.toolOptions.strokeWidth
            )
            bmpA.recycle()
            bmpB.recycle()

            result.onSuccess { (summary, generatedStrokes) ->
                _workspace.update { s ->
                    val shifted = s.strokes.map { st ->
                        if (st.frameIndex >= insertFrameIndex) st.copy(frameIndex = st.frameIndex + 1) else st
                    }
                    s.copy(
                        frameCount = (s.frameCount + 1).coerceAtMost(600),
                        currentFrame = insertFrameIndex,
                        strokes = shifted + generatedStrokes,
                        statusBanner = "Inserted AI In-Between cel at Frame ${insertFrameIndex + 1}"
                    )
                }
                _aiState.value = AiTaskState.Success(summary)
            }.onFailure { err ->
                _aiState.value = AiTaskState.Error(err.localizedMessage ?: "AI in-betweening failed.")
            }
        }
    }

    fun resetAiState() {
        _aiState.value = AiTaskState.Idle
    }

    fun newBlankProject() {
        playbackJob?.cancel()
        val preservedSwatches = _workspace.value.savedColorSwatches
        _workspace.value = WorkspaceUiState(
            memberUids = listOf(currentUserId),
            isGuestMode = isGuestMode,
            savedColorSwatches = preservedSwatches,
            statusBanner = "Created fresh studio scene."
        )
    }

    fun saveProjectToCloud() {
        val repo = repository
        if (isGuestMode || repo == null) {
            _workspace.update {
                it.copy(statusBanner = "Offline Guest mode: Cloud Sync requires Google Sign-In. Export locally anytime.")
            }
            return
        }
        val state = _workspace.value
        viewModelScope.launch {
            _workspace.update { it.copy(cloudSyncBusy = true) }
            val result = repo.saveProject(
                existingProjectId = state.projectId,
                existingMemberUids = state.memberUids,
                title = state.projectTitle,
                resolutionPreset = state.resolutionPreset,
                fps = state.fps,
                frameCount = state.frameCount,
                layers = state.layers,
                strokes = state.strokes,
                grading = state.grading,
                fxStack = state.fxStack
            )
            result.onSuccess { savedId ->
                _workspace.update {
                    it.copy(
                        projectId = savedId,
                        cloudSyncBusy = false,
                        statusBanner = "Synced '${state.projectTitle}' to Cloud Firestore."
                    )
                }
            }.onFailure { err ->
                _workspace.update {
                    it.copy(
                        cloudSyncBusy = false,
                        statusBanner = "Cloud sync failed: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun loadCloudProject(doc: ProjectDocument) {
        playbackJob?.cancel()
        val restoredGrading = ColorGradingSettings(
            exposure = (doc.grading["exposure"] ?: 0.0).toFloat(),
            contrast = (doc.grading["contrast"] ?: 1.0).toFloat(),
            highlights = (doc.grading["highlights"] ?: 0.0).toFloat(),
            shadows = (doc.grading["shadows"] ?: 0.0).toFloat(),
            saturation = (doc.grading["saturation"] ?: 1.0).toFloat(),
            temperature = (doc.grading["temperature"] ?: 0.0).toFloat(),
            tint = (doc.grading["tint"] ?: 0.0).toFloat(),
            vibrance = (doc.grading["vibrance"] ?: 0.0).toFloat(),
            vignette = (doc.grading["vignette"] ?: 0.0).toFloat(),
            sharpening = (doc.grading["sharpening"] ?: 0.0).toFloat(),
            liftX = (doc.grading["liftX"] ?: 0.0).toFloat(),
            gammaX = (doc.grading["gammaX"] ?: 0.0).toFloat(),
            gainX = (doc.grading["gainX"] ?: 0.0).toFloat(),
            lutPreset = LutPreset.fromRaw(doc.lutPreset)
        )
        val restoredLayers = doc.layerSummaries.mapNotNull { m ->
            val id = m["id"] as? String ?: return@mapNotNull null
            val name = m["name"] as? String ?: "Layer"
            val typeRaw = m["type"] as? String ?: LayerType.RASTER.name
            val type = LayerType.entries.firstOrNull { it.name == typeRaw } ?: LayerType.RASTER
            val blendRaw = m["blendMode"] as? String ?: StudioBlendMode.NORMAL.name
            val blend = StudioBlendMode.entries.firstOrNull { it.name == blendRaw } ?: StudioBlendMode.NORMAL
            StudioLayer(
                id = id,
                name = name,
                type = type,
                visible = m["visible"] as? Boolean ?: true,
                opacity = (m["opacity"] as? Number)?.toFloat() ?: 1f,
                blendMode = blend,
                clippingMask = m["clippingMask"] as? Boolean ?: false
            )
        }.ifEmpty { defaultStudioLayers() }

        val restoredStrokes = doc.strokeSnapshot.mapNotNull { m ->
            val id = m["id"] as? String ?: return@mapNotNull null
            val layerId = m["layerId"] as? String ?: restoredLayers.first().id
            val frameIdx = (m["frameIndex"] as? Number)?.toInt() ?: 0
            val rawPoints = m["points"] as? List<*> ?: emptyList<Any>()
            val pts = rawPoints.mapNotNull { pItem ->
                val pMap = pItem as? Map<*, *> ?: return@mapNotNull null
                val x = (pMap["x"] as? Number)?.toFloat() ?: return@mapNotNull null
                val y = (pMap["y"] as? Number)?.toFloat() ?: return@mapNotNull null
                val pr = (pMap["p"] as? Number)?.toFloat() ?: 1f
                StrokePoint(x, y, pr)
            }
            CanvasStroke(
                id = id,
                layerId = layerId,
                frameIndex = frameIdx,
                isVector = m["isVector"] as? Boolean ?: false,
                isEraser = m["isEraser"] as? Boolean ?: false,
                colorArgb = (m["colorArgb"] as? Number)?.toLong() ?: 0xFF111318L,
                baseWidth = (m["baseWidth"] as? Number)?.toFloat() ?: 8f,
                opacity = (m["opacity"] as? Number)?.toFloat() ?: 1f,
                feathering = 0f,
                points = pts
            )
        }

        val restoredFx = doc.fxNames.mapNotNull { raw ->
            val t = FxType.entries.firstOrNull { it.name == raw } ?: return@mapNotNull null
            FxEffectItem(id = "fx_${t.name}", type = t)
        }

        val preservedSwatches = _workspace.value.savedColorSwatches
        _workspace.value = WorkspaceUiState(
            projectId = doc.id,
            memberUids = doc.memberUids,
            projectTitle = doc.title,
            resolutionPreset = ResolutionPreset.fromRaw(doc.resolutionPreset),
            fps = doc.fps.toInt().coerceIn(12, 120),
            frameCount = doc.frameCount.toInt().coerceIn(1, 600),
            layers = restoredLayers,
            selectedLayerId = restoredLayers.first().id,
            strokes = restoredStrokes,
            grading = restoredGrading,
            fxStack = restoredFx,
            savedColorSwatches = preservedSwatches,
            statusBanner = "Opened cloud project '${doc.title}'."
        )
    }

    fun inviteCollaborator(collaboratorUid: String) {
        val repo = repository
        if (isGuestMode || repo == null) {
            _workspace.update { it.copy(statusBanner = "Offline Guest mode: Sign in with Google to invite collaborators.") }
            return
        }
        val state = _workspace.value
        val projId = state.projectId
        if (projId.isNullOrBlank()) {
            _workspace.update { it.copy(statusBanner = "Save the project to Cloud first before inviting collaborators.") }
            return
        }
        viewModelScope.launch {
            val res = repo.addCollaborator(projId, state.memberUids, collaboratorUid)
            res.onSuccess {
                _workspace.update {
                    it.copy(
                        memberUids = (it.memberUids + collaboratorUid.trim()).distinct(),
                        statusBanner = "Added collaborator $collaboratorUid"
                    )
                }
            }.onFailure { err ->
                _workspace.update { it.copy(statusBanner = err.localizedMessage ?: "Invite failed.") }
            }
        }
    }

    fun postFrameComment(body: String) {
        val repo = repository
        if (isGuestMode || repo == null) {
            _workspace.update { it.copy(statusBanner = "Offline Guest mode: Sign in with Google to post cloud comments.") }
            return
        }
        val state = _workspace.value
        val projId = state.projectId
        if (projId.isNullOrBlank()) {
            _workspace.update { it.copy(statusBanner = "Save the project to Cloud first to post frame comments.") }
            return
        }
        viewModelScope.launch {
            val res = repo.addFrameComment(
                projectId = projId,
                memberUids = state.memberUids,
                frameNumber = state.currentFrame + 1,
                body = body
            )
            res.onSuccess {
                _workspace.update { it.copy(statusBanner = "Posted comment on Frame ${state.currentFrame + 1}") }
            }.onFailure { err ->
                _workspace.update { it.copy(statusBanner = err.localizedMessage ?: "Comment failed.") }
            }
        }
    }

    fun deleteCloudProject(projectId: String) {
        val repo = repository
        if (isGuestMode || repo == null) return
        viewModelScope.launch {
            val res = repo.deleteProject(projectId)
            res.onSuccess {
                _workspace.update { state ->
                    if (state.projectId == projectId) state.copy(projectId = null, statusBanner = "Deleted cloud project.")
                    else state.copy(statusBanner = "Deleted cloud project.")
                }
            }.onFailure { err ->
                _workspace.update { it.copy(statusBanner = err.localizedMessage ?: "Delete failed.") }
            }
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

        fun provideFactory(
            currentUserId: String,
            isGuestMode: Boolean = false
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val repo = if (isGuestMode) {
                    null
                } else {
                    try {
                        val databaseId = app.getString(com.example.R.string.firestore_database_id)
                        val db = if (databaseId.isNotBlank()) {
                            FirebaseFirestore.getInstance(databaseId)
                        } else {
                            FirebaseFirestore.getInstance()
                        }
                        StudioRepository(db)
                    } catch (_: Exception) {
                        null
                    }
                }
                StudioViewModel(
                    repository = repo,
                    aiService = AiStudioService(),
                    currentUserId = currentUserId,
                    isGuestMode = isGuestMode
                )
            }
        }
    }
}
