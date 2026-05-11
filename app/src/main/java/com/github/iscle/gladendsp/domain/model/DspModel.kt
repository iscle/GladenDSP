package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * One of the eight DSP variants supported by the Windows app
 * (port of `Gladen.Six2Eight.RunningMode`).
 *
 * `identTx` is the 4-byte ASCII tag the host sends in opcode 0x80;
 * `identRx` is the tag the device echoes back when [identTx] differs (only D26).
 *
 * Channel counts come from the Windows app's per-mode UI logic. They are
 * the maximum addressable channels on the device — features like 8V or
 * "D24 skips ch 4/5" are encoded in [capabilities].
 */
@Serializable
sealed class DspModel(
    val key: String,
    val displayName: String,
    val identTx: String,
    val identRx: String = identTx,
    val outputChannels: Int,
    val inputChannels: Int,
    val capabilities: Capabilities,
) {

    @Serializable
    data object Mode4to6 : DspModel(
        key = "4to6",
        displayName = "4to6",
        identTx = "4to6",
        outputChannels = 6,
        inputChannels = 4,
        capabilities = Capabilities(supportsMixer = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object Mode6to8 : DspModel(
        key = "6to8",
        displayName = "6to8",
        identTx = "6to8",
        outputChannels = 8,
        inputChannels = 6,
        capabilities = Capabilities(supportsMixer = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object Mode6to8V8 : DspModel(
        key = "6to8v8",
        displayName = "6to8 V8",
        identTx = "6to8",
        outputChannels = 8,
        inputChannels = 6,
        capabilities = Capabilities(supportsMixer = true, is8V = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object ModeD24 : DspModel(
        key = "d24",
        displayName = "D2-100.4",
        identTx = "D2-4",
        outputChannels = 6,
        inputChannels = 4,
        // The PC app hides outputs 4/5 (zero-indexed) on this variant and
        // disables a couple of the mixer matrix cells, but the mixer feature
        // itself is still accessible.
        capabilities = Capabilities(supportsMixer = true, channelsToHide = setOf(4, 5)),
    )

    @Serializable
    data object ModeD26 : DspModel(
        key = "d26",
        displayName = "D2-80.6",
        identTx = "D2T",
        identRx = "D2-6",
        outputChannels = 6,
        inputChannels = 4,
        capabilities = Capabilities(supportsMixer = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object ModeD21304 : DspModel(
        key = "d21304",
        displayName = "One 130.4 DSP",
        identTx = "1304",
        outputChannels = 4,
        inputChannels = 4,
        capabilities = Capabilities(supportsMixer = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object ModeD608 : DspModel(
        key = "d608",
        displayName = "One 60.8 DSP",
        identTx = "60-8",
        outputChannels = 8,
        inputChannels = 6,
        capabilities = Capabilities(supportsMixer = true, channelsToHide = emptySet()),
    )

    @Serializable
    data object Mode6to8Pro : DspModel(
        key = "6t8p",
        displayName = "6to8 Pro",
        identTx = "6t8P",
        outputChannels = 8,
        inputChannels = 6,
        capabilities = Capabilities(
            supportsMixer = true,
            isPro = true,
            channelsToHide = emptySet()
        ),
    )

    @Serializable
    data class Capabilities(
        val supportsMixer: Boolean,
        val is8V: Boolean = false,
        val isPro: Boolean = false,
        val channelsToHide: Set<Int> = emptySet(),
    )

    companion object {
        /**
         * Deferred via [lazy] because `data object` subclasses of a sealed
         * class aren't initialized when the companion's static initializer
         * runs — accessing them eagerly there yields null.
         */
        val ALL: List<DspModel> by lazy {
            listOf(
                Mode4to6, Mode6to8, Mode6to8V8, ModeD24, ModeD26,
                ModeD21304, ModeD608, Mode6to8Pro,
            )
        }

        fun byKey(key: String): DspModel? = ALL.firstOrNull { it.key == key }

        /**
         * The PC handshake sends [identTx] and matches the reply against
         * [identRx]; this returns the model whose RX matches the bytes
         * just received (or null if no match).
         */
        fun fromIdentRx(rxBytes: ByteArray): DspModel? {
            val rxString = rxBytes.toString(Charsets.US_ASCII)
            return ALL.firstOrNull { it.identRx == rxString }
        }
    }
}
