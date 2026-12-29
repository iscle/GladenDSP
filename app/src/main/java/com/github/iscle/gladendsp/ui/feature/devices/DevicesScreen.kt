package com.github.iscle.gladendsp.ui.feature.devices

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.BluetoothStatus
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton
import com.github.iscle.gladendsp.ui.designsystem.text

@Composable
fun DevicesScreen(
    onConnect: (address: String, name: String?) -> Unit,
    onWorkOffline: () -> Unit,
    viewModel: DevicesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { viewModel.stopScan() }
    }
    DevicesContent(
        state = state,
        permissions = viewModel.bluetoothPermissions,
        onConnect = onConnect,
        onWorkOffline = onWorkOffline,
        onRefresh = viewModel::refresh,
        onScan = viewModel::scan,
        onRename = viewModel::rename,
        onForget = viewModel::forget,
    )
}

@Composable
private fun DevicesContent(
    state: DevicesUiState,
    permissions: Array<String>,
    onConnect: (address: String, name: String?) -> Unit,
    onWorkOffline: () -> Unit,
    onRefresh: () -> Unit,
    onScan: () -> Unit,
    onRename: (address: String, name: String) -> Unit,
    onForget: (address: String) -> Unit,
) {
    FlowScreen(
        title = stringResource(R.string.devices_title),
        subtitle = stringResource(R.string.devices_subtitle),
        footer = { SecondaryButton(stringResource(R.string.devices_offline), onWorkOffline, Modifier.fillMaxWidth()) },
    ) {
        if (state.saved.isNotEmpty()) {
            Panel(title = stringResource(R.string.devices_saved)) {
                state.saved.forEach { known -> SavedDeviceRow(known, onConnect, onRename, onForget) }
            }
        }
        val usb = state.others.filter { it.kind == Adapter.Kind.Usb }
        Panel(title = stringResource(R.string.devices_usb)) {
            if (usb.isEmpty()) {
                Hint(stringResource(R.string.devices_usb_hint))
            }
            usb.forEach { AdapterRow(it, onConnect) }
        }
        BluetoothPanel(state, permissions, onConnect, onRefresh, onScan)
    }
}

@Composable
private fun SavedDeviceRow(
    known: DevicesUiState.KnownDevice,
    onConnect: (String, String?) -> Unit,
    onRename: (String, String) -> Unit,
    onForget: (String) -> Unit,
) {
    val device = known.device
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    val lastUsed = DateUtils.getRelativeTimeSpanString(device.lastConnectedAt)
    ActionRow(
        title = device.alias ?: device.model.displayName,
        description = if (known.isPluggedIn) {
            stringResource(R.string.devices_plugged_in, device.model.displayName)
        } else {
            stringResource(R.string.devices_last_used, device.model.displayName, lastUsed)
        },
        icon = if (known.isUsb) Icons.Rounded.Usb else Icons.Rounded.Bluetooth,
        onClick = { onConnect(device.address, device.alias) },
        trailing = {
            Box {
                IconButton({ menuOpen = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.devices_more, device.label)) }
                DropdownMenu(menuOpen, { menuOpen = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.devices_rename)) }, { menuOpen = false; renaming = true })
                    DropdownMenuItem({ Text(stringResource(R.string.devices_forget)) }, { menuOpen = false; forgetting = true })
                }
            }
        },
    )
    if (renaming) RenameDialog(device, { onRename(device.address, it) }) { renaming = false }
    if (forgetting) {
        ConfirmDialog(
            title = stringResource(R.string.devices_forget_title, device.label),
            text = stringResource(R.string.devices_forget_text),
            confirmLabel = stringResource(R.string.devices_forget),
            destructive = true,
            onConfirm = { onForget(device.address) },
            onDismiss = { forgetting = false },
        )
    }
}

private val SavedDevice.label get() = alias ?: model.displayName

@Composable
private fun RenameDialog(device: SavedDevice, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(device.alias.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.devices_name)) },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text(device.model.displayName) })
        },
        confirmButton = {
            TextButton({
                onRename(name)
                onDismiss()
            }) { Text(stringResource(R.string.devices_name_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AdapterRow(adapter: Adapter, onConnect: (String, String?) -> Unit) {
    ActionRow(
        title = adapter.name ?: stringResource(R.string.devices_unnamed),
        description = if (adapter.kind == Adapter.Kind.Nearby) stringResource(R.string.devices_nearby) else null,
        icon = if (adapter.kind == Adapter.Kind.Usb) Icons.Rounded.Usb else Icons.Rounded.Bluetooth,
        onClick = { onConnect(adapter.address, adapter.name) },
    )
}

@Composable
private fun BluetoothPanel(
    state: DevicesUiState,
    permissions: Array<String>,
    onConnect: (String, String?) -> Unit,
    onRefresh: () -> Unit,
    onScan: () -> Unit,
) {
    val context = LocalContext.current
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onRefresh()
    }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onRefresh() }
    Panel(
        title = stringResource(R.string.devices_bluetooth),
        trailing = { if (state.isScanning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
    ) {
        when (state.bluetooth) {
            BluetoothStatus.Unavailable -> Hint(stringResource(R.string.devices_bluetooth_unavailable))

            BluetoothStatus.PermissionNeeded -> {
                Hint(stringResource(R.string.devices_bluetooth_permission))
                SecondaryButton(stringResource(R.string.devices_bluetooth_allow), { askPermission.launch(permissions) })
            }

            BluetoothStatus.Off -> {
                Hint(stringResource(R.string.devices_bluetooth_off))
                SecondaryButton(stringResource(R.string.devices_bluetooth_turn_on), { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) })
            }

            BluetoothStatus.Ready -> {
                val found = state.others.filter { it.kind != Adapter.Kind.Usb }
                if (found.isEmpty()) Hint(stringResource(R.string.devices_bluetooth_empty))
                found.forEach { AdapterRow(it, onConnect) }
                state.scanError?.let {
                    Text(it.text.text(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                SecondaryButton(
                    stringResource(if (state.isScanning) R.string.devices_searching else R.string.devices_search),
                    onScan,
                    icon = if (state.isScanning) Icons.AutoMirrored.Rounded.BluetoothSearching else Icons.Rounded.Search,
                    enabled = !state.isScanning,
                )
                TextButton({ context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                    Text(stringResource(R.string.devices_bluetooth_settings))
                }
            }
        }
    }
}
