package com.github.iscle.gladendsp.ui.feature.sound

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.ui.designsystem.GraphCurve
import com.github.iscle.gladendsp.ui.designsystem.GraphHandle
import com.github.iscle.gladendsp.ui.designsystem.ResponseGraph
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.designsystem.TwoPane
import com.github.iscle.gladendsp.ui.feature.sound.SoundUiState.Tool
import com.github.iscle.gladendsp.ui.theme.channelColor

/** Crossover and equalizer of one speaker pair, or the equalizer in front of all of them. */
@Composable
fun SoundScreen(viewModel: SoundViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editedSlot by remember(state.pair, state.side) { mutableStateOf<Int?>(null) }
    var askingWhichSide by remember { mutableStateOf(false) }
    if (state.bands.isEmpty()) return

    val accent = if (state.isInput) MaterialTheme.colorScheme.primary else channelColor(state.pair * 2 + (state.side ?: 0))
    TwoPane(
        picture = { height ->
            TargetPicker(
                state,
                onPair = viewModel::selectPair,
                onTool = viewModel::selectTool,
                onSide = { side ->
                    if (side == null && state.sidesDiffer) askingWhichSide = true else viewModel.selectSide(side)
                },
            )
            SoundGraph(state, accent, viewModel, Modifier.fillMaxWidth().height(height), onFilter = { editedSlot = it })
        },
        controls = {
            when (state.tool) {
                Tool.Crossover -> CrossoverControls(state, accent, viewModel, onEdit = { editedSlot = it })
                Tool.Equalizer -> EqualizerControls(state, accent, viewModel)
            }
        },
    )

    editedSlot?.let { slot ->
        val filter = state.filters.getOrNull(slot)?.takeIf { it.enabled }
        if (filter != null) {
            FilterEditor(
                filter,
                accent,
                onChange = { viewModel.setFilter(slot, it) },
                onRemove = {
                    editedSlot = null
                    viewModel.removeFilter(slot)
                },
                onDismiss = { editedSlot = null },
            )
        }
    }
    if (askingWhichSide) {
        WhichSideDialog(state.pair, viewModel::copySide) { askingWhichSide = false }
    }
}

@Composable
private fun TargetPicker(
    state: SoundUiState,
    onPair: (Int) -> Unit,
    onTool: (Tool) -> Unit,
    onSide: (Int?) -> Unit,
) {
    val colors = state.model.outputPairs.map { channelColor(it * 2) }
    Segmented(
        options = state.model.eqPairs,
        selected = state.pair,
        onSelect = onPair,
        label = { if (it == ChannelLayout.INPUT_EQ_PAIR) stringResource(R.string.sound_input) else "${it * 2 + 1}+${it * 2 + 2}" },
        color = { colors.getOrNull(it) },
    )
    if (state.isInput) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Segmented(
            options = Tool.entries,
            selected = state.tool,
            onSelect = onTool,
            label = {
                when (it) {
                    Tool.Crossover -> stringResource(R.string.sound_crossover)
                    Tool.Equalizer -> stringResource(R.string.sound_equalizer)
                }
            },
            modifier = Modifier.weight(1.4f),
        )
        Segmented(
            options = listOf(null, 0, 1),
            selected = state.side,
            onSelect = onSide,
            label = { if (it == null) stringResource(R.string.sound_both) else "${state.pair * 2 + 1 + it}" },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SoundGraph(state: SoundUiState, accent: Color, viewModel: SoundViewModel, modifier: Modifier, onFilter: (Int) -> Unit) {
    val isCrossover = state.tool == Tool.Crossover
    val neighbours = state.neighbours.map { (pair, curve) -> GraphCurve(curve, channelColor(pair * 2), faint = true) }
    ResponseGraph(
        frequenciesHz = state.frequenciesHz,
        curves = neighbours + GraphCurve(state.curve, accent, filled = true),
        range = if (isCrossover) -36..12 else -15..15,
        description = stringResource(
            if (isCrossover) R.string.sound_crossover_graph else R.string.sound_equalizer_graph,
        ),
        modifier = modifier,
        handles = if (isCrossover) crossoverHandles(state, accent) else bandHandles(state, accent),
        onSelect = { id ->
            when {
                !isCrossover -> viewModel.selectBand(id)
                id >= 0 -> onFilter(id)
            }
        },
        onDrag = { id, frequency, decibels ->
            when {
                !isCrossover -> viewModel.setBand(id) { it.copy(frequencyHz = frequency, gainDb = decibels.toHalfDecibels()) }
                id == HIGH_PASS_HANDLE -> viewModel.setEdgeFrequency(FilterType.HighPass, frequency)
                id == LOW_PASS_HANDLE -> viewModel.setEdgeFrequency(FilterType.LowPass, frequency)
                else -> state.filters.getOrNull(id)?.let { filter ->
                    val gain = if (filter.hasGain) decibels.toHalfDecibels() else filter.gainDb
                    viewModel.setFilter(id, filter.copy(frequencyHz = frequency, gainDb = gain))
                }
            }
        },
    )
}

private const val HIGH_PASS_HANDLE = -1
private const val LOW_PASS_HANDLE = -2

private fun crossoverHandles(state: SoundUiState, accent: Color): List<GraphHandle> = buildList {
    state.highPass.current?.let { add(GraphHandle(HIGH_PASS_HANDLE, it.frequencyHz, 0f, accent, selected = true)) }
    state.lowPass.current?.let { add(GraphHandle(LOW_PASS_HANDLE, it.frequencyHz, 0f, accent, selected = true)) }
    state.filters.forEachIndexed { slot, filter ->
        if (filter.enabled && !filter.isCrossover) {
            add(GraphHandle(slot, filter.frequencyHz, if (filter.hasGain) filter.gainDb else 0f, accent, selected = false))
        }
    }
}

private fun bandHandles(state: SoundUiState, accent: Color): List<GraphHandle> =
    state.bands.mapIndexedNotNull { i, band ->
        val selected = i == state.selectedBand
        // Thirty untouched dots would bury the curve.
        if (!selected && band.gainDb == 0f) null
        else GraphHandle(i, band.frequencyHz, band.gainDb, accent, selected)
    }

internal val BiQuadFilter.hasGain: Boolean get() = isShelf || type == FilterType.EQ

internal fun Float.toHalfDecibels(): Float = Math.round(this * 2) / 2f

@Composable
private fun WhichSideDialog(pair: Int, onCopy: (Int) -> Unit, onDismiss: () -> Unit) {
    val first = pair * 2 + 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sound_sides_title, first, first + 1)) },
        text = { Text(stringResource(R.string.sound_sides_text)) },
        confirmButton = {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.End, Alignment.CenterVertically) {
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
                for (side in 0..1) {
                    TextButton({
                        onDismiss()
                        onCopy(side)
                    }) { Text(stringResource(R.string.output, first + side)) }
                }
            }
        },
    )
}
