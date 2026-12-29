package com.github.iscle.gladendsp.ui.feature.inputs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.NumberEntry
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.designsystem.SwitchRow
import com.github.iscle.gladendsp.ui.designsystem.TwoPane
import com.github.iscle.gladendsp.ui.designsystem.ValueSlider

/** Which input plays on which output, and which sources may take over. */
@Composable
fun InputsScreen(viewModel: InputsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isMain = state.source == MixerSource.Main
    TwoPane(
        picture = { _ ->
            Segmented(state.model.mixerSources, state.source, viewModel::selectSource, { it.label(state.model) })
            if (isMain || state.input.enabled) {
                Routing(state, viewModel::setCell)
            } else {
                Panel {
                    Text(stringResource(R.string.inputs_unused), style = MaterialTheme.typography.titleMedium)
                    Hint(stringResource(R.string.inputs_unused_text))
                }
            }
        },
        controls = {
            if (isMain) {
                Panel { Hint(stringResource(R.string.inputs_main_text)) }
            } else {
                Trigger(state, viewModel)
            }
            HoldTime(state.mixer.offDelaySteps, viewModel::setOffDelay)
        },
    )
}

@Composable
private fun MixerSource.label(model: DspModel): String = when (this) {
    MixerSource.Main -> stringResource(R.string.inputs_main)
    MixerSource.AuxA, MixerSource.AuxB -> "AUX ${auxInput(model)}"
    MixerSource.Optical -> stringResource(R.string.optical)
}

/** The last analogue pair of the processor doubles as the AUX trigger. */
private fun MixerSource.auxInput(model: DspModel): Int =
    (if (model.hasFullInputs) 5 else 3) + (ordinal - MixerSource.AuxA.ordinal)

@Composable
private fun inputLabel(input: Int): String =
    if (input == MixerSettings.INPUT_OPTICAL) stringResource(R.string.optical) else pairLabel(input)

private fun pairLabel(pair: Int): String = "${pair * 2 + 1}+${pair * 2 + 2}"

@Composable
private fun Routing(state: InputsUiState, onCell: (output: Int, input: Int, percent: Int) -> Unit) {
    var output by rememberSaveable { mutableIntStateOf(0) }
    var input by rememberSaveable { mutableIntStateOf(0) }
    val matrix = state.input.matrix
    Panel(title = stringResource(R.string.inputs_routing), trailing = { Hint(stringResource(R.string.inputs_routing_axes)) }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.width(RowLabelWidth))
                state.model.matrixInputs.forEach {
                    Text(
                        inputLabel(it),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
            state.model.outputPairs.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pairLabel(row), Modifier.width(RowLabelWidth), style = MaterialTheme.typography.titleSmall)
                    state.model.matrixInputs.forEach { column ->
                        val percent = matrix[MixerSettings.cell(row, column)]
                        Cell(
                            percent = percent,
                            description = stringResource(R.string.inputs_cell, inputLabel(column), pairLabel(row), percent),
                            isSelected = row == output && column == input,
                            onClick = {
                                output = row
                                input = column
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        val percent = matrix[MixerSettings.cell(output, input)]
        val range = MixerSettings.PERCENT_RANGE
        ValueSlider(
            label = stringResource(R.string.inputs_cell_label, inputLabel(input), pairLabel(output)),
            value = "$percent %",
            position = percent / 100f,
            onPosition = { onCell(output, input, Math.round(it * 100)) },
            onStep = { onCell(output, input, (percent + it).coerceIn(range)) },
            entry = NumberEntry("$percent", "%", stringResource(R.string.value_range, "0", "100 %")) {
                onCell(output, input, it.toInt().coerceIn(range))
            },
        )
    }
}

private val RowLabelWidth = 56.dp

@Composable
private fun Cell(percent: Int, description: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .then(if (isSelected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(percent / 100f).background(colors.primary.copy(alpha = 0.28f)))
        Text(
            if (percent == 0) "–" else "$percent",
            Modifier.align(Alignment.Center),
            style = MaterialTheme.typography.titleSmall,
            color = if (percent == 0) colors.onSurfaceVariant else colors.onSurface,
        )
    }
}

@Composable
private fun Trigger(state: InputsUiState, viewModel: InputsViewModel) {
    Panel {
        SwitchRow(
            title = stringResource(R.string.inputs_switch),
            description = if (state.source == MixerSource.Optical) {
                stringResource(R.string.inputs_switch_optical)
            } else {
                stringResource(R.string.inputs_switch_aux, state.source.auxInput(state.model))
            },
            checked = state.input.enabled,
            onCheckedChange = viewModel::setEnabled,
        )
        if (!state.input.enabled) return@Panel
        val sensitivity = InputsViewModel.sensitivityOf(state.input.threshold)
        val percent = Math.round(sensitivity * 100)
        ValueSlider(
            label = stringResource(R.string.inputs_sensitivity),
            value = "$percent %",
            position = sensitivity,
            onPosition = viewModel::setSensitivity,
            onStep = { viewModel.setSensitivity((percent + it) / 100f) },
            entry = NumberEntry("$percent", "%", stringResource(R.string.value_range, "0", "100 %")) {
                viewModel.setSensitivity((it / 100).toFloat())
            },
        )
        Hint(stringResource(R.string.inputs_sensitivity_text))
        if (state.source == MixerSource.Optical) {
            SwitchRow(
                title = stringResource(R.string.inputs_volume),
                description = stringResource(R.string.inputs_volume_text),
                checked = state.mixer.volumeAdaption,
                onCheckedChange = viewModel::setVolumeAdaption,
            )
        }
    }
}

@Composable
private fun HoldTime(steps: Int, onChange: (Int) -> Unit) {
    val range = MixerSettings.OFF_DELAY_RANGE
    val seconds = steps / 2.0
    Panel {
        ValueSlider(
            label = stringResource(R.string.inputs_hold),
            value = "${Format.decimal(seconds, 1)} s",
            position = steps / range.last.toFloat(),
            onPosition = { onChange(Math.round(it * range.last)) },
            onStep = { onChange((steps + it).coerceIn(range)) },
            entry = NumberEntry(Format.decimal(seconds, 1), "s", stringResource(R.string.value_range, "0", "30 s")) {
                onChange(Math.round(it * 2).toInt().coerceIn(range))
            },
        )
        Hint(stringResource(R.string.inputs_hold_text))
    }
}
