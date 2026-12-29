package com.github.iscle.gladendsp.domain.model

/**
 * One of the eight processors supported by the Windows app
 * (`Gladen.Six2Eight.RunningMode`).
 *
 * [identTx] is the ASCII tag the host sends in the identification request and
 * [identRx] the one the device answers with; they only differ on the D2-80.6.
 *
 * Every model accepts the full preset on the wire. The flags below describe
 * what its hardware can actually use, i.e. what the Windows app leaves enabled.
 *
 * @property outputChannels channels the user can tune.
 * @property hasFullInputs whether inputs 5+6 and the input equalizer exist.
 * @property levelOffsetDb added to the attenuation when a level is shown; the
 *   8 V output stages have 6 dB of headroom above the nominal 0 dB.
 */
enum class DspModel(
    val key: String,
    val displayName: String,
    val identTx: String,
    val identRx: String = identTx,
    val outputChannels: Int = ChannelLayout.OUTPUT_COUNT,
    val hasFullInputs: Boolean = true,
    val hasOptical: Boolean = true,
    val levelOffsetDb: Int = 0,
) {
    Mode4to6("4to6", "4to6", "4to6", outputChannels = 6, hasFullInputs = false),
    Mode6to8("6to8", "6to8", "6to8"),
    Mode6to8V8("6to8v8", "6to8 V8", "6to8", levelOffsetDb = 6),
    ModeD24(
        "d24", "D2-100.4", "D2-4",
        outputChannels = 6, hasFullInputs = false, levelOffsetDb = 6,
    ),
    ModeD26("d26", "D2-80.6", "D2T", identRx = "D2-6"),
    ModeD21304(
        "d21304", "One 130.4 DSP", "1304",
        outputChannels = 6, hasFullInputs = false, hasOptical = false,
    ),
    ModeD608("d608", "One 60.8 DSP", "60-8", hasOptical = false),
    Mode6to8Pro("6t8p", "6to8 Pro", "6t8P", hasOptical = false);

    val outputs: IntRange get() = 0 until outputChannels
    val outputPairs: IntRange get() = 0 until outputChannels / 2
    val hasInputEq: Boolean get() = hasFullInputs

    /** Pairs that own equalizer bands, including the input equalizer where fitted. */
    val eqPairs: List<Int>
        get() = outputPairs.toList() + listOfNotNull(ChannelLayout.INPUT_EQ_PAIR.takeIf { hasInputEq })

    /** Mixer sources with their own routing matrix. */
    val mixerSources: List<MixerSource>
        get() = MixerSource.entries.filter { it != MixerSource.Optical || hasOptical }

    /** Physical input pairs that can feed the matrix, as matrix input indices. */
    val matrixInputs: List<Int>
        get() = (0 until MixerSettings.MATRIX_DIM).filter { input ->
            when (input) {
                MixerSettings.INPUT_56 -> hasFullInputs
                MixerSettings.INPUT_OPTICAL -> hasOptical
                else -> true
            }
        }

    fun levelDb(raw: Int): Double = levelOffsetDb - raw / 2.0

    fun levelRaw(db: Double): Int =
        Math.round((levelOffsetDb - db) * 2.0).toInt().coerceIn(LevelSettings.RAW_RANGE)

    /**
     * Factory level. Models with headroom start at 0 dB rather than wide open,
     * except the two line outputs of the D2-100.4.
     */
    fun defaultLevelRaw(channel: Int): Int = when {
        this == ModeD24 && channel in 4..5 -> 0
        else -> levelOffsetDb * 2
    }

    companion object {
        fun byKey(key: String): DspModel? = entries.firstOrNull { it.key == key }

        /**
         * The 6to8 and the 6to8 V8 share an identity tag; the device tells them
         * apart with the 8 V flag of the identification reply.
         */
        fun fromIdent(ident: String, is8V: Boolean): DspModel? =
            if (ident == Mode6to8.identRx) {
                if (is8V) Mode6to8V8 else Mode6to8
            } else {
                entries.firstOrNull { it.identRx == ident }
            }
    }
}
