package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.QSelection
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import java.io.StringReader
import javax.inject.Inject
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/**
 * Reads and writes the `.628` preset files of the Windows app, which are its
 * `DataSettingsOverview` run through .NET's `XmlSerializer`.
 *
 * Quirks of the format, all reproduced here:
 *  - a muted channel stores its level with the high byte set to 0xFF;
 *  - every filter and EQ list has the size of the largest pair, unused or not;
 *  - an unused filter has type `None` and zeroes for parameters;
 *  - matrices are listed by input and then output, transposed from the wire.
 */
class PresetXmlCodec @Inject constructor() {

    // region Reading

    fun decode(text: String): Result<Preset> = try {
        Result.success(parse(text.removePrefix(BOM)).normalized())
    } catch (e: SAXException) {
        Result.failure(ProblemException(Problem.NotAPreset, e))
    } catch (e: ProblemException) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(ProblemException(Problem.PresetDamaged, e))
    }

    private fun parse(text: String): Preset {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(text)))
            .documentElement
        if (root.tagName != "PresetSettings") throw ProblemException(Problem.NotAPreset)

        val levels = root.child("Section-GainLevel").ints("Channels", ChannelLayout.OUTPUT_COUNT)
        val phase = root.child("Section-Phaseshift").ints("Channels", ChannelLayout.OUTPUT_COUNT)
        var preset = Preset(
            timeDelay = TimeDelaySettings(
                root.child("Section-TimeDelay").ints("Channels", ChannelLayout.OUTPUT_COUNT).toIntArray(),
            ),
            levels = LevelSettings(
                rawLevels = levels.map { it and 0xFF }.toIntArray(),
                mutes = levels.map { it and MUTE_FLAG != 0 }.toBooleanArray(),
            ),
            phase = phase.foldIndexed(PhaseSettings()) { ch, acc, value -> acc.withChannel(ch, value != 0) },
            mixer = root.child("Mixer-Settings").toMixer(),
        )
        root.child("Section-Filters").child("FilterPairList").children("DataFilterChannelPairs")
            .take(ChannelLayout.OUTPUT_PAIR_COUNT)
            .forEachIndexed { pair, element ->
                element.child("ChannelFilterPair").children("DataFilterSet").take(2).forEachIndexed { side, set ->
                    val filters = set.child("SingleChannelFilterList").children("DataSingleBiQuad").map { it.toFilter() }
                    preset = preset.editFilters(pair, sides = listOf(side)) { filters }
                }
            }
        root.child("Section-EQ").child("ChannelsByPair").children("DataEQChannelPair")
            .take(ChannelLayout.EQ_PAIR_COUNT)
            .forEachIndexed { pair, element ->
                element.child("ChannelPair").children("DataEQBands").take(2).forEachIndexed { side, set ->
                    val bands = set.child("EQBandSettings").children("DataSingleEQ").map { it.toBand() }
                    if (side in ChannelLayout.sides(pair)) preset = preset.editEq(pair, listOf(side)) { bands }
                }
            }
        return preset
    }

    private fun Element.toFilter(): BiQuadFilter {
        val type = FilterType.entries.firstOrNull { it.name == text("FilterType") } ?: return BiQuadFilter()
        val filter = BiQuadFilter(
            enabled = text("Enabled").toBoolean(),
            type = type,
            slewRate = when (text("SlewRate")) {
                "SRUndefined" -> SlewRate.Undefined
                "SR6DB" -> SlewRate.SR6dB
                else -> SlewRate.SR12dB
            },
            frequencyHz = number("FilterFrequence").toInt(),
            q = number("Q-Factor"),
            gainDb = number("Gain").toFloat(),
            qSelection = QSelection.entries.firstOrNull { it.name == text("Predefined-Q") } ?: QSelection.Undefined,
        )
        val named = filter.alignment?.takeIf { it != CrossoverAlignment.VariableQ } ?: return filter
        return filter.withAlignment(named)
    }

    private fun Element.toBand() = EqBand(
        enabled = text("Enabled").toBoolean(),
        frequencyHz = number("FilterFrequence").toInt(),
        q = number("Q-Factor"),
        gainDb = number("Gain").toFloat(),
    )

    private fun Element.toMixer(): MixerSettings {
        val inputs = children("MixerMatrix").map { source ->
            val threshold = source.number("Threshold").toInt()
            val byInput = source.children("DataMatrix").map { it.ints("MatrixData", MixerSettings.MATRIX_DIM) }
            require(byInput.size >= MixerSettings.MATRIX_DIM) { "A mixer matrix is incomplete" }
            MixerSettings.MixerInput(
                matrix = IntArray(MixerSettings.MATRIX_CELLS) {
                    byInput[it % MixerSettings.MATRIX_DIM][it / MixerSettings.MATRIX_DIM]
                },
                threshold = if (threshold in MixerSettings.THRESHOLD_RANGE) threshold else MixerSettings.THRESHOLD_DEFAULT,
                enabled = source.text("Enabled").toBoolean(),
            )
        }
        require(inputs.size >= MixerSettings.INPUT_COUNT) { "The mixer settings are incomplete" }
        return MixerSettings(
            inputs = inputs.take(MixerSettings.INPUT_COUNT),
            volumeAdaption = text("TriggerVolume").toBoolean(),
            offDelaySteps = number("SwitchingOffDelay").toInt(),
        )
    }

    private fun Element.children(name: String): List<Element> =
        (0 until childNodes.length).map(childNodes::item).filterIsInstance<Element>().filter { it.tagName == name }

    private fun Element.child(name: String): Element =
        requireNotNull(children(name).firstOrNull()) { "The preset has no $name" }

    private fun Element.text(name: String): String = child(name).textContent.trim()

    private fun Element.number(name: String): Double =
        requireNotNull(text(name).toDoubleOrNull()?.takeIf { it.isFinite() }) { "$name is not a number" }

    private fun Element.ints(name: String, count: Int): List<Int> {
        val values = children(name).map { requireNotNull(it.textContent.trim().toIntOrNull()) { "$name is not a number" } }
        require(values.size >= count) { "The preset has too few $name" }
        return values.take(count)
    }

    // endregion

    // region Writing

    fun encode(preset: Preset): String = Writer().apply {
        element(
            "PresetSettings",
            """ xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:xsd="http://www.w3.org/2001/XMLSchema"""",
        ) {
            element("Section-TimeDelay", component("Delay")) {
                preset.timeDelay.unitsPerChannel.forEach { value("Channels", it) }
            }
            element("Section-GainLevel", component("Gain")) {
                preset.levels.rawLevels.forEachIndexed { ch, raw ->
                    value("Channels", if (preset.levels.mutes[ch]) raw or MUTE_FLAG else raw)
                }
            }
            element("Section-Filters") { filters(preset) }
            element("Section-EQ") { equalizers(preset) }
            element("Section-Phaseshift", component("PhaseShift")) {
                for (ch in 0 until ChannelLayout.OUTPUT_COUNT) value("Channels", if (preset.phase.isInverted(ch)) 1 else 0)
            }
            element("Mixer-Settings") { mixer(preset.mixer) }
        }
    }.toString()

    private fun Writer.filters(preset: Preset) = element("FilterPairList") {
        for (pair in 0 until ChannelLayout.OUTPUT_PAIR_COUNT) element("DataFilterChannelPairs") {
            element("ChannelFilterPair") {
                for (side in 0..1) element("DataFilterSet") {
                    element("SingleChannelFilterList") {
                        repeat(LISTED_FILTERS) { section("DataSingleBiQuad", preset.filters(pair, side).getOrNull(it)) }
                    }
                }
            }
        }
    }

    private fun Writer.equalizers(preset: Preset) = element("ChannelsByPair") {
        for (pair in 0 until ChannelLayout.EQ_PAIR_COUNT) element("DataEQChannelPair") {
            element("ChannelPair") {
                for (side in 0..1) element("DataEQBands") {
                    val bands = (if (side in ChannelLayout.sides(pair)) preset else Preset()).eq(pair, side)
                    element("EQBandSettings") {
                        repeat(LISTED_BANDS) { section("DataSingleEQ", (bands.getOrNull(it) ?: UNUSED_BAND).toBiQuad()) }
                    }
                }
            }
        }
    }

    private fun Writer.section(tag: String, filter: BiQuadFilter?) = element(tag, component("BiQuad")) {
        // An equalizer band keeps its settings while off; the Windows app has no such state for filters.
        val used = filter?.takeIf { it.enabled || it.type == FilterType.EQ }
        value("Enabled", used?.enabled ?: false)
        value("FilterType", used?.type ?: "None")
        value(
            "SlewRate",
            when (used?.slewRate) {
                SlewRate.SR6dB -> "SR6DB"
                SlewRate.SR12dB -> "SR12DB"
                SlewRate.Undefined, null -> "SRUndefined"
            },
        )
        value("FilterFrequence", used?.frequencyHz ?: 0)
        value("Q-Factor", used?.q ?: 0)
        value("Gain", used?.gainDb ?: 0)
        value("Predefined-Q", used?.qSelection ?: QSelection.Undefined)
    }

    private fun Writer.mixer(mixer: MixerSettings) {
        mixer.inputs.forEachIndexed { source, input ->
            element("MixerMatrix") {
                for (from in 0 until MixerSettings.MATRIX_DIM) element("DataMatrix") {
                    for (to in 0 until MixerSettings.MATRIX_DIM) value("MatrixData", input.matrix[MixerSettings.cell(to, from)])
                }
                value("Enabled", input.enabled)
                value(
                    "Threshold",
                    when {
                        source == 0 -> 0
                        input.enabled -> input.threshold
                        else -> THRESHOLD_OFF
                    },
                )
            }
        }
        value("TriggerVolume", mixer.volumeAdaption)
        value("SwitchingOffDelay", mixer.offDelaySteps)
    }

    private fun component(type: String) = """ ComponentIndex="0" ComponentType="$type""""

    private class Writer {
        private val out = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        private var depth = 0

        fun element(tag: String, attributes: String = "", content: Writer.() -> Unit) {
            line("<$tag$attributes>")
            depth++
            content()
            depth--
            line("</$tag>")
        }

        /** Only numbers, booleans and enum names are written, so nothing needs escaping. .NET omits a zero fraction. */
        fun value(tag: String, value: Any) = line("<$tag>${value.toString().removeSuffix(".0")}</$tag>")

        private fun line(text: String) {
            repeat(depth) { out.append("  ") }
            out.append(text).append('\n')
        }

        override fun toString() = out.toString()
    }

    // endregion

    private companion object {
        const val BOM = "\uFEFF"
        const val MUTE_FLAG = 0xFF00
        const val THRESHOLD_OFF = 255
        const val LISTED_FILTERS = 5
        const val LISTED_BANDS = 30
        val UNUSED_BAND = EqBand(frequencyHz = 0)
    }
}
