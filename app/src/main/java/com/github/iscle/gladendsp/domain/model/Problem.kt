package com.github.iscle.gladendsp.domain.model

import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import java.io.IOException

/** What can go wrong, for the UI to put into the user's language. */
sealed interface Problem {
    // Reaching the adapter
    data object BluetoothPermissionMissing : Problem
    data object BluetoothOff : Problem
    data object BluetoothUnreachable : Problem
    data object BluetoothLost : Problem
    data object SearchFailed : Problem
    data object UsbUnsupportedByPhone : Problem
    data object UsbNotPluggedIn : Problem
    data object UsbAdapterUnsupported : Problem
    data object UsbAccessDenied : Problem
    data object UsbOpenFailed : Problem
    data object UsbUnplugged : Problem
    data object LinkBroken : Problem

    // Talking to the processor
    data object NoDspFound : Problem
    data object NotADsp : Problem
    data object NotConnected : Problem
    data object NoAnswer : Problem
    data object StoppedAnswering : Problem
    data object UnreadableAnswer : Problem
    data object NoPresets : Problem

    /** @property code the result code of the device; anything but 0 means it refused. */
    data class Rejected(val code: Int) : Problem

    // Preset files
    data object FileNotOpened : Problem
    data object FileNotWritten : Problem
    data object FileTooBig : Problem
    data object NotAPreset : Problem
    data object PresetDamaged : Problem
    data object PresetTooNew : Problem

    data object Unknown : Problem
}

/** Carries a [Problem] through a [Result]. Its message is only for the log. */
class ProblemException(val problem: Problem, cause: Throwable? = null) : IOException(problem.toString(), cause)

val Throwable.problem: Problem
    get() = when (this) {
        is ProblemException -> problem
        is UninitializedDeviceException -> Problem.NoPresets
        else -> Problem.Unknown
    }
