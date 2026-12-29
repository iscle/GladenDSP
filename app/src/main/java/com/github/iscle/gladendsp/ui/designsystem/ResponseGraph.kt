package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * @property decibels one value for each frequency of the graph.
 * @property filled shades the area below, for the curve being edited.
 */
@Immutable
class GraphCurve(val decibels: DoubleArray, val color: Color, val filled: Boolean = false, val faint: Boolean = false)

/** A point on the graph that can be grabbed. */
@Immutable
data class GraphHandle(val id: Int, val frequencyHz: Int, val decibels: Float, val color: Color, val selected: Boolean)

/**
 * Frequency response on a logarithmic axis.
 *
 * @param frequenciesHz the axis the curves were calculated for.
 * @param range the visible levels in dB.
 * @param onDrag a handle was moved to a frequency and level.
 */
@Composable
fun ResponseGraph(
    frequenciesHz: DoubleArray,
    curves: List<GraphCurve>,
    range: IntRange,
    description: String,
    modifier: Modifier = Modifier,
    handles: List<GraphHandle> = emptyList(),
    onSelect: (Int) -> Unit = {},
    onDrag: (id: Int, frequencyHz: Int, decibels: Float) -> Unit = { _, _, _ -> },
) {
    val currentHandles by rememberUpdatedState(handles)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val labels = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)

    Canvas(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(range) {
                val plot = plotArea(size.width.toFloat(), size.height.toFloat())
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val grabbed = currentHandles
                        .map { it to (plot.at(it.frequencyHz.toDouble(), it.decibels.toDouble(), range) - down.position) }
                        .filter { (_, distance) -> distance.getDistance() < GrabRadius.toPx() }
                        .minByOrNull { (_, distance) -> distance.getDistance() }
                        ?: return@awaitEachGesture
                    val (handle, grabOffset) = grabbed
                    down.consume()
                    currentOnSelect(handle.id)
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    drag(down.id) { change ->
                        if (change.positionChange() != Offset.Zero) {
                            val to = change.position + grabOffset
                            currentOnDrag(handle.id, plot.frequency(to.x), plot.decibels(to.y, range))
                        }
                        change.consume()
                    }
                }
            },
    ) {
        val plot = plotArea(size.width, size.height)
        drawGrid(plot, range, colors.outlineVariant, colors.outline, measurer, labels)
        clipRect(plot.left, plot.top, plot.right, plot.bottom) {
            curves.forEach { drawCurve(plot, range, frequenciesHz, it) }
        }
        handles.sortedBy { it.selected }.forEach { handle ->
            val at = plot.at(handle.frequencyHz.toDouble(), handle.decibels.toDouble().coerceIn(range), range)
            if (handle.selected) drawCircle(handle.color.copy(alpha = 0.25f), 16.dp.toPx(), at)
            drawCircle(colors.surfaceContainer, (if (handle.selected) 9.dp else 6.dp).toPx(), at)
            drawCircle(handle.color, (if (handle.selected) 7.dp else 4.5.dp).toPx(), at)
        }
    }
}

private fun Double.coerceIn(range: IntRange) = coerceIn(range.first.toDouble(), range.last.toDouble())

private val GrabRadius = 30.dp

private fun Density.plotArea(width: Float, height: Float) =
    Rect(left = 28.dp.toPx(), top = 8.dp.toPx(), right = width - 8.dp.toPx(), bottom = height - 20.dp.toPx())

private fun Rect.at(frequencyHz: Double, decibels: Double, range: IntRange) = Offset(
    left + FrequencyScale.position(frequencyHz) * width,
    top + ((range.last - decibels) / (range.last - range.first)).toFloat() * height,
)

private fun Rect.frequency(x: Float): Int = FrequencyScale.value(((x - left) / width).coerceIn(0f, 1f)).roundToFrequency()

private fun Rect.decibels(y: Float, range: IntRange): Float =
    (range.last - (y - top) / height * (range.last - range.first)).coerceIn(range.first.toFloat(), range.last.toFloat())

private fun DrawScope.drawGrid(
    plot: Rect,
    range: IntRange,
    line: Color,
    zero: Color,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val hairline = 1.dp.toPx()
    val step = if (range.last - range.first > 40) 12 else 6
    for (db in range.first..range.last) {
        if (db % step != 0) continue
        val y = plot.at(20.0, db.toDouble(), range).y
        drawLine(if (db == 0) zero else line, Offset(plot.left, y), Offset(plot.right, y), hairline)
        val text = measurer.measure(if (db > 0) "+$db" else "$db".replace('-', '−'), style)
        drawText(text, topLeft = Offset(plot.left - text.size.width - 6.dp.toPx(), y - text.size.height / 2))
    }
    var labelsEnd = Float.NEGATIVE_INFINITY
    for (decade in listOf(10, 100, 1_000, 10_000)) for (digit in 1..9) {
        val hz = decade * digit
        if (hz !in 20..20_000) continue
        val x = plot.at(hz.toDouble(), 0.0, range).x
        val labelled = hz in LabelledFrequencies
        drawLine(line.copy(alpha = if (labelled) 1f else 0.45f), Offset(x, plot.top), Offset(x, plot.bottom), hairline)
        if (labelled) {
            val text = measurer.measure(Format.shortFrequency(hz), style)
            val left = (x - text.size.width / 2).coerceIn(plot.left - 4.dp.toPx(), plot.right - text.size.width)
            if (left < labelsEnd + 3.dp.toPx()) continue
            labelsEnd = left + text.size.width
            drawText(text, topLeft = Offset(left, plot.bottom + 5.dp.toPx()))
        }
    }
}

private fun DrawScope.drawCurve(plot: Rect, range: IntRange, frequenciesHz: DoubleArray, curve: GraphCurve) {
    // Far below the graph is as good as out of sight, and keeps the path small.
    val floor = range.first - 60.0
    val path = Path()
    frequenciesHz.forEachIndexed { i, hz ->
        val at = plot.at(hz, curve.decibels[i].coerceAtLeast(floor), range)
        if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
    }
    if (curve.filled) {
        val area = Path().apply {
            addPath(path)
            lineTo(plot.right, plot.bottom)
            lineTo(plot.left, plot.bottom)
            close()
        }
        val shade = Brush.verticalGradient(
            listOf(curve.color.copy(alpha = 0.28f), curve.color.copy(alpha = 0.02f)),
            startY = plot.top,
            endY = plot.bottom,
        )
        drawPath(area, shade)
    }
    drawPath(
        path,
        curve.color,
        alpha = if (curve.faint) 0.35f else 1f,
        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private val LabelledFrequencies = setOf(20, 50, 100, 200, 500, 1_000, 2_000, 5_000, 10_000, 20_000)
