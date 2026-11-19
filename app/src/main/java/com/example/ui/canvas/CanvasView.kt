package com.example.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.OnionNextTint
import com.example.ui.theme.OnionPrevTint
import com.example.ui.theme.PlayheadRed
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioVermilion
import com.example.viewmodel.CanvasUiState
import com.example.viewmodel.CanvasViewModel
import com.example.viewmodel.DrawnPath
import kotlin.math.hypot

@Composable
fun CanvasView(
    modifier: Modifier = Modifier,
    viewModel: CanvasViewModel = viewModel(),
    showControls: Boolean = true,
    onSwatchesUpdated: (List<Long>) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    CanvasView(
        state = state,
        onStartPath = viewModel::startPath,
        onAppendPoint = viewModel::appendToPath,
        onCommitPath = viewModel::commitPath,
        onCancelPath = viewModel::cancelPath,
        onSelectFrame = viewModel::selectFrame,
        onPlay = viewModel::play,
        onPause = viewModel::pause,
        onPreviousFrame = viewModel::previousFrame,
        onNextFrame = viewModel::nextFrame,
        onAddFrame = viewModel::addFrame,
        onDuplicateFrame = viewModel::duplicateCurrentFrame,
        onDeleteFrame = viewModel::deleteCurrentFrame,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onClearFrame = viewModel::clearCurrentFrame,
        onSelectColor = viewModel::setColor,
        onSaveCustomColor = { argb ->
            viewModel.saveCustomColor(argb)
            onSwatchesUpdated(viewModel.uiState.value.savedSwatches)
        },
        onRemoveCustomColor = { argb ->
            viewModel.removeCustomColor(argb)
            onSwatchesUpdated(viewModel.uiState.value.savedSwatches)
        },
        onStrokeWidthChange = viewModel::setStrokeWidth,
        onHardnessChange = viewModel::setHardness,
        onOpacityChange = viewModel::setOpacity,
        onToggleEraser = viewModel::setEraser,
        onToggleOnionSkin = viewModel::toggleOnionSkin,
        onOnionAlphaChange = viewModel::setOnionSkinAlpha,
        onOnionPrevCountChange = viewModel::setOnionSkinPreviousCount,
        onOnionNextCountChange = viewModel::setOnionSkinNextCount,
        onOnionFalloffChange = viewModel::setOnionSkinFalloff,
        onOnionColorTintChange = viewModel::setOnionSkinColorTint,
        onSelectTool = viewModel::setTool,
        onFillFrame = viewModel::fillCurrentFrame,
        onBeginTransform = viewModel::beginSelectionTransform,
        onTranslatePaths = viewModel::translateCurrentFramePaths,
        onCommitTransform = viewModel::commitSelectionTransform,
        onCancelTransform = viewModel::cancelSelectionTransform,
        showControls = showControls,
        modifier = modifier
    )
}

@Composable
fun CanvasView(
    state: CanvasUiState,
    onStartPath: (Float, Float, Float) -> Unit,
    onAppendPoint: (Float, Float, Float) -> Unit,
    onCommitPath: () -> Unit,
    onCancelPath: () -> Unit,
    onSelectFrame: (Int) -> Unit,
    onAddFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearFrame: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onSaveCustomColor: (Long) -> Unit = {},
    onRemoveCustomColor: (Long) -> Unit = {},
    onStrokeWidthChange: (Float) -> Unit,
    onToggleEraser: (Boolean) -> Unit,
    onToggleOnionSkin: () -> Unit,
    onPlay: () -> Unit = {},
    onPause: () -> Unit = {},
    onPreviousFrame: () -> Unit = { onSelectFrame((state.currentFrameIndex - 1).coerceAtLeast(0)) },
    onNextFrame: () -> Unit = { onSelectFrame((state.currentFrameIndex + 1).coerceAtMost((state.totalFrames - 1).coerceAtLeast(0))) },
    onHardnessChange: (Float) -> Unit = {},
    onOpacityChange: (Float) -> Unit = {},
    onOnionAlphaChange: (Float) -> Unit = {},
    onOnionPrevCountChange: (Int) -> Unit = {},
    onOnionNextCountChange: (Int) -> Unit = {},
    onOnionFalloffChange: (Float) -> Unit = {},
    onOnionColorTintChange: (Boolean) -> Unit = {},
    onSelectTool: (FloatingCanvasTool) -> Unit = {},
    onFillFrame: () -> Unit = {},
    onBeginTransform: () -> Unit = {},
    onTranslatePaths: (Float, Float) -> Unit = { _, _ -> },
    onCommitTransform: () -> Unit = {},
    onCancelTransform: () -> Unit = {},
    modifier: Modifier = Modifier,
    showControls: Boolean = true
) {
    val swatches = state.savedSwatches
    var showOnionSettings by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPanelLight)
    ) {
        if (showControls) {
            // Top Brush & Tool Control Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolToggleIcon(
                    icon = Icons.Filled.Brush,
                    contentDescription = "Brush Tool",
                    selected = !state.isEraser,
                    tag = "canvas_view_brush_btn",
                    onClick = { onToggleEraser(false) }
                )
                ToolToggleIcon(
                    icon = Icons.Filled.CleaningServices,
                    contentDescription = "Eraser Tool",
                    selected = state.isEraser,
                    tag = "canvas_view_eraser_btn",
                    onClick = { onToggleEraser(true) }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    swatches.forEach { argb ->
                        val active = !state.isEraser && state.activeColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) StudioCobalt else StudioHairlineBorder,
                                    shape = CircleShape
                                )
                                .clickable { onSelectColor(argb) }
                        )
                    }
                }

                Text(
                    text = "${state.strokeWidth.toInt()}px",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkBlack
                )
                Slider(
                    value = state.strokeWidth,
                    onValueChange = onStrokeWidthChange,
                    valueRange = 2f..48f,
                    modifier = Modifier.width(88.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                )

                ToolToggleIcon(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = state.lastUndoLabel?.let { "Undo $it" } ?: "Undo",
                    selected = false,
                    enabled = state.canUndo,
                    tag = "canvas_view_undo_btn",
                    onClick = onUndo
                )
                ToolToggleIcon(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = state.lastRedoLabel?.let { "Redo $it" } ?: "Redo",
                    selected = false,
                    enabled = state.canRedo,
                    tag = "canvas_view_redo_btn",
                    onClick = onRedo
                )
                Text(
                    text = "${state.undoCount}/${state.redoCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkMuted
                )
                ToolToggleIcon(
                    icon = Icons.Filled.Layers,
                    contentDescription = "Toggle Onion Skin",
                    selected = state.onionSkin.enabled,
                    tag = "canvas_view_onion_btn",
                    onClick = onToggleOnionSkin
                )
                ToolToggleIcon(
                    icon = Icons.Filled.Tune,
                    contentDescription = "Onion Skin Settings",
                    selected = showOnionSettings,
                    tag = "canvas_view_onion_settings_btn",
                    onClick = { showOnionSettings = !showOnionSettings }
                )
                ToolToggleIcon(
                    icon = Icons.Filled.DeleteOutline,
                    contentDescription = "Clear Frame",
                    selected = false,
                    tag = "canvas_view_clear_btn",
                    onClick = onClearFrame
                )
            }
            HorizontalDivider(color = StudioHairlineBorder)

            // Expandable Onion Skinning Parameter Strip
            AnimatedVisibility(visible = showOnionSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPanelLight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Onion α ${(state.onionSkin.baseAlpha * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkBlack
                        )
                        Slider(
                            value = state.onionSkin.baseAlpha,
                            onValueChange = onOnionAlphaChange,
                            valueRange = 0.05f..0.85f,
                            modifier = Modifier
                                .width(100.dp)
                                .testTag("canvas_view_onion_alpha_slider"),
                            colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                        )

                        Text(
                            text = "Falloff ${(state.onionSkin.falloffFactor * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkMuted
                        )
                        Slider(
                            value = state.onionSkin.falloffFactor,
                            onValueChange = onOnionFalloffChange,
                            valueRange = 0.2f..1f,
                            modifier = Modifier.width(86.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                        )

                        FrameStepperChip(
                            label = "Prev",
                            count = state.onionSkin.previousFramesCount,
                            accentColor = OnionPrevTint,
                            tag = "onion_prev_stepper",
                            onDecrement = { onOnionPrevCountChange(state.onionSkin.previousFramesCount - 1) },
                            onIncrement = { onOnionPrevCountChange(state.onionSkin.previousFramesCount + 1) }
                        )

                        FrameStepperChip(
                            label = "Next",
                            count = state.onionSkin.nextFramesCount,
                            accentColor = OnionNextTint,
                            tag = "onion_next_stepper",
                            onDecrement = { onOnionNextCountChange(state.onionSkin.nextFramesCount - 1) },
                            onIncrement = { onOnionNextCountChange(state.onionSkin.nextFramesCount + 1) }
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tint", style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
                            Spacer(modifier = Modifier.width(4.dp))
                            Switch(
                                checked = state.onionSkin.useColorTint,
                                onCheckedChange = onOnionColorTintChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioCanvasWhite,
                                    checkedTrackColor = StudioCobalt
                                )
                            )
                        }
                    }
                    HorizontalDivider(color = StudioHairlineBorder)
                }
            }
        }

        // Drawing Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(StudioBezelGray)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .testTag("canvas_view_surface"),
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shadowElevation = 2.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.currentFrameIndex, state.activeTool) {
                            detectTapGestures { offset ->
                                when (state.activeTool) {
                                    FloatingCanvasTool.FILL_BUCKET -> onFillFrame()
                                    FloatingCanvasTool.PENCIL, FloatingCanvasTool.ERASER -> {
                                        val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                        val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                        onStartPath(nx, ny, 1f)
                                        onCommitPath()
                                    }
                                    FloatingCanvasTool.SELECTION -> Unit
                                }
                            }
                        }
                        .pointerInput(
                            state.currentFrameIndex,
                            state.activeTool,
                            state.activeColorArgb,
                            state.strokeWidth,
                            state.isEraser
                        ) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    when (state.activeTool) {
                                        FloatingCanvasTool.SELECTION -> onBeginTransform()
                                        FloatingCanvasTool.PENCIL, FloatingCanvasTool.ERASER -> {
                                            val nx = (start.x / size.width).coerceIn(0f, 1f)
                                            val ny = (start.y / size.height).coerceIn(0f, 1f)
                                            onStartPath(nx, ny, 0.9f)
                                        }
                                        FloatingCanvasTool.FILL_BUCKET -> Unit
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    when (state.activeTool) {
                                        FloatingCanvasTool.SELECTION -> {
                                            onTranslatePaths(
                                                dragAmount.x / size.width,
                                                dragAmount.y / size.height
                                            )
                                        }
                                        FloatingCanvasTool.PENCIL, FloatingCanvasTool.ERASER -> {
                                            val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                            val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                            val pressure = if (change.pressure in 0.01f..1f) {
                                                change.pressure
                                            } else {
                                                val speed = hypot(dragAmount.x, dragAmount.y)
                                                (1.05f - speed / 55f).coerceIn(0.35f, 1f)
                                            }
                                            onAppendPoint(nx, ny, pressure)
                                        }
                                        FloatingCanvasTool.FILL_BUCKET -> Unit
                                    }
                                },
                                onDragEnd = {
                                    when (state.activeTool) {
                                        FloatingCanvasTool.SELECTION -> onCommitTransform()
                                        FloatingCanvasTool.PENCIL, FloatingCanvasTool.ERASER -> onCommitPath()
                                        FloatingCanvasTool.FILL_BUCKET -> Unit
                                    }
                                },
                                onDragCancel = {
                                    when (state.activeTool) {
                                        FloatingCanvasTool.SELECTION -> onCancelTransform()
                                        FloatingCanvasTool.PENCIL, FloatingCanvasTool.ERASER -> onCancelPath()
                                        FloatingCanvasTool.FILL_BUCKET -> Unit
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    // Subtle cel grid
                    val step = 48.dp.toPx()
                    var gx = step
                    while (gx < w) {
                        drawLine(Color(0x14111318), Offset(gx, 0f), Offset(gx, h), 1f)
                        gx += step
                    }
                    var gy = step
                    while (gy < h) {
                        drawLine(Color(0x14111318), Offset(0f, gy), Offset(w, gy), 1f)
                        gy += step
                    }

                    // Multi-Frame Onion Skinning with per-frame adjustable alpha & tint
                    if (state.onionSkin.enabled && !state.isPlaying) {
                        state.onionSkinFrames.forEach { skin ->
                            skin.paths.forEach { path ->
                                val skinColor = if (skin.tintArgb != null) {
                                    Color(skin.tintArgb).copy(alpha = skin.alpha)
                                } else {
                                    Color(path.colorArgb).copy(alpha = skin.alpha)
                                }
                                drawFramePath(path, w, h, overrideColor = skinColor)
                            }
                        }
                    }

                    // Committed Paths for current frame
                    state.currentFramePaths.forEach { path ->
                        drawFramePath(path, w, h)
                    }

                    // Live Active Path
                    state.activePath?.let { draft ->
                        drawFramePath(draft, w, h)
                    }
                }
            }

            // Floating vertical retro tool palette + Tool Properties + Color Swatches panel over the canvas area
            FloatingToolPalette(
                selectedTool = state.activeTool,
                onSelectTool = onSelectTool,
                brushSize = state.strokeWidth,
                brushHardness = state.brushHardness,
                brushOpacity = state.brushOpacity,
                activeColorArgb = state.activeColorArgb,
                savedSwatches = state.savedSwatches,
                onBrushSizeChange = onStrokeWidthChange,
                onBrushHardnessChange = onHardnessChange,
                onBrushOpacityChange = onOpacityChange,
                onSelectColor = onSelectColor,
                onSaveCustomSwatch = onSaveCustomColor,
                onRemoveCustomSwatch = onRemoveCustomColor,
                containerWidthPx = constraints.maxWidth.toFloat(),
                containerHeightPx = constraints.maxHeight.toFloat(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
        }

        if (showControls) {
            HorizontalDivider(color = StudioHairlineBorder)
            // Bottom Frame-by-Frame Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "F${state.currentFrameIndex + 1}/${state.totalFrames}",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioInkBlack
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (idx in 0 until state.totalFrames) {
                        val isCurrent = idx == state.currentFrameIndex
                        val hasInk = state.frames[idx].orEmpty().isNotEmpty()
                        val isOnionTracked = state.onionSkinFrames.any { it.frameIndex == idx }
                        val onionSkinForIdx = state.onionSkinFrames.firstOrNull { it.frameIndex == idx }
                        Surface(
                            color = when {
                                isCurrent -> PlayheadRed
                                isOnionTracked && (onionSkinForIdx?.offset ?: 0) < 0 -> OnionPrevTint.copy(alpha = 0.18f)
                                isOnionTracked && (onionSkinForIdx?.offset ?: 0) > 0 -> OnionNextTint.copy(alpha = 0.18f)
                                hasInk -> StudioCobaltContainer
                                else -> StudioCanvasWhite
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isCurrent -> PlayheadRed
                                    isOnionTracked && (onionSkinForIdx?.offset ?: 0) < 0 -> OnionPrevTint
                                    isOnionTracked && (onionSkinForIdx?.offset ?: 0) > 0 -> OnionNextTint
                                    else -> StudioHairlineBorder
                                }
                            ),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier
                                .height(32.dp)
                                .width(34.dp)
                                .clickable { onSelectFrame(idx) }
                                .testTag("canvas_view_frame_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) StudioCanvasWhite else StudioInkBlack
                                )
                            }
                        }
                    }
                }

                ToolToggleIcon(
                    icon = Icons.Filled.Add,
                    contentDescription = "Add Frame",
                    selected = false,
                    tag = "canvas_view_add_frame_btn",
                    onClick = onAddFrame
                )
                ToolToggleIcon(
                    icon = Icons.Filled.ContentCopy,
                    contentDescription = "Duplicate Frame",
                    selected = false,
                    tag = "canvas_view_dup_frame_btn",
                    onClick = onDuplicateFrame
                )
                ToolToggleIcon(
                    icon = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete Frame",
                    selected = false,
                    tintOverride = StudioVermilion,
                    tag = "canvas_view_del_frame_btn",
                    onClick = onDeleteFrame
                )
            }

            HorizontalDivider(color = StudioHairlineBorder)

            // Playback Control Bar below the Cel Sketchpad frame strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioPanelLight)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("canvas_playback_control_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CanvasPlaybackBtn(
                    icon = Icons.Filled.SkipPrevious,
                    label = "Prev",
                    contentDescription = "Previous Frame",
                    selected = false,
                    enabled = state.currentFrameIndex > 0,
                    activeColor = StudioCobalt,
                    tag = "canvas_prev_frame_btn",
                    onClick = onPreviousFrame
                )
                CanvasPlaybackBtn(
                    icon = Icons.Filled.PlayArrow,
                    label = "Play",
                    contentDescription = "Play",
                    selected = state.isPlaying,
                    enabled = !state.isPlaying,
                    activeColor = StudioCobalt,
                    tag = "canvas_play_btn",
                    onClick = onPlay
                )
                CanvasPlaybackBtn(
                    icon = Icons.Filled.Pause,
                    label = "Pause",
                    contentDescription = "Pause",
                    selected = !state.isPlaying,
                    enabled = state.isPlaying,
                    activeColor = PlayheadRed,
                    tag = "canvas_pause_btn",
                    onClick = onPause
                )
                CanvasPlaybackBtn(
                    icon = Icons.Filled.SkipNext,
                    label = "Next",
                    contentDescription = "Next Frame",
                    selected = false,
                    enabled = state.currentFrameIndex < state.totalFrames - 1,
                    activeColor = StudioCobalt,
                    tag = "canvas_next_frame_btn",
                    onClick = onNextFrame
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Frame ${state.currentFrameIndex + 1} / ${state.totalFrames} • ${state.playbackFps} fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkMuted
                )
            }
        }
    }
}

@Composable
private fun CanvasPlaybackBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    selected: Boolean,
    enabled: Boolean,
    activeColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    val bgColor = when {
        selected -> activeColor
        enabled -> StudioCanvasWhite
        else -> StudioChromeGray
    }
    val tint = when {
        selected -> StudioCanvasWhite
        enabled -> StudioInkBlack
        else -> StudioInkMuted
    }
    Surface(
        color = bgColor,
        border = BorderStroke(1.dp, if (selected) activeColor else StudioHairlineBorder),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FrameStepperChip(
    label: String,
    count: Int,
    accentColor: Color,
    tag: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        color = StudioCanvasWhite,
        border = BorderStroke(1.dp, accentColor),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accentColor, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "−",
                style = MaterialTheme.typography.labelMedium,
                color = StudioInkBlack,
                modifier = Modifier
                    .clickable { onDecrement() }
                    .padding(horizontal = 4.dp)
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = StudioInkBlack,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Text(
                text = "+",
                style = MaterialTheme.typography.labelMedium,
                color = StudioInkBlack,
                modifier = Modifier
                    .clickable { onIncrement() }
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun ToolToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    selected: Boolean,
    tag: String,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) StudioCobalt else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (selected) StudioCobalt else StudioHairlineBorder),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier
            .size(36.dp)
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> StudioBezelGray
                    selected -> StudioCanvasWhite
                    tintOverride != null -> tintOverride
                    else -> StudioInkBlack
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun DrawScope.drawFramePath(
    drawnPath: DrawnPath,
    width: Float,
    height: Float,
    overrideColor: Color? = null
) {
    if (drawnPath.points.isEmpty()) return
    val color = overrideColor ?: if (drawnPath.isEraser) {
        StudioCanvasWhite
    } else {
        Color(drawnPath.colorArgb).copy(alpha = drawnPath.opacity.coerceIn(0.05f, 1f))
    }
    val avgPressure = drawnPath.points.map { it.pressure }.average().toFloat().coerceIn(0.3f, 1.1f)
    val strokePx = (drawnPath.strokeWidth * avgPressure * (width / 800f)).coerceAtLeast(1.5f)
    val softness = (1f - drawnPath.hardness).coerceIn(0f, 1f)

    if (drawnPath.points.size == 1) {
        val pt = drawnPath.points.first()
        val center = Offset(pt.x * width, pt.y * height)
        if (softness > 0.08f && !drawnPath.isEraser && overrideColor == null) {
            drawCircle(
                color = color.copy(alpha = color.alpha * 0.28f),
                radius = (strokePx / 2f) * (1f + softness * 0.8f),
                center = center
            )
        }
        drawCircle(
            color = color,
            radius = strokePx / 2f,
            center = center
        )
        return
    }

    val composePath = Path().apply {
        val first = drawnPath.points.first()
        moveTo(first.x * width, first.y * height)
        for (i in 1 until drawnPath.points.size) {
            val prev = drawnPath.points[i - 1]
            val curr = drawnPath.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * width
            val midY = ((prev.y + curr.y) * 0.5f) * height
            quadraticTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = drawnPath.points.last()
        lineTo(last.x * width, last.y * height)
    }

    if (softness > 0.08f && !drawnPath.isEraser && overrideColor == null) {
        drawPath(
            path = composePath,
            color = color.copy(alpha = color.alpha * 0.25f),
            style = Stroke(width = strokePx * (1f + softness), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    drawPath(
        path = composePath,
        color = color,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
