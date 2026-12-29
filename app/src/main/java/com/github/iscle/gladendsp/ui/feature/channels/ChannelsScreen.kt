package com.github.iscle.gladendsp.ui.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.ui.designsystem.Fader
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.NumberEntry
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.designsystem.TogglePill
import com.github.iscle.gladendsp.ui.designsystem.TwoPane
import com.github.iscle.gladendsp.ui.designsystem.ValueSlider
import com.github.iscle.gladendsp.ui.designsystem.symbol
import com.github.iscle.gladendsp.ui.theme.channelColor

/** Level, polarity and delay of every output, laid out like a mixing desk. */
@Composable
fun ChannelsScreen(viewModel: ChannelsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channel = state.selectedChannel ?: return
    var aligning by remember { mutableStateOf(false) }

    TwoPane(
        picture = { height ->
            Panel {
                Row(Modifier.fillMaxWidth()) {
                    state.channels.forEach { ChannelStrip(it, state, height, viewModel) }
                }
            }
        },
        controls = {
            ChannelPanel(channel, state, viewModel)
            LinkPanel(state, viewModel::toggleLink)
            SecondaryButton(
                stringResource(R.string.channels_align),
                { aligning = true },
                Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Straighten,
            )
        },
    )
    if (aligning) {
        AlignmentSheet(state.model, state.delayUnit, viewModel::alignTo) { aligning = false }
    }
}

@Composable
private fun RowScope.ChannelStrip(
    channel: ChannelsUiState.Channel,
    state: ChannelsUiState,
    faderHeight: Dp,
    viewModel: ChannelsViewModel,
) {
    val isSelected = channel.index == state.selected
    val color = channelColor(channel.index)
    val level = "${Format.decibels(channel.levelDb)} dB"
    Column(
        Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.small)
            .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(Format.decibels(channel.levelDb), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
        Fader(
            position = LevelScale.position(channel.rawLevel),
            onPosition = { viewModel.setLevel(channel.index, LevelScale.raw(it)) },
            label = stringResource(R.string.channels_level_of, channel.index + 1),
            value = level,
            color = color,
            highlighted = isSelected,
            dimmed = channel.isMuted,
            onTouched = { viewModel.select(channel.index) },
            modifier = Modifier.fillMaxWidth().height(faderHeight),
        )
        MuteButton(channel) { viewModel.setMuted(channel.index, !channel.isMuted) }
        Row(
            Modifier.clickable(role = Role.Tab) { viewModel.select(channel.index) }.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(7.dp).background(color, CircleShape))
            Text("${channel.index + 1}", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun MuteButton(channel: ChannelsUiState.Channel, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(
        if (channel.isMuted) R.string.channels_unmute_output else R.string.channels_mute_output,
        channel.index + 1,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(horizontal = 3.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(if (channel.isMuted) colors.error else colors.surfaceContainerHighest)
            .clickable(role = Role.Switch, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "M",
            style = MaterialTheme.typography.labelLarge,
            color = if (channel.isMuted) colors.onError else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChannelPanel(channel: ChannelsUiState.Channel, state: ChannelsUiState, viewModel: ChannelsViewModel) {
    val color = channelColor(channel.index)
    Panel(
        title = stringResource(R.string.output, channel.index + 1),
        trailing = {
            TogglePill(
                stringResource(R.string.channels_mute),
                channel.isMuted,
                { viewModel.setMuted(channel.index, it) },
                accent = MaterialTheme.colorScheme.error,
            )
            TogglePill(
                stringResource(R.string.channels_invert),
                channel.isInverted,
                { viewModel.setInverted(channel.index, it) },
                accent = color,
            )
        },
    ) {
        LevelSlider(channel, state.model, color) { viewModel.setLevel(channel.index, it) }
        DelaySlider(channel.delayUnits, state.delayUnit, color) { viewModel.setDelay(channel.index, it) }
        Segmented(DelayUnit.entries, state.delayUnit, viewModel::setDelayUnit, { it.symbol })
    }
}

@Composable
private fun LevelSlider(channel: ChannelsUiState.Channel, model: DspModel, color: Color, onChange: (Int) -> Unit) {
    val range = LevelSettings.RAW_RANGE
    ValueSlider(
        label = stringResource(R.string.level),
        value = "${Format.decibels(channel.levelDb)} dB",
        position = LevelScale.position(channel.rawLevel),
        onPosition = { onChange(LevelScale.raw(it)) },
        // Louder means less attenuation.
        onStep = { onChange((channel.rawLevel - it).coerceIn(range)) },
        entry = NumberEntry(
            current = Format.decimal(channel.levelDb, 1),
            unit = "dB",
            hint = stringResource(
                R.string.value_range,
                Format.decibels(model.levelDb(range.last), 0),
                "${Format.decibels(model.levelDb(range.first), 0)} dB",
            ),
            signed = true,
        ) { onChange(model.levelRaw(it)) },
        accent = color,
    )
}

@Composable
private fun DelaySlider(units: Int, unit: DelayUnit, color: Color, onChange: (Int) -> Unit) {
    val range = TimeDelaySettings.UNIT_RANGE
    val span = (range.last - range.first).toFloat()
    val value = Format.delay(units, unit)
    ValueSlider(
        label = stringResource(R.string.delay),
        value = value,
        position = (units - range.first) / span,
        onPosition = { onChange(range.first + Math.round(it * span)) },
        onStep = { onChange((units + it).coerceIn(range)) },
        entry = NumberEntry(
            current = value.substringBefore(' '),
            unit = unit.symbol,
            hint = stringResource(R.string.value_up_to, Format.delay(range.last, unit)),
        ) { onChange(Format.delayUnits(it, unit)) },
        accent = color,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkPanel(state: ChannelsUiState, onToggle: (Int) -> Unit) {
    Panel(title = stringResource(R.string.channels_link)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.channels.forEach { channel ->
                val description = stringResource(R.string.channels_link_output, channel.index + 1)
                TogglePill(
                    "${channel.index + 1}",
                    channel.index in state.linked,
                    { onToggle(channel.index) },
                    Modifier.semantics { contentDescription = description },
                    accent = channelColor(channel.index),
                    dot = channelColor(channel.index),
                )
            }
        }
        Hint(stringResource(R.string.channels_link_text))
    }
}
