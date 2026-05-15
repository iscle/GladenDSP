package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import javax.inject.Inject
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Windows-compatible XML preset codec.
 *
 * Produces and consumes the same `DataSettingsOverview` element shape that the
 * MOSCONI GLADEN DSP v1 PC app uses, so a `.xml` file written by us round-trips
 * through the desktop app and vice versa.
 *
 * The implementation uses **`javax.xml.parsers`** DOM, which is part of the
 * JDK and available on both Android (via the platform's DOM impl) and the
 * unit-test JVM — so the same code path is exercised by unit tests.
 *
 * The decode side is intentionally lenient — any missing section falls back
 * to the [Preset] defaults rather than throwing.
 */
class PresetXmlCodec @Inject constructor() {

    fun encode(preset: Preset): String {
        val w = StringWriter()
        w.write("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        w.write("<DataSettingsOverview>\n")
        writeTimeDelay(w, preset.timeDelay)
        writeLevels(w, preset.levels)
        writePhase(w, preset.phase)
        writeFilters(w, preset.filters)
        writeEqs(w, preset.eqs)
        writeMixer(w, preset.mixer)
        w.write("</DataSettingsOverview>\n")
        return w.toString()
    }

    fun decode(xml: String): Result<Preset> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = doc.documentElement
            ?: error("Missing <DataSettingsOverview> root element")
        require(root.tagName == "DataSettingsOverview") {
            "Unexpected root element: ${root.tagName}"
        }

        var timeDelay = TimeDelaySettings()
        var levels = LevelSettings()
        var phase = PhaseSettings()
        var filters = Preset.FilterBank()
        var eqs = Preset.EqBank()
        var mixer = MixerSettings()

        for (child in root.elementChildren()) {
            when (child.tagName) {
                "Section-TimeDelay" -> timeDelay = parseTimeDelay(child)
                "Section-GainLevel" -> levels = parseLevels(child)
                "Section-Phaseshift" -> phase = parsePhase(child)
                "Section-Filters" -> filters = parseFilters(child)
                "Section-EQ" -> eqs = parseEqs(child)
                "Mixer-Settings" -> mixer = parseMixer(child)
            }
        }
        Preset(
            timeDelay = timeDelay,
            levels = levels,
            phase = phase,
            filters = filters,
            eqs = eqs,
            mixer = mixer,
        )
    }

    // ---- writers ----

    private fun writeTimeDelay(w: StringWriter, td: TimeDelaySettings) {
        w.write("  <Section-TimeDelay>\n")
        for (ch in td.unitsPerChannel.indices) {
            w.write("    <Channel Index=\"$ch\" Value=\"${td.unitsPerChannel[ch]}\" />\n")
        }
        w.write("  </Section-TimeDelay>\n")
    }

    private fun writeLevels(w: StringWriter, levels: LevelSettings) {
        w.write("  <Section-GainLevel>\n")
        for (ch in levels.rawLevels.indices) {
            w.write(
                "    <Channel Index=\"$ch\" Value=\"${levels.rawLevels[ch]}\"" +
                        " Muted=\"${levels.mutes[ch]}\" />\n",
            )
        }
        w.write("  </Section-GainLevel>\n")
    }

    private fun writePhase(w: StringWriter, p: PhaseSettings) {
        w.write("  <Section-Phaseshift Mask=\"${p.invertMask}\" />\n")
    }

    private fun writeFilters(w: StringWriter, fb: Preset.FilterBank) {
        w.write("  <Section-Filters>\n")
        for ((pairIndex, pair) in fb.pairs.withIndex()) {
            w.write("    <Pair Index=\"$pairIndex\">\n")
            writeFilterChannel(w, "A", pair.channelA)
            writeFilterChannel(w, "B", pair.channelB)
            w.write("    </Pair>\n")
        }
        w.write("  </Section-Filters>\n")
    }

    private fun writeFilterChannel(w: StringWriter, channel: String, list: List<BiQuadFilter>) {
        w.write("      <Channel Name=\"$channel\">\n")
        for ((index, f) in list.withIndex()) {
            w.write(
                "        <Filter Index=\"$index\" Enabled=\"${f.enabled}\" Type=\"${f.type}\"" +
                        " SlewRate=\"${f.slewRate}\" QSelection=\"${f.qSelection}\"" +
                        " FilterFrequence=\"${f.frequencyHz}\" Q-Factor=\"${f.q}\"" +
                        " Gain=\"${f.gainDb}\" />\n",
            )
        }
        w.write("      </Channel>\n")
    }

    private fun writeEqs(w: StringWriter, eq: Preset.EqBank) {
        w.write("  <Section-EQ>\n")
        for ((pairIndex, pair) in eq.pairs.withIndex()) {
            w.write("    <Pair Index=\"$pairIndex\">\n")
            writeEqChannel(w, "A", pair.channelA)
            writeEqChannel(w, "B", pair.channelB)
            w.write("    </Pair>\n")
        }
        w.write("  </Section-EQ>\n")
    }

    private fun writeEqChannel(w: StringWriter, channel: String, list: List<EqBand>) {
        w.write("      <Channel Name=\"$channel\">\n")
        for ((index, b) in list.withIndex()) {
            w.write(
                "        <Band Index=\"$index\" Enabled=\"${b.enabled}\"" +
                        " FilterFrequence=\"${b.frequencyHz}\" Q-Factor=\"${b.q}\"" +
                        " Gain=\"${b.gainDb}\" />\n",
            )
        }
        w.write("      </Channel>\n")
    }

    private fun writeMixer(w: StringWriter, mixer: MixerSettings) {
        w.write("  <Mixer-Settings VolumeAdaption=\"${mixer.volumeAdaption}\" Delay=\"${mixer.delay}\">\n")
        for ((i, input) in mixer.inputs.withIndex()) {
            w.write(
                "    <Input Index=\"$i\" Threshold=\"${input.threshold}\"" +
                        " Enabled=\"${input.enabled}\">\n",
            )
            w.write("      <Matrix>${input.matrix.joinToString(",")}</Matrix>\n")
            w.write("    </Input>\n")
        }
        w.write("  </Mixer-Settings>\n")
    }

    // ---- parsers (DOM) ----

    private fun parseTimeDelay(node: Element): TimeDelaySettings {
        val mm = IntArray(TimeDelaySettings.CHANNEL_COUNT)
        for (child in node.elementChildren()) {
            if (child.tagName != "Channel") continue
            val idx = child.intAttr("Index")
            val v = child.intAttr("Value")
            if (idx in mm.indices) mm[idx] = v
        }
        return TimeDelaySettings(mm)
    }

    private fun parseLevels(node: Element): LevelSettings {
        val raw = IntArray(LevelSettings.CHANNEL_COUNT) { LevelSettings.DEFAULT_RAW }
        val mute = BooleanArray(LevelSettings.CHANNEL_COUNT)
        for (child in node.elementChildren()) {
            if (child.tagName != "Channel") continue
            val idx = child.intAttr("Index")
            if (idx in raw.indices) {
                raw[idx] = child.intAttr("Value", default = LevelSettings.DEFAULT_RAW)
                mute[idx] = child.boolAttr("Muted")
            }
        }
        return LevelSettings(rawLevels = raw, mutes = mute)
    }

    private fun parsePhase(node: Element): PhaseSettings =
        PhaseSettings(invertMask = node.intAttr("Mask"))

    private fun parseFilters(node: Element): Preset.FilterBank {
        val pairs = MutableList(Preset.FilterBank.PAIR_COUNT) { Preset.FilterBank.FilterPair() }
        for (pairNode in node.elementChildren()) {
            if (pairNode.tagName != "Pair") continue
            val pairIndex = pairNode.intAttr("Index", default = -1)
            if (pairIndex !in pairs.indices) continue
            val workingA = MutableList(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() }
            val workingB = MutableList(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() }
            for (channelNode in pairNode.elementChildren()) {
                if (channelNode.tagName != "Channel") continue
                val side = channelNode.getAttribute("Name")
                val target = if (side == "A") workingA else workingB
                for (filterNode in channelNode.elementChildren()) {
                    if (filterNode.tagName != "Filter") continue
                    val idx = filterNode.intAttr("Index", default = -1)
                    if (idx in 0 until Preset.FilterBank.FILTERS_PER_PAIR) {
                        target[idx] = parseFilter(filterNode)
                    }
                }
            }
            pairs[pairIndex] = Preset.FilterBank.FilterPair(workingA.toList(), workingB.toList())
        }
        return Preset.FilterBank(pairs)
    }

    private fun parseFilter(node: Element): BiQuadFilter = BiQuadFilter(
        enabled = node.boolAttr("Enabled"),
        type = node.enumAttr("Type", BiQuadFilter.FilterType.HighPass),
        slewRate = node.enumAttr("SlewRate", BiQuadFilter.SlewRate.Undefined),
        qSelection = node.enumAttr("QSelection", BiQuadFilter.QSelection.Undefined),
        frequencyHz = node.intAttr("FilterFrequence", default = 1000),
        q = node.doubleAttr("Q-Factor", default = 0.707),
        gainDb = node.floatAttr("Gain", default = 0f),
    )

    private fun parseEqs(node: Element): Preset.EqBank {
        val pairs = MutableList(Preset.EqBank.PAIR_COUNT) { Preset.EqBank.EqPair() }
        for (pairNode in node.elementChildren()) {
            if (pairNode.tagName != "Pair") continue
            val pairIndex = pairNode.intAttr("Index", default = -1)
            if (pairIndex !in pairs.indices) continue
            val workingA = MutableList(Preset.EqBank.BANDS_PER_PAIR) { EqBand() }
            val workingB = MutableList(Preset.EqBank.BANDS_PER_PAIR) { EqBand() }
            for (channelNode in pairNode.elementChildren()) {
                if (channelNode.tagName != "Channel") continue
                val side = channelNode.getAttribute("Name")
                val target = if (side == "A") workingA else workingB
                for (bandNode in channelNode.elementChildren()) {
                    if (bandNode.tagName != "Band") continue
                    val idx = bandNode.intAttr("Index", default = -1)
                    if (idx in 0 until Preset.EqBank.BANDS_PER_PAIR) {
                        target[idx] = EqBand(
                            enabled = bandNode.boolAttr("Enabled"),
                            frequencyHz = bandNode.intAttr("FilterFrequence", default = 1000),
                            q = bandNode.doubleAttr("Q-Factor", default = 1.0),
                            gainDb = bandNode.floatAttr("Gain", default = 0f),
                        )
                    }
                }
            }
            pairs[pairIndex] = Preset.EqBank.EqPair(workingA.toList(), workingB.toList())
        }
        return Preset.EqBank(pairs)
    }

    private fun parseMixer(node: Element): MixerSettings {
        val inputs = MutableList(MixerSettings.INPUT_COUNT) { MixerSettings.MixerInput() }
        val volumeAdaption = node.boolAttr("VolumeAdaption")
        val delay = node.intAttr("Delay", default = 0)
        for (inputNode in node.elementChildren()) {
            if (inputNode.tagName != "Input") continue
            val idx = inputNode.intAttr("Index", default = -1)
            if (idx !in inputs.indices) continue
            val threshold = inputNode.intAttr("Threshold", default = 0)
            val enabled = inputNode.boolAttr("Enabled")
            var matrix = IntArray(MixerSettings.MATRIX_CELLS)
            for (matrixNode in inputNode.elementChildren()) {
                if (matrixNode.tagName == "Matrix") {
                    val parsed =
                        matrixNode.textContent.split(',').mapNotNull { it.trim().toIntOrNull() }
                    if (parsed.size == MixerSettings.MATRIX_CELLS) matrix = parsed.toIntArray()
                }
            }
            inputs[idx] =
                MixerSettings.MixerInput(matrix = matrix, threshold = threshold, enabled = enabled)
        }
        return MixerSettings(inputs = inputs, volumeAdaption = volumeAdaption, delay = delay)
    }

    // ---- DOM helpers ----

    private fun Element.elementChildren(): Sequence<Element> = sequence {
        val list: NodeList = childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) yield(n as Element)
        }
    }

    private fun Element.intAttr(name: String, default: Int = 0): Int =
        getAttribute(name).takeIf { it.isNotEmpty() }?.toIntOrNull() ?: default

    private fun Element.doubleAttr(name: String, default: Double = 0.0): Double =
        getAttribute(name).takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: default

    private fun Element.floatAttr(name: String, default: Float = 0f): Float =
        getAttribute(name).takeIf { it.isNotEmpty() }?.toFloatOrNull() ?: default

    private fun Element.boolAttr(name: String): Boolean =
        getAttribute(name).equals("true", ignoreCase = true)

    private inline fun <reified E : Enum<E>> Element.enumAttr(name: String, default: E): E {
        val value = getAttribute(name).takeIf { it.isNotEmpty() } ?: return default
        return runCatching { enumValueOf<E>(value) }.getOrDefault(default)
    }

    companion object {
        const val MIME_TYPE = "application/xml"
        const val FILE_EXTENSION = "xml"
    }
}
