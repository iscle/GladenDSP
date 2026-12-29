package com.github.iscle.gladendsp.ui.feature.sound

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
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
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
    EdgePanel("High-pass", "Keeps the lows away from this speaker", state.highPass, accent, viewModel)
    EdgePanel("Low-pass", "Keeps the highs away from this speaker", state.lowPass, accent, viewModel)
    FilterList(state, viewModel, onEdit)
    Templates(state.model, viewModel::applyTemplate)
}

@Composable
private fun EdgePanel(
    title: String,
    purpose: String,
    edge: SoundUiState.Edge,
    accent: Color,
    viewModel: SoundViewModel,
) {
    Panel(title = title, trailing = { SlopePicker(edge) { viewModel.setSlope(edge.type, it) } }) {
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
                edge.current == null -> "Off"
                else -> edge.current.slope?.label ?: "Custom"
            },
            icon = Icons.Rounded.UnfoldMore,
            onClick = { open = true },
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            (listOf(null) + CrossoverSlope.entries).forEach { slope ->
                DropdownMenuItem(
                    text = { Text(slope?.label ?: "Off") },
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
        title = "Filters",
        trailing = { Hint("${used.size} of ${state.filters.size} used") },
    ) {
        Column {
            used.forEach { (slot, filter) ->
                ActionRow(
                    title = filter.type.label,
                    description = filter.summary,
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
                SecondaryButton("Add filter", { open = true }, icon = Icons.Rounded.Add)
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
    get() = when (this) {
        FilterType.HighPass -> "High-pass"
        FilterType.LowPass -> "Low-pass"
        FilterType.BandPass -> "Band-pass"
        FilterType.Notch -> "Notch"
        FilterType.HighShelf -> "High shelf"
        FilterType.LowShelf -> "Low shelf"
        FilterType.EQ -> "Parametric EQ"
    }

private val BiQuadFilter.summary: String
    get() = listOfNotNull(
        Format.frequency(frequencyHz),
        alignment?.label,
        "${Format.decibels(gainDb.toDouble())} dB".takeIf { hasGain },
        "$bandwidthHz Hz wide".takeIf { type == FilterType.Notch },
    ).joinToString(" · ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Templates(model: DspModel, onApply: (CrossoverTemplate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<CrossoverTemplate?>(null) }
    SecondaryButton(
        "Start from a speaker setup",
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
                Text("Speaker setup", style = MaterialTheme.typography.headlineSmall)
                Hint("Sets the crossovers of all outputs to a common starting point.")
                CrossoverTemplate.availableOn(model).forEach { template ->
                    ActionRow(
                        title = template.displayName,
                        description = template.description,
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
            title = template.displayName,
            text = "This replaces the crossover filters of every output in this preset. Levels, delays and the " +
                "equalizer stay. Turn the volume down first and check that your wiring matches:\n\n${template.description}",
            confirmLabel = "Apply",
            onConfirm = { onApply(template) },
            onDismiss = { confirming = null },
        )
    }
}
