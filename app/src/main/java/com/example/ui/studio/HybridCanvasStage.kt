package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.StudioEngine
import com.example.model.AiTaskState
import com.example.model.ColorGradingSettings
import com.example.model.CanvasStroke
import com.example.model.FxType
import com.example.model.LayerType
import com.example.model.PressureCurve
import com.example.model.StrokePoint
import com.example.model.StudioTool
import com.example.ui.canvas.FloatingCanvasTool
import com.example.ui.canvas.FloatingToolPalette
import com.example.ui.theme.OnionNextTint
import com.example.ui.theme.OnionPrevTint
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioVermilion
import com.example.viewmodel.WorkspaceUiState
import kotlin.math.pow

@Composable
fun HybridCanvasStage(
    state: WorkspaceUiState,
    aiState: AiTaskState,
    onStrokeCompleted: (List<StrokePoint>) -> Unit,
    onFillFrame: (Float, Float) -> Unit,
    onSelectOffset: (Float, Float) -> Unit,
    onPlaceTrackingPin: (Float, Float) -> Unit,
    onPickColor: (Long) -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleOnion: () -> Unit,
    onRunQuickRotoscope: () -> Unit,
    onSelectTool: (StudioTool) -> Unit = {},
    onUpdateToolOptions: ((com.example.model.ToolOptions) -> com.example.model.ToolOptions) -> Unit = {},
    onSaveCustomColor: (Long) -> Unit = {},
    onRemoveCustomColor: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeDraftPoints = remember { mutableStateListOf<StrokePoint>() }

    val draft = activeDraftPoints.toList()
    val activeLayer = state.layers.firstOrNull { it.id == state.selectedLayerId }
    val offset = activeLayer?.let { com.example.engine.SceneRenderer.layerOffset(it, state.currentFrame, state.anchors) } ?: (0f to 0f)
    val localDraft = draft.map { it.copy(x = it.x - offset.first, y = it.y - offset.second) }
    val previewStrokes = if (draft.isEmpty()) state.strokes else state.strokes + CanvasStroke(
        "live-draft", state.selectedLayerId, state.currentFrame, state.activeTool == StudioTool.VECTOR_PEN,
        state.activeTool == StudioTool.ERASER, state.toolOptions.activeColorArgb, state.toolOptions.strokeWidth,
        state.toolOptions.opacity, state.toolOptions.feathering, state.toolOptions.blendMode, localDraft, alphaLocked = activeLayer?.lockAlpha == true)
    val key = listOf(state.currentFrame, state.layers, previewStrokes, state.videoFrames, state.importedImages,
        state.anchors, state.grading, state.fxStack, state.resolutionPreset, state.showCheckerboard, state.onionSkin, state.isPlaying)
    val preview by produceState<android.graphics.Bitmap?>(null, key) {
        value = withContext(Dispatchers.Default) {
            val w = 960
            val h = (w.toLong() * state.resolutionPreset.heightPx / state.resolutionPreset.widthPx).toInt()
            val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            if (!state.showCheckerboard) canvas.drawColor(android.graphics.Color.WHITE)
            fun render(frame: Int, strokes: List<CanvasStroke>) = StudioEngine.renderFrameToBitmap(
                w, h, frame, state.layers, strokes, state.videoFrames, state.importedImages, state.grading,
                state.fxStack, state.anchors, true)
            if (state.onionSkin.enabled && !state.isPlaying) {
                val frames = ((state.currentFrame - state.onionSkin.prevFrames)..(state.currentFrame + state.onionSkin.nextFrames)).filter { it in 0 until state.frameCount && it != state.currentFrame }
                frames.forEach { f ->
                    // Onion skin is drawing-only and respects layer visibility and erasure.
                    val skin = StudioEngine.renderFrameToBitmap(w, h, f, state.layers.filter { it.type == LayerType.RASTER || it.type == LayerType.VECTOR || it.type == LayerType.GROUP }, state.strokes, emptyMap(), emptyMap(), ColorGradingSettings(), emptyList(), state.anchors, true)
                    val paint = android.graphics.Paint().apply {
                        alpha = (255 * state.onionSkin.opacity / kotlin.math.abs(state.currentFrame - f)).toInt()
                        colorFilter = android.graphics.PorterDuffColorFilter(if (f < state.currentFrame) 0xFFDC2626.toInt() else 0xFF2563EB.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)
                    }
                    canvas.drawBitmap(skin, 0f, 0f, paint); skin.recycle()
                }
            }
            val current = render(state.currentFrame, previewStrokes)
            canvas.drawBitmap(current, 0f, 0f, null); current.recycle()
            bitmap
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBezelGray)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val aspect = state.resolutionPreset.widthPx.toFloat() / state.resolutionPreset.heightPx.toFloat()

            Surface(
                modifier = Modifier
                    .aspectRatio(aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > aspect)
                    .graphicsLayer(
                        scaleX = state.zoomScale,
                        scaleY = state.zoomScale
                    )
                    .clipToBounds()
                    .testTag("hybrid_canvas_stage"),
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shadowElevation = 2.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 1. Optional transparency checkerboard
                    if (state.showCheckerboard) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cell = 18.dp.toPx()
                            val cols = (size.width / cell).toInt() + 1
                            val rows = (size.height / cell).toInt() + 1
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    if ((r + c) % 2 == 1) {
                                        drawRect(
                                            color = Color(0xFFE5E7EB),
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell, cell)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    preview?.let { bitmap ->
                        Image(bitmap.asImageBitmap(), "Shared scene preview", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                    }

                    // 3. Interactive Hybrid Vector + Raster + Onion Skin + FX Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(state.activeTool, state.currentFrame, state.selectedLayerId) {
                                detectTapGestures { offset ->
                                    if (state.isPlaying) return@detectTapGestures
                                    val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                    when (state.activeTool) {
                                        StudioTool.FILL -> onFillFrame(nx, ny)
                                        StudioTool.TRACKER_PIN -> onPlaceTrackingPin(nx, ny)
                                        StudioTool.ROTOSCOPE_WAND -> onRunQuickRotoscope()
                                        StudioTool.EYEDROPPER -> {
                                            val hit = state.strokes.lastOrNull {
                                                it.frameIndex == state.currentFrame &&
                                                    it.points.any { p ->
                                                        kotlin.math.abs(p.x - nx) < 0.06f && kotlin.math.abs(p.y - ny) < 0.06f
                                                    }
                                            }
                                            if (hit != null) onPickColor(hit.colorArgb)
                                        }
                                        StudioTool.RASTER_BRUSH, StudioTool.VECTOR_PEN, StudioTool.ERASER -> onStrokeCompleted(listOf(StrokePoint(nx, ny, 1f)))
                                        else -> Unit
                                    }
                                }
                            }
                            .pointerInput(
                                state.activeTool,
                                state.currentFrame,
                                state.selectedLayerId,
                                state.toolOptions
                            ) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        activeDraftPoints.clear()
                                        if (state.activeTool == StudioTool.RASTER_BRUSH ||
                                            state.activeTool == StudioTool.VECTOR_PEN ||
                                            state.activeTool == StudioTool.ERASER
                                        ) {
                                            val nx = (startOffset.x / size.width).coerceIn(0f, 1f)
                                            val ny = (startOffset.y / size.height).coerceIn(0f, 1f)
                                            activeDraftPoints.add(StrokePoint(nx, ny, 0.85f))
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        when (state.activeTool) {
                                            StudioTool.SELECT -> {
                                                onSelectOffset(
                                                    dragAmount.x / size.width,
                                                    dragAmount.y / size.height
                                                )
                                            }
                                            StudioTool.RASTER_BRUSH,
                                            StudioTool.VECTOR_PEN,
                                            StudioTool.ERASER -> {
                                                val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                                val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                                val rawPressure = if (change.pressure > 0f && change.pressure <= 1f) {
                                                    change.pressure
                                                } else {
                                                    // Velocity-responsive dynamic pressure simulation
                                                    1f
                                                }
                                                val curvedPressure = applyPressureCurve(rawPressure, state.toolOptions.pressureCurve)
                                                val last = activeDraftPoints.lastOrNull()
                                                val factor = (1f - state.toolOptions.smoothing * .65f).coerceIn(.25f, 1f)
                                                activeDraftPoints.add(StrokePoint(if (last == null) nx else last.x + (nx - last.x) * factor, if (last == null) ny else last.y + (ny - last.y) * factor, curvedPressure))
                                            }
                                            else -> Unit
                                        }
                                    },
                                    onDragEnd = {
                                        if (activeDraftPoints.isNotEmpty()) {
                                            onStrokeCompleted(activeDraftPoints.toList())
                                            activeDraftPoints.clear()
                                        }
                                    },
                                    onDragCancel = {
                                        activeDraftPoints.clear()
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        // Pixel/Perspective Grid
                        if (state.showGrid) {
                            val step = 48.dp.toPx()
                            var gx = step
                            while (gx < w) {
                                drawLine(Color(0x18111318), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                                gx += step
                            }
                            var gy = step
                            while (gy < h) {
                                drawLine(Color(0x18111318), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                                gy += step
                            }
                        }

                        // Object Tracking Pin Markers
                        state.anchors.forEach { anchor ->
                            val pos = anchor.framePositions[state.currentFrame]
                            if (pos != null) {
                                val cx = pos.first * w
                                val cy = pos.second * h
                                drawCircle(StudioVermilion, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                                drawLine(StudioVermilion, Offset(cx - 12.dp.toPx(), cy), Offset(cx + 12.dp.toPx(), cy), 1.5.dp.toPx())
                                drawLine(StudioVermilion, Offset(cx, cy - 12.dp.toPx()), Offset(cx, cy + 12.dp.toPx()), 1.5.dp.toPx())
                            }
                        }

                        // AI Rotoscope Bounding Overlay
                        if (aiState is AiTaskState.Success && aiState.rotoscope != null) {
                            val box = aiState.rotoscope.boundingBoxNormalized
                            if (box.size == 4) {
                                val left = box[0] * w
                                val top = box[1] * h
                                val bw = (box[2] - box[0]) * w
                                val bh = (box[3] - box[1]) * h
                                drawRect(
                                    color = StudioCobalt,
                                    topLeft = Offset(left, top),
                                    size = Size(bw, bh),
                                    style = Stroke(
                                        width = 2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                    )
                                )
                            }
                        }

                        // Safe Action / Title Margins
                        if (state.showSafeMargins) {
                            drawRect(
                                color = StudioCobalt.copy(alpha = 0.45f),
                                topLeft = Offset(w * 0.05f, h * 0.05f),
                                size = Size(w * 0.9f, h * 0.9f),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
                            )
                            drawRect(
                                color = StudioVermilion.copy(alpha = 0.45f),
                                topLeft = Offset(w * 0.1f, h * 0.1f),
                                size = Size(w * 0.8f, h * 0.8f),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f))
                            )
                        }
                    }
                }
            }

            // Bottom-right floating Classic Canvas HUD
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
                color = StudioChromeGray.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = "Toggle Onion Skin",
                        tint = if (state.onionSkin.enabled) StudioCobalt else StudioInkMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onToggleOnion() }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Zoom Out",
                        tint = StudioInkBlack,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onZoomChange(state.zoomScale - 0.25f) }
                    )
                    Text(
                        text = "${(state.zoomScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioInkBlack,
                        modifier = Modifier.clickable { onZoomChange(1f) }
                    )
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Zoom In",
                        tint = StudioInkBlack,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onZoomChange(state.zoomScale + 0.25f) }
                    )
                }
            }


        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawComposeStroke(
    stroke: CanvasStroke,
    width: Float,
    height: Float,
    layerOpacity: Float = 1f,
    overrideColor: Color? = null
) {
    if (stroke.points.isEmpty()) return
    val baseColor = overrideColor ?: if (stroke.isEraser) {
        StudioCanvasWhite
    } else {
        Color(stroke.colorArgb).copy(alpha = (stroke.opacity * layerOpacity).coerceIn(0.05f, 1f))
    }

    val scaleRef = width / 900f
    val avgPressure = stroke.points.map { it.pressure }.average().toFloat().coerceIn(0.3f, 1.2f)
    val strokeW = (stroke.baseWidth * avgPressure * scaleRef).coerceAtLeast(1.5f)

    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        drawCircle(color = baseColor, radius = strokeW / 2f, center = Offset(p.x * width, p.y * height))
        return
    }

    val path = Path().apply {
        val first = stroke.points.first()
        moveTo(first.x * width, first.y * height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * width
            val midY = ((prev.y + curr.y) * 0.5f) * height
            quadraticTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = stroke.points.last()
        lineTo(last.x * width, last.y * height)
    }

    if (stroke.feathering > 0.08f && !stroke.isVector && !stroke.isEraser) {
        drawPath(
            path = path,
            color = baseColor.copy(alpha = baseColor.alpha * 0.25f),
            style = Stroke(width = strokeW * (1f + stroke.feathering), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    drawPath(
        path = path,
        color = baseColor,
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun applyPressureCurve(raw: Float, curve: PressureCurve): Float {
    val p = raw.coerceIn(0.15f, 1f)
    return when (curve) {
        PressureCurve.LINEAR -> p
        PressureCurve.SOFT -> p.pow(0.65f)
        PressureCurve.HARD -> p.pow(1.6f)
        PressureCurve.S_CURVE -> (p * p * (3f - 2f * p))
    }
}
