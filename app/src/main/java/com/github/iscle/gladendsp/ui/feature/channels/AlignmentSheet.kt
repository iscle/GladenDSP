package com.github.iscle.gladendsp.ui.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.PrimaryButton
import com.github.iscle.gladendsp.ui.theme.channelColor

/** Works out the delays from a tape measure. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlignmentSheet(model: DspModel, delayUnit: DelayUnit, onApply: (List<Double?>) -> Unit, onDismiss: () -> Unit) {
    val isInches = delayUnit == DelayUnit.Inches
    val distances = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(*Array(model.outputChannels) { "" }) }
    val parsed = distances.map { text -> Format.parse(text)?.takeIf { it >= 0 } }
    val isValid = distances.zip(parsed).all { (text, value) -> text.isBlank() || value != null }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Align by distance", style = MaterialTheme.typography.headlineSmall)
            Hint(
                "Measure from your head to each speaker. Closer speakers wait for the farthest one, so that all of " +
                    "them arrive together. Outputs you leave empty keep their delay.",
            )
            model.outputs.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { channel ->
                        OutlinedTextField(
                            value = distances[channel],
                            onValueChange = { distances[channel] = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("Output ${channel + 1}") },
                            leadingIcon = { Box(Modifier.size(8.dp).background(channelColor(channel), CircleShape), Alignment.Center) {} },
                            suffix = { Text(if (isInches) "in" else "cm") },
                            isError = distances[channel].isNotBlank() && parsed[channel] == null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        )
                    }
                }
            }
            PrimaryButton(
                "Set delays",
                {
                    onApply(parsed.map { it?.times(if (isInches) TimeDelaySettings.CM_PER_INCH else 1.0) })
                    onDismiss()
                },
                enabled = isValid && parsed.count { it != null } >= 2,
            )
        }
    }
}
