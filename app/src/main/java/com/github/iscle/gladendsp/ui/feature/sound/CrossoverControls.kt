package com.github.iscle.gladendsp.ui.feature.sound

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.FrequencySlider
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton

@Composable
fun CrossoverControls(state: SoundUiState, accent: Color, viewModel: SoundViewModel, onEdit: (Int) -> Unit) {
    EdgePanel(stringResource(R.string.crossover_high_pass_text), state.highPass, accent, viewModel)
    EdgePanel(stringResource(R.string.crossover_low_pass_text), state.lowPass, accent, viewModel)
    FilterList(state, viewModel, onEdit)
    Templates(state.model, viewModel::applyTemplate)
}

@Composable
private fun EdgePanel(
    purpose: String,
    edge: SoundUiState.Edge,
    accent: Color,
    viewModel: SoundViewModel,
) {
    Panel(title = edge.type.label, trailing = { SlopePicker(edge) { viewModel.setSlope(edge.type, it) } }) {
        val current = edge.current
        if (current == null) {
            Hint(purpose)
        } else {
            FrequencySlider(current.frequencyHz, { viewModel.setEdgeFrequency(edge.type, it) }, accent)
        }
    }
}

@Composable
private fun SlopePicker(edge: SoundUiState.Edge, onPick: (CrossoverSlope?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SecondaryButton(
            text = when {
                edge.current == null -> stringResource(R.string.off)
                else -> edge.current.slope?.label ?: stringResource(R.string.crossover_custom)
            },
            icon = Icons.Rounded.UnfoldMore,
            onClick = { open = true },
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            (listOf(null) + CrossoverSlope.entries).forEach { slope ->
                DropdownMenuItem(
                    text = { Text(slope?.label ?: stringResource(R.string.off)) },
                    // A steep slope takes two filters, which may not be free.
                    enabled = slope == null || slope in edge.slopes,
                    onClick = {
                        open = false
                        onPick(slope)
                    },
                )
            }
        }
    }
}

/** The filters behind the two slopes, plus any extra ones. */
@Composable
private fun FilterList(state: SoundUiState, viewModel: SoundViewModel, onEdit: (Int) -> Unit) {
    val used = state.filters.withIndex().filter { it.value.enabled }
    Panel(
        title = stringResource(R.string.crossover_filters),
        trailing = { Hint(stringResource(R.string.crossover_filters_used, used.size, state.filters.size)) },
    ) {
        Column {
            used.forEach { (slot, filter) ->
                ActionRow(
                    title = filter.type.label,
                    description = filter.summary(),
                    onClick = { onEdit(slot) },
                    trailing = {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
        if (state.hasFreeFilter) {
            var open by remember { mutableStateOf(false) }
            Box {
                SecondaryButton(stringResource(R.string.crossover_add_filter), { open = true }, icon = Icons.Rounded.Add)
                DropdownMenu(open, onDismissRequest = { open = false }) {
                    FilterType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type.label) },
                            onClick = {
                                open = false
                                val slot = state.filters.indexOfFirst { !it.enabled }
                                viewModel.setFilter(slot, BiQuadFilter.of(type))
                                onEdit(slot)
                            },
                        )
                    }
                }
            }
        }
    }
}

internal val FilterType.label: String
    @Composable get() = stringResource(
        when (this) {
            FilterType.HighPass -> R.string.filter_high_pass
            FilterType.LowPass -> R.string.filter_low_pass
            FilterType.BandPass -> R.string.filter_band_pass
            FilterType.Notch -> R.string.filter_notch
            FilterType.HighShelf -> R.string.filter_high_shelf
            FilterType.LowShelf -> R.string.filter_low_shelf
            FilterType.EQ -> R.string.filter_eq
        },
    )

internal val CrossoverAlignment.label: String
    @Composable get() = when (this) {
        CrossoverAlignment.LinkwitzRiley12 -> "Linkwitz-Riley 12 dB"
        CrossoverAlignment.Bessel12 -> "Bessel 12 dB"
        CrossoverAlignment.Butterworth6 -> "Butterworth 6 dB"
        CrossoverAlignment.Butterworth12 -> "Butterworth 12 dB"
        CrossoverAlignment.Chebyshev12 -> "Chebyshev 12 dB"
        CrossoverAlignment.VariableQ -> stringResource(R.string.filter_variable_q)
    }

@Composable
private fun BiQuadFilter.summary(): String = listOfNotNull(
    Format.frequency(frequencyHz),
    alignment?.label,
    "${Format.decibels(gainDb.toDouble())} dB".takeIf { hasGain },
    if (type == FilterType.Notch) stringResource(R.string.filter_bandwidth, bandwidthHz) else null,
).joinToString(" · ")

@get:StringRes
private val CrossoverTemplate.title: Int
    get() = when (this) {
        CrossoverTemplate.TwoWaySub -> R.string.template_two_way
        CrossoverTemplate.ThreeWaySub -> R.string.template_three_way
        CrossoverTemplate.FrontRearSub -> R.string.template_front_rear
        CrossoverTemplate.Clear -> R.string.template_clear
    }

@get:StringRes
private val CrossoverTemplate.description: Int
    get() = when (this) {
        CrossoverTemplate.TwoWaySub -> R.string.template_two_way_text
        CrossoverTemplate.ThreeWaySub -> R.string.template_three_way_text
        CrossoverTemplate.FrontRearSub -> R.string.template_front_rear_text
        CrossoverTemplate.Clear -> R.string.template_clear_text
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Templates(model: DspModel, onApply: (CrossoverTemplate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<CrossoverTemplate?>(null) }
    SecondaryButton(
        stringResource(R.string.template_start),
        { open = true },
        Modifier.fillMaxWidth(),
        icon = Icons.Rounded.AutoAwesome,
    )
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            Column(
                Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.template_title), style = MaterialTheme.typography.headlineSmall)
                Hint(stringResource(R.string.template_text))
                CrossoverTemplate.availableOn(model).forEach { template ->
                    ActionRow(
                        title = stringResource(template.title),
                        description = stringResource(template.description),
                        onClick = {
                            open = false
                            confirming = template
                        },
                    )
                }
            }
        }
    }
    confirming?.let { template ->
        ConfirmDialog(
            title = stringResource(template.title),
            text = stringResource(R.string.template_confirm, stringResource(template.description)),
            confirmLabel = stringResource(R.string.template_apply),
            onConfirm = { onApply(template) },
            onDismiss = { confirming = null },
        )
    }
}
