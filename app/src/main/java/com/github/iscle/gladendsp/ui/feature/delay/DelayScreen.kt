package com.github.iscle.gladendsp.ui.feature.delay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DelayScreen(
    onBack: () -> Unit,
    viewModel: DelayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDistanceSheet by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.distanceToast) {
        val toast = state.distanceToast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissDistanceToast() }
    }

    FeatureScaffold(
        title = "Time delay",
        subtitle = "Per-channel delay (units ≈ 20.83 µs each at 48 kHz)",
        onBack = onBack,
        actions = {
            LongPressHint(text = "Compute delay from the speaker distance to the listener") {
                IconButton(onClick = { showDistanceSheet = true }, enabled = state.isEditable) {
                    Icon(Icons.Default.Straighten, contentDescription = "Compute from distance")
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier
            .fillMaxSize()
            .padding(innerPadding)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!state.isEditable) {
                    NotReadyMessage()
                } else {
                    Text(
                        "Device runs at ${state.sampleRateHz / 1000} kHz · wire multiplier ×${state.sampleRateHz / 48_000}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        state.visibleChannels.forEach { ch ->
                            DelayRow(
                                channel = ch,
                                units = state.delays.unitsPerChannel[ch],
                                onChange = { viewModel.setUnits(ch, it) },
                            )
                        }
                    }
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showDistanceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDistanceSheet = false },
            sheetState = sheetState,
        ) {
            DistanceCalculatorSheet(
                visibleChannels = state.visibleChannels,
                distancesMm = state.distancesMm,
                unit = state.distanceUnit,
                computedDelays = state.computedDelays,
                isConnected = state.isConnected,
                isApplying = state.isApplyingDistances,
                onSetUnit = viewModel::setDistanceUnit,
                onSetDistance = viewModel::setDistance,
                onApply = {
                    viewModel.applyComputedDelays()
                    showDistanceSheet = false
                },
            )
        }
    }
}

@Composable
private fun NotReadyMessage() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Open Devices to connect a DSP, or pick a model to edit offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DelayRow(channel: Int, units: Int, onChange: (Int) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Channel ${channel + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(formatDelay(units), style = MaterialTheme.typography.titleMedium)
            }
            Slider(
                value = units.toFloat(),
                onValueChange = { onChange(it.toInt()) },
                valueRange = 0f..MAX_UNITS.toFloat(),
            )
        }
    }
}

/** Format a unit count as "X.XX ms · Y cm". */
private fun formatDelay(units: Int): String {
    val ms = TimeDelaySettings.unitsToMs(units)
    val cm = TimeDelaySettings.unitsToMillimetres(units) / 10.0
    return "${"%.2f".format(ms)} ms · ${"%.1f".format(cm)} cm"
}

/** 720 units ≈ 15 ms — the cap the PC source uses. */
private const val MAX_UNITS = 720
