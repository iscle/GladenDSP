package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings

/**
 * Files produced by the Windows app's own decompiled classes:
 *  - `pc-biquads.csv`: what it sends for a grid of filters,
 *  - `pc-chart.csv`: the curves it draws for [desktopPreset],
 *  - `pc-preset.628`: [desktopPreset] as it saves it.
 */
fun desktopFile(name: String): String =
    checkNotNull(object {}.javaClass.getResource("/$name")) { "Missing test resource $name" }.readText()

fun String.hexToBytes(): ByteArray = replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

/** The device keeps the Q of a filter with three decimals. */
fun Preset.asStoredOnDevice(): Preset = (0..3).fold(this) { preset, pair ->
    preset.editFilters(pair, sides = 0..1) { filters ->
        filters.map { if (it.alignment in listOf(null, CrossoverAlignment.VariableQ)) it.copy(q = Math.round(it.q * 1000) / 1000.0) else it }
    }
}

fun <T> List<T>.with(index: Int, value: T): List<T> = mapIndexed { i, old -> if (i == index) value else old }

/** A preset that uses every feature, equal to the one in `pc-preset.628`. */
val desktopPreset: Preset = Preset(
    timeDelay = TimeDelaySettings(IntArray(8) { 1 + 37 * it }),
    levels = LevelSettings(IntArray(8) { 5 * it }).withMute(5, true),
    phase = PhaseSettings().withChannel(1, true).withChannel(4, true).withChannel(7, true),
    mixer = MixerSettings(volumeAdaption = true, offDelaySteps = 12)
        .withInput(MixerSource.AuxA) { it.withCell(output = 1, input = 2, percent = 55).copy(enabled = true, threshold = 100) }
        .withInput(MixerSource.Optical) { it.withCell(output = 0, input = 3, percent = 80) },
)
    .editEq(0, listOf(1)) { it.with(7, EqBand(frequencyHz = 130, q = 2.5, gainDb = -4.3f)) }
    .editEq(2, listOf(0)) { it.with(8, it[8].copy(gainDb = 6f)) }
    .editEq(4, 0..1) { it.with(2, it[2].copy(gainDb = 3.2f)) }
    .editFilters(0, listOf(0)) {
        it.with(0, BiQuadFilter(true, FilterType.HighPass, frequencyHz = 2_500).withAlignment(CrossoverAlignment.LinkwitzRiley12))
    }
    .editFilters(0, listOf(1)) {
        it.with(0, BiQuadFilter(true, FilterType.HighPass, frequencyHz = 3_000).withAlignment(CrossoverAlignment.Butterworth6))
    }
    .editFilters(1, listOf(0)) {
        it.with(
            1,
            BiQuadFilter(true, FilterType.LowPass, frequencyHz = 120, q = 1.25).withAlignment(CrossoverAlignment.VariableQ),
        )
    }
    .editFilters(1, listOf(1)) { it.with(2, BiQuadFilter.of(FilterType.Notch).copy(frequencyHz = 1_000, q = 20.0)) }
    .editFilters(2, listOf(0)) { it.with(0, BiQuadFilter.of(FilterType.HighShelf).copy(frequencyHz = 8_000, gainDb = 4.5f)) }
    .editFilters(3, listOf(1)) { it.with(3, BiQuadFilter.of(FilterType.LowShelf).copy(frequencyHz = 60, gainDb = -6f)) }
