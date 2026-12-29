package com.github.iscle.gladendsp.ui.feature.sound

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.EqRange
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.Fader
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.FrequencySlider
import com.github.iscle.gladendsp.ui.designsystem.GainSlider
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.QSlider
import com.github.iscle.gladendsp.ui.designsystem.TogglePill

@Composable
fun EqualizerControls(state: SoundUiState, accent: Color, viewModel: SoundViewModel) {
    Panel(
        title = stringResource(R.string.eq_bands, state.bands.size),
        trailing = {
            val anyOn = state.bands.any { it.enabled }
            TogglePill(stringResource(if (anyOn) R.string.on else R.string.eq_bypassed), anyOn, viewModel::setAllBandsEnabled)
            ResetMenu(state, viewModel::resetBands)
        },
    ) {
        BandFaders(state, accent, viewModel)
    }
    val band = state.band ?: return
    val index = state.selectedBand
    Panel(
        title = stringResource(R.string.eq_band, index + 1),
        trailing = {
            TogglePill(
                stringResource(if (band.enabled) R.string.on else R.string.off),
                band.enabled,
                { on -> viewModel.setBand(index) { it.copy(enabled = on) } },
            )
        },
    ) {
        GainSlider(band.gainDb, { gain -> viewModel.setBand(index) { it.copy(gainDb = gain) } }, accent)
        FrequencySlider(band.frequencyHz, { hz -> viewModel.setBand(index) { it.copy(frequencyHz = hz) } }, accent)
        QSlider(band.q, { q -> viewModel.setBand(index) { it.copy(q = q) } }, accent)
    }
}

@Composable
private fun BandFaders(state: SoundUiState, accent: Color, viewModel: SoundViewModel) {
    val list = rememberLazyListState()
    LaunchedEffect(state.pair, state.selectedBand) {
        // Follow a band picked on the graph, but leave the row alone when it is in view.
        val visible = list.layoutInfo.visibleItemsInfo.map { it.index }
        if (state.selectedBand !in visible) list.animateScrollToItem((state.selectedBand - 2).coerceAtLeast(0))
    }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(state.bands) { index, band ->
            BandFader(
                band,
                accent,
                isSelected = index == state.selectedBand,
                onSelect = { viewModel.selectBand(index) },
                onGain = { gain -> viewModel.setBand(index) { it.copy(gainDb = gain) } },
            )
        }
    }
}

@Composable
private fun BandFader(band: EqBand, accent: Color, isSelected: Boolean, onSelect: () -> Unit, onGain: (Float) -> Unit) {
    val range = BiQuadFilter.GAIN_RANGE
    val span = range.endInclusive - range.start
    Column(
        Modifier
            .width(44.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val value = Format.decibels(band.gainDb.toDouble())
        Text(value, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Fader(
            position = (band.gainDb - range.start) / span,
            onPosition = { onGain((range.start + it * span).toHalfDecibels()) },
            label = stringResource(R.string.eq_gain_at, Format.frequency(band.frequencyHz)),
            value = "$value dB",
            color = accent,
            detent = 0.5f,
            highlighted = isSelected,
            dimmed = !band.enabled,
            onTouched = onSelect,
            modifier = Modifier.width(44.dp).height(150.dp),
        )
        Text(
            Format.shortFrequency(band.frequencyHz),
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ResetMenu(state: SoundUiState, onReset: (EqRange) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<EqRange?>(null) }
    // The large equalizers cover the whole range already.
    val ranges = EqRange.entries.distinctBy { it.frequencies(state.pair) }.takeUnless { state.isInput } ?: listOf(EqRange.Fullrange)
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.eq_reset_menu)) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            ranges.forEach { range ->
                DropdownMenuItem(
                    text = { Text(stringResource(if (ranges.size == 1) R.string.eq_reset_flat else range.resetLabel)) },
                    onClick = {
                        open = false
                        confirming = range
                    },
                )
            }
        }
    }
    confirming?.let { range ->
        ConfirmDialog(
            title = stringResource(R.string.eq_reset_title),
            text = stringResource(R.string.eq_reset_text, state.bands.size),
            confirmLabel = stringResource(R.string.reset),
            destructive = true,
            onConfirm = { onReset(range) },
            onDismiss = { confirming = null },
        )
    }
}

@get:StringRes
private val EqRange.resetLabel: Int
    get() = when (this) {
        EqRange.Fullrange -> R.string.eq_reset_fullrange
        EqRange.Woofer -> R.string.eq_reset_woofer
        EqRange.Midrange -> R.string.eq_reset_midrange
        EqRange.Tweeter -> R.string.eq_reset_tweeter
    }
