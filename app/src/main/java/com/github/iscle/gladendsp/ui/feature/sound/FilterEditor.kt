package com.github.iscle.gladendsp.ui.feature.sound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.ui.designsystem.FrequencySlider
import com.github.iscle.gladendsp.ui.designsystem.GainSlider
import com.github.iscle.gladendsp.ui.designsystem.LogScale
import com.github.iscle.gladendsp.ui.designsystem.NumberEntry
import com.github.iscle.gladendsp.ui.designsystem.QSlider
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton
import com.github.iscle.gladendsp.ui.designsystem.ValueSlider

/** Every parameter of a single filter, showing only the ones its type has. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterEditor(
    filter: BiQuadFilter,
    accent: Color,
    onChange: (BiQuadFilter) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(filter.type.label, style = MaterialTheme.typography.headlineSmall)
                TextButton(
                    onRemove,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.filter_remove)) }
            }
            filter.alignment?.let { current ->
                AlignmentPicker(current) { onChange(filter.withAlignment(it)) }
            }
            FrequencySlider(filter.frequencyHz, { onChange(filter.copy(frequencyHz = it)) }, accent)
            if (filter.hasGain) GainSlider(filter.gainDb, { onChange(filter.copy(gainDb = it)) }, accent)
            when {
                filter.type == FilterType.Notch ->
                    BandwidthSlider(filter.bandwidthHz, { onChange(filter.withBandwidth(it)) }, accent)

                filter.isCrossover && filter.alignment != CrossoverAlignment.VariableQ -> Unit
                else -> QSlider(filter.q, { onChange(filter.copy(q = it)) }, accent)
            }
        }
    }
}

@Composable
private fun AlignmentPicker(current: CrossoverAlignment, onPick: (CrossoverAlignment) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SecondaryButton(current.label, { open = true }, icon = Icons.Rounded.UnfoldMore)
        DropdownMenu(open, onDismissRequest = { open = false }) {
            CrossoverAlignment.entries.forEach { alignment ->
                DropdownMenuItem(
                    text = { Text(alignment.label) },
                    onClick = {
                        open = false
                        onPick(alignment)
                    },
                )
            }
        }
    }
}

@Composable
private fun BandwidthSlider(bandwidthHz: Int, onChange: (Int) -> Unit, accent: Color) {
    val range = BiQuadFilter.NOTCH_BANDWIDTH_RANGE
    ValueSlider(
        label = stringResource(R.string.bandwidth),
        value = "$bandwidthHz Hz",
        position = BandwidthScale.position(bandwidthHz.toDouble()),
        onPosition = { onChange(BandwidthScale.value(it).toInt().coerceIn(range)) },
        onStep = { onChange((bandwidthHz + it).coerceIn(range)) },
        entry = NumberEntry(
            "$bandwidthHz",
            "Hz",
            stringResource(R.string.value_range, "${range.first}", "${range.last} Hz"),
        ) { onChange(it.toInt().coerceIn(range)) },
        accent = accent,
    )
}

private val BandwidthScale = BiQuadFilter.NOTCH_BANDWIDTH_RANGE.let { LogScale(it.first.toDouble(), it.last.toDouble()) }
