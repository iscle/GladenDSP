package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.github.iscle.gladendsp.domain.model.BiQuadFilter

@Composable
fun FrequencySlider(frequencyHz: Int, onChange: (Int) -> Unit, accent: Color) {
    val range = BiQuadFilter.FREQUENCY_RANGE
    ValueSlider(
        label = "Frequency",
        value = Format.frequency(frequencyHz),
        position = FrequencyScale.position(frequencyHz.toDouble()),
        onPosition = { onChange(FrequencyScale.value(it).roundToFrequency()) },
        onStep = { onChange(frequencyHz.stepFrequency(it).coerceIn(range)) },
        entry = NumberEntry("$frequencyHz", "Hz", "${range.first} to ${range.last} Hz") {
            onChange(it.toInt().coerceIn(range))
        },
        accent = accent,
    )
}

@Composable
fun GainSlider(gainDb: Float, onChange: (Float) -> Unit, accent: Color) {
    val range = BiQuadFilter.GAIN_RANGE
    val span = range.endInclusive - range.start
    ValueSlider(
        label = "Gain",
        value = "${Format.decibels(gainDb.toDouble())} dB",
        position = (gainDb - range.start) / span,
        onPosition = { onChange(Math.round((range.start + it * span) * 2) / 2f) },
        onStep = { onChange((gainDb + it * 0.1f).tenths().coerceIn(range)) },
        entry = NumberEntry(Format.decimal(gainDb.toDouble(), 1), "dB", "−12 to +12 dB", signed = true) {
            onChange(it.toFloat().tenths().coerceIn(range))
        },
        accent = accent,
    )
}

private fun Float.tenths(): Float = Math.round(this * 10) / 10f

@Composable
fun QSlider(q: Double, onChange: (Double) -> Unit, accent: Color) {
    val range = BiQuadFilter.Q_RANGE
    ValueSlider(
        label = "Q (narrowness)",
        value = Format.q(q),
        position = QScale.position(q),
        onPosition = { onChange(QScale.value(it).hundredths()) },
        onStep = { onChange((q + it * if (q < 5) 0.05 else 0.5).hundredths().coerceIn(range)) },
        entry = NumberEntry(Format.q(q), "", "0.5 to 40") { onChange(it.hundredths().coerceIn(range)) },
        accent = accent,
    )
}

private val QScale = LogScale(BiQuadFilter.Q_RANGE.start, BiQuadFilter.Q_RANGE.endInclusive)

private fun Double.hundredths(): Double = Math.round(this * 100) / 100.0
