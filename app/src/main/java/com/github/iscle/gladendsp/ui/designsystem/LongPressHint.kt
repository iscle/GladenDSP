package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeout

/**
 * Wraps a clickable composable so that long-pressing it opens a small modal
 * bottom sheet explaining what the control does. Tapping the wrapped content
 * fires its normal handler; long-press intercepts the gesture and shows the
 * hint instead.
 *
 * The pointer input runs in parallel with the inner control's own click
 * detection. On long press it fires haptic feedback, opens the sheet, and
 * consumes the upcoming up event so the inner clickable's onClick / Switch's
 * onCheckedChange / FilterChip's onClick doesn't also fire.
 *
 * Use this for icon buttons, switches, chips, and other controls whose
 * function isn't obvious from the icon or label alone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LongPressHint(
    text: String,
    content: @Composable () -> Unit,
) {
    var showSheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier.pointerInput(text) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation()
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showSheet = true
                    waitForUpOrCancellation()?.consume()
                }
            }
        },
    ) {
        content()
    }

    if (showSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
