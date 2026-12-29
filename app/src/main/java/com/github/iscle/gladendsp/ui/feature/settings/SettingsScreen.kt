package com.github.iscle.gladendsp.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Format
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.PIN_LENGTH
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.PinField
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.designsystem.symbol
import com.github.iscle.gladendsp.ui.designsystem.text

@Composable
fun SettingsScreen(onBack: () -> Unit, onSyncAgain: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var choosingPin by remember { mutableStateOf(false) }
    var resettingRemote by remember { mutableStateOf(false) }

    FlowScreen(title = stringResource(R.string.settings_title), onBack = onBack) {
        state.message?.let { message ->
            Panel { ActionRow(message.text(), viewModel::messageShown, description = stringResource(R.string.settings_dismiss)) }
        }
        Panel(title = stringResource(R.string.settings_appearance)) {
            Segmented(
                options = ThemeMode.entries,
                selected = state.settings.theme,
                onSelect = viewModel::setTheme,
                label = {
                    when (it) {
                        ThemeMode.System -> stringResource(R.string.settings_theme_system)
                        ThemeMode.Light -> stringResource(R.string.settings_theme_light)
                        ThemeMode.Dark -> stringResource(R.string.settings_theme_dark)
                    }
                },
            )
        }
        Panel(title = stringResource(R.string.settings_delay_unit)) {
            Segmented(DelayUnit.entries, state.settings.delayUnit, viewModel::setDelayUnit, { it.symbol })
        }
        val device = state.device
        if (device == null) {
            Panel(title = stringResource(R.string.settings_offline)) {
                Hint(stringResource(R.string.settings_offline_text))
                ActionRow(stringResource(R.string.settings_offline_leave), viewModel::leave, icon = Icons.AutoMirrored.Rounded.Logout)
            }
        } else {
            DevicePanel(
                device,
                hasPin = state.hasPin,
                onSyncAgain = onSyncAgain,
                onSetPin = { choosingPin = true },
                onRemovePin = { viewModel.setPin(null) },
                onResetRemote = { resettingRemote = true },
                onDisconnect = viewModel::leave,
            )
        }
        Hint(stringResource(R.string.settings_font))
    }

    if (choosingPin) NewPinSheet(viewModel::setPin) { choosingPin = false }
    if (resettingRemote) {
        ConfirmDialog(
            title = stringResource(R.string.settings_remote_title),
            text = stringResource(R.string.settings_remote_confirm),
            confirmLabel = stringResource(R.string.reset),
            destructive = true,
            onConfirm = viewModel::resetRemote,
            onDismiss = { resettingRemote = false },
        )
    }
}

@Composable
private fun DevicePanel(
    device: DeviceInfo,
    hasPin: Boolean,
    onSyncAgain: () -> Unit,
    onSetPin: () -> Unit,
    onRemovePin: () -> Unit,
    onResetRemote: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Panel(title = device.model.displayName) {
        Fact(stringResource(R.string.settings_firmware), Format.decimal(device.firmwareVersion, 2))
        Fact(stringResource(R.string.settings_sample_rate), "${Format.decimal(device.sampleRateHz / 1000.0, 1)} kHz")
        Column {
            ActionRow(
                stringResource(R.string.settings_sync),
                onSyncAgain,
                description = stringResource(R.string.settings_sync_text),
                icon = Icons.Rounded.Sync,
            )
            if (hasPin) {
                ActionRow(
                    stringResource(R.string.settings_pin_remove),
                    onRemovePin,
                    description = stringResource(R.string.settings_pin_remove_text),
                    icon = Icons.Rounded.LockOpen,
                )
            } else {
                ActionRow(
                    stringResource(R.string.settings_pin_set),
                    onSetPin,
                    description = stringResource(R.string.settings_pin_set_text),
                    icon = Icons.Rounded.Lock,
                )
            }
            ActionRow(
                stringResource(R.string.settings_remote),
                onResetRemote,
                description = stringResource(R.string.settings_remote_text),
                icon = Icons.Rounded.SettingsRemote,
            )
            ActionRow(
                stringResource(R.string.settings_disconnect),
                onDisconnect,
                icon = Icons.AutoMirrored.Rounded.Logout,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

/** Asks twice: a mistyped PIN would lock the user out of their own processor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewPinSheet(onSet: (String) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(if (first == null) R.string.settings_pin_choose else R.string.settings_pin_repeat),
                style = MaterialTheme.typography.headlineSmall,
            )
            PinField(
                typed,
                isError = mismatch,
                onPinChange = { pin ->
                    mismatch = false
                    typed = pin
                    if (pin.length == PIN_LENGTH) {
                        when (first) {
                            null -> first = pin
                            pin -> {
                                onDismiss()
                                onSet(pin)
                            }
                            else -> {
                                first = null
                                mismatch = true
                            }
                        }
                        typed = ""
                    }
                },
            )
            Hint(stringResource(if (mismatch) R.string.settings_pin_mismatch else R.string.settings_pin_text))
        }
    }
}
