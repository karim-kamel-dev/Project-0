package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.FxType
import com.example.model.InspectorTab
import com.example.model.LayerType
import com.example.model.LutPreset
import com.example.model.PressureCurve
import com.example.model.ResolutionPreset
import com.example.model.StudioBlendMode
import com.example.model.StudioTool
import com.example.model.TopMenu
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
import com.example.viewmodel.WorkspaceUiState

@Composable
fun ClassicMenuBar(
    state: WorkspaceUiState,
    onNewProject: () -> Unit,
    onOpenCloudProjects: () -> Unit,
    onSaveToCloud: () -> Unit,
    onImportVideo: () -> Unit,
    onImportImage: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenBlueprint: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearFrame: () -> Unit,
    onCopyFrame: () -> Unit,
    onPasteFrame: () -> Unit,
    onToggleOnion: () -> Unit,
    onSetResolution: (ResolutionPreset) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleSafeMargins: () -> Unit,
    onToggleCheckerboard: () -> Unit,
    onResetZoom: () -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onToggleClipMask: () -> Unit,
    onInsertFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onAiInBetween: () -> Unit,
    onSetFps: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onAddFx: (FxType) -> Unit,
    onClearFx: () -> Unit,
    onSelectInspector: (InspectorTab) -> Unit,
    onApplyLut: (LutPreset) -> Unit,
    onResetGrading: () -> Unit,
    onToggleToolBar: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleTimeline: () -> Unit,
    onResetWorkspace: () -> Unit,
    onSignOut: () -> Unit
) {
    var openMenu by remember { mutableStateOf<TopMenu?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioChromeGray)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Classic Studio brand badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .background(StudioInkBlack, MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "AnimaStudio",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioCanvasWhite,
                    fontWeight = FontWeight.Bold
                )
            }

            TopMenu.entries.forEach { menu ->
                Box {
                    val isSelected = openMenu == menu
                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(if (isSelected) StudioCobalt else Color.Transparent)
                            .clickable { openMenu = if (isSelected) null else menu }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("menu_${menu.name.lowercase()}")
                    ) {
                        Text(
                            text = menu.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) StudioCanvasWhite else StudioInkBlack
                        )
                    }

                    DropdownMenu(
                        expanded = isSelected,
                        onDismissRequest = { openMenu = null },
                        modifier = Modifier.background(StudioCanvasWhite)
                    ) {
                        when (menu) {
                            TopMenu.FILE -> {
                                MenuRow("New Blank Scene", "Ctrl+N") { openMenu = null; onNewProject() }
                                MenuRow("Cloud Projects & Share...", "Ctrl+O") { openMenu = null; onOpenCloudProjects() }
                                MenuRow("Save / Sync to Cloud", "Ctrl+S") { openMenu = null; onSaveToCloud() }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Import Video for Rotoscoping...", "Ctrl+I") { openMenu = null; onImportVideo() }
                                MenuRow("Import Reference Image...", "Ctrl+Shift+I") { openMenu = null; onImportImage() }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Export Settings...", "Ctrl+E") { openMenu = null; onOpenExport() }
                                MenuRow(
                                    if (state.isGuestMode) "Sign In with Google..." else "Sign Out of Studio",
                                    ""
                                ) { openMenu = null; onSignOut() }
                            }
                            TopMenu.EDIT -> {
                                MenuRow("Undo Stroke", "Ctrl+Z") { openMenu = null; onUndo() }
                                MenuRow("Redo Stroke", "Ctrl+Shift+Z") { openMenu = null; onRedo() }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Copy Frame Strokes", "Ctrl+C") { openMenu = null; onCopyFrame() }
                                MenuRow("Paste Frame Strokes", "Ctrl+V") { openMenu = null; onPasteFrame() }
                                MenuRow("Clear Active Cel Frame", "Del") { openMenu = null; onClearFrame() }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow(
                                    if (state.onionSkin.enabled) "Disable Onion Skin" else "Enable Onion Skin",
                                    "Shift+O"
                                ) { openMenu = null; onToggleOnion() }
                            }
                            TopMenu.CANVAS -> {
                                ResolutionPreset.entries.forEach { preset ->
                                    MenuRow("Set ${preset.label}", if (state.resolutionPreset == preset) "●" else "") {
                                        openMenu = null
                                        onSetResolution(preset)
                                    }
                                }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow(if (state.showGrid) "Hide Pixel Grid" else "Show Pixel Grid", "Ctrl+'") {
                                    openMenu = null; onToggleGrid()
                                }
                                MenuRow(if (state.showSafeMargins) "Hide Safe Action Margins" else "Show Safe Action Margins", "") {
                                    openMenu = null; onToggleSafeMargins()
                                }
                                MenuRow(if (state.showCheckerboard) "Solid White Paper" else "Alpha Checkerboard", "") {
                                    openMenu = null; onToggleCheckerboard()
                                }
                                MenuRow("Reset Canvas Zoom (100%)", "Ctrl+0") { openMenu = null; onResetZoom() }
                            }
                            TopMenu.LAYER -> {
                                LayerType.entries.forEach { lt ->
                                    MenuRow("New ${lt.label} Layer", "") { openMenu = null; onAddLayer(lt) }
                                }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Toggle Clipping Mask on Active", "Ctrl+Alt+G") { openMenu = null; onToggleClipMask() }
                                MenuRow("Open Layers Inspector", "F7") { openMenu = null; onSelectInspector(InspectorTab.LAYERS) }
                            }
                            TopMenu.FRAME -> {
                                MenuRow("Insert Keyframe", "F6") { openMenu = null; onInsertFrame() }
                                MenuRow("Duplicate Current Frame", "F5") { openMenu = null; onDuplicateFrame() }
                                MenuRow("AI In-Between (Gemini)", "Shift+F6") { openMenu = null; onAiInBetween() }
                                MenuRow("Delete Current Frame", "Shift+F5") { openMenu = null; onDeleteFrame() }
                                HorizontalDivider(color = StudioBezelGray)
                                listOf(12, 24, 30, 60, 120).forEach { rate ->
                                    MenuRow("Rate: $rate fps", if (state.fps == rate) "●" else "") {
                                        openMenu = null; onSetFps(rate)
                                    }
                                }
                                MenuRow(if (state.isPlaying) "Stop Playback" else "Play Loop", "Space") {
                                    openMenu = null; onTogglePlay()
                                }
                            }
                            TopMenu.EFFECTS -> {
                                FxType.entries.forEach { fx ->
                                    MenuRow("Add ${fx.label}", "") {
                                        openMenu = null; onAddFx(fx); onSelectInspector(InspectorTab.FX)
                                    }
                                }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Clear FX Stack", "") { openMenu = null; onClearFx() }
                            }
                            TopMenu.COLOR -> {
                                MenuRow("Open Color Grading Suite", "F8") { openMenu = null; onSelectInspector(InspectorTab.COLOR) }
                                HorizontalDivider(color = StudioBezelGray)
                                LutPreset.entries.forEach { lut ->
                                    MenuRow("LUT: ${lut.label}", if (state.grading.lutPreset == lut) "●" else "") {
                                        openMenu = null; onApplyLut(lut)
                                    }
                                }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Reset Color Grading", "") { openMenu = null; onResetGrading() }
                            }
                            TopMenu.WINDOW -> {
                                MenuRow(if (state.showToolBarOptions) "Hide Tool Options Bar" else "Show Tool Options Bar", "") {
                                    openMenu = null; onToggleToolBar()
                                }
                                MenuRow(if (state.showInspectorDock) "Hide Inspector Dock" else "Show Inspector Dock", "") {
                                    openMenu = null; onToggleInspector()
                                }
                                MenuRow(if (state.showTimelineDock) "Hide Timeline Dock" else "Show Timeline Dock", "") {
                                    openMenu = null; onToggleTimeline()
                                }
                                HorizontalDivider(color = StudioBezelGray)
                                MenuRow("Reset Studio Workspace", "") { openMenu = null; onResetWorkspace() }
                            }
                            TopMenu.HELP -> {
                                MenuRow("Product & Tech Stack Blueprint", "F1") { openMenu = null; onOpenBlueprint() }
                                MenuRow("AI Smart Rotoscope Guide", "") {
                                    openMenu = null; onSelectInspector(InspectorTab.AI_ROTO)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Project title & sync pill
            Text(
                text = buildString {
                    append("${state.projectTitle} • ${state.resolutionPreset.widthPx}×${state.resolutionPreset.heightPx} @ ${state.fps}fps")
                    if (state.isGuestMode) append(" • Offline")
                },
                style = MaterialTheme.typography.labelSmall,
                color = StudioInkMuted,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        HorizontalDivider(color = StudioHairlineBorder)
    }
}

@Composable
private fun MenuRow(title: String, shortcut: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = StudioInkBlack)
                if (shortcut.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(shortcut, style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                }
            }
        },
        onClick = onClick
    )
}

@Composable
fun ToolContextBar(
    state: WorkspaceUiState,
    onUpdateOptions: ((com.example.model.ToolOptions) -> com.example.model.ToolOptions) -> Unit,
    onSelectSwatch: (Long) -> Unit = { argb -> onUpdateOptions { it.copy(activeColorArgb = argb) } },
    onSaveSwatch: (Long) -> Unit = {}
) {
    val opts = state.toolOptions
    val swatches = state.savedColorSwatches

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioPanelLight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active tool label pill
            Surface(
                color = StudioCobaltContainer,
                border = BorderStroke(1.dp, StudioCobalt),
                shape = MaterialTheme.shapes.extraSmall
            ) {
                Text(
                    text = "${state.activeTool.label} (${state.activeTool.shortcut})",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioCobalt,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Color swatches
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                swatches.forEach { argb ->
                    val selected = opts.activeColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) StudioCobalt else StudioHairlineBorder,
                                shape = CircleShape
                            )
                            .clickable { onSelectSwatch(argb) }
                    )
                }
                if (opts.activeColorArgb !in swatches) {
                    Surface(
                        color = StudioCanvasWhite,
                        border = BorderStroke(1.dp, StudioCobalt),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { onSaveSwatch(opts.activeColorArgb) }
                            .testTag("context_bar_save_color_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Save Active Color Swatch",
                                tint = StudioCobalt,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Stroke Size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Size ${opts.strokeWidth.toInt()}px", style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
                Slider(
                    value = opts.strokeWidth,
                    onValueChange = { v -> onUpdateOptions { it.copy(strokeWidth = v) } },
                    valueRange = 2f..64f,
                    modifier = Modifier.width(96.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                )
            }

            // Opacity
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Op ${(opts.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
                Slider(
                    value = opts.opacity,
                    onValueChange = { v -> onUpdateOptions { it.copy(opacity = v) } },
                    valueRange = 0.05f..1f,
                    modifier = Modifier.width(84.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                )
            }

            // Feathering
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Feather ${(opts.feathering * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
                Slider(
                    value = opts.feathering,
                    onValueChange = { v -> onUpdateOptions { it.copy(feathering = v) } },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(78.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCobalt, activeTrackColor = StudioCobalt)
                )
            }

            // Pressure Curve cycle button
            Surface(
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.clickable {
                    val all = PressureCurve.entries
                    val next = all[(all.indexOf(opts.pressureCurve) + 1) % all.size]
                    onUpdateOptions { it.copy(pressureCurve = next) }
                }
            ) {
                Text(
                    text = "Curve: ${opts.pressureCurve.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkBlack,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            // Blend Mode cycle button
            Surface(
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.clickable {
                    val all = StudioBlendMode.entries
                    val next = all[(all.indexOf(opts.blendMode) + 1) % all.size]
                    onUpdateOptions { it.copy(blendMode = next) }
                }
            ) {
                Text(
                    text = "Blend: ${opts.blendMode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkBlack,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            // Tilt & Snapping toggles
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tilt", style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                Spacer(modifier = Modifier.width(4.dp))
                Switch(
                    checked = opts.tiltSensitivity,
                    onCheckedChange = { c -> onUpdateOptions { it.copy(tiltSensitivity = c) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = StudioCanvasWhite, checkedTrackColor = StudioCobalt)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Snap", style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                Spacer(modifier = Modifier.width(4.dp))
                Switch(
                    checked = opts.snapping,
                    onCheckedChange = { c -> onUpdateOptions { it.copy(snapping = c) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = StudioCanvasWhite, checkedTrackColor = StudioCobalt)
                )
            }
        }
        HorizontalDivider(color = StudioHairlineBorder)
    }
}

@Composable
fun LeftToolPalette(
    activeTool: StudioTool,
    onSelectTool: (StudioTool) -> Unit,
    onOpenBlueprint: () -> Unit,
    activeColorArgb: Long = 0xFF111318L,
    onSaveActiveColor: (Long) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(52.dp)
            .background(StudioChromeGray)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StudioTool.entries.forEach { tool ->
            val selected = activeTool == tool
            val icon = toolIcon(tool)
            Surface(
                color = if (selected) StudioCobalt else StudioCanvasWhite,
                border = BorderStroke(1.dp, if (selected) StudioCobalt else StudioHairlineBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .size(44.dp)
                    .clickable { onSelectTool(tool) }
                    .testTag("tool_${tool.name.lowercase()}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tool.label,
                        tint = if (selected) StudioCanvasWhite else StudioInkBlack,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        HorizontalDivider(color = StudioHairlineBorder, modifier = Modifier.padding(horizontal = 8.dp))

        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioInkBlack),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .size(44.dp)
                .clickable { onSaveActiveColor(activeColorArgb) }
                .testTag("left_palette_active_color")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(Color(activeColorArgb), MaterialTheme.shapes.extraSmall)
                        .border(1.dp, StudioInkBlack, MaterialTheme.shapes.extraSmall)
                )
            }
        }

        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioHairlineBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .size(44.dp)
                .clickable { onOpenBlueprint() }
                .testTag("blueprint_shortcut_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Architecture Blueprint",
                    tint = StudioCobalt,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun toolIcon(tool: StudioTool): ImageVector = when (tool) {
    StudioTool.SELECT -> Icons.Filled.NearMe
    StudioTool.RASTER_BRUSH -> Icons.Filled.Brush
    StudioTool.VECTOR_PEN -> Icons.Filled.Create
    StudioTool.ERASER -> Icons.Filled.CleaningServices
    StudioTool.FILL -> Icons.Filled.FormatColorFill
    StudioTool.EYEDROPPER -> Icons.Filled.Colorize
    StudioTool.ROTOSCOPE_WAND -> Icons.Filled.AutoFixHigh
    StudioTool.TRACKER_PIN -> Icons.Filled.MyLocation
}
