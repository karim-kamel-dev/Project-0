package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.DefaultStudioSwatches
import com.example.ui.canvas.FloatingCanvasTool
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.pow

@Immutable
data class PathPoint(
    val x: Float, // Normalized 0f..1f horizontal coordinate
    val y: Float, // Normalized 0f..1f vertical coordinate
    val pressure: Float = 1f
)

@Immutable
data class DrawnPath(
    val id: String = UUID.randomUUID().toString(),
    val points: List<PathPoint>,
    val colorArgb: Long = 0xFF111318L,
    val strokeWidth: Float = 8f,
    val isEraser: Boolean = false,
    val opacity: Float = 1f,
    val hardness: Float = 0.9f
)

@Immutable
data class OnionSkinConfig(
    val enabled: Boolean = true,
    val previousFramesCount: Int = 2,
    val nextFramesCount: Int = 1,
    val baseAlpha: Float = 0.35f,
    val falloffFactor: Float = 0.55f,
    val previousTintArgb: Long = 0xFFE11D48L,
    val nextTintArgb: Long = 0xFF0284C7L,
    val useColorTint: Boolean = true
)

@Immutable
data class OnionSkinFrame(
    val frameIndex: Int,
    val offset: Int, // Negative for previous frames, positive for next frames
    val alpha: Float,
    val tintArgb: Long?,
    val paths: List<DrawnPath>
)

@Immutable
data class CanvasUiState(
    val frames: Map<Int, List<DrawnPath>> = mapOf(0 to emptyList()),
    val currentFrameIndex: Int = 0,
    val totalFrames: Int = 1,
    val activePath: DrawnPath? = null,
    val activeColorArgb: Long = 0xFF111318L,
    val savedSwatches: List<Long> = DefaultStudioSwatches,
    val strokeWidth: Float = 8f,
    val brushHardness: Float = 0.9f,
    val brushOpacity: Float = 1f,
    val isEraser: Boolean = false,
    val activeTool: FloatingCanvasTool = FloatingCanvasTool.PENCIL,
    val onionSkin: OnionSkinConfig = OnionSkinConfig(),
    val onionSkinFrames: List<OnionSkinFrame> = emptyList(),
    val isPlaying: Boolean = false,
    val playbackFps: Int = 12,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoCount: Int = 0,
    val redoCount: Int = 0,
    val lastUndoLabel: String? = null,
    val lastRedoLabel: String? = null
) {
    val onionSkinEnabled: Boolean
        get() = onionSkin.enabled

    val currentFramePaths: List<DrawnPath>
        get() = frames[currentFrameIndex].orEmpty()

    val previousFramePaths: List<DrawnPath>
        get() = if (currentFrameIndex > 0) frames[currentFrameIndex - 1].orEmpty() else emptyList()

    val nextFramePaths: List<DrawnPath>
        get() = if (currentFrameIndex + 1 < totalFrames) frames[currentFrameIndex + 1].orEmpty() else emptyList()
}

class CanvasViewModel(
    val undoRedoManager: CanvasUndoRedoManager = CanvasUndoRedoManager()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CanvasUiState())
    val uiState: StateFlow<CanvasUiState> = _uiState.asStateFlow()

    private var playbackJob: Job? = null

    private fun updateCanvasState(transform: (CanvasUiState) -> CanvasUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            val trackedSkins = computeOnionSkinFrames(
                frames = next.frames,
                currentFrameIndex = next.currentFrameIndex,
                totalFrames = next.totalFrames,
                config = next.onionSkin
            )
            val fIdx = next.currentFrameIndex
            next.copy(
                onionSkinFrames = trackedSkins,
                canUndo = undoRedoManager.canUndo(fIdx),
                canRedo = undoRedoManager.canRedo(fIdx),
                undoCount = undoRedoManager.undoCount(fIdx),
                redoCount = undoRedoManager.redoCount(fIdx),
                lastUndoLabel = undoRedoManager.peekUndoLabel(fIdx),
                lastRedoLabel = undoRedoManager.peekRedoLabel(fIdx)
            )
        }
    }

    private fun computeOnionSkinFrames(
        frames: Map<Int, List<DrawnPath>>,
        currentFrameIndex: Int,
        totalFrames: Int,
        config: OnionSkinConfig
    ): List<OnionSkinFrame> {
        if (!config.enabled) return emptyList()
        val result = mutableListOf<OnionSkinFrame>()

        // Track previous frames (furthest first so closer frames draw on top)
        for (dist in config.previousFramesCount downTo 1) {
            val targetIdx = currentFrameIndex - dist
            if (targetIdx >= 0) {
                val paths = frames[targetIdx].orEmpty().filterNot { it.isEraser }
                if (paths.isNotEmpty()) {
                    val alpha = (config.baseAlpha * config.falloffFactor.pow(dist - 1))
                        .coerceIn(0.03f, 0.90f)
                    result.add(
                        OnionSkinFrame(
                            frameIndex = targetIdx,
                            offset = -dist,
                            alpha = alpha,
                            tintArgb = if (config.useColorTint) config.previousTintArgb else null,
                            paths = paths
                        )
                    )
                }
            }
        }

        // Track next frames (furthest first)
        for (dist in config.nextFramesCount downTo 1) {
            val targetIdx = currentFrameIndex + dist
            if (targetIdx < totalFrames) {
                val paths = frames[targetIdx].orEmpty().filterNot { it.isEraser }
                if (paths.isNotEmpty()) {
                    val alpha = (config.baseAlpha * config.falloffFactor.pow(dist - 1))
                        .coerceIn(0.03f, 0.90f)
                    result.add(
                        OnionSkinFrame(
                            frameIndex = targetIdx,
                            offset = dist,
                            alpha = alpha,
                            tintArgb = if (config.useColorTint) config.nextTintArgb else null,
                            paths = paths
                        )
                    )
                }
            }
        }

        return result
    }

    fun startPath(normalizedX: Float, normalizedY: Float, pressure: Float = 1f) {
        val clampedX = normalizedX.coerceIn(0f, 1f)
        val clampedY = normalizedY.coerceIn(0f, 1f)
        val clampedP = pressure.coerceIn(0.2f, 1f)
        _uiState.update { state ->
            state.copy(
                activePath = DrawnPath(
                    points = listOf(PathPoint(clampedX, clampedY, clampedP)),
                    colorArgb = state.activeColorArgb,
                    strokeWidth = state.strokeWidth,
                    isEraser = state.isEraser,
                    opacity = state.brushOpacity,
                    hardness = state.brushHardness
                )
            )
        }
    }

    fun appendToPath(normalizedX: Float, normalizedY: Float, pressure: Float = 1f) {
        val clampedX = normalizedX.coerceIn(0f, 1f)
        val clampedY = normalizedY.coerceIn(0f, 1f)
        val clampedP = pressure.coerceIn(0.2f, 1f)
        _uiState.update { state ->
            val current = state.activePath ?: return@update state
            state.copy(
                activePath = current.copy(
                    points = current.points + PathPoint(clampedX, clampedY, clampedP)
                )
            )
        }
    }

    fun commitPath() {
        updateCanvasState { state ->
            val finished = state.activePath ?: return@updateCanvasState state
            if (finished.points.isEmpty()) {
                return@updateCanvasState state.copy(activePath = null)
            }
            val frameIdx = state.currentFrameIndex
            val beforePaths = state.frames[frameIdx].orEmpty()
            val afterPaths = beforePaths + finished
            undoRedoManager.recordAction(
                frameIndex = frameIdx,
                label = if (finished.isEraser) "Erase Stroke" else "Draw Stroke",
                beforePaths = beforePaths,
                afterPaths = afterPaths
            )
            val updatedFrames = state.frames.toMutableMap().apply {
                put(frameIdx, afterPaths)
            }
            state.copy(
                frames = updatedFrames,
                activePath = null
            )
        }
    }

    fun cancelPath() {
        _uiState.update { it.copy(activePath = null) }
    }

    fun selectFrame(frameIndex: Int) {
        updateCanvasState { state ->
            val clamped = frameIndex.coerceIn(0, (state.totalFrames - 1).coerceAtLeast(0))
            val updatedFrames = if (state.frames.containsKey(clamped)) {
                state.frames
            } else {
                state.frames + (clamped to emptyList())
            }
            state.copy(
                frames = updatedFrames,
                currentFrameIndex = clamped,
                activePath = null
            )
        }
    }

    fun previousFrame() {
        pause()
        selectFrame((_uiState.value.currentFrameIndex - 1).coerceAtLeast(0))
    }

    fun nextFrame() {
        pause()
        selectFrame((_uiState.value.currentFrameIndex + 1).coerceAtMost((_uiState.value.totalFrames - 1).coerceAtLeast(0)))
    }

    fun play() {
        if (_uiState.value.isPlaying) return
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = true, activePath = null) }
        playbackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying) {
                val fps = _uiState.value.playbackFps.coerceIn(1, 60)
                delay((1000L / fps).coerceAtLeast(16L))
                val state = _uiState.value
                if (!state.isPlaying) break
                val nextIdx = if (state.totalFrames <= 1) 0 else (state.currentFrameIndex + 1) % state.totalFrames
                selectFrame(nextIdx)
            }
        }
    }

    fun pause() {
        playbackJob?.cancel()
        playbackJob = null
        if (_uiState.value.isPlaying) {
            _uiState.update { it.copy(isPlaying = false) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }

    fun addFrame() {
        updateCanvasState { state ->
            val newIndex = state.totalFrames
            val updatedFrames = state.frames + (newIndex to emptyList())
            state.copy(
                frames = updatedFrames,
                totalFrames = newIndex + 1,
                currentFrameIndex = newIndex,
                activePath = null
            )
        }
    }

    fun duplicateCurrentFrame() {
        updateCanvasState { state ->
            val insertAt = state.currentFrameIndex + 1
            val currentPaths = state.frames[state.currentFrameIndex].orEmpty()
                .map { it.copy(id = UUID.randomUUID().toString()) }

            val shiftedFrames = mutableMapOf<Int, List<DrawnPath>>()
            for (i in 0 until state.totalFrames) {
                val targetIndex = if (i >= insertAt) i + 1 else i
                shiftedFrames[targetIndex] = state.frames[i].orEmpty()
            }
            shiftedFrames[insertAt] = currentPaths
            undoRedoManager.shiftFramesForInsert(insertAt, state.totalFrames)

            state.copy(
                frames = shiftedFrames,
                totalFrames = state.totalFrames + 1,
                currentFrameIndex = insertAt,
                activePath = null
            )
        }
    }

    fun deleteCurrentFrame() {
        updateCanvasState { state ->
            if (state.totalFrames <= 1) {
                val beforePaths = state.frames[0].orEmpty()
                if (beforePaths.isNotEmpty()) {
                    undoRedoManager.recordAction(0, "Clear Frame", beforePaths, emptyList())
                }
                val cleared = state.frames.toMutableMap().apply { put(0, emptyList()) }
                return@updateCanvasState state.copy(frames = cleared, activePath = null)
            }
            val removed = state.currentFrameIndex
            val compactedFrames = mutableMapOf<Int, List<DrawnPath>>()

            var writeIdx = 0
            for (i in 0 until state.totalFrames) {
                if (i == removed) continue
                compactedFrames[writeIdx] = state.frames[i].orEmpty()
                writeIdx++
            }
            undoRedoManager.compactFramesAfterDelete(removed, state.totalFrames)
            val nextTotal = state.totalFrames - 1
            state.copy(
                frames = compactedFrames,
                totalFrames = nextTotal,
                currentFrameIndex = removed.coerceAtMost(nextTotal - 1),
                activePath = null
            )
        }
    }

    fun undo() {
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            val restoredPaths = undoRedoManager.undo(frameIdx) ?: return@updateCanvasState state
            val updatedFrames = state.frames.toMutableMap().apply {
                put(frameIdx, restoredPaths)
            }
            state.copy(frames = updatedFrames, activePath = null)
        }
    }

    fun redo() {
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            val reappliedPaths = undoRedoManager.redo(frameIdx) ?: return@updateCanvasState state
            val updatedFrames = state.frames.toMutableMap().apply {
                put(frameIdx, reappliedPaths)
            }
            state.copy(frames = updatedFrames, activePath = null)
        }
    }

    fun clearHistory() {
        updateCanvasState { state ->
            undoRedoManager.clearAll()
            state
        }
    }

    fun clearCurrentFrame() {
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            val beforePaths = state.frames[frameIdx].orEmpty()
            if (beforePaths.isEmpty()) {
                return@updateCanvasState state.copy(activePath = null)
            }
            undoRedoManager.recordAction(
                frameIndex = frameIdx,
                label = "Clear Frame",
                beforePaths = beforePaths,
                afterPaths = emptyList()
            )
            val updatedFrames = state.frames.toMutableMap().apply { put(frameIdx, emptyList()) }
            state.copy(frames = updatedFrames, activePath = null)
        }
    }

    fun setColor(colorArgb: Long) {
        val opaqueColor = colorArgb or 0xFF000000L
        _uiState.update { state ->
            val nextTool = if (state.activeTool == FloatingCanvasTool.ERASER) {
                FloatingCanvasTool.PENCIL
            } else {
                state.activeTool
            }
            state.copy(activeColorArgb = opaqueColor, isEraser = false, activeTool = nextTool)
        }
    }

    fun saveCustomColor(colorArgb: Long) {
        val opaqueColor = colorArgb or 0xFF000000L
        _uiState.update { state ->
            val updated = if (opaqueColor in state.savedSwatches) {
                state.savedSwatches
            } else {
                state.savedSwatches + opaqueColor
            }
            val nextTool = if (state.activeTool == FloatingCanvasTool.ERASER) {
                FloatingCanvasTool.PENCIL
            } else {
                state.activeTool
            }
            state.copy(
                savedSwatches = updated,
                activeColorArgb = opaqueColor,
                isEraser = false,
                activeTool = nextTool
            )
        }
    }

    fun removeCustomColor(colorArgb: Long) {
        _uiState.update { state ->
            if (state.savedSwatches.size <= 1) return@update state
            val updated = state.savedSwatches.filterNot { it == colorArgb }
            if (updated.isEmpty()) return@update state
            val nextActive = if (state.activeColorArgb == colorArgb) updated.first() else state.activeColorArgb
            state.copy(
                savedSwatches = updated,
                activeColorArgb = nextActive
            )
        }
    }

    fun setSavedSwatches(swatches: List<Long>) {
        if (swatches.isEmpty()) return
        val normalized = swatches.map { it or 0xFF000000L }.distinct()
        _uiState.update { state ->
            state.copy(savedSwatches = normalized)
        }
    }

    fun setStrokeWidth(width: Float) {
        _uiState.update { it.copy(strokeWidth = width.coerceIn(2f, 64f)) }
    }

    fun setHardness(hardness: Float) {
        _uiState.update { it.copy(brushHardness = hardness.coerceIn(0f, 1f)) }
    }

    fun setOpacity(opacity: Float) {
        _uiState.update { it.copy(brushOpacity = opacity.coerceIn(0.05f, 1f)) }
    }

    fun setEraser(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isEraser = enabled,
                activeTool = if (enabled) FloatingCanvasTool.ERASER else FloatingCanvasTool.PENCIL
            )
        }
    }

    fun setTool(tool: FloatingCanvasTool) {
        _uiState.update {
            it.copy(
                activeTool = tool,
                isEraser = tool == FloatingCanvasTool.ERASER,
                activePath = null
            )
        }
    }

    fun fillCurrentFrame() {
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            val beforePaths = state.frames[frameIdx].orEmpty()
            val fillStroke = DrawnPath(
                points = listOf(
                    PathPoint(0.05f, 0.5f, 1f),
                    PathPoint(0.95f, 0.5f, 1f)
                ),
                colorArgb = state.activeColorArgb,
                strokeWidth = 900f,
                isEraser = false,
                opacity = state.brushOpacity,
                hardness = 1f
            )
            val afterPaths = beforePaths + fillStroke
            undoRedoManager.recordAction(
                frameIndex = frameIdx,
                label = "Fill Frame",
                beforePaths = beforePaths,
                afterPaths = afterPaths
            )
            val updatedFrames = state.frames.toMutableMap().apply {
                put(frameIdx, afterPaths)
            }
            state.copy(frames = updatedFrames, activePath = null)
        }
    }

    fun beginSelectionTransform() {
        val state = _uiState.value
        val frameIdx = state.currentFrameIndex
        undoRedoManager.beginBatch(
            frameIndex = frameIdx,
            initialPaths = state.frames[frameIdx].orEmpty(),
            label = "Move Paths"
        )
    }

    fun translateCurrentFramePaths(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            val currentPaths = state.frames[frameIdx].orEmpty()
            if (currentPaths.isEmpty()) return@updateCanvasState state
            val shifted = currentPaths.map { path ->
                path.copy(
                    points = path.points.map { pt ->
                        pt.copy(
                            x = (pt.x + dx).coerceIn(0f, 1f),
                            y = (pt.y + dy).coerceIn(0f, 1f)
                        )
                    }
                )
            }
            if (!undoRedoManager.hasActiveBatch()) {
                undoRedoManager.recordAction(
                    frameIndex = frameIdx,
                    label = "Move Paths",
                    beforePaths = currentPaths,
                    afterPaths = shifted
                )
            }
            val updatedFrames = state.frames.toMutableMap().apply { put(frameIdx, shifted) }
            state.copy(frames = updatedFrames)
        }
    }

    fun commitSelectionTransform() {
        updateCanvasState { state ->
            val frameIdx = state.currentFrameIndex
            undoRedoManager.commitBatch(frameIdx, state.frames[frameIdx].orEmpty())
            state
        }
    }

    fun cancelSelectionTransform() {
        updateCanvasState { state ->
            val restored = undoRedoManager.cancelBatch() ?: return@updateCanvasState state
            val frameIdx = state.currentFrameIndex
            val updatedFrames = state.frames.toMutableMap().apply { put(frameIdx, restored) }
            state.copy(frames = updatedFrames)
        }
    }

    // Onion Skinning System Controls
    fun toggleOnionSkin() {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(enabled = !state.onionSkin.enabled))
        }
    }

    fun setOnionSkinAlpha(alpha: Float) {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(baseAlpha = alpha.coerceIn(0.05f, 0.85f)))
        }
    }

    fun setOnionSkinPreviousCount(count: Int) {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(previousFramesCount = count.coerceIn(0, 4)))
        }
    }

    fun setOnionSkinNextCount(count: Int) {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(nextFramesCount = count.coerceIn(0, 4)))
        }
    }

    fun setOnionSkinFalloff(falloff: Float) {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(falloffFactor = falloff.coerceIn(0.2f, 1.0f)))
        }
    }

    fun setOnionSkinColorTint(useTint: Boolean) {
        updateCanvasState { state ->
            state.copy(onionSkin = state.onionSkin.copy(useColorTint = useTint))
        }
    }

    fun updateOnionSkinConfig(transform: (OnionSkinConfig) -> OnionSkinConfig) {
        updateCanvasState { state ->
            state.copy(onionSkin = transform(state.onionSkin))
        }
    }

    fun getPathsForFrame(frameIndex: Int): List<DrawnPath> =
        _uiState.value.frames[frameIndex].orEmpty()

    fun loadFrames(frames: Map<Int, List<DrawnPath>>, currentFrameIndex: Int = 0) {
        val safeFrames = if (frames.isEmpty()) mapOf(0 to emptyList()) else frames
        val maxKey = safeFrames.keys.maxOrNull() ?: 0
        val total = maxOf(safeFrames.size, maxKey + 1)
        undoRedoManager.clearAll()
        updateCanvasState {
            it.copy(
                frames = safeFrames,
                totalFrames = total,
                currentFrameIndex = currentFrameIndex.coerceIn(0, total - 1),
                activePath = null
            )
        }
    }
}
