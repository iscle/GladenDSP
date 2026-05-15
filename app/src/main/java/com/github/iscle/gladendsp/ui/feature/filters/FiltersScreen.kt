package com.github.iscle.gladendsp.ui.feature.filters

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.data.protocol.biquad.ChartCalculator
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint
import com.github.iscle.gladendsp.ui.designsystem.drawChartAxisLabels
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private const val F_MIN = 10.0
private const val F_MAX = 20_000.0
private const val G_MIN = -24f
private const val G_MAX = 12f
private const val Q_MIN = 0.1
private const val Q_MAX = 10.0
private const val CURVE_SAMPLES = 256
private const val CHART_SAMPLE_RATE_HZ = 48_000.0
private const val GAIN_STEPS = 359 // 0.1 dB steps across the 36 dB span

private const val CHART_LEFT_MARGIN_DP = 28
private const val CHART_BOTTOM_MARGIN_DP = 14

private val AXIS_FREQ_LABELS: List<Pair<Int, String>> = listOf(
    50 to "50",
    100 to "100",
    500 to "500",
    1000 to "1k",
    5000 to "5k",
    10000 to "10k",
)

/**
 * Slew rates the user can pick on a single slot. A single biquad section is
 * mathematically capped at 2nd-order (12 dB/oct); the 18 and 24 dB enum values
 * exist for wire-format round-tripping with templates and legacy presets, but
 * choosing them on a single slot would silently behave like 12 dB/oct.
 */
private val USER_SELECTABLE_SLEW_RATES = listOf(
    BiQuadFilter.SlewRate.SR6dB,
    BiQuadFilter.SlewRate.SR12dB,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersScreen(
    onBack: () -> Unit,
    viewModel: FiltersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showResetAllDialog by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }

    LaunchedEffect(state.templateToast) {
        val toast = state.templateToast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissTemplateToast() }
    }

    val subtitle = if (state.isEditable && state.filtersForSelection.isNotEmpty()) {
        val active = state.filtersForSelection.count { it.enabled }
        "${state.filtersForSelection.size} slots · $active active"
    } else {
        "Five crossover slots per channel"
    }

    FeatureScaffold(
        title = "Filters",
        subtitle = subtitle,
        onBack = onBack,
        actions = {
            if (state.isEditable && state.filtersForSelection.isNotEmpty()) {
                LongPressHint(text = "Bypass every slot on this pair") {
                    Switch(
                        checked = state.isFiltersOnForCurrentPair,
                        onCheckedChange = { viewModel.setFiltersEnabledForCurrentPair(it) },
                        thumbContent = if (state.isFiltersOnForCurrentPair) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.FilterAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            }
                        } else null,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
                LongPressHint(text = "Clear every slot on this pair") {
                    IconButton(onClick = { showResetAllDialog = true }) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset all filters")
                    }
                }
            }
            if (state.isEditable) {
                LongPressHint(text = "Apply a preset crossover template across all pairs") {
                    IconButton(onClick = { showTemplates = true }) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = "Crossover templates")
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!state.isEditable) {
                NotReadyMessage()
            } else {
                FiltersEditor(
                    state = state,
                    onSelectPair = viewModel::selectPair,
                    onSelectChannel = viewModel::selectChannel,
                    onUpdateFilter = viewModel::updateFilter,
                    onResetFilter = viewModel::resetFilter,
                    onSetLinked = viewModel::setLinked,
                    onCopyChannel = viewModel::copyChannel,
                )
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showResetAllDialog) {
        val slotCount = state.filtersForSelection.size
        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            title = { Text("Reset all slots?") },
            text = {
                Text("Clear all $slotCount slots on both channels of pair ${state.selectedPair + 1}? Type, frequency, Q, and gain will be lost.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetAllDialog = false
                    viewModel.resetAllFilters()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllDialog = false }) { Text("Cancel") }
            },
        )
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
private fun FiltersEditor(
    state: FiltersUiState,
    onSelectPair: (Int) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onUpdateFilter: (Int, BiQuadFilter) -> Unit,
    onResetFilter: (Int) -> Unit,
    onSetLinked: (Int, Boolean) -> Unit,
    onCopyChannel: (Int, Int, Int) -> Unit,
) {
    var selectedSlot by remember(state.selectedPair, state.selectedChannel) {
        mutableStateOf(0)
    }
    val expandedSlots = remember(state.selectedPair, state.selectedChannel) {
        mutableStateMapOf<Int, Boolean>().apply {
            state.filtersForSelection.forEachIndexed { i, f -> put(i, f.enabled) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
        ChannelControls(
            selectedChannel = state.selectedChannel,
            isLinked = state.isCurrentPairLinked,
            isOutOfSync = state.isCurrentPairOutOfSync,
            onSelectChannel = onSelectChannel,
            onToggleLink = { onSetLinked(state.selectedPair, !state.isCurrentPairLinked) },
            onCopy = { from, to -> onCopyChannel(state.selectedPair, from, to) },
        )

        FilterChart(
            filters = state.filtersForSelection,
            shadowFilters = if (state.isCurrentPairLinked) state.otherChannelFilters else emptyList(),
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        )

        if (state.filtersForSelection.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No filter slots on this pair.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(count = state.filtersForSelection.size, key = { it }) { i ->
                    val filter = state.filtersForSelection[i]
                    val other = state.otherChannelFilters.getOrNull(i)
                    val isSlotOutOfSync = state.isCurrentPairLinked &&
                        other != null && other != filter
                    FilterCard(
                        index = i,
                        filter = filter,
                        isSelected = i == selectedSlot,
                        isExpanded = expandedSlots[i] ?: filter.enabled,
                        isOutOfSync = isSlotOutOfSync,
                        onToggleExpanded = {
                            val current = expandedSlots[i] ?: filter.enabled
                            expandedSlots[i] = !current
                            selectedSlot = i
                        },
                        onChange = { f ->
                            selectedSlot = i
                            if (f.enabled && !filter.enabled) expandedSlots[i] = true
                            onUpdateFilter(i, f)
                        },
                        onReset = {
                            selectedSlot = i
                            onResetFilter(i)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelControls(
    selectedChannel: Int,
    isLinked: Boolean,
    isOutOfSync: Boolean,
    onSelectChannel: (Int) -> Unit,
    onToggleLink: () -> Unit,
    onCopy: (from: Int, to: Int) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        listOf(0, 1).forEach { ch ->
            FilterChip(
                selected = ch == selectedChannel,
                onClick = { onSelectChannel(ch) },
                label = { Text(if (ch == 0) "Ch A" else "Ch B") },
            )
        }
        LongPressHint(
            text = if (isLinked) {
                "Edits to either channel mirror to the other one"
            } else {
                "Mirror edits across both channels of this pair"
            },
        ) {
            BadgedBox(
                badge = {
                    if (isOutOfSync) {
                        Badge(containerColor = MaterialTheme.colorScheme.error)
                    }
                },
            ) {
                FilterChip(
                    selected = isLinked,
                    onClick = onToggleLink,
                    label = { Text(if (isOutOfSync) "Linked · differs" else "Link") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isLinked) Icons.Filled.Link else Icons.Filled.LinkOff,
                            contentDescription = null,
                        )
                    },
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Box {
            LongPressHint(text = "Copy one channel's slots onto the other") {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Channel options")
                }
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Copy Ch A → Ch B") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onCopy(0, 1)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Copy Ch B → Ch A") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onCopy(1, 0)
                    },
                )
            }
        }
    }
}

private enum class EditTarget { Freq, Q, Gain }

@Composable
private fun FilterCard(
    index: Int,
    filter: BiQuadFilter,
    isSelected: Boolean,
    isExpanded: Boolean,
    isOutOfSync: Boolean,
    onToggleExpanded: () -> Unit,
    onChange: (BiQuadFilter) -> Unit,
    onReset: () -> Unit,
) {
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var typeMenuOpen by remember { mutableStateOf(false) }
    var slewMenuOpen by remember { mutableStateOf(false) }
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        onClick = onToggleExpanded,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Slot ${index + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (isOutOfSync) {
                    Icon(
                        imageVector = Icons.Filled.SyncProblem,
                        contentDescription = "Channels differ on this slot",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (!isExpanded && filter.enabled) {
                    Text(
                        filter.summary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (isExpanded) {
                    LongPressHint(text = "Clear this slot back to a blank state") {
                        IconButton(onClick = onReset) {
                            Icon(
                                Icons.Filled.RestartAlt,
                                contentDescription = "Reset slot ${index + 1}",
                            )
                        }
                    }
                }
                Switch(
                    checked = filter.enabled,
                    onCheckedChange = { onChange(filter.copy(enabled = it)) },
                )
            }

            if (isExpanded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { typeMenuOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(filter.type.label()) }
                        DropdownMenu(
                            expanded = typeMenuOpen,
                            onDismissRequest = { typeMenuOpen = false },
                        ) {
                            BiQuadFilter.FilterType.entries.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type.label()) },
                                    onClick = {
                                        typeMenuOpen = false
                                        val updated = filter.copy(
                                            type = type,
                                            slewRate = if (type == BiQuadFilter.FilterType.HighPass ||
                                                type == BiQuadFilter.FilterType.LowPass
                                            ) {
                                                if (filter.slewRate == BiQuadFilter.SlewRate.Undefined)
                                                    BiQuadFilter.SlewRate.SR12dB
                                                else filter.slewRate
                                            } else filter.slewRate,
                                        )
                                        onChange(updated)
                                    },
                                )
                            }
                        }
                    }
                    if (filter.type.usesSlewRate()) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { slewMenuOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(filter.slewRate.label()) }
                            DropdownMenu(
                                expanded = slewMenuOpen,
                                onDismissRequest = { slewMenuOpen = false },
                            ) {
                                // A single biquad section can only do 1st-order
                                // (6 dB/oct) or 2nd-order (12 dB/oct). 18 and 24
                                // dB/oct require cascading two slots at the same
                                // frequency — pick a template or duplicate the
                                // filter on a second slot to get those slopes.
                                USER_SELECTABLE_SLEW_RATES.forEach { sr ->
                                    DropdownMenuItem(
                                        text = { Text(sr.label()) },
                                        onClick = {
                                            slewMenuOpen = false
                                            onChange(filter.copy(slewRate = sr))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                ParameterSlider(
                    label = "Freq",
                    sliderValue = freqToSliderValue(filter.frequencyHz),
                    onSliderValueChange = { v ->
                        val hz = sliderValueToFreq(v).roundToInt().coerceIn(10, 20_000)
                        onChange(filter.copy(frequencyHz = hz))
                    },
                    valueLabel = formatFreq(filter.frequencyHz),
                    onLabelClick = { editing = EditTarget.Freq },
                )
                if (filter.type.usesQ()) {
                    ParameterSlider(
                        label = "Q",
                        sliderValue = qToSliderValue(filter.q.toFloat()),
                        onSliderValueChange = { v ->
                            val q = sliderValueToQ(v).toDouble().coerceIn(Q_MIN, Q_MAX)
                            onChange(filter.copy(q = q))
                        },
                        valueLabel = "Q %.2f".format(filter.q),
                        onLabelClick = { editing = EditTarget.Q },
                    )
                }
                if (filter.type.usesGain()) {
                    ParameterSlider(
                        label = "Gain",
                        sliderValue = filter.gainDb,
                        valueRange = G_MIN..G_MAX,
                        steps = GAIN_STEPS,
                        onSliderValueChange = { v ->
                            onChange(filter.copy(gainDb = v.coerceIn(G_MIN, G_MAX)))
                        },
                        valueLabel = "%+.1f dB".format(filter.gainDb),
                        onLabelClick = { editing = EditTarget.Gain },
                    )
                }
            }
        }
    }

    when (editing) {
        EditTarget.Freq -> NumericEditDialog(
            title = "Slot ${index + 1} · Frequency",
            initialText = filter.frequencyHz.toString(),
            unitSuffix = "Hz",
            rangeHint = "10 – 20000 Hz",
            keyboardType = KeyboardType.Number,
            parse = ::parseFreqInput,
            onCommit = { hz -> onChange(filter.copy(frequencyHz = hz)) },
            onDismiss = { editing = null },
        )
        EditTarget.Q -> NumericEditDialog(
            title = "Slot ${index + 1} · Q factor",
            initialText = "%.2f".format(filter.q),
            unitSuffix = "",
            rangeHint = "0.10 – 10.00",
            keyboardType = KeyboardType.Number,
            parse = ::parseQInput,
            onCommit = { q -> onChange(filter.copy(q = q)) },
            onDismiss = { editing = null },
        )
        EditTarget.Gain -> NumericEditDialog(
            title = "Slot ${index + 1} · Gain",
            initialText = "%.1f".format(filter.gainDb),
            unitSuffix = "dB",
            rangeHint = "−24.0 to +12.0 dB (0.1 dB step)",
            keyboardType = KeyboardType.Number,
            parse = ::parseGainInput,
            onCommit = { g -> onChange(filter.copy(gainDb = g)) },
            onDismiss = { editing = null },
        )
        null -> Unit
    }
}

@Composable
private fun ParameterSlider(
    label: String,
    sliderValue: Float,
    onSliderValueChange: (Float) -> Unit,
    valueLabel: String,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onLabelClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(36.dp),
        )
        Slider(
            value = sliderValue,
            onValueChange = onSliderValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.weight(1f),
        )
        val valueText: @Composable () -> Unit = {
            val valueModifier = Modifier
                .width(88.dp)
                .let { if (onLabelClick != null) it.clickable(onClick = onLabelClick) else it }
                .padding(vertical = 10.dp, horizontal = 4.dp)
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (onLabelClick != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    LocalContentColor.current
                },
                modifier = valueModifier,
                textAlign = TextAlign.End,
            )
        }
        if (onLabelClick != null) {
            LongPressHint(text = "Tap to enter an exact $label value") { valueText() }
        } else {
            valueText()
        }
    }
}

@Composable
private fun FilterChart(
    filters: List<BiQuadFilter>,
    shadowFilters: List<BiQuadFilter>,
    modifier: Modifier,
) {
    val surface = MaterialTheme.colorScheme.surfaceVariant
    // Chart background is `surfaceVariant`, so `outlineVariant` is too close
    // in luminance to be visible — bump to `outline` with a soft alpha.
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val zeroLineColor = MaterialTheme.colorScheme.outline
    val curveColor = MaterialTheme.colorScheme.primary
    val shadowCurveColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)

    val calc = remember { ChartCalculator(CHART_SAMPLE_RATE_HZ) }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(surface),
    ) {
        val leftMargin = CHART_LEFT_MARGIN_DP.dp.toPx()
        val bottomMargin = CHART_BOTTOM_MARGIN_DP.dp.toPx()
        val chartW = size.width - leftMargin
        val chartH = size.height - bottomMargin
        val gridStroke = 1.dp.toPx()
        val zeroStroke = 1.5.dp.toPx()
        val curveStroke = 2.5.dp.toPx()

        val freqGridHz = listOf(50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0)
        freqGridHz.forEach { f ->
            val x = leftMargin + freqToX(f.toFloat(), chartW)
            drawLine(gridColor, Offset(x, 0f), Offset(x, chartH), strokeWidth = gridStroke)
        }
        listOf(-18f, -12f, -6f, 6f, 12f).forEach { g ->
            val y = gainToY(g, chartH)
            drawLine(gridColor, Offset(leftMargin, y), Offset(size.width, y), strokeWidth = gridStroke)
        }
        val zeroY = gainToY(0f, chartH)
        drawLine(zeroLineColor, Offset(leftMargin, zeroY), Offset(size.width, zeroY), strokeWidth = zeroStroke)

        if (shadowFilters.isNotEmpty()) {
            drawPath(
                buildCurvePath(shadowFilters, calc, leftMargin, chartW, chartH),
                color = shadowCurveColor,
                style = Stroke(width = curveStroke, cap = StrokeCap.Round),
            )
        }
        drawPath(
            buildCurvePath(filters, calc, leftMargin, chartW, chartH),
            color = curveColor,
            style = Stroke(width = curveStroke, cap = StrokeCap.Round),
        )

        drawChartAxisLabels(
            textMeasurer = textMeasurer,
            labelStyle = labelStyle,
            leftMargin = leftMargin,
            chartH = chartH,
            canvasWidth = size.width,
            freqLabels = AXIS_FREQ_LABELS,
            gainLabels = listOf(
                12 to "+12", 6 to "+6", 0 to "0", -6 to "-6", -12 to "-12", -18 to "-18",
            ),
            gainToY = { db -> gainToY(db.toFloat(), chartH) },
            freqToX = { hz -> freqToX(hz.toFloat(), chartW) },
        )
    }
}

private fun buildCurvePath(
    filters: List<BiQuadFilter>,
    calc: ChartCalculator,
    leftMargin: Float,
    chartW: Float,
    chartH: Float,
): Path {
    val path = Path()
    for (i in 0..CURVE_SAMPLES) {
        val t = i.toDouble() / CURVE_SAMPLES
        val f = F_MIN * (F_MAX / F_MIN).pow(t)
        var dB = 0.0
        for (filter in filters) {
            if (filter.enabled) dB += calc.magnitudeDb(filter, f)
        }
        val x = leftMargin + (t * chartW).toFloat()
        val y = gainToY(dB.toFloat().coerceIn(G_MIN - 6f, G_MAX + 6f), chartH)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> NumericEditDialog(
    title: String,
    initialText: String,
    unitSuffix: String,
    rangeHint: String,
    keyboardType: KeyboardType,
    parse: (String) -> Result<T>,
    onCommit: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember {
        mutableStateOf(
            TextFieldValue(initialText, selection = TextRange(0, initialText.length))
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val tryCommit = {
        parse(text.text)
            .onSuccess { value ->
                onCommit(value)
                onDismiss()
            }
            .onFailure { error = it.message ?: "Invalid value" }
        Unit
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                isError = error != null,
                singleLine = true,
                suffix = if (unitSuffix.isEmpty()) null else { @Composable { Text(unitSuffix) } },
                supportingText = { Text(error ?: rangeHint) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { tryCommit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        confirmButton = { TextButton(onClick = tryCommit) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

private fun BiQuadFilter.summary(): String = when (type) {
    BiQuadFilter.FilterType.HighPass,
    BiQuadFilter.FilterType.LowPass ->
        "${type.label()} · ${formatFreq(frequencyHz)} · ${slewRate.label()}"
    BiQuadFilter.FilterType.HighShelf,
    BiQuadFilter.FilterType.LowShelf ->
        "${type.label()} · ${formatFreq(frequencyHz)} · ${"%+.1f".format(gainDb)} dB"
    BiQuadFilter.FilterType.BandPass,
    BiQuadFilter.FilterType.Notch ->
        "${type.label()} · ${formatFreq(frequencyHz)} · Q ${"%.2f".format(q)}"
    BiQuadFilter.FilterType.EQ ->
        "Peak · ${formatFreq(frequencyHz)} · ${"%+.1f".format(gainDb)} dB · Q ${"%.2f".format(q)}"
}

private fun BiQuadFilter.FilterType.label(): String = when (this) {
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

private fun BiQuadFilter.FilterType.usesSlewRate(): Boolean =
    this == BiQuadFilter.FilterType.HighPass || this == BiQuadFilter.FilterType.LowPass

private fun BiQuadFilter.FilterType.usesQ(): Boolean = when (this) {
    BiQuadFilter.FilterType.HighShelf, BiQuadFilter.FilterType.LowShelf -> false
    else -> true
}

private fun BiQuadFilter.FilterType.usesGain(): Boolean = when (this) {
    BiQuadFilter.FilterType.HighShelf,
    BiQuadFilter.FilterType.LowShelf,
    BiQuadFilter.FilterType.EQ -> true
    else -> false
}

private fun freqToX(freqHz: Float, widthPx: Float): Float {
    val lf = log10(freqHz.coerceAtLeast(F_MIN.toFloat()).toDouble())
    val lmin = log10(F_MIN)
    val lmax = log10(F_MAX)
    return ((lf - lmin) / (lmax - lmin) * widthPx).toFloat()
}

private fun gainToY(gainDb: Float, heightPx: Float): Float =
    (G_MAX - gainDb) / (G_MAX - G_MIN) * heightPx

private fun freqToSliderValue(freqHz: Int): Float {
    val lf = log10(freqHz.coerceAtLeast(F_MIN.toInt()).toDouble())
    val lmin = log10(F_MIN)
    val lmax = log10(F_MAX)
    return ((lf - lmin) / (lmax - lmin)).toFloat().coerceIn(0f, 1f)
}

private fun sliderValueToFreq(value: Float): Float {
    val lmin = log10(F_MIN)
    val lmax = log10(F_MAX)
    val lf = lmin + value.coerceIn(0f, 1f) * (lmax - lmin)
    return 10.0.pow(lf).toFloat()
}

private fun qToSliderValue(q: Float): Float {
    val lmin = log10(Q_MIN)
    val lmax = log10(Q_MAX)
    val lq = log10(q.toDouble().coerceAtLeast(Q_MIN))
    return ((lq - lmin) / (lmax - lmin)).toFloat().coerceIn(0f, 1f)
}

private fun sliderValueToQ(value: Float): Float {
    val lmin = log10(Q_MIN)
    val lmax = log10(Q_MAX)
    val lq = lmin + value.coerceIn(0f, 1f) * (lmax - lmin)
    return 10.0.pow(lq).toFloat()
}

private fun formatFreq(hz: Int): String = when {
    hz >= 1000 -> {
        val kHz = hz / 1000.0
        val s = "%.2f".format(kHz).trimEnd('0').trimEnd('.')
        "$s kHz"
    }
    else -> "$hz Hz"
}

private fun parseFreqInput(text: String): Result<Int> {
    val n = text.trim().toIntOrNull()
        ?: return Result.failure(IllegalArgumentException("Enter a whole number of hertz"))
    if (n !in 10..20_000) {
        return Result.failure(IllegalArgumentException("Must be between 10 and 20000 Hz"))
    }
    return Result.success(n)
}

private fun parseQInput(text: String): Result<Double> {
    val raw = text.trim().replace(',', '.').toDoubleOrNull()
        ?: return Result.failure(IllegalArgumentException("Enter a number"))
    if (raw < Q_MIN || raw > Q_MAX) {
        return Result.failure(
            IllegalArgumentException("Must be between %.2f and %.2f".format(Q_MIN, Q_MAX))
        )
    }
    return Result.success(raw)
}

private fun parseGainInput(text: String): Result<Float> {
    val raw = text.trim().replace(',', '.').toFloatOrNull()
        ?: return Result.failure(IllegalArgumentException("Enter a number"))
    if (raw < G_MIN || raw > G_MAX) {
        return Result.failure(
            IllegalArgumentException("Must be between %+.1f and %+.1f dB".format(G_MIN, G_MAX))
        )
    }
    val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(G_MIN, G_MAX)
    return Result.success(snapped)
}
