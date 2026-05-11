package com.github.iscle.gladendsp.ui.feature.delay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings

/**
 * Shared "Compute time-alignment from distance" sheet — used by the Delay
 * screen (bulk) and the Channel Inspector (when the user wants to set this
 * channel's delay from a measurement). The math is bulk by nature (farthest
 * speaker = 0, others get the delta) so even from the inspector the sheet
 * shows every visible channel.
 */
@Composable
fun DistanceCalculatorSheet(
    visibleChannels: List<Int>,
    distancesMm: List<Int>,
    unit: DistanceUnit,
    computedDelays: TimeDelaySettings,
    isConnected: Boolean,
    isApplying: Boolean,
    onSetUnit: (DistanceUnit) -> Unit,
    onSetDistance: (Int, String) -> Unit,
    onApply: () -> Unit,
) {
    val raw = remember { mutableStateMapOf<Int, String>() }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Compute from distance",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Measure each speaker's distance to the listening position. The farthest channel " +
                    "becomes the reference (0 ms); everything else gets enough delay to arrive in sync.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        UnitToggle(unit, onChange = onSetUnit)

        if (!isConnected) {
            Text(
                "Not connected — Apply will save locally and sync on next connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            visibleChannels.forEach { ch ->
                DistanceRow(
                    channel = ch,
                    displayValue = raw[ch] ?: formatDistance(distancesMm.getOrElse(ch) { 0 }, unit),
                    unit = unit,
                    computedDelayUnits = computedDelays.unitsPerChannel[ch],
                    onValueChange = { txt ->
                        raw[ch] = txt
                        onSetDistance(ch, txt)
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isApplying) {
                CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
            }
            Button(onClick = onApply, enabled = !isApplying) {
                Text("Apply to active preset")
            }
        }
    }
}

@Composable
private fun UnitToggle(current: DistanceUnit, onChange: (DistanceUnit) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        SegmentedButton(
            selected = current == DistanceUnit.CM,
            onClick = { onChange(DistanceUnit.CM) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        ) { Text("cm") }
        SegmentedButton(
            selected = current == DistanceUnit.IN,
            onClick = { onChange(DistanceUnit.IN) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        ) { Text("in") }
    }
}

@Composable
private fun DistanceRow(
    channel: Int,
    displayValue: String,
    unit: DistanceUnit,
    computedDelayUnits: Int,
    onValueChange: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Channel ${channel + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Δ ${"%.2f".format(TimeDelaySettings.unitsToMs(computedDelayUnits))} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = displayValue,
                onValueChange = onValueChange,
                singleLine = true,
                label = { Text(if (unit == DistanceUnit.CM) "cm" else "in") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

fun formatDistance(mm: Int, unit: DistanceUnit): String = when (unit) {
    DistanceUnit.CM -> "%.1f".format(mm / 10.0)
    DistanceUnit.IN -> "%.2f".format(mm / 25.4)
}
