package com.example.ui.studio

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.model.CloudUiState
import com.example.model.ExportFormat
import com.example.model.ExportState
import com.example.model.ProjectDocument
import com.example.model.ResolutionPreset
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
import java.io.File

@Composable
fun ExportStudioDialog(
    state: WorkspaceUiState,
    exportState: ExportState,
    onSelectResolution: (ResolutionPreset) -> Unit,
    onSelectFps: (Int) -> Unit,
    onStartExport: (ExportFormat, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    var selectedFormat by remember { mutableStateOf(ExportFormat.PNG_SEQUENCE) }
    var includeAlpha by remember { mutableStateOf(true) }
    var showAdvancedFormats by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val primaryFormats = remember {
        listOf(
            ExportFormat.PNG_SEQUENCE,
            ExportFormat.MP4_H264,
            ExportFormat.TRANSPARENT_GIF
        )
    }
    val advancedFormats = remember {
        listOf(
            ExportFormat.TIFF_EXR_SEQUENCE,
            ExportFormat.PRORES_4444,
            ExportFormat.DESKTOP_PROJECT
        )
    }
    val durationSec = remember(state.frameCount, state.fps) {
        val sec = state.frameCount.toFloat() / state.fps.coerceAtLeast(1).toFloat()
        String.format("%.2fs", sec)
    }
    val isExporting = exportState is ExportState.Exporting

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioInkBlack),
            shape = MaterialTheme.shapes.medium,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("export_settings_dialog")
        ) {
            Column {
                DialogTitleBar("Export Settings", onDismiss)

                // Current Animation Project Spec Strip
                Surface(
                    color = StudioPanelLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.projectTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioInkBlack,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "${state.frameCount} frames • $durationSec runtime",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkMuted
                            )
                        }
                        Surface(
                            color = StudioCobaltContainer,
                            border = BorderStroke(1.dp, StudioCobalt),
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text(
                                text = "${state.resolutionPreset.widthPx}×${state.resolutionPreset.heightPx} • ${state.fps}fps • ${selectedFormat.shortBadge}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioCobalt,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = StudioHairlineBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Resolution Selection
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("export_resolution_section")
                    ) {
                        Text(
                            text = "Resolution",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInkBlack
                        )
                        ResolutionPreset.entries.chunked(2).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPresets.forEach { preset ->
                                    val selected = state.resolutionPreset == preset
                                    Surface(
                                        color = if (selected) StudioCobaltContainer else StudioPanelLight,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) StudioCobalt else StudioHairlineBorder
                                        ),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable(enabled = !isExporting) { onSelectResolution(preset) }
                                            .testTag("export_res_${preset.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = preset.label.substringAfter("(").removeSuffix(")"),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) StudioCobalt else StudioInkBlack,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${preset.widthPx} × ${preset.heightPx}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) StudioCobalt else StudioInkMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Frame Rate Selection
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("export_fps_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Frame Rate (FPS)",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioInkBlack
                            )
                            Text(
                                text = "Est. $durationSec",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkMuted
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(12, 24, 30, 60, 120).forEach { rate ->
                                val selected = state.fps == rate
                                Surface(
                                    color = if (selected) StudioCobalt else StudioPanelLight,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) StudioCobalt else StudioHairlineBorder
                                    ),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clickable(enabled = !isExporting) { onSelectFps(rate) }
                                        .testTag("export_fps_$rate")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "$rate",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) StudioCanvasWhite else StudioInkBlack,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. File Format Selection (PNG, MP4, GIF + Advanced Master Formats)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("export_format_section")
                    ) {
                        Text(
                            text = "File Format",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInkBlack
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            primaryFormats.forEach { fmt ->
                                val selected = selectedFormat == fmt
                                val icon = when (fmt) {
                                    ExportFormat.PNG_SEQUENCE -> Icons.Filled.Image
                                    ExportFormat.MP4_H264 -> Icons.Filled.Movie
                                    ExportFormat.TRANSPARENT_GIF -> Icons.Filled.GifBox
                                    else -> Icons.Filled.Image
                                }
                                val subtitle = when (fmt) {
                                    ExportFormat.PNG_SEQUENCE -> "Image Seq"
                                    ExportFormat.MP4_H264 -> "H.264 Video"
                                    ExportFormat.TRANSPARENT_GIF -> "Loop Anim"
                                    else -> fmt.extension.uppercase()
                                }
                                Surface(
                                    color = if (selected) StudioCobaltContainer else StudioPanelLight,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) StudioCobalt else StudioHairlineBorder
                                    ),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clickable(enabled = !isExporting) { selectedFormat = fmt }
                                        .testTag("export_format_${fmt.shortBadge.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = fmt.label,
                                            tint = if (selected) StudioCobalt else StudioInkBlack,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = fmt.shortBadge,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) StudioCobalt else StudioInkBlack,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) StudioCobalt else StudioInkMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Alpha Transparency Option (when supported)
                        if (selectedFormat.supportsAlpha) {
                            Surface(
                                color = StudioPanelLight,
                                border = BorderStroke(1.dp, StudioBezelGray),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Transparent Background (Alpha)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = StudioInkBlack
                                        )
                                        Text(
                                            text = if (includeAlpha) "RGBA alpha channel preserved" else "Solid white cel paper",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioInkMuted
                                        )
                                    }
                                    Switch(
                                        checked = includeAlpha,
                                        enabled = !isExporting,
                                        onCheckedChange = { includeAlpha = it },
                                        modifier = Modifier.testTag("export_alpha_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = StudioCanvasWhite,
                                            checkedTrackColor = StudioCobalt
                                        )
                                    )
                                }
                            }
                        }

                        // Collapsible Pro / Master Formats
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedFormats = !showAdvancedFormats }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Studio Master & Desktop Formats",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = if (showAdvancedFormats) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showAdvancedFormats) "Hide advanced formats" else "Show advanced formats",
                                tint = StudioInkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = showAdvancedFormats) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                advancedFormats.forEach { fmt ->
                                    val sel = selectedFormat == fmt
                                    Surface(
                                        color = if (sel) StudioCobaltContainer else StudioPanelLight,
                                        border = BorderStroke(1.dp, if (sel) StudioCobalt else StudioHairlineBorder),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isExporting) { selectedFormat = fmt }
                                            .testTag("export_format_${fmt.shortBadge.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = fmt.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (sel) StudioCobalt else StudioInkBlack,
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            Text(
                                                text = fmt.shortBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StudioInkMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Live Export Progress / Result Status
                    when (exportState) {
                        is ExportState.Exporting -> {
                            val progress = if (exportState.totalFrames > 0) {
                                (exportState.currentFrame.toFloat() / exportState.totalFrames.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Surface(
                                color = StudioCobaltContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, StudioCobalt),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_progress_indicator")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = exportState.stage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioCobalt,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${(progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioCobalt,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = StudioCobalt
                                    )
                                }
                            }
                        }
                        is ExportState.Completed -> {
                            Surface(
                                color = StudioPanelLight,
                                border = BorderStroke(1.dp, StudioTeal),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_completed_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = StudioTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Export Complete",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = StudioTeal
                                        )
                                    }
                                    Text(
                                        text = exportState.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioInkBlack
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val file = File(exportState.filePath)
                                            if (file.exists()) {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = exportState.mimeType
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share Exported Animation"))
                                            }
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, StudioTeal),
                                        modifier = Modifier.testTag("export_share_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Share,
                                            contentDescription = null,
                                            tint = StudioTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share / Save File", color = StudioTeal)
                                    }
                                }
                            }
                        }
                        is ExportState.Error -> {
                            Surface(
                                color = StudioPanelLight,
                                border = BorderStroke(1.dp, StudioVermilion),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = exportState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioVermilion,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        ExportState.Idle -> Unit
                    }
                }

                HorizontalDivider(color = StudioHairlineBorder)

                // Formal Action Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioChromeGray)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isExporting,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, StudioHairlineBorder),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(44.dp)
                            .testTag("cancel_export_button")
                    ) {
                        Text(
                            text = if (exportState is ExportState.Completed) "Done" else "Cancel",
                            color = StudioInkBlack,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Button(
                        onClick = { onStartExport(selectedFormat, includeAlpha) },
                        enabled = !isExporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioCobalt,
                            contentColor = StudioCanvasWhite
                        ),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(44.dp)
                            .testTag("start_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isExporting) "Exporting..." else "Start Export",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CloudProjectsDialog(
    currentUserId: String,
    state: WorkspaceUiState,
    projectsState: CloudUiState<List<ProjectDocument>>,
    onUpdateTitle: (String) -> Unit,
    onSaveToCloud: () -> Unit,
    onLoadProject: (ProjectDocument) -> Unit,
    onDeleteProject: (String) -> Unit,
    onInviteCollaborator: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val clipboard = LocalClipboardManager.current
    var collaboratorUid by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioHairlineBorder),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                DialogTitleBar("Cloud Projects & Collaboration", onDismiss)
                Column(
                    modifier = Modifier
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.isGuestMode) {
                        Surface(
                            color = StudioCobaltContainer,
                            border = BorderStroke(1.dp, StudioCobalt),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Offline / Guest Mode: Canvas, Timeline, Color, FX & Local 4K/8K Export are active. Sign in with Google from File → Sign In to sync to Cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioCobalt,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Active Scene Save + Title
                    OutlinedTextField(
                        value = state.projectTitle,
                        onValueChange = onUpdateTitle,
                        label = { Text("Active Scene Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = onSaveToCloud,
                        enabled = !state.cloudSyncBusy && !state.isGuestMode,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCobalt, contentColor = StudioCanvasWhite),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_cloud_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when {
                                state.isGuestMode -> "Cloud Sync Unavailable in Guest Mode"
                                state.projectId == null -> "Save New Project to Cloud"
                                else -> "Sync Updates to Cloud"
                            }
                        )
                    }

                    HorizontalDivider(color = StudioBezelGray)

                    // Your Studio UID & Invite Collaborator
                    Text("Team Collaboration", style = MaterialTheme.typography.titleSmall)
                    Surface(
                        color = StudioPanelLight,
                        border = BorderStroke(1.dp, StudioHairlineBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Your Studio UID", style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                                Text(currentUserId, style = MaterialTheme.typography.labelMedium, color = StudioInkBlack, maxLines = 1)
                            }
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = "Copy Studio UID",
                                tint = StudioCobalt,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { clipboard.setText(AnnotatedString(currentUserId)) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = collaboratorUid,
                            onValueChange = { collaboratorUid = it },
                            placeholder = { Text("Collaborator Studio UID...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (collaboratorUid.isNotBlank()) {
                                    onInviteCollaborator(collaboratorUid)
                                    collaboratorUid = ""
                                }
                            },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioTeal, contentColor = StudioCanvasWhite)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = "Add Collaborator", modifier = Modifier.size(18.dp))
                        }
                    }

                    HorizontalDivider(color = StudioBezelGray)
                    Text("Your Synced & Shared Scenes", style = MaterialTheme.typography.titleSmall)

                    when (projectsState) {
                        is CloudUiState.Loading -> Text("Syncing cloud scenes...", style = MaterialTheme.typography.bodySmall, color = StudioInkMuted)
                        is CloudUiState.Error -> Text(projectsState.message, style = MaterialTheme.typography.bodySmall, color = StudioVermilion)
                        is CloudUiState.Success -> {
                            if (projectsState.data.isEmpty()) {
                                Text("No cloud projects yet. Tap Save New Project above.", style = MaterialTheme.typography.bodySmall, color = StudioInkMuted)
                            } else {
                                projectsState.data.forEach { proj ->
                                    Surface(
                                        color = if (proj.id == state.projectId) StudioCobaltContainer else StudioPanelLight,
                                        border = BorderStroke(1.dp, if (proj.id == state.projectId) StudioCobalt else StudioHairlineBorder),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onLoadProject(proj)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(proj.title, style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
                                                Text(
                                                    "${proj.resolutionPreset} • ${proj.fps}fps • ${proj.frameCount}f • ${proj.memberUids.size} member(s)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StudioInkMuted
                                                )
                                            }
                                            if (proj.ownerId == currentUserId) {
                                                Icon(
                                                    Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete Project",
                                                    tint = StudioVermilion,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clickable { onDeleteProject(proj.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlueprintDialog(onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = StudioCanvasWhite,
            border = BorderStroke(1.dp, StudioHairlineBorder),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                DialogTitleBar("AnimaStudio Pro — System Blueprint", onDismiss)
                Column(
                    modifier = Modifier
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BlueprintSection(
                        "1. Dockable UI Layout & Classic Light Chrome",
                        "• Top Menu Bar (File, Edit, Canvas, Layer, Frame, Effects, Color, Window, Help)\n" +
                            "• Dynamic Tool Options Bar (Stroke, Pressure Curve, Tilt, Feather, Blend, Snap)\n" +
                            "• Left Tool Palette (V/B/P/E/G/I/W/T)\n" +
                            "• Center Hybrid Stage with Onion Skinning & HUD\n" +
                            "• Right Dockable Inspector (Layers, Color, FX, AI/Collab)\n" +
                            "• Bottom Multi-Track NLE + Keyframe Sub-Timeline"
                    )
                    BlueprintSection(
                        "2. Dual-Platform Engine Tech Stack",
                        "• Android Workstation (Live): Kotlin + Jetpack Compose + Hardware Canvas/AGSL + MediaMetadataRetriever + MediaCodec/MediaMuxer + Firebase AI Logic + Cloud Firestore.\n" +
                            "• Desktop Pro Core Blueprint: C++20 / Qt 6 docking chrome, Metal (macOS) / Vulkan (Win/Linux) GPU tile renderer, OpenColorIO (OCIO) 32-bit float LUT pipeline, FFmpeg/ProRes SDK."
                    )
                    BlueprintSection(
                        "3. Lossless 4K / 8K / 120fps Rendering Pipeline",
                        "1. Vector Bezier Tessellation + 16-bit/32-bit float Linear RGBA Tile Buffer\n" +
                            "2. Video Frame Decode & Optical Flow Motion Vector Cache\n" +
                            "3. Bottom-Up Layer Compositing with Clipping Masks & Blend Modes\n" +
                            "4. Adjustment Layer ColorMatrix / 3D LUT / Lift-Gamma-Gain Pass\n" +
                            "5. Stackable Shader FX (Glow, Grain, Light Leaks, Chromatic Aberration)\n" +
                            "6. Lossless PNG/EXR/TIFF/ProRes 4444/H.264-H.265 Muxing"
                    )
                }
            }
        }
    }
}

@Composable
private fun BlueprintSection(title: String, body: String) {
    Surface(
        color = StudioPanelLight,
        border = BorderStroke(1.dp, StudioBezelGray),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = StudioCobalt)
            Text(body, style = MaterialTheme.typography.bodySmall, color = StudioInkBlack)
        }
    }
}

@Composable
private fun DialogTitleBar(title: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioChromeGray)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = StudioInkBlack)
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Close Dialog",
            tint = StudioInkBlack,
            modifier = Modifier
                .size(20.dp)
                .clickable { onDismiss() }
        )
    }
    HorizontalDivider(color = StudioHairlineBorder)
}
