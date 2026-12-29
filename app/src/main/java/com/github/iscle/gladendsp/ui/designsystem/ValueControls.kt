package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.R
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A numeric setting: slider for the rough value, buttons for single steps, and a
 * tap on the figure to type it.
 *
 * @param position where the slider stands, 0..1.
 * @param onPosition the slider moved.
 * @param onStep minus or plus was pressed, with -1 or 1.
 * @param entry how the value is typed.
 */
@Composable
fun ValueSlider(
    label: String,
    value: String,
    position: Float,
    onPosition: (Float) -> Unit,
    onStep: (Int) -> Unit,
    entry: NumberEntry,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StepButton(Icons.Rounded.Remove, stringResource(R.string.value_decrease, label)) { onStep(-1) }
            EditableValue(label, value, entry)
            StepButton(Icons.Rounded.Add, stringResource(R.string.value_increase, label)) { onStep(1) }
        }
        ThinSlider(
            position,
            onPosition,
            accent,
            Modifier.semantics {
                contentDescription = label
                stateDescription = value
            },
        )
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(44.dp)) {
        Icon(icon, description, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A value that opens a keyboard when tapped. */
@Composable
fun EditableValue(label: String, value: String, entry: NumberEntry, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    Text(
        value,
        modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.value_type, label)) { editing = true }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
    )
    if (editing) NumberDialog(label, entry) { editing = false }
}

/**
 * @property current the value the field starts with, without its unit.
 * @property hint what may be entered.
 * @property onEntered receives the number as typed; the caller brings it into range.
 */
data class NumberEntry(
    val current: String,
    val unit: String,
    val hint: String,
    val signed: Boolean = false,
    val onEntered: (Double) -> Unit,
)

@Composable
private fun NumberDialog(label: String, entry: NumberEntry, onDismiss: () -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(entry.current, TextRange(0, entry.current.length))) }
    val number = Format.parse(field.text)
    val focus = remember { FocusRequester() }
    val submit = {
        if (number != null) {
            entry.onEntered(number)
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                isError = number == null,
                suffix = { Text(entry.unit) },
                supportingText = { Text(entry.hint) },
                textStyle = MaterialTheme.typography.headlineSmall,
                keyboardOptions = KeyboardOptions(
                    // The decimal keypad has no minus on many keyboards.
                    keyboardType = if (entry.signed) KeyboardType.Phone else KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(submit, enabled = number != null) { Text(stringResource(R.string.value_set)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThinSlider(
    position: Float,
    onPosition: (Float) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    Slider(
        value = position.coerceIn(0f, 1f),
        onValueChange = onPosition,
        modifier = modifier.fillMaxWidth().height(40.dp),
        interactionSource = interactions,
        thumb = {
            Box(Modifier.size(22.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape))
            }
        },
        track = {
            Box(
                Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth(position.coerceIn(0f, 1f)).height(4.dp).background(accent, CircleShape))
            }
        },
    )
}

/** Slider scales. Frequencies and Q are perceived by ratio, not by difference. */
class LogScale(private val from: Double, private val to: Double) {
    fun position(value: Double): Float = (ln(value.coerceIn(from, to) / from) / ln(to / from)).toFloat()
    fun value(position: Float): Double = from * (to / from).pow(position.toDouble())
}

val FrequencyScale = LogScale(20.0, 20_000.0)

/** Rounds to what an ear can tell apart: three significant digits. */
fun Double.roundToFrequency(): Int = when {
    this < 200 -> roundToInt()
    this < 1_000 -> (this / 5).roundToInt() * 5
    this < 10_000 -> (this / 50).roundToInt() * 50
    else -> (this / 100).roundToInt() * 100
}

/** The next frequency one press away, coarser the higher it is. */
fun Int.stepFrequency(direction: Int): Int = this + direction * when {
    this < 200 -> 1
    this < 1_000 -> 5
    this < 10_000 -> 50
    else -> 100
}
