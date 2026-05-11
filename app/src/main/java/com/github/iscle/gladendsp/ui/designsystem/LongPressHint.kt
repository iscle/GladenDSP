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
import androidx.compose.ui.input.pointer.PointerEventPass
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
 * On long press it fires haptic feedback, opens the sheet, then consumes every
 * remaining event of the gesture in [PointerEventPass.Initial]. The inner
 * clickable (IconButton / Switch / FilterChip) sees those events as consumed
 * in [PointerEventPass.Main] and treats the gesture as canceled — so its
 * onClick / onCheckedChange never fires.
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
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showSheet = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        if (event.changes.all { !it.pressed }) break
                    }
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
