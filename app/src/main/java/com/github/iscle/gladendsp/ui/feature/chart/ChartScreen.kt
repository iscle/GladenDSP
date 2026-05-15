package com.github.iscle.gladendsp.ui.feature.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.ChannelColorSwatch
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.colorForChannel
import com.github.iscle.gladendsp.ui.designsystem.drawChartAxisLabels
import kotlin.math.log10

@Composable
fun ChartScreen(
    onBack: () -> Unit,
    viewModel: ChartViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Frequency response",
        subtitle = "Magnitude per channel · 10 Hz – 20 kHz",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.isEditable) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Connect a DSP or pick a model to edit offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    state.visibleChannels.forEach { ch ->
                        FilterChip(
                            selected = ch in state.selectedChannels,
                            onClick = { viewModel.toggleChannel(ch) },
                            leadingIcon = { ChannelColorSwatch(channel = ch) },
                            label = { Text("Ch ${ch + 1}") },
                        )
                    }
                }

                Card(modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)) {
                    val gridColor = MaterialTheme.colorScheme.outlineVariant
                    val zeroLineColor = MaterialTheme.colorScheme.outline
                    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val textMeasurer = rememberTextMeasurer()
                    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
                    Box(Modifier
                        .fillMaxSize()
                        .padding(8.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val yMin = -30f
                            val yMax = 18f
                            val leftMargin = 28.dp.toPx()
                            val bottomMargin = 14.dp.toPx()
                            val chartW = size.width - leftMargin
                            val chartH = size.height - bottomMargin
                            if (chartW <= 0f || chartH <= 0f) return@Canvas
                            val gridStroke = 1.dp.toPx()
                            val zeroStroke = 1.5.dp.toPx()
                            val curveStroke = 2.5.dp.toPx()

                            val gainToY = { db: Float ->
                                chartH * (1 - (db - yMin) / (yMax - yMin))
                            }

                            // Horizontal grid lines at major dB values.
                            listOf(12f, 6f, -6f, -12f, -18f, -24f).forEach { db ->
                                val y = gainToY(db)
                                drawLine(
                                    gridColor,
                                    Offset(leftMargin, y),
                                    Offset(size.width, y),
                                    strokeWidth = gridStroke,
                                )
                            }
                            val zeroDbY = gainToY(0f)
                            drawLine(
                                zeroLineColor,
                                Offset(leftMargin, zeroDbY),
                                Offset(size.width, zeroDbY),
                                strokeWidth = zeroStroke,
                            )

                            val freqAxis = state.frequencyAxisHz
                            if (freqAxis.isEmpty()) return@Canvas
                            val xMin = log10(freqAxis.first())
                            val xMax = log10(freqAxis.last())
                            val freqToX = { hz: Double ->
                                (((log10(hz) - xMin) / (xMax - xMin)) * chartW)
                                    .toFloat()
                                    .coerceIn(0f, chartW)
                            }

                            // Vertical grid lines at decade / half-decade frequencies.
                            listOf(50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0)
                                .forEach { hz ->
                                    val x = leftMargin + freqToX(hz)
                                    drawLine(
                                        gridColor,
                                        Offset(x, 0f),
                                        Offset(x, chartH),
                                        strokeWidth = gridStroke,
                                    )
                                }

                            for ((channelIndex, curve) in state.curves) {
                                if (channelIndex !in state.selectedChannels) continue
                                val color = colorForChannel(channelIndex)
                                val path = Path()
                                for (i in curve.indices) {
                                    val freq = freqAxis[i]
                                    val x = leftMargin + freqToX(freq)
                                    val y = gainToY(curve[i].toFloat().coerceIn(yMin, yMax))
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path,
                                    color = color,
                                    style = Stroke(width = curveStroke, cap = StrokeCap.Round),
                                )
                            }

                            drawChartAxisLabels(
                                textMeasurer = textMeasurer,
                                labelStyle = labelStyle,
                                leftMargin = leftMargin,
                                chartH = chartH,
                                canvasWidth = size.width,
                                freqLabels = listOf(
                                    50 to "50",
                                    100 to "100",
                                    500 to "500",
                                    1000 to "1k",
                                    5000 to "5k",
                                    10000 to "10k",
                                ),
                                gainLabels = listOf(
                                    12 to "+12",
                                    6 to "+6",
                                    0 to "0",
                                    -6 to "-6",
                                    -12 to "-12",
                                    -18 to "-18",
                                    -24 to "-24",
                                ),
                                gainToY = { db -> gainToY(db.toFloat()) },
                                freqToX = { hz -> freqToX(hz.toDouble()) },
                            )
                        }
                    }
                }
            }
        }
    }
}
