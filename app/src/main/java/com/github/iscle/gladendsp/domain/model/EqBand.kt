package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * A single parametric EQ band. Maps to `Gladen.Core.DataStructs.Base.DataSingleEQ`.
 *
 * Five channel pairs × 30 bands = 150 EQ bands per preset. Each is just
 * a biquad with FilterType.EQ on the wire, but separated here for the
 * UI to address them by index in their respective channel pair.
 */
@Serializable
data class EqBand(
    val enabled: Boolean = false,
    val frequencyHz: Int = 1_000,
    val q: Double = 1.0,
    val gainDb: Float = 0f,
)
