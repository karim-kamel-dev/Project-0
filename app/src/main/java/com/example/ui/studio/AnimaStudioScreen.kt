package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.InspectorTab
import com.example.ui.canvas.CanvasView
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioTeal
import com.example.viewmodel.CanvasViewModel
import com.example.viewmodel.StudioViewModel

@Composable
fun AnimaStudioScreen(
    viewModel: StudioViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.workspace.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val localProjects by viewModel.localProjects.collectAsStateWithLifecycle()
    val frameComments by viewModel.frameComments.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var showLocalDialog by remember { mutableStateOf(false) }
    var showBlueprintDialog by remember { mutableStateOf(false) }
    var showSketchpadDialog by remember { mutableStateOf(false) }
    var showLayerSidePanel by remember { mutableStateOf(false) }
    var compactInspectorExpanded by remember { mutableStateOf(false) }
    val canvasViewModel: CanvasViewModel = viewModel()

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("anima_studio_swatches", android.content.Context.MODE_PRIVATE)
        val raw = prefs.getString("saved_swatches_csv", null)
        if (!raw.isNullOrBlank()) {
            val loaded = raw.split(",").mapNotNull { it.toLongOrNull() }
            if (loaded.isNotEmpty()) {
                viewModel.setSavedColorSwatches(loaded)
                canvasViewModel.setSavedSwatches(loaded)
            }
        }
    }

    LaunchedEffect(state.savedColorSwatches) {
        val prefs = context.getSharedPreferences("anima_studio_swatches", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("saved_swatches_csv", state.savedColorSwatches.joinToString(",")).apply()
        canvasViewModel.setSavedSwatches(state.savedColorSwatches)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importVideoUri(context, uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importImageUri(context, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioPanelLight)
            .safeDrawingPadding()
    ) {
        // 1. Classic Top Menu Bar
        ClassicMenuBar(
            state = state,
            onNewProject = { viewModel.newBlankProject() },
            onOpenLocalProjects = { showLocalDialog = true },
            onSaveLocal = { viewModel.saveProjectLocally() },
            onImportVideo = {
                videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            onImportImage = {
                imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenExport = {
                viewModel.resetExportState()
                showExportDialog = true
            },
            onOpenBlueprint = { showBlueprintDialog = true },
            onUndo = { viewModel.undoStroke() },
            onRedo = { viewModel.redoStroke() },
            onClearFrame = { viewModel.clearCurrentFrame() },
            onCopyFrame = { viewModel.copyCurrentFrame() },
            onPasteFrame = { viewModel.pasteToCurrentFrame() },
            onToggleOnion = { viewModel.updateOnionSkin { it.copy(enabled = !it.enabled) } },
            onSetResolution = { viewModel.setResolutionPreset(it) },
            onToggleGrid = { viewModel.toggleGrid() },
            onToggleSafeMargins = { viewModel.toggleSafeMargins() },
            onToggleCheckerboard = { viewModel.toggleCheckerboard() },
            onResetZoom = { viewModel.setZoom(1f) },
            onAddLayer = { viewModel.addLayer(it) },
            onToggleClipMask = {
                viewModel.updateLayer(state.selectedLayerId) { it.copy(clippingMask = !it.clippingMask) }
            },
            onInsertFrame = { viewModel.insertKeyframeFrame() },
            onDuplicateFrame = { viewModel.duplicateCurrentFrame() },
            onDeleteFrame = { viewModel.deleteCurrentFrame() },
            onAiInBetween = { viewModel.runAiInBetweening() },
            onSetFps = { viewModel.setFps(it) },
            onTogglePlay = { viewModel.togglePlayback() },
            onAddFx = { viewModel.addFx(it) },
            onClearFx = { viewModel.clearFx() },
            onSelectInspector = {
                viewModel.selectInspectorTab(it)
                compactInspectorExpanded = true
            },
            onApplyLut = { lut -> viewModel.updateGrading { it.copy(lutPreset = lut) } },
            onResetGrading = { viewModel.resetGrading() },
            onToggleToolBar = { viewModel.togglePanelVisibility(toolOptions = !state.showToolBarOptions) },
            onToggleInspector = { viewModel.togglePanelVisibility(inspector = !state.showInspectorDock) },
            onToggleTimeline = { viewModel.togglePanelVisibility(timeline = !state.showTimelineDock) },
            onResetWorkspace = { viewModel.resetWorkspaceLayout() },
            onSignOut = onSignOut
        )

        DevelopmentTools(viewModel) { showExportDialog = true }

        // 2. Quick Utility Strip (Undo/Redo, Import Video, Layers Side Panel, Local Projects, Export)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioPanelLight)
                .testTag("utility_actions_scroll")
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickChip(Icons.AutoMirrored.Filled.Undo, "Undo", "undo_btn") { viewModel.undoStroke() }
            QuickChip(Icons.AutoMirrored.Filled.Redo, "Redo", "redo_btn") { viewModel.redoStroke() }
            QuickChip(Icons.Filled.VideoFile, "Import Video", "import_video_btn") {
                videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
            QuickChip(
                icon = Icons.Filled.Layers,
                label = "Layers",
                tag = "layer_panel_toggle_btn",
                accent = showLayerSidePanel
            ) {
                compactInspectorExpanded = false
                showLayerSidePanel = !showLayerSidePanel
            }
            Spacer(modifier = Modifier.weight(1f, fill = false))
            QuickChip(
                icon = Icons.Filled.FolderOpen,
                label = if (state.localSaveBusy) "Saving..." else "Projects",
                tag = "local_projects_btn",
                accent = true
            ) { showLocalDialog = true }
            QuickChip(
                icon = Icons.Filled.Download,
                label = "Export",
                tag = "export_modal_btn",
                accent = true
            ) {
                viewModel.resetExportState()
                showExportDialog = true
            }
        }
        HorizontalDivider(color = StudioHairlineBorder)

        // 3. Dynamic Tool Customization Context Bar
        if (state.showToolBarOptions) {
            ToolContextBar(
                state = state,
                onUpdateOptions = { viewModel.updateToolOptions(it) },
                onSelectSwatch = { viewModel.selectColor(it) },
                onSaveSwatch = { viewModel.saveCustomColorSwatch(it) }
            )
        }

        // Optional status notification banner
        if (state.statusBanner != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioCobaltContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.statusBanner ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCobalt,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss status",
                    tint = StudioCobalt,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { viewModel.clearStatusBanner() }
                )
            }
        }

        // 4. Adaptive Studio Body (Compact Phone vs Expanded Tablet/Foldable)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideScreen = maxWidth >= 720.dp

            if (isWideScreen) {
                // Wide / Tablet / Landscape Desktop-Class Docked Studio
                Row(modifier = Modifier.fillMaxSize()) {
                    LeftToolPalette(
                        activeTool = state.activeTool,
                        onSelectTool = { viewModel.selectTool(it) },
                        onOpenBlueprint = { showBlueprintDialog = true },
                        activeColorArgb = state.toolOptions.activeColorArgb,
                        onSaveActiveColor = { viewModel.saveCustomColorSwatch(it) }
                    )
                    HybridCanvasStage(
                        state = state,
                        aiState = aiState,
                        onStrokeCompleted = { viewModel.addStroke(it) },
                        onFillFrame = { x, y -> viewModel.fillCurrentFrame(x, y) },
                        onSelectOffset = { dx, dy -> viewModel.offsetActiveLayer(dx, dy) },
                        onPlaceTrackingPin = { nx, ny -> viewModel.placeTrackingPin(nx, ny) },
                        onPickColor = { argb -> viewModel.selectColor(argb) },
                        onZoomChange = { viewModel.setZoom(it) },
                        onToggleOnion = { viewModel.updateOnionSkin { it.copy(enabled = !it.enabled) } },
                        onRunQuickRotoscope = { viewModel.runAiRotoscope(false) },
                        onSelectTool = { viewModel.selectTool(it) },
                        onUpdateToolOptions = { viewModel.updateToolOptions(it) },
                        onSaveCustomColor = { viewModel.saveCustomColorSwatch(it) },
                        onRemoveCustomColor = { viewModel.removeCustomColorSwatch(it) },
                        modifier = Modifier.weight(1f)
                    )
                    AnimatedVisibility(
                        visible = showLayerSidePanel &&
                            (!state.showInspectorDock || state.activeInspectorTab != InspectorTab.LAYERS)
                    ) {
                        LayerManagementSidePanel(
                            layers = state.layers,
                            selectedLayerId = state.selectedLayerId,
                            onSelectLayer = { viewModel.selectLayer(it) },
                            onAddLayer = { viewModel.addLayer(it) },
                            onRemoveLayer = { viewModel.deleteLayer(it) },
                            onToggleVisibility = { id ->
                                viewModel.updateLayer(id) { it.copy(visible = !it.visible) }
                            },
                            onOpacityChange = { id, opacity ->
                                viewModel.updateLayer(id) { it.copy(opacity = opacity) }
                            },
                            onClose = { showLayerSidePanel = false },
                            modifier = Modifier.width(240.dp)
                        )
                    }
                    if (state.showInspectorDock) {
                        InspectorDockPanel(
                            state = state,
                            aiState = aiState,
                            commentsState = frameComments,
                            onSelectTab = { viewModel.selectInspectorTab(it) },
                            onSelectLayer = { viewModel.selectLayer(it) },
                            onAddLayer = { viewModel.addLayer(it) },
                            onUpdateLayer = { id, fn -> viewModel.updateLayer(id, fn) },
                            onMoveLayer = { id, d -> viewModel.moveLayer(id, d) },
                            onDeleteLayer = { viewModel.deleteLayer(it) },
                            onUpdateGrading = { viewModel.updateGrading(it) },
                            onResetGrading = { viewModel.resetGrading() },
                            onAddFx = { viewModel.addFx(it) },
                            onUpdateFx = { id, fn -> viewModel.updateFx(id, fn) },
                            onRemoveFx = { viewModel.removeFx(it) },
                            onRunAiRotoscope = { viewModel.runAiRotoscope(it) },
                            onRunAiInBetween = { viewModel.runAiInBetweening() },
                            onPostComment = { viewModel.postFrameComment(it) },
                            modifier = Modifier
                                .width(310.dp)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                // Compact Handheld Studio Layout: Left Toolbar + Canvas + Quick Dock Toggle Tabs
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LeftToolPalette(
                            activeTool = state.activeTool,
                            onSelectTool = { viewModel.selectTool(it) },
                            onOpenBlueprint = { showBlueprintDialog = true },
                            activeColorArgb = state.toolOptions.activeColorArgb,
                            onSaveActiveColor = { viewModel.saveCustomColorSwatch(it) }
                        )
                        if (compactInspectorExpanded && state.showInspectorDock) {
                            InspectorDockPanel(
                                state = state,
                                aiState = aiState,
                                commentsState = frameComments,
                                onSelectTab = { viewModel.selectInspectorTab(it) },
                                onSelectLayer = { viewModel.selectLayer(it) },
                                onAddLayer = { viewModel.addLayer(it) },
                                onUpdateLayer = { id, fn -> viewModel.updateLayer(id, fn) },
                                onMoveLayer = { id, d -> viewModel.moveLayer(id, d) },
                                onDeleteLayer = { viewModel.deleteLayer(it) },
                                onUpdateGrading = { viewModel.updateGrading(it) },
                                onResetGrading = { viewModel.resetGrading() },
                                onAddFx = { viewModel.addFx(it) },
                                onUpdateFx = { id, fn -> viewModel.updateFx(id, fn) },
                                onRemoveFx = { viewModel.removeFx(it) },
                                onRunAiRotoscope = { viewModel.runAiRotoscope(it) },
                                onRunAiInBetween = { viewModel.runAiInBetweening() },
                                onPostComment = { viewModel.postFrameComment(it) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            HybridCanvasStage(
                                state = state,
                                aiState = aiState,
                                onStrokeCompleted = { viewModel.addStroke(it) },
                                onFillFrame = { x, y -> viewModel.fillCurrentFrame(x, y) },
                                onSelectOffset = { dx, dy -> viewModel.offsetActiveLayer(dx, dy) },
                                onPlaceTrackingPin = { nx, ny -> viewModel.placeTrackingPin(nx, ny) },
                                onPickColor = { argb -> viewModel.selectColor(argb) },
                                onZoomChange = { viewModel.setZoom(it) },
                                onToggleOnion = { viewModel.updateOnionSkin { it.copy(enabled = !it.enabled) } },
                                onRunQuickRotoscope = { viewModel.runAiRotoscope(false) },
                                onSelectTool = { viewModel.selectTool(it) },
                                onUpdateToolOptions = { viewModel.updateToolOptions(it) },
                                onSaveCustomColor = { viewModel.saveCustomColorSwatch(it) },
                                onRemoveCustomColor = { viewModel.removeCustomColorSwatch(it) },
                                modifier = Modifier.weight(1f)
                            )
                            val sidePanelWidth = (this@BoxWithConstraints.maxWidth * 0.44f).coerceIn(176.dp, 250.dp)
                            AnimatedVisibility(visible = showLayerSidePanel) {
                                LayerManagementSidePanel(
                                    layers = state.layers,
                                    selectedLayerId = state.selectedLayerId,
                                    onSelectLayer = { viewModel.selectLayer(it) },
                                    onAddLayer = { viewModel.addLayer(it) },
                                    onRemoveLayer = { viewModel.deleteLayer(it) },
                                    onToggleVisibility = { id ->
                                        viewModel.updateLayer(id) { it.copy(visible = !it.visible) }
                                    },
                                    onOpacityChange = { id, opacity ->
                                        viewModel.updateLayer(id) { it.copy(opacity = opacity) }
                                    },
                                    onClose = { showLayerSidePanel = false },
                                    modifier = Modifier.width(sidePanelWidth)
                                )
                            }
                        }
                    }

                    // Compact Dock Switcher Strip (Canvas vs Layers/Color/FX/AI)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioChromeGray)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DockSwitchChip("Stage", !compactInspectorExpanded) {
                            compactInspectorExpanded = false
                        }
                        InspectorTab.entries.forEach { tab ->
                            val active = compactInspectorExpanded && state.activeInspectorTab == tab
                            DockSwitchChip(tab.label, active) {
                                viewModel.selectInspectorTab(tab)
                                compactInspectorExpanded = true
                            }
                        }
                    }
                }
            }
        }

        // 5. Bottom Multi-Track NLE & Keyframe Timeline Dock + Playback Control Bar
        if (state.showTimelineDock) {
            TimelineDock(
                state = state,
                onSeekFrame = { viewModel.seekFrame(it) },
                onTogglePlay = { viewModel.togglePlayback() },
                onInsertFrame = { viewModel.insertKeyframeFrame() },
                onDuplicateFrame = { viewModel.duplicateCurrentFrame() },
                onDeleteFrame = { viewModel.deleteCurrentFrame() },
                onCycleFps = {
                    val rates = listOf(12, 24, 30, 60)
                    val next = rates[(rates.indexOf(state.fps) + 1) % rates.size]
                    viewModel.setFps(next)
                },
                onToggleOnion = { viewModel.updateOnionSkin { it.copy(enabled = !it.enabled) } },
                onToggleKeyframe = { id, track -> viewModel.toggleKeyframe(id, track) },
                onPlay = { viewModel.startPlayback() },
                onPause = { viewModel.pausePlayback() },
                onPreviousFrame = { viewModel.stepPreviousFrame() },
                onNextFrame = { viewModel.stepNextFrame() }
            )
        }
    }

    // Studio Modals
    if (showExportDialog) {
        ExportStudioDialog(
            state = state,
            exportState = exportState,
            onSelectResolution = { viewModel.setResolutionPreset(it) },
            onSelectFps = { viewModel.setFps(it) },
            onStartExport = { fmt, includeAlpha -> viewModel.startExport(context, fmt, includeAlpha) },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showLocalDialog) {
        LocalProjectsDialog(
            currentUserId = viewModel.currentUserId,
            state = state,
            projectsState = localProjects,
            onUpdateTitle = { viewModel.updateProjectTitle(it) },
            onSaveLocal = { viewModel.saveProjectLocally() },
            onLoadProject = { viewModel.loadLocalProject(it) },
            onDeleteProject = { viewModel.deleteLocalProject(it) },
            onInviteCollaborator = { viewModel.inviteCollaborator(it) },
            onDismiss = { showLocalDialog = false }
        )
    }

    if (showBlueprintDialog) {
        BlueprintDialog(onDismiss = { showBlueprintDialog = false })
    }

    if (showSketchpadDialog) {
        BackHandler { showSketchpadDialog = false }
        Dialog(
            onDismissRequest = { showSketchpadDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = StudioCanvasWhite,
                border = BorderStroke(1.dp, StudioHairlineBorder),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.85f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioChromeGray)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Cel Sketchpad — Frame-by-Frame CanvasView",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInkBlack
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Sketchpad",
                            tint = StudioInkBlack,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { showSketchpadDialog = false }
                        )
                    }
                    HorizontalDivider(color = StudioHairlineBorder)
                    CanvasView(
                        viewModel = canvasViewModel,
                        onSwatchesUpdated = { updated ->
                            viewModel.setSavedColorSwatches(updated)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (accent) StudioTeal else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (accent) StudioTeal else StudioHairlineBorder),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (accent) StudioCanvasWhite else StudioInkBlack,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (accent) StudioCanvasWhite else StudioInkBlack,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DockSwitchChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) StudioCobalt else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (active) StudioCobalt else StudioHairlineBorder),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier
            .weight(1f)
            .clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) StudioCanvasWhite else StudioInkBlack,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
