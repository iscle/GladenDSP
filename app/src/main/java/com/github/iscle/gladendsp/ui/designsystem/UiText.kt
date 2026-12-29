package com.github.iscle.gladendsp.ui.designsystem

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.Problem

/**
 * A sentence chosen by a ViewModel, which outlives a change of language and so
 * must not hold the words themselves.
 *
 * @property args values for the placeholders; a [UiText] among them is resolved too.
 */
data class UiText(@param:StringRes val id: Int, val args: List<Any> = emptyList()) {

    fun resolve(resources: Resources): String =
        resources.getString(id, *args.map { if (it is UiText) it.resolve(resources) else it }.toTypedArray())
}

@Composable
fun UiText.text(): String = resolve(LocalResources.current)

/** A full sentence, so that it can stand alone or follow another one. */
val Problem.text: UiText
    get() = when (this) {
        Problem.BluetoothPermissionMissing -> UiText(R.string.problem_bluetooth_permission)
        Problem.BluetoothOff -> UiText(R.string.problem_bluetooth_off)
        Problem.BluetoothUnreachable -> UiText(R.string.problem_bluetooth_unreachable)
        Problem.BluetoothLost -> UiText(R.string.problem_bluetooth_lost)
        Problem.SearchFailed -> UiText(R.string.problem_search_failed)
        Problem.UsbUnsupportedByPhone -> UiText(R.string.problem_usb_unsupported_by_phone)
        Problem.UsbNotPluggedIn -> UiText(R.string.problem_usb_not_plugged_in)
        Problem.UsbAdapterUnsupported -> UiText(R.string.problem_usb_adapter_unsupported)
        Problem.UsbAccessDenied -> UiText(R.string.problem_usb_access_denied)
        Problem.UsbOpenFailed -> UiText(R.string.problem_usb_open_failed)
        Problem.UsbUnplugged -> UiText(R.string.problem_usb_unplugged)
        Problem.LinkBroken -> UiText(R.string.problem_link_broken)
        Problem.NoDspFound -> UiText(R.string.problem_no_dsp_found)
        Problem.NotADsp -> UiText(R.string.problem_not_a_dsp)
        Problem.NotConnected -> UiText(R.string.problem_not_connected)
        Problem.NoAnswer -> UiText(R.string.problem_no_answer)
        Problem.StoppedAnswering -> UiText(R.string.problem_stopped_answering)
        Problem.UnreadableAnswer -> UiText(R.string.problem_unreadable_answer)
        Problem.NoPresets -> UiText(R.string.problem_no_presets)
        is Problem.Rejected -> UiText(R.string.problem_rejected, listOf(code))
        Problem.FileNotOpened -> UiText(R.string.problem_file_not_opened)
        Problem.FileNotWritten -> UiText(R.string.problem_file_not_written)
        Problem.FileTooBig -> UiText(R.string.problem_file_too_big)
        Problem.NotAPreset -> UiText(R.string.problem_not_a_preset)
        Problem.PresetDamaged -> UiText(R.string.problem_preset_damaged)
        Problem.PresetTooNew -> UiText(R.string.problem_preset_too_new)
        Problem.Unknown -> UiText(R.string.problem_unknown)
    }
