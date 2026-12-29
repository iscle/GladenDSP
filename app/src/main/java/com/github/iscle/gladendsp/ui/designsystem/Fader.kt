package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * A mixing-desk fader. Dragging moves it relative to where it stands, so that a
 * finger landing on it never makes a speaker jump in level.
 *
 * @param position 0 at the bottom, 1 at the top.
 * @param detent position the filled part starts from, marked with a line.
 */
@Composable
fun Fader(
    position: Float,
    onPosition: (Float) -> Unit,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    detent: Float = 0f,
    highlighted: Boolean = false,
    dimmed: Boolean = false,
    onTouched: () -> Unit = {},
) {
    val currentPosition by rememberUpdatedState(position)
    val currentOnPosition by rememberUpdatedState(onPosition)
    val currentOnTouched by rememberUpdatedState(onTouched)
    val haptics = LocalHapticFeedback.current
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val knob = if (highlighted) color else MaterialTheme.colorScheme.onSurface
    val notch = MaterialTheme.colorScheme.surfaceContainer
    val detentColor = MaterialTheme.colorScheme.outline

    Canvas(
        modifier
            .semantics {
                contentDescription = label
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
                setProgress {
                    onPosition(it.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(Unit) { detectTapGestures { currentOnTouched() } }
            .pointerInput(detent) {
                val travel = size.height - KnobHeight.toPx()
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        dragged = currentPosition
                        currentOnTouched()
                    },
                ) { change, dy ->
                    change.consume()
                    val before = dragged
                    dragged = (dragged - dy / travel).coerceIn(0f, 1f)
                    if (detent > 0f && (before < detent) != (dragged < detent)) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    currentOnPosition(dragged)
                }
            },
    ) {
        val alpha = if (dimmed) 0.35f else 1f
        val knobSize = Size(minOf(size.width, KnobWidth.toPx()), KnobHeight.toPx())
        val trackWidth = 4.dp.toPx()
        val x = center.x
        fun y(at: Float) = knobSize.height / 2 + (1 - at) * (size.height - knobSize.height)

        drawRoundRect(
            track,
            Offset(x - trackWidth / 2, y(1f)),
            Size(trackWidth, y(0f) - y(1f)),
            CornerRadius(trackWidth),
        )
        if (detent > 0f) {
            drawLine(detentColor, Offset(x - knobSize.width / 2, y(detent)), Offset(x + knobSize.width / 2, y(detent)), 1.dp.toPx())
        }
        val from = y(detent)
        val to = y(position.coerceIn(0f, 1f))
        drawRoundRect(
            color,
            Offset(x - trackWidth / 2, minOf(from, to)),
            Size(trackWidth, kotlin.math.abs(to - from)),
            CornerRadius(trackWidth),
            alpha = alpha,
        )
        drawRoundRect(
            if (dimmed) track else knob,
            Offset(x - knobSize.width / 2, to - knobSize.height / 2),
            knobSize,
            CornerRadius(knobSize.height / 3),
        )
        drawLine(notch, Offset(x - knobSize.width / 4, to), Offset(x + knobSize.width / 4, to), 2.dp.toPx())
    }
}

private val KnobWidth = 28.dp
private val KnobHeight = 16.dp
