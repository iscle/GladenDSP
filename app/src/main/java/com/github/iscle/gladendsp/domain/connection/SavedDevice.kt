package com.github.iscle.gladendsp.domain.connection

import com.github.iscle.gladendsp.domain.model.DspModel

/** A processor the phone has connected to before. */
data class SavedDevice(
    val address: String,
    val alias: String?,
    val model: DspModel,
    val lastConnectedAt: Long,
)
