package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Digits of a device PIN. */
const val PIN_LENGTH = 4

/** One box per digit of a PIN; anything else that is typed is dropped. */
@Composable
fun PinField(pin: String, onPinChange: (String) -> Unit, isError: Boolean, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    BasicTextField(
        value = pin,
        onValueChange = { text -> onPinChange(text.filter { it in '0'..'9' }.take(PIN_LENGTH)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = modifier.focusRequester(focus).semantics { contentDescription = "PIN" },
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(PIN_LENGTH) { i ->
                    val color = when {
                        isError -> MaterialTheme.colorScheme.error
                        i == pin.length -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Box(
                        Modifier.width(54.dp).height(64.dp).border(1.5.dp, color, MaterialTheme.shapes.medium),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (i < pin.length) Text("•", style = MaterialTheme.typography.headlineLarge)
                    }
                }
            }
        },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}
