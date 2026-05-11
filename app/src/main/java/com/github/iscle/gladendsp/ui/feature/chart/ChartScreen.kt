package com.github.iscle.gladendsp.ui.feature.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.visibleChannels.forEach { ch ->
                        FilterChip(
                            selected = ch in state.selectedChannels,
                            onClick = { viewModel.toggleChannel(ch) },
                            label = { Text("Ch ${ch + 1}") },
                        )
                    }
                }

                Card(modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)) {
                    Box(Modifier
                        .fillMaxSize()
                        .padding(8.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val yMin = -30f
                            val yMax = 18f
                            val w = size.width
                            val h = size.height

                            val gridColor = Color.Gray.copy(alpha = 0.3f)
                            val zeroDbY = h * (1 - (0f - yMin) / (yMax - yMin))
                            drawLine(gridColor, Offset(0f, zeroDbY), Offset(w, zeroDbY), 1f)

                            val freqAxis = state.frequencyAxisHz
                            if (freqAxis.isEmpty()) return@Canvas
                            val xMin = log10(freqAxis.first())
                            val xMax = log10(freqAxis.last())

                            val palette = listOf(
                                Color(0xFFEF5350),
                                Color(0xFF42A5F5),
                                Color(0xFF66BB6A),
                                Color(0xFFFFCA28),
                                Color(0xFFAB47BC),
                                Color(0xFF26A69A),
                                Color(0xFFEC407A),
                                Color(0xFF7E57C2),
                            )

                            for ((channelIndex, curve) in state.curves) {
                                if (channelIndex !in state.selectedChannels) continue
                                val color = palette[channelIndex % palette.size]
                                val path = Path()
                                for (i in curve.indices) {
                                    val freq = freqAxis[i]
                                    val xRatio = ((log10(freq) - xMin) / (xMax - xMin)).toFloat()
                                    val yRatio = 1f - ((curve[i] - yMin) / (yMax - yMin)).toFloat()
                                    val x = xRatio.coerceIn(0f, 1f) * w
                                    val y = yRatio.coerceIn(0f, 1f) * h
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, color = color, style = Stroke(width = 3f))
                            }
                        }
                    }
                }
            }
        }
    }
}
