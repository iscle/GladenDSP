package com.github.iscle.gladendsp.ui.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.CrossoverEdge
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.GraphCurve
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.ResponseGraph
import com.github.iscle.gladendsp.ui.designsystem.TwoPane
import com.github.iscle.gladendsp.ui.theme.channelColor

/** The whole system at a glance: what every output plays and how the bands meet. */
@Composable
fun OverviewScreen(viewModel: OverviewViewModel, onOpenOutput: (Int) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.outputs.isEmpty()) return
    TwoPane(
        picture = { height ->
            Panel {
                ResponseGraph(
                    frequenciesHz = state.frequenciesHz,
                    curves = state.outputs.filter { it.isShown }.map { GraphCurve(it.curve, channelColor(it.channel)) },
                    range = -36..12,
                    description = stringResource(R.string.overview_graph),
                    modifier = Modifier.fillMaxWidth().height(height),
                )
                Row(Modifier.fillMaxWidth()) {
                    state.outputs.forEach { CurveToggle(it) { viewModel.toggle(it.channel) } }
                }
            }
        },
        controls = {
            Panel(title = stringResource(R.string.overview_outputs)) {
                Column {
                    state.outputs.forEach { output ->
                        ActionRow(
                            title = "${output.channel + 1}   ${bandLabel(output.highPass, output.lowPass)}",
                            description = output.summary(state.delayUnit),
                            onClick = { onOpenOutput(output.channel) },
                            color = if (output.isMuted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            trailing = {
                                Box(Modifier.size(8.dp).background(channelColor(output.channel), CircleShape))
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun RowScope.CurveToggle(output: OverviewUiState.Output, onToggle: () -> Unit) {
    val color = channelColor(output.channel)
    val description = stringResource(R.string.overview_curve, output.channel + 1)
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 44.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(output.isShown, enabled = !output.isMuted, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = description }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "${output.channel + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = if (output.isShown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
        Box(
            Modifier.padding(top = 5.dp).size(width = 18.dp, height = 3.dp)
                .background(if (output.isShown) color else MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

/** The range between two crossover edges in words. */
@Composable
internal fun bandLabel(highPass: CrossoverEdge?, lowPass: CrossoverEdge?): String = when {
    highPass != null && lowPass != null ->
        "${Format.frequency(highPass.frequencyHz)} – ${Format.frequency(lowPass.frequencyHz)}"
    highPass != null -> stringResource(R.string.band_above, Format.frequency(highPass.frequencyHz))
    lowPass != null -> stringResource(R.string.band_below, Format.frequency(lowPass.frequencyHz))
    else -> stringResource(R.string.band_full)
}

@Composable
private fun OverviewUiState.Output.summary(unit: DelayUnit): String = listOfNotNull(
    stringResource(R.string.overview_muted).takeIf { isMuted },
    "${Format.decibels(levelDb)} dB",
    Format.delay(delayUnits, unit),
    stringResource(R.string.overview_inverted).takeIf { isInverted },
).joinToString(" · ")
