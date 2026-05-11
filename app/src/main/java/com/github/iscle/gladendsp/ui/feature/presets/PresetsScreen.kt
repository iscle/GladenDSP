package com.github.iscle.gladendsp.ui.feature.presets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun PresetsScreen(
    onBack: () -> Unit,
    viewModel: PresetsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var exportSlot by remember { mutableStateOf<PresetSlot?>(null) }
    var exportFormat by remember { mutableStateOf(PresetsViewModel.ExportFormat.Json) }

    val openLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                // Look up the display name for nicer UX in the import dialog.
                val name = uri.lastPathSegment
                viewModel.openFileForImport(uri, name)
            }
        }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            when (exportFormat) {
                PresetsViewModel.ExportFormat.Json -> "application/json"
                PresetsViewModel.ExportFormat.WindowsXml -> "application/xml"
            },
        )
    ) { uri ->
        val slot = exportSlot
        if (uri != null && slot != null) {
            viewModel.exportSlot(slot, uri, exportFormat)
        }
        exportSlot = null
    }

    LaunchedEffect(state.toast) {
        val toast = state.toast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissToast() }
    }

    FeatureScaffold(
        title = "Presets",
        subtitle = "Four memory banks on the device. Dirty slots have local edits that will sync the next time you connect.",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    openLauncher.launch(
                        arrayOf(
                            "application/json",
                            "application/xml",
                            "text/xml",
                            "*/*"
                        )
                    )
                }) { Text("Import…") }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                state.slots.forEach { snapshot ->
                    PresetRow(
                        snapshot = snapshot,
                        isActive = snapshot.slot == state.activePreset,
                        otherSlots = PresetSlot.entries.filter { it != snapshot.slot },
                        onActivate = { viewModel.switchTo(snapshot.slot) },
                        onCopyTo = { viewModel.copy(snapshot.slot, it) },
                        onExport = { fmt ->
                            exportSlot = snapshot.slot
                            exportFormat = fmt
                            val ext =
                                if (fmt == PresetsViewModel.ExportFormat.Json) "gldn.json" else "xml"
                            createLauncher.launch("preset-${snapshot.slot.ordinal + 1}.$ext")
                        },
                    )
                }
            }

            SnackbarHost(snackbar)
        }
    }

    state.pendingImport?.let { pending ->
        ImportDialog(
            pending = pending,
            onCancel = viewModel::cancelImport,
            onConfirm = viewModel::confirmImport,
        )
    }
}

@Composable
private fun PresetRow(
    snapshot: PresetRepository.SlotSnapshot,
    isActive: Boolean,
    otherSlots: List<PresetSlot>,
    onActivate: () -> Unit,
    onCopyTo: (PresetSlot) -> Unit,
    onExport: (PresetsViewModel.ExportFormat) -> Unit,
) {
    var copyMenuOpen by remember { mutableStateOf(false) }
    var exportMenuOpen by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Preset ${snapshot.slot.ordinal + 1}",
                    style = MaterialTheme.typography.titleMedium
                )
                if (isActive) {
                    Spacer(Modifier.padding(start = 8.dp))
                    Badge { Text("Active") }
                }
                if (snapshot.dirty) {
                    Spacer(Modifier.padding(start = 8.dp))
                    Badge(containerColor = MaterialTheme.colorScheme.tertiary) { Text("Dirty") }
                }
            }
            Text(
                "Last edited: ${snapshot.lastEditedAt.formatTimestamp()}\n" +
                        "Last synced: ${snapshot.lastSyncedAt.formatTimestamp()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onActivate, enabled = !isActive) { Text("Activate") }
                OutlinedButton(onClick = { copyMenuOpen = true }) { Text("Copy to…") }
                DropdownMenu(expanded = copyMenuOpen, onDismissRequest = { copyMenuOpen = false }) {
                    otherSlots.forEach { other ->
                        DropdownMenuItem(
                            text = { Text("Preset ${other.ordinal + 1}") },
                            onClick = { copyMenuOpen = false; onCopyTo(other) },
                        )
                    }
                }
                OutlinedButton(onClick = { exportMenuOpen = true }) { Text("Export…") }
                DropdownMenu(
                    expanded = exportMenuOpen,
                    onDismissRequest = { exportMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Native (.gldn.json)") },
                        onClick = {
                            exportMenuOpen = false; onExport(PresetsViewModel.ExportFormat.Json)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Windows-compat (.xml)") },
                        onClick = {
                            exportMenuOpen =
                                false; onExport(PresetsViewModel.ExportFormat.WindowsXml)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportDialog(
    pending: PendingImport,
    onCancel: () -> Unit,
    onConfirm: (PresetSlot) -> Unit,
) {
    var selected by remember { mutableStateOf(PresetSlot.Preset1) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Import preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pending.sourceLabel)
                Text(
                    "Source model: ${if (pending.presetModelKey.isEmpty()) "—" else pending.presetModelKey}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("Choose destination slot:", style = MaterialTheme.typography.bodyMedium)
                PresetSlot.entries.forEach { slot ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(
                            selected = selected == slot,
                            onClick = { selected = slot },
                        )
                        Text("Preset ${slot.ordinal + 1}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selected) }) { Text("Import") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

private fun Long.formatTimestamp(): String =
    if (this <= 0) "—" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(this))
