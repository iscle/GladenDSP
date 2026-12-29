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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.ReadableWidth
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.feature.overview.bandLabel

/** The four memories of the processor, and moving presets between them and files. */
@Composable
fun PresetsScreen(viewModel: PresetsViewModel, onActivate: (PresetSlot) -> Unit, onMessage: suspend (UiText) -> Unit) {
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
                stringResource(R.string.presets_hint),
                Modifier.padding(horizontal = 8.dp),
            )
        }
    }

    copying?.let { (from, to) ->
        ConfirmDialog(
            title = stringResource(R.string.presets_copy_title, to.number),
            text = stringResource(R.string.presets_copy_text, from.number),
            confirmLabel = stringResource(R.string.presets_copy),
            onConfirm = { viewModel.copy(from, to) },
            onDismiss = { copying = null },
        )
    }
    state.imported?.let { import ->
        ConfirmDialog(
            title = stringResource(R.string.presets_load_title, import.file.name),
            text = listOfNotNull(
                stringResource(R.string.presets_load_text, import.slot.number),
                import.file.model?.takeIf { import.isForAnother(state.model) }
                    ?.let { stringResource(R.string.presets_load_other_model, it.displayName) },
            ).joinToString(" "),
            confirmLabel = stringResource(R.string.presets_load),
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
        title = stringResource(R.string.preset, preset.slot.number),
        trailing = {
            if (isActive) {
                Text(stringResource(R.string.presets_playing), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            } else {
                TextButton(onActivate, enabled = !isBusy) { Text(stringResource(R.string.presets_switch)) }
            }
            PresetMenu(preset.slot, enabled = !isBusy, onCopy, onImport, onExport)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            preset.bands.forEachIndexed { pair, (highPass, lowPass) ->
                Hint("${pair * 2 + 1}+${pair * 2 + 2}   ${bandLabel(highPass, lowPass)}")
            }
            Hint(
                if (preset.equalizedBands == 0) {
                    stringResource(R.string.presets_flat)
                } else {
                    pluralStringResource(R.plurals.presets_bands_used, preset.equalizedBands, preset.equalizedBands)
                },
            )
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
        IconButton({ open = true }, enabled = enabled) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.presets_options, slot.number))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            PresetSlot.entries.filter { it != slot }.forEach { target ->
                item(stringResource(R.string.presets_copy_to, target.number)) { onCopy(target) }
            }
            HorizontalDivider()
            item(stringResource(R.string.presets_import), onImport)
            item(stringResource(R.string.presets_export_windows)) { onExport(PresetFormat.Windows) }
            item(stringResource(R.string.presets_export_app)) { onExport(PresetFormat.App) }
        }
    }
}
