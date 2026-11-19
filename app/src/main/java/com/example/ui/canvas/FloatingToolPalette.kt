package com.example.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.HighlightAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DefaultStudioSwatches
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import kotlin.math.roundToInt

enum class FloatingCanvasTool(
    val label: String,
    val shortcut: String,
    val testTag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PENCIL(
        label = "Pencil",
        shortcut = "B",
        testTag = "floating_tool_pencil",
        selectedIcon = Icons.Filled.Edit,
        unselectedIcon = Icons.Outlined.Edit
    ),
    ERASER(
        label = "Eraser",
        shortcut = "E",
        testTag = "floating_tool_eraser",
        selectedIcon = Icons.Filled.CleaningServices,
        unselectedIcon = Icons.Outlined.CleaningServices
    ),
    FILL_BUCKET(
        label = "Fill Bucket",
        shortcut = "G",
        testTag = "floating_tool_fill_bucket",
        selectedIcon = Icons.Filled.FormatColorFill,
        unselectedIcon = Icons.Outlined.FormatColorFill
    ),
    SELECTION(
        label = "Selection",
        shortcut = "V",
        testTag = "floating_tool_selection",
        selectedIcon = Icons.Filled.HighlightAlt,
        unselectedIcon = Icons.Outlined.HighlightAlt
    )
}

/**
 * Minimalist retro floating vertical tool palette inspired by classic Mac OS / Photoshop / Flash
 * toolboxes, paired with a persistent 'Tool Properties' panel that appears whenever a tool is
 * selected to adjust brush Size, Hardness, and Opacity.
 */
@Composable
fun FloatingToolPalette(
    selectedTool: FloatingCanvasTool?,
    onSelectTool: (FloatingCanvasTool) -> Unit,
    modifier: Modifier = Modifier,
    brushSize: Float = 8f,
    brushHardness: Float = 0.9f,
    brushOpacity: Float = 1f,
    activeColorArgb: Long = 0xFF111318L,
    savedSwatches: List<Long> = DefaultStudioSwatches,
    onBrushSizeChange: (Float) -> Unit = {},
    onBrushHardnessChange: (Float) -> Unit = {},
    onBrushOpacityChange: (Float) -> Unit = {},
    onSelectColor: (Long) -> Unit = {},
    onSaveCustomSwatch: (Long) -> Unit = {},
    onRemoveCustomSwatch: (Long) -> Unit = {},
    showToolProperties: Boolean = true,
    showColorSwatches: Boolean = true,
    containerWidthPx: Float = Float.MAX_VALUE,
    containerHeightPx: Float = Float.MAX_VALUE,
    paletteWidth: Dp = 58.dp
) {
    val density = LocalDensity.current
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var collapsed by remember { mutableStateOf(false) }
    var swatchesExpanded by remember { mutableStateOf(true) }

    val propsVisible = showToolProperties && !collapsed && selectedTool != null
    val swatchesVisible = showColorSwatches && !collapsed && swatchesExpanded
    val sidePanelVisible = propsVisible || swatchesVisible
    val sideBySideProperties = containerWidthPx >= with(density) { 264.dp.toPx() }
    val propertiesWidth = if (sideBySideProperties) 182.dp else 160.dp

    val totalWidthPx = with(density) {
        if (sidePanelVisible && sideBySideProperties) {
            (paletteWidth + 6.dp + propertiesWidth).toPx()
        } else if (sidePanelVisible) {
            propertiesWidth.toPx()
        } else {
            paletteWidth.toPx()
        }
    }
    val maxAvailableHeightDp: Dp = if (containerHeightPx < Float.MAX_VALUE / 2f) {
        with(density) { (containerHeightPx - 16f).coerceAtLeast(180f).toDp() }
    } else {
        Dp.Unspecified
    }
    val estimatedHeightPx = with(density) {
        when {
            collapsed -> 40.dp.toPx()
            sidePanelVisible && !sideBySideProperties -> 420.dp.toPx()
            else -> 300.dp.toPx()
        }
    }
    val maxDragX = (containerWidthPx - totalWidthPx - 16f).coerceAtLeast(0f)
    val maxDragY = (containerHeightPx - estimatedHeightPx - 16f).coerceAtLeast(0f)

    val paletteBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .width(paletteWidth)
                .drawBehind {
                    drawRoundRect(
                        color = Color(0x55111318),
                        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                .testTag("floating_tool_palette")
        ) {
            Surface(
                color = StudioChromeGray,
                border = BorderStroke(1.dp, StudioInkBlack),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Classic retro Mac OS horizontal pinstripe title/drag bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .background(StudioBezelGray)
                            .pointerInput(maxDragX, maxDragY) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxDragX)
                                    offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxDragY)
                                }
                            }
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(StudioCanvasWhite)
                                .border(1.dp, StudioInkBlack)
                                .clickable { collapsed = !collapsed }
                                .testTag("floating_palette_collapse_btn")
                        )
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(10.dp)
                        ) {
                            val lineYs = listOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
                            lineYs.forEach { y ->
                                drawLine(
                                    color = StudioInkMuted,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = StudioInkBlack, thickness = 1.dp)

                    AnimatedVisibility(
                        visible = !collapsed,
                        enter = expandVertically(animationSpec = spring()),
                        exit = shrinkVertically(animationSpec = spring())
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioPanelLight)
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FloatingCanvasTool.entries.forEach { tool ->
                                RetroToolButton(
                                    tool = tool,
                                    selected = selectedTool == tool,
                                    onClick = { onSelectTool(tool) }
                                )
                            }
                            if (showColorSwatches) {
                                HorizontalDivider(
                                    color = StudioHairlineBorder,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                RetroColorSwatchToggle(
                                    activeColorArgb = activeColorArgb,
                                    expanded = swatchesExpanded,
                                    onClick = { swatchesExpanded = !swatchesExpanded }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val propertiesPanel: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = propsVisible,
            enter = expandVertically(animationSpec = spring()),
            exit = shrinkVertically(animationSpec = spring())
        ) {
            selectedTool?.let { activeTool ->
                ToolPropertiesFloatingPanel(
                    tool = activeTool,
                    brushSize = brushSize,
                    brushHardness = brushHardness,
                    brushOpacity = brushOpacity,
                    activeColorArgb = activeColorArgb,
                    onBrushSizeChange = onBrushSizeChange,
                    onBrushHardnessChange = onBrushHardnessChange,
                    onBrushOpacityChange = onBrushOpacityChange,
                    panelWidth = propertiesWidth
                )
            }
        }
    }

    val colorSwatchPanel: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = swatchesVisible,
            enter = expandVertically(animationSpec = spring()),
            exit = shrinkVertically(animationSpec = spring())
        ) {
            ColorSwatchFloatingPanel(
                activeColorArgb = activeColorArgb,
                isEraserActive = selectedTool == FloatingCanvasTool.ERASER,
                savedSwatches = savedSwatches,
                onSelectColor = onSelectColor,
                onSaveCustomSwatch = onSaveCustomSwatch,
                onRemoveCustomSwatch = onRemoveCustomSwatch,
                panelWidth = propertiesWidth
            )
        }
    }

    val scrollHeightModifier = if (maxAvailableHeightDp != Dp.Unspecified) {
        Modifier.heightIn(max = maxAvailableHeightDp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier.offset {
            IntOffset(
                offsetX.coerceIn(0f, maxDragX).roundToInt(),
                offsetY.coerceIn(0f, maxDragY).roundToInt()
            )
        }
    ) {
        if (sideBySideProperties) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                paletteBox()
                if (sidePanelVisible) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = scrollHeightModifier.verticalScroll(rememberScrollState())
                    ) {
                        propertiesPanel()
                        colorSwatchPanel()
                    }
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.Start,
                modifier = scrollHeightModifier.verticalScroll(rememberScrollState())
            ) {
                paletteBox()
                propertiesPanel()
                colorSwatchPanel()
            }
        }
    }
}

@Composable
private fun ToolPropertiesFloatingPanel(
    tool: FloatingCanvasTool,
    brushSize: Float,
    brushHardness: Float,
    brushOpacity: Float,
    activeColorArgb: Long,
    onBrushSizeChange: (Float) -> Unit,
    onBrushHardnessChange: (Float) -> Unit,
    onBrushOpacityChange: (Float) -> Unit,
    panelWidth: Dp
) {
    Box(
        modifier = Modifier
            .width(panelWidth)
            .drawBehind {
                drawRoundRect(
                    color = Color(0x55111318),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            .testTag("tool_properties_panel")
    ) {
        Surface(
            color = StudioPanelLight,
            border = BorderStroke(1.dp, StudioInkBlack),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                // Retro Tool Properties Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioBezelGray)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tool Properties",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = StudioInkBlack,
                        maxLines = 1
                    )
                    Surface(
                        color = StudioCobaltContainer,
                        border = BorderStroke(1.dp, StudioCobalt),
                        shape = RoundedCornerShape(2.dp)
                    ) {
                        Text(
                            text = tool.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = StudioCobalt,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            maxLines = 1
                        )
                    }
                }
                HorizontalDivider(color = StudioInkBlack, thickness = 1.dp)

                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Live Brush Tip Preview + Size readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = StudioCanvasWhite,
                            border = BorderStroke(1.dp, StudioHairlineBorder),
                            shape = RoundedCornerShape(3.dp),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Canvas(modifier = Modifier.size(30.dp)) {
                                val minSide = size.minDimension
                                val previewRadius = ((brushSize / 64f) * (minSide * 0.44f))
                                    .coerceIn(2.dp.toPx(), minSide * 0.44f)
                                val previewColor = Color(activeColorArgb).copy(alpha = brushOpacity.coerceIn(0.05f, 1f))
                                val hardStop = brushHardness.coerceIn(0.05f, 0.98f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0f to previewColor,
                                            hardStop to previewColor,
                                            1f to previewColor.copy(alpha = 0f)
                                        ),
                                        center = center,
                                        radius = previewRadius
                                    ),
                                    radius = previewRadius,
                                    center = center
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Brush Size",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkBlack
                            )
                            Text(
                                text = "${brushSize.toInt()} px",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioCobalt,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Size Slider
                    Slider(
                        value = brushSize.coerceIn(2f, 64f),
                        onValueChange = onBrushSizeChange,
                        valueRange = 2f..64f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("tool_props_size_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioCobalt,
                            activeTrackColor = StudioCobalt,
                            inactiveTrackColor = StudioBezelGray
                        )
                    )

                    // Hardness Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hardness",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkBlack
                        )
                        Text(
                            text = "${(brushHardness * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkMuted,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = brushHardness.coerceIn(0f, 1f),
                        onValueChange = onBrushHardnessChange,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("tool_props_hardness_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioCobalt,
                            activeTrackColor = StudioCobalt,
                            inactiveTrackColor = StudioBezelGray
                        )
                    )

                    // Opacity Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Opacity",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkBlack
                        )
                        Text(
                            text = "${(brushOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioInkMuted,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = brushOpacity.coerceIn(0.05f, 1f),
                        onValueChange = onBrushOpacityChange,
                        valueRange = 0.05f..1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("tool_props_opacity_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioCobalt,
                            activeTrackColor = StudioCobalt,
                            inactiveTrackColor = StudioBezelGray
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun RetroToolButton(
    tool: FloatingCanvasTool,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) StudioCobalt else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (selected) StudioInkBlack else StudioHairlineBorder),
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clickable { onClick() }
            .testTag(tool.testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (selected) tool.selectedIcon else tool.unselectedIcon,
                contentDescription = tool.label,
                tint = if (selected) StudioCanvasWhite else StudioInkBlack,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = tool.shortcut,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) StudioCanvasWhite.copy(alpha = 0.88f) else StudioInkMuted,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 3.dp, bottom = 1.dp)
            )
        }
    }
}

@Composable
private fun RetroColorSwatchToggle(
    activeColorArgb: Long,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (expanded) StudioCobaltContainer else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (expanded) StudioCobalt else StudioHairlineBorder),
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clickable { onClick() }
            .testTag("floating_palette_swatches_btn")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color(activeColorArgb), RoundedCornerShape(2.dp))
                    .border(1.5.dp, StudioInkBlack, RoundedCornerShape(2.dp))
            )
            Icon(
                imageVector = Icons.Filled.Palette,
                contentDescription = if (expanded) "Hide Color Swatches" else "Show Color Swatches",
                tint = if (expanded) StudioCobalt else StudioInkBlack,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(11.dp)
            )
        }
    }
}
