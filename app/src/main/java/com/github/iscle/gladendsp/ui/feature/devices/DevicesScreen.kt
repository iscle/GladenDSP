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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.BluetoothStatus
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton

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
        title = "Connect",
        subtitle = "Choose the adapter your processor is plugged into.",
        footer = { SecondaryButton("Work without a device", onWorkOffline, Modifier.fillMaxWidth()) },
    ) {
        if (state.saved.isNotEmpty()) {
            Panel(title = "Your processors") {
                state.saved.forEach { known -> SavedDeviceRow(known, onConnect, onRename, onForget) }
            }
        }
        val usb = state.others.filter { it.kind == Adapter.Kind.Usb }
        Panel(title = "USB cable") {
            if (usb.isEmpty()) {
                Hint("Plug the adapter into your phone. It appears here on its own.")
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
        description = "${device.model.displayName} · " + if (known.isPluggedIn) "plugged in" else "last used $lastUsed",
        icon = if (known.isUsb) Icons.Rounded.Usb else Icons.Rounded.Bluetooth,
        onClick = { onConnect(device.address, device.alias) },
        trailing = {
            Box {
                IconButton({ menuOpen = true }) { Icon(Icons.Rounded.MoreVert, "More for ${device.label}") }
                DropdownMenu(menuOpen, { menuOpen = false }) {
                    DropdownMenuItem({ Text("Rename") }, { menuOpen = false; renaming = true })
                    DropdownMenuItem({ Text("Forget") }, { menuOpen = false; forgetting = true })
                }
            }
        },
    )
    if (renaming) RenameDialog(device, { onRename(device.address, it) }) { renaming = false }
    if (forgetting) {
        ConfirmDialog(
            title = "Forget ${device.label}?",
            text = "The presets this phone keeps for it are deleted too. The processor itself is not changed.",
            confirmLabel = "Forget",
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
        title = { Text("Name") },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text(device.model.displayName) })
        },
        confirmButton = {
            TextButton({
                onRename(name)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AdapterRow(adapter: Adapter, onConnect: (String, String?) -> Unit) {
    ActionRow(
        title = adapter.name ?: "Unnamed device",
        description = if (adapter.kind == Adapter.Kind.Nearby) "Nearby, not paired yet" else null,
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
        title = "Bluetooth",
        trailing = { if (state.isScanning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
    ) {
        when (state.bluetooth) {
            BluetoothStatus.Unavailable -> Hint("This phone has no Bluetooth. Use a USB cable instead.")

            BluetoothStatus.PermissionNeeded -> {
                Hint("Allow access to nearby devices to see your adapters.")
                SecondaryButton("Allow", { askPermission.launch(permissions) })
            }

            BluetoothStatus.Off -> {
                Hint("Bluetooth is off.")
                SecondaryButton("Turn on", { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) })
            }

            BluetoothStatus.Ready -> {
                val found = state.others.filter { it.kind != Adapter.Kind.Usb }
                if (found.isEmpty()) Hint("Pair the serial adapter in the Bluetooth settings, or search for it here.")
                found.forEach { AdapterRow(it, onConnect) }
                state.scanError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                SecondaryButton(
                    if (state.isScanning) "Searching…" else "Search nearby",
                    onScan,
                    icon = if (state.isScanning) Icons.AutoMirrored.Rounded.BluetoothSearching else Icons.Rounded.Search,
                    enabled = !state.isScanning,
                )
                TextButton({ context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                    Text("Open Bluetooth settings")
                }
            }
        }
    }
}
