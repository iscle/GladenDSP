package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText

/**
 * Draws dB labels in the chart's left margin and frequency labels in the
 * bottom margin. The callers map their dB / Hz domain values to chart-space
 * coordinates via [gainToY] and [freqToX] (relative to the chart area, *not*
 * the canvas), and pass in the margin sizes so the helper can position the
 * text correctly.
 */
fun DrawScope.drawChartAxisLabels(
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    leftMargin: Float,
    chartH: Float,
    canvasWidth: Float,
    freqLabels: List<Pair<Int, String>>,
    gainLabels: List<Pair<Int, String>>,
    gainToY: (Int) -> Float,
    freqToX: (Int) -> Float,
) {
    gainLabels.forEach { (db, text) ->
        val y = gainToY(db)
        if (y < 0f || y > chartH) return@forEach
        val layout = textMeasurer.measure(AnnotatedString(text), style = labelStyle)
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(
                x = (leftMargin - layout.size.width - 4f).coerceAtLeast(0f),
                y = (y - layout.size.height / 2f).coerceIn(0f, chartH - layout.size.height),
            ),
        )
    }
    freqLabels.forEach { (hz, text) ->
        val x = leftMargin + freqToX(hz)
        val layout = textMeasurer.measure(AnnotatedString(text), style = labelStyle)
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(
                x = (x - layout.size.width / 2f)
                    .coerceIn(leftMargin, canvasWidth - layout.size.width),
                y = chartH + 1f,
            ),
        )
    }
}
