package com.example.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.StudioViewModel

@Composable
fun DevelopmentTools(viewModel: StudioViewModel, onShowExport: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.workspace.collectAsStateWithLifecycle()
    val recoveries by viewModel.recoverableProjects.collectAsStateWithLifecycle()
    var showRecovery by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBackup(context, uri)
    }
    Row(Modifier.fillMaxWidth().testTag("development_actions_scroll").horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("DEV • " + if (state.hasUnsavedChanges) "Unsaved edits" else "Saved / new scene", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        TextButton(onClick = { viewModel.saveProjectLocally() }) { Text("Save") }
        TextButton(onClick = { showRecovery = true }) { Text("Recoveries (${recoveries.size})") }
        TextButton(onClick = { viewModel.resetExportState(); viewModel.saveBackup(context); onShowExport() }) { Text("Backup project") }
        TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("Import .kkstudio") }
    }
    if (state.sceneChanging) AlertDialog(onDismissRequest = {}, title = { Text("Protecting your scene…") }, text = { CircularProgressIndicator() }, confirmButton = {})
    if (showRecovery) AlertDialog(onDismissRequest = { showRecovery = false }, title = { Text("Local recoveries") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text("Recent edits are written after 1.2 seconds of inactivity. Sudden process loss may lose the last unsaved edits. Back up before uninstalling.")
                if (recoveries.isEmpty()) Text("No recoveries yet.")
                recoveries.forEach { project ->
                    TextButton(onClick = { viewModel.restoreRecovery(project.id); showRecovery = false }) {
                        Text(project.title + " • " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(project.updatedAt ?: 0L)))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showRecovery = false }) { Text("Close") } })
}
