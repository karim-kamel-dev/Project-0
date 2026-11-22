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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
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
    val documentKey: String = UUID.randomUUID().toString(),
    val documentRevision: Long = 0,
    val hasUnsavedChanges: Boolean = false,
    val sceneChanging: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val projectTitle: String = "Cel Scene 01",
    val resolutionPreset: ResolutionPreset = ResolutionPreset.HD_720,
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
        name = "Clean Ink",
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

    private val undoHistory = java.util.ArrayDeque<WorkspaceUiState>()
    private val redoHistory = java.util.ArrayDeque<WorkspaceUiState>()
    private var editCounter = 0L
    private var lastMoveAt = 0L
    val recoverableProjects = repository?.observeRecoveries()?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        ?: MutableStateFlow<List<ProjectDocument>>(emptyList())

    init {
        viewModelScope.launch {
            _workspace.map { it.documentRevision }.distinctUntilChanged().collectLatest { revision ->
                if (revision == 0L) return@collectLatest
                delay(1200)
                val snapshot = _workspace.value
                try { repository?.saveRecovery(snapshot) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { _workspace.update { it.copy(statusBanner = "Recovery save failed: ${e.message}. Save a portable backup.") } }
            }
        }
    }

    private fun editDocument(coalesce: Boolean = false, transform: (WorkspaceUiState) -> WorkspaceUiState) {
        val before = _workspace.value
        if (before.sceneChanging) return
        val after = transform(before)
        val limitError = com.example.engine.SceneLimits.error(after)
        if (limitError != null) {
            _workspace.update { it.copy(statusBanner = "Edit cancelled: $limitError") }
            return
        }
        if (after == before) return
        val moving = coalesce
        val now = android.os.SystemClock.elapsedRealtime()
        if (!(moving && lastMoveAt > 0 && now - lastMoveAt < 350)) {
            undoHistory.addLast(before)
            if (undoHistory.size > 32) undoHistory.removeFirst()
        }
        lastMoveAt = if (moving) now else 0
        redoHistory.clear()
        _workspace.value = after.copy(documentRevision = ++editCounter, hasUnsavedChanges = true, redoStack = emptyList())
    }

    private fun restoreHistory(saved: WorkspaceUiState, message: String) {
        val current = _workspace.value
        _workspace.value = saved.copy(projectId = current.projectId, documentKey = current.documentKey,
            documentRevision = ++editCounter, isPlaying = false, localSaveBusy = false,
            hasUnsavedChanges = true, statusBanner = message)
    }

    private fun resetHistory() { undoHistory.clear(); redoHistory.clear(); lastMoveAt = 0 }

    private fun changeScene(loader: suspend () -> WorkspaceUiState) {
        if (_workspace.value.localSaveBusy || _workspace.value.sceneChanging) return
        pausePlayback()
        val previous = _workspace.value
        _workspace.update { it.copy(sceneChanging = true) }
        viewModelScope.launch {
            try {
                repository?.saveRecovery(previous)
                val loaded = loader()
                sceneGeneration++; resetHistory()
                _workspace.value = loaded.copy(documentRevision = ++editCounter, sceneChanging = false, isPlaying = false, localSaveBusy = false)
            } catch (e: CancellationException) { _workspace.update { it.copy(sceneChanging = false) }; throw e }
              catch (e: Exception) { _workspace.update { it.copy(sceneChanging = false, statusBanner = "Scene unchanged: ${e.message}") } }
        }
    }

    fun restoreRecovery(id: String) = changeScene {
        requireNotNull(repository).loadRecovery(id).copy(hasUnsavedChanges = true,
            statusBanner = "Recovered local edits. Save a project or portable backup.")
    }

    fun saveBackup(context: Context) {
        val snapshot = _workspace.value
        viewModelScope.launch {
            try {
                val file = requireNotNull(repository).writeBackup(context, snapshot)
                _exportState.value = ExportState.Completed(file.absolutePath, "application/zip", "Portable .kkstudio project, including drawing media and local notes.")
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) { _exportState.value = ExportState.Error("Backup failed: ${e.message}") }
        }
    }

    fun importBackup(context: Context, uri: Uri) = changeScene {
        requireNotNull(repository).readBackup(context, uri).copy(hasUnsavedChanges = true,
            statusBanner = "Imported as a separate project copy.")
    }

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
        if (preset == ResolutionPreset.DCI_8K) { _workspace.update { it.copy(statusBanner = "8K is not supported in this build.") }; return }
        editDocument { it.copy(resolutionPreset = preset, statusBanner = "Canvas set to ${preset.label}") }
    }

    fun setFps(fps: Int) {
        val clamped = fps.coerceIn(1, 60)
        editDocument { it.copy(fps = clamped, statusBanner = "Timeline rate: $clamped fps") }
    }

    fun updateProjectTitle(title: String) {
        editDocument { it.copy(projectTitle = title.take(80)) }
    }

    fun addStroke(points: List<StrokePoint>) {
        if (points.isEmpty()) return
        val state = _workspace.value
        val layer = state.layers.firstOrNull { it.id == state.selectedLayerId } ?: return
        if (layer.lockPixels || (layer.lockAlpha && state.activeTool == StudioTool.ERASER)) {
            editDocument { it.copy(statusBanner = "Layer '${layer.name}' is locked.") }
            return
        }
        if (layer.type !in listOf(LayerType.RASTER, LayerType.VECTOR)) {
            editDocument { it.copy(statusBanner = "Select a Raster or Vector layer to draw.") }
            return
        }

        val offset = com.example.engine.SceneRenderer.layerOffset(layer, state.currentFrame, state.anchors)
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
            points = points.map { it.copy(x = it.x - offset.first, y = it.y - offset.second) },
            alphaLocked = layer.lockAlpha
        )
        editDocument {
            it.copy(
                strokes = it.strokes + stroke,
                redoStack = emptyList()
            )
        }
    }

    fun fillCurrentFrame(x: Float = .5f, y: Float = .5f) {
        val state = _workspace.value
        val layer = state.layers.firstOrNull { it.id == state.selectedLayerId } ?: return
        if (layer.lockPixels || layer.lockAlpha || layer.type !in listOf(LayerType.RASTER, LayerType.VECTOR)) {
            _workspace.update { it.copy(statusBanner = "Choose an unlocked drawing layer. Unlock alpha before filling.") }; return
        }
        // Convert canvas seed to layer-local coordinates, including a manually pinned offset.
        val pin = state.anchors.firstOrNull { it.pinnedLayerId == layer.id }
        val p = pin?.framePositions?.get(state.currentFrame); val base = pin?.framePositions?.get(0)
        val dx = layer.offsetX + if (p != null && base != null) p.first - base.first else 0f
        val dy = layer.offsetY + if (p != null && base != null) p.second - base.second else 0f
        val seed = StrokePoint(x - dx, y - dy)
        if (seed.x !in 0f..1f || seed.y !in 0f..1f) return
        editDocument { it.copy(strokes = it.strokes + CanvasStroke(UUID.randomUUID().toString(), layer.id, state.currentFrame, false,
            colorArgb = state.toolOptions.activeColorArgb, baseWidth = 0f, opacity = state.toolOptions.opacity,
            feathering = 0f, points = emptyList(), fillSeed = seed, fillTolerance = state.toolOptions.tolerance), statusBanner = "Filled connected region. Undo is available.") }
    }

    fun offsetActiveLayer(dx: Float, dy: Float) {
        editDocument(coalesce = true) { state ->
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
        if (undoHistory.isEmpty()) return
        pausePlayback()
        redoHistory.addLast(_workspace.value)
        restoreHistory(undoHistory.removeLast(), "Undid scene edit.")
    }

    fun redoStroke() {
        if (redoHistory.isEmpty()) return
        pausePlayback()
        undoHistory.addLast(_workspace.value)
        restoreHistory(redoHistory.removeLast(), "Redid scene edit.")
    }

    fun clearCurrentFrame() {
        editDocument { state ->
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
        editDocument { state ->
            if (state.copiedFrameStrokes.isEmpty()) return@editDocument state.copy(statusBanner = "Clipboard is empty.")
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
        editDocument { state ->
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
        editDocument { state ->
            state.copy(layers = state.layers.map { if (it.id == layerId) transform(it) else it })
        }
    }

    fun moveLayer(layerId: String, delta: Int) {
        editDocument { state ->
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
        editDocument { state ->
            if (state.layers.size <= 1) return@editDocument state.copy(statusBanner = "At least one layer is required.")
            val filtered = state.layers.filterNot { it.id == layerId }
            val nextSelected = if (state.selectedLayerId == layerId) filtered.first().id else state.selectedLayerId
            state.copy(
                layers = filtered,
                selectedLayerId = nextSelected,
                strokes = state.strokes.filterNot { it.layerId == layerId },
                importedImages = state.importedImages - layerId,
                anchors = state.anchors.filterNot { it.pinnedLayerId == layerId }
            )
        }
    }

    fun toggleKeyframe(layerId: String, track: String) {
        editDocument { state ->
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

    fun insertKeyframeFrame() = editDocument { com.example.engine.SceneTimeline.insert(it, it.currentFrame) }

    fun duplicateCurrentFrame() = editDocument { com.example.engine.SceneTimeline.insert(it, it.currentFrame + 1, true) }

    fun deleteCurrentFrame() = editDocument { com.example.engine.SceneTimeline.delete(it) }

    fun startPlayback() {
        if (_workspace.value.isPlaying) return
        playbackJob?.cancel()
        _workspace.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            while (_workspace.value.isPlaying) {
                val fps = _workspace.value.fps.coerceIn(1, 60)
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
        editDocument { it.copy(grading = transform(it.grading)) }
    }

    fun resetGrading() {
        editDocument { it.copy(grading = ColorGradingSettings(), statusBanner = "Color grading reset.") }
    }

    fun addFx(type: FxType) {
        editDocument { state ->
            val item = FxEffectItem(
                id = "fx_${UUID.randomUUID().toString().take(6)}",
                type = type
            )
            state.copy(fxStack = state.fxStack + item, statusBanner = "Added ${type.label}")
        }
    }

    fun updateFx(fxId: String, transform: (FxEffectItem) -> FxEffectItem) {
        editDocument { state ->
            state.copy(fxStack = state.fxStack.map { if (it.id == fxId) transform(it) else it })
        }
    }

    fun removeFx(fxId: String) {
        editDocument { state ->
            state.copy(fxStack = state.fxStack.filterNot { it.id == fxId })
        }
    }

    fun clearFx() {
        editDocument { it.copy(fxStack = emptyList(), statusBanner = "FX stack cleared.") }
    }

    fun placeTrackingPin(normX: Float, normY: Float) {
        editDocument { state ->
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

    internal fun acceptVideoFrames(frames: Map<Int, Bitmap>) {
        editDocument { state ->
            val updatedLayers = if (state.layers.any { it.type == LayerType.VIDEO }) state.layers else
                state.layers + StudioLayer("layer_video", "Video Reference", LayerType.VIDEO, colorTagArgb = 0xFFD97706)
            state.copy(videoFrames = frames, layers = updatedLayers,
                statusBanner = "Imported ${frames.size} sampled reference frames. This is not an FPS-matched video timeline.")
        }
    }

    internal fun acceptImage(targetId: String, bitmap: Bitmap) {
        if (_workspace.value.layers.none { it.id == targetId && it.type in listOf(LayerType.RASTER, LayerType.VECTOR) }) {
            _workspace.update { it.copy(statusBanner = "Choose a drawing layer for this image.") }; return
        }
        editDocument { it.copy(importedImages = it.importedImages + (targetId to bitmap), statusBanner = "Imported reference image.") }
    }

    fun importVideoUri(context: Context, uri: Uri) {
        val generation = sceneGeneration
        val count = _workspace.value.frameCount.coerceAtMost(com.example.engine.SceneLimits.VIDEO_REFERENCE_FRAMES)
        viewModelScope.launch {
            _workspace.update { it.copy(statusBanner = "Sampling up to 24 video-reference frames…") }
            val result = StudioEngine.extractVideoFrames(context, uri, count)
            if (generation != sceneGeneration || _workspace.value.sceneChanging) return@launch
            result.onSuccess { frames -> acceptVideoFrames(frames) }
                .onFailure { err -> _workspace.update { it.copy(statusBanner = "Video import failed: ${err.localizedMessage}") } }
        }
    }

    fun importImageUri(context: Context, uri: Uri) {
        val generation = sceneGeneration
        val target = _workspace.value.selectedLayerId
        viewModelScope.launch {
            val result = StudioEngine.decodeImageUri(context, uri)
            if (generation != sceneGeneration || _workspace.value.sceneChanging) return@launch
            result.onSuccess { bmp -> acceptImage(target, bmp) }
                .onFailure { err -> _workspace.update { it.copy(statusBanner = "Image import failed: ${err.localizedMessage}") } }
        }
    }

    fun runAiRotoscope(generateIsolatedMatte: Boolean) {
        _aiState.value = AiTaskState.Error("Online AI is not included in this offline edition. Use video import and manual tracing.")
    }

    fun runAiInBetweening() {
        _aiState.value = AiTaskState.Error("Online AI is not included in this offline edition. Draw or duplicate frames manually.")
    }

    fun newBlankProject() = changeScene {
        WorkspaceUiState(memberUids = listOf(currentUserId), savedColorSwatches = _workspace.value.savedColorSwatches,
            statusBanner = "New scene. Previous edits kept in Recoveries.")
    }

    fun saveProjectLocally() {
        val repo = repository ?: return
        if (_workspace.value.localSaveBusy || _workspace.value.sceneChanging) return
        val generation = sceneGeneration
        val snapshot = _workspace.value.copy(isPlaying = false, localSaveBusy = false, statusBanner = null)
        _workspace.update { it.copy(localSaveBusy = true) }
        viewModelScope.launch {
            try {
                val id = repo.saveWorkspace(snapshot)
                _workspace.update {
                    if (sceneGeneration == generation) it.copy(projectId = id, localSaveBusy = false,
                        hasUnsavedChanges = it.documentRevision != snapshot.documentRevision,
                        statusBanner = if (it.documentRevision == snapshot.documentRevision) "Saved locally." else "Snapshot saved. Newer changes still need saving.")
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

    fun loadLocalProject(doc: ProjectDocument) = changeScene {
        requireNotNull(repository).loadWorkspace(doc.id).copy(hasUnsavedChanges = false,
            statusBanner = "Opened local project '${doc.title}'.")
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
        if (_workspace.value.localSaveBusy || _workspace.value.sceneChanging) return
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
