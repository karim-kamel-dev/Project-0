package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AiTaskState
import com.example.model.CloudUiState
import com.example.model.ColorGradingSettings
import com.example.model.FrameComment
import com.example.model.FxEffectItem
import com.example.model.FxType
import com.example.model.InspectorTab
import com.example.model.LayerType
import com.example.model.LutPreset
import com.example.model.StudioBlendMode
import com.example.model.StudioLayer
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioVermilion
import com.example.viewmodel.WorkspaceUiState

@Composable
fun InspectorDockPanel(
    state: WorkspaceUiState,
    aiState: AiTaskState,
    commentsState: CloudUiState<List<FrameComment>>,
    onSelectTab: (InspectorTab) -> Unit,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onUpdateLayer: (String, (StudioLayer) -> StudioLayer) -> Unit,
    onMoveLayer: (String, Int) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onUpdateGrading: ((ColorGradingSettings) -> ColorGradingSettings) -> Unit,
    onResetGrading: () -> Unit,
    onAddFx: (FxType) -> Unit,
    onUpdateFx: (String, (FxEffectItem) -> FxEffectItem) -> Unit,
    onRemoveFx: (String) -> Unit,
    onRunAiRotoscope: (Boolean) -> Unit,
    onRunAiInBetween: () -> Unit,
    onPostComment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = StudioPanelLight,
        border = BorderStroke(1.dp, StudioHairlineBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Classic Studio Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InspectorTab.entries.forEach { tab ->
                    val selected = state.activeInspectorTab == tab
                    Surface(
                        color = if (selected) StudioCanvasWhite else StudioChromeGray,
                        border = BorderStroke(1.dp, if (selected) StudioCobalt else StudioHairlineBorder),
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTab(tab) }
                            .testTag("tab_${tab.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) StudioCobalt else StudioInkBlack,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = StudioHairlineBorder)

            when (state.activeInspectorTab) {
                InspectorTab.LAYERS -> LayersTabContent(
                    state = state,
                    onSelectLayer = onSelectLayer,
                    onAddLayer = onAddLayer,
                    onUpdateLayer = onUpdateLayer,
                    onMoveLayer = onMoveLayer,
                    onDeleteLayer = onDeleteLayer
                )
                InspectorTab.COLOR -> ColorGradingTabContent(
                    grading = state.grading,
                    onUpdateGrading = onUpdateGrading,
                    onResetGrading = onResetGrading
                )
                InspectorTab.FX -> FxStackTabContent(
                    fxStack = state.fxStack,
                    onAddFx = onAddFx,
                    onUpdateFx = onUpdateFx,
                    onRemoveFx = onRemoveFx
                )
                InspectorTab.AI_ROTO -> AiAndCollaborationTabContent(
                    state = state,
                    aiState = aiState,
                    commentsState = commentsState,
                    onRunAiRotoscope = onRunAiRotoscope,
                    onRunAiInBetween = onRunAiInBetween,
                    onPostComment = onPostComment
                )
            }
        }
    }
}

@Composable
private fun LayersTabContent(
    state: WorkspaceUiState,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onUpdateLayer: (String, (StudioLayer) -> StudioLayer) -> Unit,
    onMoveLayer: (String, Int) -> Unit,
    onDeleteLayer: (String) -> Unit
) {
    var addMenuExpanded by remember { mutableStateOf(false) }
    val selectedLayer = state.layers.firstOrNull { it.id == state.selectedLayerId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Layer Hierarchy (${state.layers.size})", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
            Box {
                OutlinedButton(
                    onClick = { addMenuExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, StudioCobalt),
                    modifier = Modifier.testTag("add_layer_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Layer", modifier = Modifier.size(16.dp), tint = StudioCobalt)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Layer", style = MaterialTheme.typography.labelMedium, color = StudioCobalt)
                }
                DropdownMenu(
                    expanded = addMenuExpanded,
                    onDismissRequest = { addMenuExpanded = false },
                    modifier = Modifier.background(StudioCanvasWhite)
                ) {
                    LayerType.entries.forEach { lt ->
                        DropdownMenuItem(
                            text = { Text("New ${lt.label} Layer", style = MaterialTheme.typography.bodySmall) },
                            onClick = { addMenuExpanded = false; onAddLayer(lt) }
                        )
                    }
                }
            }
        }

        // Selected layer controls (Opacity, Blend Mode, Locks, Clipping Mask, Color Tag)
        if (selectedLayer != null) {
            Surface(
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shape = MaterialTheme.shapes.small
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedLayer.name, style = MaterialTheme.typography.titleSmall, color = StudioCobalt)
                        Text(selectedLayer.type.label, style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity ${(selectedLayer.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(80.dp))
                        Slider(
                            value = selectedLayer.opacity,
                            onValueChange = { op -> onUpdateLayer(selectedLayer.id) { it.copy(opacity = op) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = StudioPanelLight,
                            border = BorderStroke(1.dp, StudioHairlineBorder),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.clickable {
                                val all = StudioBlendMode.entries
                                val next = all[(all.indexOf(selectedLayer.blendMode) + 1) % all.size]
                                onUpdateLayer(selectedLayer.id) { it.copy(blendMode = next) }
                            }
                        ) {
                            Text(
                                "Blend: ${selectedLayer.blendMode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (selectedLayer.clippingMask) StudioCobaltContainer else StudioPanelLight,
                            border = BorderStroke(1.dp, if (selectedLayer.clippingMask) StudioCobalt else StudioHairlineBorder),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.clickable {
                                onUpdateLayer(selectedLayer.id) { it.copy(clippingMask = !it.clippingMask) }
                            }
                        ) {
                            Text(
                                "Clip Mask",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedLayer.clippingMask) StudioCobalt else StudioInkBlack,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (selectedLayer.lockAlpha) StudioCobaltContainer else StudioPanelLight,
                            border = BorderStroke(1.dp, if (selectedLayer.lockAlpha) StudioCobalt else StudioHairlineBorder),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.clickable {
                                onUpdateLayer(selectedLayer.id) { it.copy(lockAlpha = !it.lockAlpha) }
                            }
                        ) {
                            Text(
                                "Alpha Lock",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedLayer.lockAlpha) StudioCobalt else StudioInkBlack,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Layer List
        state.layers.forEach { layer ->
            val isSelected = layer.id == state.selectedLayerId
            Surface(
                color = if (isSelected) StudioCobaltContainer else StudioCanvasWhite,
                border = BorderStroke(1.dp, if (isSelected) StudioCobalt else StudioHairlineBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectLayer(layer.id) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(26.dp)
                                .background(Color(layer.colorTagArgb), MaterialTheme.shapes.extraSmall)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        if (layer.clippingMask) {
                            Icon(
                                Icons.Filled.SubdirectoryArrowRight,
                                contentDescription = "Clipped",
                                tint = StudioCobalt,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = layer.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StudioInkBlack
                            )
                            Text(
                                text = "${layer.type.label} • ${(layer.opacity * 100).toInt()}% • ${layer.blendMode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkMuted
                            )
                        }
                        Icon(
                            imageVector = if (layer.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = "Toggle Visibility",
                            tint = if (layer.visible) StudioInkBlack else StudioInkMuted,
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onUpdateLayer(layer.id) { it.copy(visible = !it.visible) } }
                                .padding(2.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (layer.lockPixels) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = "Lock Pixels",
                            tint = if (layer.lockPixels) StudioVermilion else StudioInkMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onUpdateLayer(layer.id) { it.copy(lockPixels = !it.lockPixels) } }
                                .padding(2.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = StudioInkMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onMoveLayer(layer.id, -1) }
                                .padding(2.dp)
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = StudioInkMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onMoveLayer(layer.id, 1) }
                                .padding(2.dp)
                        )
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete Layer",
                            tint = StudioVermilion,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onDeleteLayer(layer.id) }
                                .padding(2.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Op",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkMuted
                        )
                        Slider(
                            value = layer.opacity,
                            onValueChange = { op -> onUpdateLayer(layer.id) { it.copy(opacity = op) } },
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = StudioCobalt,
                                activeTrackColor = StudioCobalt
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorGradingTabContent(
    grading: ColorGradingSettings,
    onUpdateGrading: ((ColorGradingSettings) -> ColorGradingSettings) -> Unit,
    onResetGrading: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Color Grading & 3D LUTs", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
            Text(
                text = "Reset",
                style = MaterialTheme.typography.labelMedium,
                color = StudioVermilion,
                modifier = Modifier.clickable { onResetGrading() }
            )
        }

        // 3D LUT Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LutPreset.entries.forEach { lut ->
                val selected = grading.lutPreset == lut
                Surface(
                    color = if (selected) StudioCobalt else StudioCanvasWhite,
                    border = BorderStroke(1.dp, if (selected) StudioCobalt else StudioHairlineBorder),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.clickable { onUpdateGrading { it.copy(lutPreset = lut) } }
                ) {
                    Text(
                        text = lut.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) StudioCanvasWhite else StudioInkBlack,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Lift / Gamma / Gain Color Wheels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ColorWheelControl("Lift", grading.liftX, grading.liftY) { x, y ->
                onUpdateGrading { it.copy(liftX = x, liftY = y) }
            }
            ColorWheelControl("Gamma", grading.gammaX, grading.gammaY) { x, y ->
                onUpdateGrading { it.copy(gammaX = x, gammaY = y) }
            }
            ColorWheelControl("Gain", grading.gainX, grading.gainY) { x, y ->
                onUpdateGrading { it.copy(gainX = x, gainY = y) }
            }
        }

        // RGB Curve preview + midtone lift
        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioHairlineBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Text("RGB Tone Curve & HSL", style = MaterialTheme.typography.labelMedium, color = StudioInkBlack)
                Spacer(modifier = Modifier.height(6.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .background(StudioPanelLight)
                        .border(1.dp, StudioBezelGray)
                ) {
                    drawLine(Color(0x30111318), Offset(0f, size.height), Offset(size.width, 0f), 1.5f)
                    val path = Path().apply {
                        moveTo(0f, size.height)
                        quadraticTo(
                            size.width * 0.5f,
                            (size.height * 0.5f - grading.curveMidLift * size.height).coerceIn(0f, size.height),
                            size.width,
                            0f
                        )
                    }
                    drawPath(path, StudioCobalt, style = Stroke(width = 2.5.dp.toPx()))
                }
                GradingSliderRow("Curve Mid", grading.curveMidLift, -0.35f..0.35f) { v ->
                    onUpdateGrading { it.copy(curveMidLift = v) }
                }
                GradingSliderRow("HSL Hue", grading.hslHueShift, -180f..180f) { v ->
                    onUpdateGrading { it.copy(hslHueShift = v) }
                }
            }
        }

        // Primary Image Adjustments
        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioHairlineBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                GradingSliderRow("Exposure", grading.exposure, -2f..2f) { v -> onUpdateGrading { it.copy(exposure = v) } }
                GradingSliderRow("Contrast", grading.contrast, 0.5f..1.8f) { v -> onUpdateGrading { it.copy(contrast = v) } }
                GradingSliderRow("Highlights", grading.highlights, -1f..1f) { v -> onUpdateGrading { it.copy(highlights = v) } }
                GradingSliderRow("Shadows", grading.shadows, -1f..1f) { v -> onUpdateGrading { it.copy(shadows = v) } }
                GradingSliderRow("Whites", grading.whites, -1f..1f) { v -> onUpdateGrading { it.copy(whites = v) } }
                GradingSliderRow("Blacks", grading.blacks, -1f..1f) { v -> onUpdateGrading { it.copy(blacks = v) } }
                GradingSliderRow("Temp", grading.temperature, -1f..1f) { v -> onUpdateGrading { it.copy(temperature = v) } }
                GradingSliderRow("Tint", grading.tint, -1f..1f) { v -> onUpdateGrading { it.copy(tint = v) } }
                GradingSliderRow("Saturation", grading.saturation, 0f..2f) { v -> onUpdateGrading { it.copy(saturation = v) } }
                GradingSliderRow("Vibrance", grading.vibrance, -1f..1f) { v -> onUpdateGrading { it.copy(vibrance = v) } }
                GradingSliderRow("Vignette", grading.vignette, 0f..1f) { v -> onUpdateGrading { it.copy(vignette = v) } }
                GradingSliderRow("Sharpen", grading.sharpening, 0f..1f) { v -> onUpdateGrading { it.copy(sharpening = v) } }
            }
        }
    }
}

@Composable
private fun ColorWheelControl(
    label: String,
    offsetX: Float,
    offsetY: Float,
    onChange: (Float, Float) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .border(1.dp, StudioHairlineBorder, CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = ((change.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                        onChange(nx, ny)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    ),
                    alpha = 0.25f
                )
                val px = size.width * (0.5f + offsetX * 0.4f)
                val py = size.height * (0.5f + offsetY * 0.4f)
                drawCircle(StudioInkBlack, radius = 4.dp.toPx(), center = Offset(px, py))
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
    }
}

@Composable
private fun GradingSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioInkBlack, modifier = Modifier.width(68.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
        )
        Text(
            text = "%.2f".format(value),
            style = MaterialTheme.typography.labelSmall,
            color = StudioInkMuted,
            modifier = Modifier.width(36.dp)
        )
    }
}

@Composable
private fun FxStackTabContent(
    fxStack: List<FxEffectItem>,
    onAddFx: (FxType) -> Unit,
    onUpdateFx: (String, (FxEffectItem) -> FxEffectItem) -> Unit,
    onRemoveFx: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Real-Time Stackable FX", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FxType.entries.forEach { fx ->
                OutlinedButton(
                    onClick = { onAddFx(fx) },
                    shape = MaterialTheme.shapes.extraSmall,
                    border = BorderStroke(1.dp, StudioCobalt)
                ) {
                    Text("+ ${fx.label}", style = MaterialTheme.typography.labelSmall, color = StudioCobalt)
                }
            }
        }

        if (fxStack.isEmpty()) {
            Surface(
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioBezelGray),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "No active effects. Add Glow, 35mm Grain, Light Leaks, Chromatic Aberration, or Optical Flow Motion Blur above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioInkMuted,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            fxStack.forEach { item ->
                Surface(
                    color = StudioCanvasWhite,
                    border = BorderStroke(1.dp, StudioHairlineBorder),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.type.label, style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { e -> onUpdateFx(item.id) { it.copy(enabled = e) } },
                                    colors = SwitchDefaults.colors(checkedThumbColor = StudioCanvasWhite, checkedTrackColor = StudioCobalt)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove FX",
                                    tint = StudioVermilion,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onRemoveFx(item.id) }
                                )
                            }
                        }
                        GradingSliderRow("Intensity", item.intensity, 0f..1f) { v ->
                            onUpdateFx(item.id) { it.copy(intensity = v) }
                        }
                        GradingSliderRow("Radius", item.radius, 0.05f..1f) { v ->
                            onUpdateFx(item.id) { it.copy(radius = v) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiAndCollaborationTabContent(
    state: WorkspaceUiState,
    aiState: AiTaskState,
    commentsState: CloudUiState<List<FrameComment>>,
    onRunAiRotoscope: (Boolean) -> Unit,
    onRunAiInBetween: () -> Unit,
    onPostComment: (String) -> Unit
) {
    var commentDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("AI Smart Rotoscoping & In-Between", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)

        Button(
            onClick = { onRunAiRotoscope(false) },
            colors = ButtonDefaults.buttonColors(containerColor = StudioCobalt, contentColor = StudioCanvasWhite),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_rotoscope_analyze_button")
        ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("AI Rotoscope: Detect Subject", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }

        OutlinedButton(
            onClick = { onRunAiRotoscope(true) },
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, StudioTeal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_rotoscope_isolate_button")
        ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = StudioTeal, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Isolate Foreground Layer (Nano Banana)", style = MaterialTheme.typography.bodySmall, color = StudioTeal)
        }

        Button(
            onClick = onRunAiInBetween,
            colors = ButtonDefaults.buttonColors(containerColor = StudioTeal, contentColor = StudioCanvasWhite),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_inbetween_button")
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("AI In-Between Frame ${state.currentFrame + 1}↔${(state.currentFrame + 2).coerceAtMost(state.frameCount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }

        when (aiState) {
            is AiTaskState.Running -> {
                Surface(color = StudioCobaltContainer, border = BorderStroke(1.dp, StudioCobalt), shape = MaterialTheme.shapes.small) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioCobalt)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = StudioCobalt)
                    }
                }
            }
            is AiTaskState.Success -> {
                Surface(color = StudioCanvasWhite, border = BorderStroke(1.dp, StudioTeal), shape = MaterialTheme.shapes.small) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AI Result", style = MaterialTheme.typography.labelMedium, color = StudioTeal)
                        Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = StudioInkBlack)
                        aiState.rotoscope?.let {
                            Text("Tip: ${it.suggestedAction}", style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, border = BorderStroke(1.dp, StudioVermilion), shape = MaterialTheme.shapes.small) {
                    Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = StudioVermilion, modifier = Modifier.padding(10.dp))
                }
            }
            AiTaskState.Idle -> Unit
        }

        HorizontalDivider(color = StudioHairlineBorder)

        Text("Object Tracker Pins (${state.anchors.size})", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
        Text(
            "Select the Tracker tool (T) and tap the canvas on keyframes to pin '${state.layers.firstOrNull { it.id == state.selectedLayerId }?.name ?: "layer"}' to moving subjects.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioInkMuted
        )

        HorizontalDivider(color = StudioHairlineBorder)

        Text("Cloud Frame Review Notes (F${state.currentFrame + 1})", style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = commentDraft,
                onValueChange = { commentDraft = it },
                placeholder = { Text("Note for Frame ${state.currentFrame + 1}...", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = StudioCobalt,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .size(44.dp)
                    .clickable {
                        if (commentDraft.isNotBlank()) {
                            onPostComment(commentDraft)
                            commentDraft = ""
                        }
                    }
                    .testTag("post_comment_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Send, contentDescription = "Send Comment", tint = StudioCanvasWhite, modifier = Modifier.size(18.dp))
                }
            }
        }

        when (commentsState) {
            is CloudUiState.Loading -> Text("Loading notes...", style = MaterialTheme.typography.bodySmall, color = StudioInkMuted)
            is CloudUiState.Error -> Text(commentsState.message, style = MaterialTheme.typography.bodySmall, color = StudioVermilion)
            is CloudUiState.Success -> {
                if (commentsState.data.isEmpty()) {
                    Text(
                        if (state.isGuestMode) {
                            "Offline Guest Mode: Sign in with Google from File menu to sync frame review comments."
                        } else {
                            "Save project to Cloud to sync frame review comments with collaborators."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioInkMuted
                    )
                } else {
                    commentsState.data.forEach { cmt ->
                        Surface(
                            color = StudioCanvasWhite,
                            border = BorderStroke(1.dp, StudioBezelGray),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Frame ${cmt.frameNumber} • ${cmt.authorName}", style = MaterialTheme.typography.labelSmall, color = StudioCobalt)
                                Text(cmt.body, style = MaterialTheme.typography.bodySmall, color = StudioInkBlack)
                            }
                        }
                    }
                }
            }
        }
    }
}
