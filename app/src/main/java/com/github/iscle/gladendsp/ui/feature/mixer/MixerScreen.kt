package com.github.iscle.gladendsp.ui.feature.mixer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint

/**
 * The Mosconi mixer exposes four logical inputs. The wire layout is the same
 * for all four (port 1..4 → 16-byte routing matrix), but the UX in the PC
 * app is per-input: the first input is the main pre-amp matrix, the last
 * carries the optical input's volume-adaption toggle, and aux 5/6 carry the
 * physical aux RCA pairs on models that have them.
 */
private enum class MixerInputKind(val index: Int, val label: String) {
    Main(0, "Main"),
    Aux5(1, "Aux 5"),
    Aux6(2, "Aux 6"),
    Optical(3, "Optical"),
}

private val MIXER_INPUTS = MixerInputKind.entries.sortedBy { it.index }

@Composable
fun MixerScreen(
    onBack: () -> Unit,
    viewModel: MixerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Mixer",
        subtitle = "Main · Aux 5 · Aux 6 · Optical routing matrix",
        onBack = onBack,
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                !state.isEditable -> NotReadyMessage("Connect a DSP or pick a model to edit offline.")
                else -> MixerContent(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NotReadyMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MixerContent(state: MixerUiState, viewModel: MixerViewModel) {
    val selectedKind = MIXER_INPUTS.firstOrNull { it.index == state.selectedInput }
        ?: MixerInputKind.Main
    val input = state.mixer.inputs[selectedKind.index]

    // The whole screen is a single vertical scroller so that small handsets
    // (and landscape) never clip the matrix. Padding is applied here rather
    // than on the Scaffold's inner Box so the scroll bar sits flush with the
    // screen edge.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InputChipRow(
            selected = selectedKind,
            onSelect = { viewModel.selectInput(it.index) },
        )

        InputControlsCard(
            kind = selectedKind,
            input = input,
            volumeAdaption = state.mixer.volumeAdaption,
            onSetEnabled = { viewModel.setInputEnabled(selectedKind.index, it) },
            onSetThreshold = { viewModel.setInputThreshold(selectedKind.index, it) },
            onSetVolumeAdaption = viewModel::setVolumeAdaption,
        )

        Text(
            "Routing matrix",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        // 16 cells = 4 rows × 4 columns. Rendered as regular Rows of weighted
        // cells (no LazyVerticalGrid) so the matrix participates in the outer
        // scroller and stretches/shrinks to the screen width.
        MatrixGrid(
            values = input.matrix,
            onChange = { cell, value -> viewModel.setMatrixCell(selectedKind.index, cell, value) },
        )

        // Tail spacer so the last row clears system bars on edge-to-edge
        // layouts. The Scaffold-supplied insets only cover the top.
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun InputChipRow(
    selected: MixerInputKind,
    onSelect: (MixerInputKind) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScrollableIfNeeded(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MIXER_INPUTS.forEach { kind ->
            FilterChip(
                selected = kind == selected,
                onClick = { onSelect(kind) },
                label = { Text(kind.label) },
            )
        }
    }
}

/**
 * Lets the chip strip scroll sideways when the row is genuinely wider than
 * the screen (e.g. on a 320 dp phone in portrait the four chips can overflow
 * once the chip text grows with system font scaling).
 */
@Composable
private fun Modifier.horizontalScrollableIfNeeded(): Modifier =
    this.then(
        Modifier.horizontalScroll(rememberScrollState()),
    )

@Composable
private fun InputControlsCard(
    kind: MixerInputKind,
    input: MixerSettings.MixerInput,
    volumeAdaption: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSetVolumeAdaption: (Boolean) -> Unit,
) {
    // PC source quirks:
    //   - SingleMixer._index == 0 (Main) hides the threshold UI entirely.
    //   - SingleMixer._index == 3 (Optical) is the only place the
    //     "adapt volume" toggle appears.
    val showThreshold = kind != MixerInputKind.Main
    val showVolumeAdaption = kind == MixerInputKind.Optical

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${kind.label} active",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = input.enabled,
                    onCheckedChange = onSetEnabled,
                )
            }

            if (showThreshold) {
                Text(
                    "Threshold: ${input.threshold}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = input.threshold.toFloat(),
                    onValueChange = { onSetThreshold(it.toInt()) },
                    valueRange = 0f..255f,
                    enabled = input.enabled,
                )
            }

            if (showVolumeAdaption) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Volume adaption",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    LongPressHint(
                        text = "Compensate per-channel gain automatically as the " +
                                "head-unit volume changes",
                    ) {
                        Switch(
                            checked = volumeAdaption,
                            onCheckedChange = onSetVolumeAdaption,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixGrid(values: IntArray, onChange: (Int, Int) -> Unit) {
    val rows = 4
    val cols = 4
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (col in 0 until cols) {
                    val cell = row * cols + col
                    MatrixCell(
                        value = values[cell],
                        onChange = { onChange(cell, it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MatrixCell(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(value.toString(), style = MaterialTheme.typography.titleSmall)
            Slider(
                value = (value + 128).toFloat(),
                onValueChange = { onChange(it.toInt() - 128) },
                valueRange = 0f..255f,
            )
        }
    }
}
