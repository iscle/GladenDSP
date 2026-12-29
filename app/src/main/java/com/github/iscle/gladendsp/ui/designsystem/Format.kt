package com.github.iscle.gladendsp.ui.designsystem

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import java.util.Locale
import kotlin.math.abs

/** Text for the values the app shows. The figures match the Windows app's. */
object Format {

    fun decibels(db: Double, decimals: Int = 1): String {
        val text = decimal(abs(db), decimals)
        return when {
            text.all { it in "0.," } -> text
            db < 0 -> "−$text"
            else -> "+$text"
        }
    }

    fun frequency(hz: Int): String = when {
        hz < 1_000 -> "$hz Hz"
        hz % 1_000 == 0 -> "${hz / 1_000} kHz"
        else -> "${decimal(hz / 1_000.0, if (hz % 100 == 0) 1 else 2)} kHz"
    }

    /** Frequency for tight spots such as axis labels and faders: 63, 1k, 12.5k. */
    fun shortFrequency(hz: Int): String = when {
        hz < 1_000 -> "$hz"
        hz % 1_000 == 0 -> "${hz / 1_000}k"
        hz % 100 == 0 || hz >= 10_000 -> "${decimal(hz / 1_000.0, 1)}k"
        else -> "${decimal(hz / 1_000.0, 2)}k"
    }

    fun q(q: Double): String = decimal(q, 2)

    fun delay(units: Int, unit: DelayUnit): String =
        "${decimal(delayValue(units, unit), unit.decimals)} ${unit.symbol}"

    fun delayValue(units: Int, unit: DelayUnit): Double = TimeDelaySettings.unitsToMs(units) * unit.perMillisecond

    fun delayUnits(value: Double, unit: DelayUnit): Int = TimeDelaySettings.unitsFromMs(value / unit.perMillisecond)

    fun decimal(value: Double, decimals: Int): String = String.format(Locale.getDefault(), "%.${decimals}f", value)

    /** Accepts both decimal separators, whatever the locale. */
    fun parse(text: String): Double? =
        text.trim().replace('−', '-').replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}

val DelayUnit.symbol: String
    get() = when (this) {
        DelayUnit.Milliseconds -> "ms"
        DelayUnit.Centimeters -> "cm"
        DelayUnit.Inches -> "in"
    }

private val DelayUnit.decimals: Int
    get() = if (this == DelayUnit.Milliseconds) 2 else 1

private val DelayUnit.perMillisecond: Double
    get() = when (this) {
        DelayUnit.Milliseconds -> 1.0
        DelayUnit.Centimeters -> TimeDelaySettings.CM_PER_MS
        DelayUnit.Inches -> TimeDelaySettings.CM_PER_MS / TimeDelaySettings.CM_PER_INCH
    }
