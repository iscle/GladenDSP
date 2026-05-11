package com.github.iscle.gladendsp.ui.feature.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun EqScreen(
    onBack: () -> Unit,
    viewModel: EqViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = rememberListDetailPaneScaffoldNavigator<Int>()
    val scope = rememberCoroutineScope()

    FeatureScaffold(
        title = "Parametric EQ",
        subtitle = "Per-pair band counts: 30 / 25 / 9 / 9",
        onBack = onBack,
    ) { innerPadding ->
        Box(Modifier
            .fillMaxSize()
            .padding(innerPadding)) {
            if (!state.isEditable) {
                NotReadyMessage()
            } else {
                NavigableListDetailPaneScaffold(
                    navigator = navigator,
                    listPane = {
                        AnimatedPane {
                            EqList(
                                state = state,
                                onSelectPair = viewModel::selectPair,
                                onSelectChannel = viewModel::selectChannel,
                                onSelectBand = { idx ->
                                    scope.launch {
                                        navigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            contentKey = idx
                                        )
                                    }
                                },
                                selected = navigator.currentDestination?.contentKey,
                            )
                        }
                    },
                    detailPane = {
                        AnimatedPane {
                            val idx = navigator.currentDestination?.contentKey
                            if (idx != null && idx in state.bandsList.indices) {
                                EqDetail(
                                    index = idx,
                                    band = state.bandsList[idx],
                                    onChange = { viewModel.updateBand(idx, it) },
                                    onBack = { scope.launch { navigator.navigateBack() } },
                                    showBack = navigator.scaffoldValue.secondary != PaneAdaptedValue.Expanded,
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Pick a band", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun NotReadyMessage() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Connect a DSP or pick a model to edit offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EqList(
    state: EqUiState,
    onSelectPair: (Int) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onSelectBand: (Int) -> Unit,
    selected: Int?,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until Preset.EqBank.PAIR_COUNT).forEach { pair ->
                val label = if (pair < 4) "Pair ${pair + 1}" else "Input"
                FilterChip(
                    selected = pair == state.selectedPair,
                    onClick = { onSelectPair(pair) },
                    label = { Text(label) },
                )
            }
        }
        if (state.selectedPair < 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1).forEach { channel ->
                    FilterChip(
                        selected = channel == state.selectedChannel,
                        onClick = { onSelectChannel(channel) },
                        label = { Text(if (channel == 0) "Ch A" else "Ch B") },
                    )
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(state.bandsList) { index, band ->
                EqBandListRow(
                    index = index,
                    band = band,
                    selected = selected == index,
                    onClick = { onSelectBand(index) },
                )
            }
        }
    }
}

@Composable
private fun EqBandListRow(index: Int, band: EqBand, selected: Boolean, onClick: () -> Unit) {
    val container =
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Band ${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (!band.enabled) "disabled"
                    else "${band.frequencyHz} Hz • Q ${"%.2f".format(band.q)} • ${"%.1f".format(band.gainDb)} dB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EqDetail(
    index: Int,
    band: EqBand,
    onChange: (EqBand) -> Unit,
    onBack: () -> Unit,
    showBack: Boolean,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showBack) OutlinedButton(onClick = onBack) { Text("Back") }
            Text(
                "Band ${index + 1}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = band.enabled, onCheckedChange = { onChange(band.copy(enabled = it)) })
        }

        LabeledSlider(
            label = "Frequency",
            valueLabel = "${band.frequencyHz} Hz",
            value = band.frequencyHz.toFloat(),
            valueRange = 20f..20_000f,
            onValueChange = { onChange(band.copy(frequencyHz = it.toInt())) },
        )
        LabeledSlider(
            label = "Q",
            valueLabel = "%.2f".format(band.q),
            value = band.q.toFloat(),
            valueRange = 0.1f..10f,
            onValueChange = { onChange(band.copy(q = it.toDouble())) },
        )
        LabeledSlider(
            label = "Gain",
            valueLabel = "${"%.1f".format(band.gainDb)} dB",
            value = band.gainDb,
            valueRange = -12f..12f,
            onValueChange = { onChange(band.copy(gainDb = it)) },
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(valueLabel, style = MaterialTheme.typography.titleSmall)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}
