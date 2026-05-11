package com.github.iscle.gladendsp.ui.feature.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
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
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FiltersScreen(
    onBack: () -> Unit,
    viewModel: FiltersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = rememberListDetailPaneScaffoldNavigator<Int>()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showTemplates by remember { mutableStateOf(false) }

    LaunchedEffect(state.templateToast) {
        val toast = state.templateToast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissTemplateToast() }
    }

    FeatureScaffold(
        title = "Filters",
        subtitle = "Five crossover slots per channel",
        onBack = onBack,
        actions = {
            LongPressHint(text = "Apply a preset crossover template to this slot") {
                IconButton(onClick = { showTemplates = true }, enabled = state.isEditable) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Crossover templates")
                }
            }
        },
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
                            FiltersList(
                                state = state,
                                onSelectPair = viewModel::selectPair,
                                onSelectChannel = viewModel::selectChannel,
                                onSelectFilter = { index ->
                                    scope.launch {
                                        navigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            contentKey = index
                                        )
                                    }
                                },
                                selectedFilter = navigator.currentDestination?.contentKey,
                            )
                        }
                    },
                    detailPane = {
                        AnimatedPane {
                            val index = navigator.currentDestination?.contentKey
                            if (index != null && index in state.filtersForSelection.indices) {
                                FilterDetail(
                                    filterIndex = index,
                                    filter = state.filtersForSelection[index],
                                    onChange = { viewModel.updateFilter(index, it) },
                                    onBack = { scope.launch { navigator.navigateBack() } },
                                    showBack = navigator.scaffoldValue.secondary != PaneAdaptedValue.Expanded,
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "Pick a filter slot",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    },
                )
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showTemplates) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTemplates = false },
            sheetState = sheetState,
        ) {
            TemplatesSheet(
                templates = state.templates,
                isConnected = state.isConnected,
                busy = state.isApplyingTemplate,
                onApply = { template ->
                    viewModel.applyTemplate(template)
                    showTemplates = false
                },
            )
        }
    }
}

@Composable
private fun TemplatesSheet(
    templates: List<CrossoverTemplate>,
    isConnected: Boolean,
    busy: Boolean,
    onApply: (CrossoverTemplate) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Crossover templates",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Picking one rewrites the filter slots on the active preset; other settings " +
                    "(levels, delays, EQ, mixer) stay as you left them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isConnected) {
            Text(
                "Not connected — applying will save locally and sync on next connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        templates.forEach { template ->
            TemplateCard(template = template, busy = busy, onApply = { onApply(template) })
        }
    }
}

@Composable
private fun TemplateCard(template: CrossoverTemplate, busy: Boolean, onApply: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                template.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                template.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                Button(onClick = onApply, enabled = !busy) { Text("Apply") }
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
private fun FiltersList(
    state: FiltersUiState,
    onSelectPair: (Int) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onSelectFilter: (Int) -> Unit,
    selectedFilter: Int?,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.visiblePairs.forEach { pair ->
                FilterChip(
                    selected = pair == state.selectedPair,
                    onClick = { onSelectPair(pair) },
                    label = { Text("Pair ${pair + 1}") },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 1).forEach { channel ->
                FilterChip(
                    selected = channel == state.selectedChannel,
                    onClick = { onSelectChannel(channel) },
                    label = { Text(if (channel == 0) "Ch A" else "Ch B") },
                )
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(state.filtersForSelection) { index, filter ->
                FilterListRow(
                    index = index,
                    filter = filter,
                    selected = selectedFilter == index,
                    onClick = { onSelectFilter(index) },
                )
            }
        }
    }
}

@Composable
private fun FilterListRow(
    index: Int,
    filter: BiQuadFilter,
    selected: Boolean,
    onClick: () -> Unit
) {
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
                    "Slot ${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (!filter.enabled) "disabled"
                    else "${filter.type.label()} • ${filter.frequencyHz} Hz • ${filter.slewRate.label()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FilterDetail(
    filterIndex: Int,
    filter: BiQuadFilter,
    onChange: (BiQuadFilter) -> Unit,
    onBack: () -> Unit,
    showBack: Boolean,
) {
    var typeMenuOpen by remember { mutableStateOf(false) }
    var slewMenuOpen by remember { mutableStateOf(false) }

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
            if (showBack) {
                OutlinedButton(onClick = onBack) { Text("Back") }
            }
            Text(
                "Slot ${filterIndex + 1}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = filter.enabled,
                onCheckedChange = { onChange(filter.copy(enabled = it)) })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { typeMenuOpen = true }) { Text(filter.type.label()) }
            DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                BiQuadFilter.FilterType.entries.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.label()) },
                        onClick = { typeMenuOpen = false; onChange(filter.copy(type = type)) },
                    )
                }
            }
            OutlinedButton(onClick = { slewMenuOpen = true }) { Text(filter.slewRate.label()) }
            DropdownMenu(expanded = slewMenuOpen, onDismissRequest = { slewMenuOpen = false }) {
                BiQuadFilter.SlewRate.entries.forEach { sr ->
                    DropdownMenuItem(
                        text = { Text(sr.label()) },
                        onClick = { slewMenuOpen = false; onChange(filter.copy(slewRate = sr)) },
                    )
                }
            }
        }

        LabeledSlider(
            label = "Frequency",
            valueLabel = "${filter.frequencyHz} Hz",
            value = filter.frequencyHz.toFloat(),
            valueRange = 10f..20_000f,
            onValueChange = { onChange(filter.copy(frequencyHz = it.toInt())) },
        )
        LabeledSlider(
            label = "Q",
            valueLabel = "%.2f".format(filter.q),
            value = filter.q.toFloat(),
            valueRange = 0.1f..10f,
            onValueChange = { onChange(filter.copy(q = it.toDouble())) },
        )
        LabeledSlider(
            label = "Gain",
            valueLabel = "${"%.1f".format(filter.gainDb)} dB",
            value = filter.gainDb,
            valueRange = -12f..12f,
            onValueChange = { onChange(filter.copy(gainDb = it)) },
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

private fun BiQuadFilter.FilterType.label(): String = when (this) {
    BiQuadFilter.FilterType.None -> "None"
    BiQuadFilter.FilterType.HighPass -> "High pass"
    BiQuadFilter.FilterType.LowPass -> "Low pass"
    BiQuadFilter.FilterType.BandPass -> "Band pass"
    BiQuadFilter.FilterType.Notch -> "Notch"
    BiQuadFilter.FilterType.HighShelf -> "High shelf"
    BiQuadFilter.FilterType.LowShelf -> "Low shelf"
    BiQuadFilter.FilterType.EQ -> "Peaking EQ"
}

private fun BiQuadFilter.SlewRate.label(): String = when (this) {
    BiQuadFilter.SlewRate.Undefined -> "—"
    BiQuadFilter.SlewRate.SR6dB -> "6 dB/oct"
    BiQuadFilter.SlewRate.SR12dB -> "12 dB/oct"
    BiQuadFilter.SlewRate.SR18dB -> "18 dB/oct"
    BiQuadFilter.SlewRate.SR24dB -> "24 dB/oct"
}
