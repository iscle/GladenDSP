package com.github.iscle.gladendsp.ui.feature.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.ui.designsystem.ChannelColorSwatch
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint
import com.github.iscle.gladendsp.ui.designsystem.colorForChannel
import com.github.iscle.gladendsp.ui.designsystem.drawChartAxisLabels
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val F_MIN = 20.0
private const val F_MAX = 20_000.0
private const val G_MIN = -12f
private const val G_MAX = 12f
private const val Q_MIN = 0.1
private const val Q_MAX = 10.0
private const val CURVE_SAMPLES = 512


// 0.1 dB increments over the ±12 dB gain range — count of intermediate
// slider stops, exclusive of the endpoints. Needs to land exactly on 0.
private const val GAIN_STEPS = 239

private const val CHART_LEFT_MARGIN_DP = 28
private const val CHART_BOTTOM_MARGIN_DP = 14

internal val AXIS_FREQ_LABELS: List<Pair<Int, String>> = listOf(
    50 to "50",
    100 to "100",
    500 to "500",
    1000 to "1k",
    5000 to "5k",
    10000 to "10k",
)

@Composable
fun EqScreen(
    onBack: () -> Unit,
    viewModel: EqViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val subtitle = if (state.isEditable && state.bandsList.isNotEmpty()) {
        val active = state.bandsList.count { it.enabled }
        "${state.bandsList.size} bands · $active active"
    } else {
        "Per-pair band counts: 30 / 25 / 9 / 9"
    }
    var showResetAllDialog by remember { mutableStateOf(false) }
    FeatureScaffold(
        title = "Parametric EQ",
        subtitle = subtitle,
        onBack = onBack,
        actions = {
            if (state.isEditable && state.bandsList.isNotEmpty()) {
                LongPressHint(
                    text = if (state.isEqOnForCurrentPair) {
                        "Bypass every band on this pair"
                    } else {
                        "Enable every band on this pair"
                    },
                ) {
                    Switch(
                        checked = state.isEqOnForCurrentPair,
                        onCheckedChange = { viewModel.setEqEnabledForCurrentPair(it) },
                        thumbContent = if (state.isEqOnForCurrentPair) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            }
                        } else null,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
                LongPressHint(text = "Restore every band on this pair to Windows defaults") {
                    IconButton(onClick = { showResetAllDialog = true }) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset all bands")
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
                EqEditor(
                    state = state,
                    onSelectPair = viewModel::selectPair,
                    onSelectChannel = viewModel::selectChannel,
                    onUpdateBand = viewModel::updateBand,
                    onResetBand = viewModel::resetBand,
                    onSetLinked = viewModel::setLinked,
                    onCopyChannel = viewModel::copyChannel,
                )
            }
        }
    }

    if (showResetAllDialog) {
        val bandCount = state.bandsList.size
        val scope = if (state.selectedPair < 4) "both channels" else "the input EQ"
        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            title = { Text("Reset all bands?") },
            text = {
                Text("Reset all $bandCount bands on $scope to defaults? Custom gain, Q, and frequency values will be lost.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetAllDialog = false
                    viewModel.resetAllBands()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllDialog = false }) { Text("Cancel") }
            },
        )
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
private fun EqEditor(
    state: EqUiState,
    onSelectPair: (Int) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onUpdateBand: (Int, EqBand) -> Unit,
    onResetBand: (Int) -> Unit,
    onSetLinked: (Int, Boolean) -> Unit,
    onCopyChannel: (Int, Int, Int) -> Unit,
) {
    var selectedBand by remember(state.selectedPair, state.selectedChannel) {
        mutableStateOf(0)
    }
    val expandedBands = remember(state.selectedPair, state.selectedChannel) {
        mutableStateMapOf<Int, Boolean>().apply {
            state.bandsList.forEachIndexed { i, b -> put(i, b.enabled) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
            ChannelControls(
                pair = state.selectedPair,
                selectedChannel = state.selectedChannel,
                isLinked = state.isCurrentPairLinked,
                isOutOfSync = state.isCurrentPairOutOfSync,
                onSelectChannel = onSelectChannel,
                onToggleLink = { onSetLinked(state.selectedPair, !state.isCurrentPairLinked) },
                onCopy = { from, to -> onCopyChannel(state.selectedPair, from, to) },
            )
        }

        EqChart(
            bands = state.bandsList,
            shadowBands = if (state.isCurrentPairLinked) state.otherChannelBands else emptyList(),
            selectedIndex = selectedBand,
            selectedGlobalChannel = state.selectedPair * 2 + state.selectedChannel,
            shadowGlobalChannel = state.selectedPair * 2 + (1 - state.selectedChannel),
            onBandSelect = { selectedBand = it },
            onBandUpdate = { i, b ->
                selectedBand = i
                onUpdateBand(i, b)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        )

        if (state.bandsList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No EQ bands on this pair.",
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
                items(count = state.bandsList.size, key = { it }) { i ->
                    val band = state.bandsList[i]
                    val other = state.otherChannelBands.getOrNull(i)
                    val isBandOutOfSync = state.isCurrentPairLinked &&
                        other != null && other != band
                    BandCard(
                        index = i,
                        band = band,
                        isSelected = i == selectedBand,
                        isExpanded = expandedBands[i] ?: band.enabled,
                        isOutOfSync = isBandOutOfSync,
                        onToggleExpanded = {
                            val current = expandedBands[i] ?: band.enabled
                            expandedBands[i] = !current
                            selectedBand = i
                        },
                        onChange = { b ->
                            selectedBand = i
                            if (b.enabled && !band.enabled) expandedBands[i] = true
                            onUpdateBand(i, b)
                        },
                        onReset = {
                            selectedBand = i
                            onResetBand(i)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelControls(
    pair: Int,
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
                leadingIcon = { ChannelColorSwatch(channel = pair * 2 + ch) },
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
            LongPressHint(text = "Copy one channel's bands onto the other") {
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

private enum class EditTarget { Freq, Gain, Q }

@Composable
private fun BandCard(
    index: Int,
    band: EqBand,
    isSelected: Boolean,
    isExpanded: Boolean,
    isOutOfSync: Boolean,
    onToggleExpanded: () -> Unit,
    onChange: (EqBand) -> Unit,
    onReset: () -> Unit,
) {
    var editing by remember { mutableStateOf<EditTarget?>(null) }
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
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Band ${index + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (isOutOfSync) {
                    Icon(
                        imageVector = Icons.Filled.SyncProblem,
                        contentDescription = "Channels differ on this band",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (!isExpanded && band.enabled) {
                    Text(
                        band.summary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (isExpanded) {
                    LongPressHint(text = "Reset this band's freq, gain, and Q to defaults") {
                        IconButton(onClick = onReset) {
                            Icon(
                                Icons.Filled.RestartAlt,
                                contentDescription = "Reset band ${index + 1} to defaults",
                            )
                        }
                    }
                }
                Switch(
                    checked = band.enabled,
                    onCheckedChange = { onChange(band.copy(enabled = it)) },
                )
            }

            if (isExpanded) {
                ParameterSlider(
                    label = "Freq",
                    sliderValue = freqToSliderValue(band.frequencyHz),
                    onSliderValueChange = { v ->
                        val hz = sliderValueToFreq(v).roundToInt().coerceIn(20, 20_000)
                        onChange(band.copy(frequencyHz = hz))
                    },
                    valueLabel = formatFreq(band.frequencyHz),
                    onLabelClick = { editing = EditTarget.Freq },
                )
                ParameterSlider(
                    label = "Gain",
                    sliderValue = band.gainDb,
                    valueRange = G_MIN..G_MAX,
                    steps = GAIN_STEPS,
                    onSliderValueChange = { v ->
                        onChange(band.copy(gainDb = v.coerceIn(G_MIN, G_MAX)))
                    },
                    valueLabel = "%+.1f dB".format(band.gainDb),
                    onLabelClick = { editing = EditTarget.Gain },
                )
                ParameterSlider(
                    label = "Q",
                    sliderValue = qToSliderValue(band.q.toFloat()),
                    onSliderValueChange = { v ->
                        val q = sliderValueToQ(v).toDouble().coerceIn(Q_MIN, Q_MAX)
                        onChange(band.copy(q = q))
                    },
                    valueLabel = "Q %.2f".format(band.q),
                    onLabelClick = { editing = EditTarget.Q },
                )
            }
        }
    }

    when (editing) {
        EditTarget.Freq -> NumericEditDialog(
            title = "Band ${index + 1} · Frequency",
            initialText = band.frequencyHz.toString(),
            unitSuffix = "Hz",
            rangeHint = "20 – 20000 Hz",
            keyboardType = KeyboardType.Number,
            parse = ::parseFreqInput,
            onCommit = { hz -> onChange(band.copy(frequencyHz = hz)) },
            onDismiss = { editing = null },
        )
        EditTarget.Gain -> NumericEditDialog(
            title = "Band ${index + 1} · Gain",
            initialText = "%.1f".format(band.gainDb),
            unitSuffix = "dB",
            rangeHint = "−12.0 to +12.0 dB (0.1 dB step)",
            keyboardType = KeyboardType.Number,
            parse = ::parseGainInput,
            onCommit = { g -> onChange(band.copy(gainDb = g)) },
            onDismiss = { editing = null },
        )
        EditTarget.Q -> NumericEditDialog(
            title = "Band ${index + 1} · Q factor",
            initialText = "%.2f".format(band.q),
            unitSuffix = "",
            rangeHint = "0.10 – 10.00",
            keyboardType = KeyboardType.Number,
            parse = ::parseQInput,
            onCommit = { q -> onChange(band.copy(q = q)) },
            onDismiss = { editing = null },
        )
        null -> Unit
    }
}

private fun EqBand.summary(): String =
    "${formatFreq(frequencyHz)} · ${"%+.1f".format(gainDb)} dB · Q ${"%.2f".format(q)}"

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
private fun EqChart(
    bands: List<EqBand>,
    shadowBands: List<EqBand>,
    selectedIndex: Int,
    selectedGlobalChannel: Int,
    shadowGlobalChannel: Int,
    onBandSelect: (Int) -> Unit,
    onBandUpdate: (Int, EqBand) -> Unit,
    modifier: Modifier,
) {
    val bandsLatest by rememberUpdatedState(bands)
    val selectedLatest by rememberUpdatedState(selectedIndex)
    var drag by remember { mutableStateOf<Pair<Int, EqBand>?>(null) }

    val effectiveBands: List<EqBand> = drag?.let { (idx, b) ->
        if (idx in bands.indices) bands.toMutableList().also { it[idx] = b } else bands
    } ?: bands

    val surface = MaterialTheme.colorScheme.surfaceVariant
    // Chart background is `surfaceVariant`, so `outlineVariant` is too close
    // in luminance to be visible — bump to `outline` with a soft alpha.
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val zeroLineColor = MaterialTheme.colorScheme.outline
    val curveColor = colorForChannel(selectedGlobalChannel)
    val shadowCurveColor = colorForChannel(shadowGlobalChannel).copy(alpha = 0.45f)
    val markerColor = curveColor
    val markerSelectedColor = MaterialTheme.colorScheme.tertiary
    val disabledColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val markerInnerColor = MaterialTheme.colorScheme.onPrimary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(surface)
            .pointerInput(Unit) {
                val leftMarginPx = CHART_LEFT_MARGIN_DP.dp.toPx()
                val bottomMarginPx = CHART_BOTTOM_MARGIN_DP.dp.toPx()
                detectDragGestures(
                    onDragStart = { offset ->
                        val chartW = size.width.toFloat() - leftMarginPx
                        val chartH = size.height.toFloat() - bottomMarginPx
                        if (chartW <= 0f || chartH <= 0f) return@detectDragGestures
                        val tolPx = 32.dp.toPx()
                        var bestIdx = -1
                        var bestDist = tolPx
                        bandsLatest.forEachIndexed { i, b ->
                            val mx = leftMarginPx + freqToX(b.frequencyHz.toFloat(), chartW)
                            val my = gainToY(b.gainDb, chartH)
                            val dx = mx - offset.x
                            val dy = my - offset.y
                            val d = sqrt(dx * dx + dy * dy)
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = i
                            }
                        }
                        if (bestIdx >= 0) {
                            drag = bestIdx to bandsLatest[bestIdx].copy(enabled = true)
                            onBandSelect(bestIdx)
                        }
                    },
                    onDrag = { change, _ ->
                        val current = drag ?: return@detectDragGestures
                        change.consume()
                        val chartW = size.width.toFloat() - leftMarginPx
                        val chartH = size.height.toFloat() - bottomMarginPx
                        if (chartW <= 0f || chartH <= 0f) return@detectDragGestures
                        val pos = change.position
                        val touchX = (pos.x - leftMarginPx).coerceIn(0f, chartW)
                        val touchY = pos.y.coerceIn(0f, chartH)
                        val newFreq = xToFreq(touchX, chartW)
                            .roundToInt().coerceIn(20, 20_000)
                        val newGain = yToGain(touchY, chartH)
                            .coerceIn(G_MIN, G_MAX)
                        drag = current.first to current.second.copy(
                            frequencyHz = newFreq,
                            gainDb = newGain,
                        )
                    },
                    onDragEnd = {
                        val (idx, band) = drag ?: return@detectDragGestures
                        onBandUpdate(idx, band)
                        drag = null
                    },
                    onDragCancel = { drag = null },
                )
            }
    ) {
        val leftMargin = CHART_LEFT_MARGIN_DP.dp.toPx()
        val bottomMargin = CHART_BOTTOM_MARGIN_DP.dp.toPx()
        val chartW = size.width - leftMargin
        val chartH = size.height - bottomMargin
        val gridStroke = 1.dp.toPx()
        val zeroStroke = 1.5.dp.toPx()
        val curveStroke = 2.5.dp.toPx()
        val markerRadius = 7.dp.toPx()
        val markerSelectedRadius = 10.dp.toPx()
        val markerInnerRadius = 2.5.dp.toPx()

        val freqGridHz = listOf(50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0)
        freqGridHz.forEach { f ->
            val x = leftMargin + freqToX(f.toFloat(), chartW)
            drawLine(gridColor, Offset(x, 0f), Offset(x, chartH), strokeWidth = gridStroke)
        }
        listOf(-12f, -6f, 6f, 12f).forEach { g ->
            val y = gainToY(g, chartH)
            drawLine(gridColor, Offset(leftMargin, y), Offset(size.width, y), strokeWidth = gridStroke)
        }
        val zeroY = gainToY(0f, chartH)
        drawLine(zeroLineColor, Offset(leftMargin, zeroY), Offset(size.width, zeroY), strokeWidth = zeroStroke)

        if (shadowBands.isNotEmpty()) {
            val shadowPath = Path()
            for (i in 0..CURVE_SAMPLES) {
                val t = i.toDouble() / CURVE_SAMPLES
                val f = F_MIN * (F_MAX / F_MIN).pow(t)
                val dB = totalResponseDb(f, shadowBands).toFloat()
                val x = leftMargin + (t * chartW).toFloat()
                val y = gainToY(dB.coerceIn(G_MIN - 6f, G_MAX + 6f), chartH)
                if (i == 0) shadowPath.moveTo(x, y) else shadowPath.lineTo(x, y)
            }
            drawPath(
                shadowPath,
                color = shadowCurveColor,
                style = Stroke(width = curveStroke, cap = StrokeCap.Round),
            )
        }

        val path = Path()
        for (i in 0..CURVE_SAMPLES) {
            val t = i.toDouble() / CURVE_SAMPLES
            val f = F_MIN * (F_MAX / F_MIN).pow(t)
            val dB = totalResponseDb(f, effectiveBands).toFloat()
            val x = leftMargin + (t * chartW).toFloat()
            val y = gainToY(dB.coerceIn(G_MIN - 6f, G_MAX + 6f), chartH)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path,
            color = curveColor,
            style = Stroke(width = curveStroke, cap = StrokeCap.Round),
        )

        effectiveBands.forEachIndexed { i, b ->
            val mx = leftMargin + freqToX(b.frequencyHz.toFloat(), chartW)
            val my = gainToY(b.gainDb, chartH)
            val isSelected = i == selectedLatest
            val color = when {
                !b.enabled -> disabledColor
                isSelected -> markerSelectedColor
                else -> markerColor
            }
            val r = if (isSelected) markerSelectedRadius else markerRadius
            drawCircle(color = color, radius = r, center = Offset(mx, my))
            if (b.enabled) {
                drawCircle(
                    color = markerInnerColor,
                    radius = markerInnerRadius,
                    center = Offset(mx, my),
                )
            }
        }

        drawChartAxisLabels(
            textMeasurer = textMeasurer,
            labelStyle = labelStyle,
            leftMargin = leftMargin,
            chartH = chartH,
            canvasWidth = size.width,
            freqLabels = AXIS_FREQ_LABELS,
            gainLabels = listOf(12 to "+12", 6 to "+6", 0 to "0", -6 to "-6", -12 to "-12"),
            gainToY = { db -> gainToY(db.toFloat(), chartH) },
            freqToX = { hz -> freqToX(hz.toFloat(), chartW) },
        )
    }
}

private fun freqToX(freqHz: Float, widthPx: Float): Float {
    val lf = log10(freqHz.coerceAtLeast(F_MIN.toFloat()).toDouble())
    val lmin = log10(F_MIN)
    val lmax = log10(F_MAX)
    return ((lf - lmin) / (lmax - lmin) * widthPx).toFloat()
}

private fun xToFreq(x: Float, widthPx: Float): Float {
    val lmin = log10(F_MIN)
    val lmax = log10(F_MAX)
    val lf = lmin + (x / widthPx).toDouble() * (lmax - lmin)
    return 10.0.pow(lf).toFloat()
}

private fun gainToY(gainDb: Float, heightPx: Float): Float =
    (G_MAX - gainDb) / (G_MAX - G_MIN) * heightPx

private fun yToGain(y: Float, heightPx: Float): Float =
    G_MAX - (y / heightPx) * (G_MAX - G_MIN)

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

/** Analog peaking-filter magnitude in dB — close enough for visualization. */
private fun bandResponseDb(freqHz: Double, band: EqBand): Double {
    if (!band.enabled || band.gainDb == 0f) return 0.0
    val f0 = band.frequencyHz.toDouble()
    if (f0 <= 0) return 0.0
    val q = band.q.coerceAtLeast(0.01)
    val gLin2 = 10.0.pow(band.gainDb.toDouble() / 10.0)
    val term = q * (freqHz / f0 - f0 / freqHz)
    val magSquared = 1.0 + (gLin2 - 1.0) / (1.0 + term * term)
    return 10.0 * log10(magSquared.coerceAtLeast(1e-12))
}

private fun totalResponseDb(freqHz: Double, bands: List<EqBand>): Double =
    bands.sumOf { bandResponseDb(freqHz, it) }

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

private fun parseFreqInput(text: String): Result<Int> {
    val n = text.trim().toIntOrNull()
        ?: return Result.failure(IllegalArgumentException("Enter a whole number of hertz"))
    if (n !in 20..20_000) {
        return Result.failure(IllegalArgumentException("Must be between 20 and 20000 Hz"))
    }
    return Result.success(n)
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
