package com.github.iscle.gladendsp.ui.feature.presets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.ReadableWidth
import com.github.iscle.gladendsp.ui.feature.overview.bandLabel

/** The four memories of the processor, and moving presets between them and files. */
@Composable
fun PresetsScreen(viewModel: PresetsViewModel, onActivate: (PresetSlot) -> Unit, onMessage: suspend (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) {
        state.message?.let {
            onMessage(it)
            viewModel.messageShown()
        }
    }

    // The picker outlives this composition when the system reclaims memory.
    var fileSlot by rememberSaveable { mutableStateOf(PresetSlot.Preset1) }
    var fileFormat by rememberSaveable { mutableStateOf(PresetFormat.Windows) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openFile(uri.toString(), fileSlot)
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.export(uri.toString(), fileSlot, fileFormat)
    }
    var copying by remember { mutableStateOf<Pair<PresetSlot, PresetSlot>?>(null) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = ReadableWidth).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isWriting) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.presets.forEach { preset ->
                PresetCard(
                    preset,
                    isActive = preset.slot == state.activeSlot,
                    isBusy = state.isWriting,
                    onActivate = { onActivate(preset.slot) },
                    onCopy = { copying = preset.slot to it },
                    onImport = {
                        fileSlot = preset.slot
                        // Neither format has a registered MIME type.
                        open.launch(arrayOf("*/*"))
                    },
                    onExport = { format ->
                        fileSlot = preset.slot
                        fileFormat = format
                        create.launch("${state.model.displayName} preset ${preset.slot.number}.${format.extension}")
                    },
                )
            }
            Hint(
                "Presets exported for Windows open in the Mosconi Gladen software, and its .628 files can be imported here.",
                Modifier.padding(horizontal = 8.dp),
            )
        }
    }

    copying?.let { (from, to) ->
        ConfirmDialog(
            title = "Overwrite preset ${to.number}?",
            text = "Everything in it is replaced by preset ${from.number}.",
            confirmLabel = "Copy",
            onConfirm = { viewModel.copy(from, to) },
            onDismiss = { copying = null },
        )
    }
    state.imported?.let { import ->
        ConfirmDialog(
            title = "Load ${import.file.name}?",
            text = buildString {
                append("It replaces everything in preset ${import.slot.number}.")
                if (import.isForAnother(state.model)) {
                    append(" It was made for the ${import.file.model?.displayName}: check levels and crossovers before you play music.")
                }
            },
            confirmLabel = "Load",
            onConfirm = viewModel::confirmImport,
            onDismiss = viewModel::cancelImport,
        )
    }
}

@Composable
private fun PresetCard(
    preset: PresetsUiState.Summary,
    isActive: Boolean,
    isBusy: Boolean,
    onActivate: () -> Unit,
    onCopy: (PresetSlot) -> Unit,
    onImport: () -> Unit,
    onExport: (PresetFormat) -> Unit,
) {
    Panel(
        title = "Preset ${preset.slot.number}",
        trailing = {
            if (isActive) {
                Text("Playing", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            } else {
                TextButton(onActivate, enabled = !isBusy) { Text("Switch to it") }
            }
            PresetMenu(preset.slot, enabled = !isBusy, onCopy, onImport, onExport)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            preset.bands.forEachIndexed { pair, (highPass, lowPass) ->
                Hint("${pair * 2 + 1}+${pair * 2 + 2}   ${bandLabel(highPass, lowPass)}")
            }
            Hint(if (preset.equalizedBands == 0) "Equalizer flat" else "${preset.equalizedBands} equalizer bands in use")
        }
    }
}

@Composable
private fun PresetMenu(
    slot: PresetSlot,
    enabled: Boolean,
    onCopy: (PresetSlot) -> Unit,
    onImport: () -> Unit,
    onExport: (PresetFormat) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun item(text: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        IconButton({ open = true }, enabled = enabled) { Icon(Icons.Rounded.MoreVert, "Options for preset ${slot.number}") }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            PresetSlot.entries.filter { it != slot }.forEach { target -> item("Copy to preset ${target.number}") { onCopy(target) } }
            HorizontalDivider()
            item("Import from file", onImport)
            item("Export for Windows (.628)") { onExport(PresetFormat.Windows) }
            item("Export for this app") { onExport(PresetFormat.App) }
        }
    }
}
