package com.github.iscle.gladendsp.ui.feature.devices

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.data.bluetooth.BluetoothScanner
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    onConnect: (address: String, alias: String?) -> Unit,
    onPickModel: () -> Unit,
    viewModel: DevicesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var scanAfterGrant by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.refreshPermissions()
        if (scanAfterGrant) {
            scanAfterGrant = false
            viewModel.startScan()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, lifecycleOwner) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopScan() }
    }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(message); viewModel.dismissError() }
    }

    val hasDevices =
        state.saved.isNotEmpty() || state.paired.isNotEmpty() || state.usbDevices.isNotEmpty()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Devices") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        floatingActionButton = {
            if (hasDevices && !state.isScanning) {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (state.hasBtPermission) {
                            viewModel.startScan()
                        } else {
                            scanAfterGrant = true
                            permissionLauncher.launch(viewModel.requiredPermissions)
                        }
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null) },
                    text = { Text("Scan") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        when {
            // Permission gate only when there's no other way to connect — USB devices
            // and remembered devices keep the list visible even when BT was skipped.
            !state.hasBtPermission && !hasDevices -> PermissionRequiredState(
                padding = innerPadding,
                onGrant = { permissionLauncher.launch(viewModel.requiredPermissions) },
                onPickModel = onPickModel,
            )

            !hasDevices -> NoDevicesState(
                padding = innerPadding,
                onScan = viewModel::startScan,
                onPickModel = onPickModel,
            )

            else -> DevicesList(
                padding = innerPadding,
                state = state,
                onConnect = onConnect,
                onRename = viewModel::rename,
                onForget = viewModel::forget,
                onGrantBluetooth = { permissionLauncher.launch(viewModel.requiredPermissions) },
            )
        }

        if (state.isScanning || state.discovered.isNotEmpty()) {
            ScanSheet(
                discovered = state.discovered,
                savedAddresses = state.saved.map { it.btAddress }.toSet(),
                isScanning = state.isScanning,
                onConnect = { device ->
                    viewModel.stopScan()
                    onConnect(device.address, device.name)
                },
                onDismiss = viewModel::stopScan,
            )
        }
    }
}

@Composable
private fun PermissionRequiredState(
    padding: PaddingValues,
    onGrant: () -> Unit,
    onPickModel: () -> Unit,
) {
    CenteredState(
        padding = padding,
        icon = Icons.Default.PermDeviceInformation,
        title = "No DSP yet",
        subtitle = "Plug in a USB DSP, grant Bluetooth access to scan wirelessly, " +
            "or pick a model to set up presets offline.",
        primary = { Button(onClick = onGrant) { Text("Grant Bluetooth access") } },
        secondary = {
            TextButton(onClick = onPickModel) { Text("Use without a device") }
        },
    )
}

@Composable
private fun NoDevicesState(
    padding: PaddingValues,
    onScan: () -> Unit,
    onPickModel: () -> Unit,
) {
    CenteredState(
        padding = padding,
        icon = Icons.Default.PermDeviceInformation,
        title = "No DSP yet",
        subtitle = "Plug in a USB DSP, scan for one over Bluetooth, " +
            "or pick a model to set up presets offline.",
        primary = {
            Button(onClick = onScan) {
                Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Scan for devices")
            }
        },
        secondary = {
            TextButton(onClick = onPickModel) { Text("Use without a device") }
        },
    )
}

@Composable
private fun CenteredState(
    padding: PaddingValues,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    primary: @Composable () -> Unit,
    secondary: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        primary()
        Spacer(Modifier.height(8.dp))
        secondary()
    }
}

@Composable
private fun DevicesList(
    padding: PaddingValues,
    state: DevicesUiState,
    onConnect: (address: String, alias: String?) -> Unit,
    onRename: (address: String, alias: String?) -> Unit,
    onForget: (address: String) -> Unit,
    onGrantBluetooth: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.saved.isNotEmpty()) {
            item { SectionLabel("Remembered devices") }
            items(state.saved, key = { "saved:${it.btAddress}" }) { dev ->
                SavedDeviceRow(
                    device = dev,
                    onConnect = { onConnect(dev.btAddress, dev.alias) },
                    onRename = { onRename(dev.btAddress, it) },
                    onForget = { onForget(dev.btAddress) },
                )
            }
        }

        // Remembered devices have their own row above — keep them out of the
        // secondary sections so a connected device isn't listed twice.
        val savedAddresses = state.saved.mapTo(HashSet()) { it.btAddress }
        val unsavedPaired = state.paired.filter { it.address !in savedAddresses }
        item { SectionLabel("Paired Bluetooth devices") }
        if (unsavedPaired.isNotEmpty()) {
            items(unsavedPaired, key = { "paired:${it.address}" }) { paired ->
                PairedRow(
                    paired = paired,
                    onConnect = { onConnect(paired.address, paired.name) },
                )
            }
        } else {
            item {
                EmptySectionPlaceholder(
                    text = if (!state.hasBtPermission) {
                        "Bluetooth access isn't granted — paired devices are hidden."
                    } else {
                        "No paired Bluetooth devices found. Pair your DSP in Android settings, " +
                            "or use the Scan button to look for one nearby."
                    },
                    // Suppress the enable-Bluetooth CTA when USB has something connectable;
                    // those users explicitly opted out of Bluetooth during onboarding.
                    action = if (!state.hasBtPermission && state.usbDevices.isEmpty()) {
                        { TextButton(onClick = onGrantBluetooth) { Text("Enable Bluetooth") } }
                    } else null,
                )
            }
        }

        val visibleUsb = state.usbDevices.filter { it.address !in savedAddresses }
        item { SectionLabel("USB serial devices") }
        if (visibleUsb.isNotEmpty()) {
            items(visibleUsb, key = { "usb:${it.address}" }) { usb ->
                UsbDeviceRow(
                    device = usb,
                    onConnect = { onConnect(usb.address, usb.displayName) },
                )
            }
        } else {
            item {
                EmptySectionPlaceholder(
                    text = "No USB DSP connected. Plug one in to see it here.",
                    action = null,
                )
            }
        }
    }
}

@Composable
private fun EmptySectionPlaceholder(text: String, action: (@Composable () -> Unit)?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (action != null) {
                Spacer(Modifier.height(4.dp))
                action()
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSheet(
    discovered: List<BluetoothScanner.Discovered>,
    savedAddresses: Set<String>,
    isScanning: Boolean,
    onConnect: (BluetoothScanner.Discovered) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isScanning) "Scanning…" else "Found devices",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) {
                    Text(if (isScanning) "Stop" else "Close")
                }
            }
            if (isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (discovered.isEmpty()) {
                Text(
                    "No devices yet. Make sure your DSP is powered on and in range.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(discovered, key = { it.address }) { device ->
                        DiscoveredRow(
                            device = device,
                            alreadySaved = device.address in savedAddresses,
                            onConnect = { onConnect(device) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DiscoveredRow(
    device: BluetoothScanner.Discovered,
    alreadySaved: Boolean,
    onConnect: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.Bluetooth, contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(device.name ?: device.address, style = MaterialTheme.typography.titleMedium)
                val secondary = buildString {
                    append(device.address)
                    if (device.bonded) append(" • paired")
                    if (alreadySaved) append(" • saved")
                }
                Text(
                    secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onConnect) { Text("Connect") }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun SavedDeviceRow(
    device: SavedDevice,
    onConnect: () -> Unit,
    onRename: (String?) -> Unit,
    onForget: () -> Unit,
) {
    var renameOpen by remember { mutableStateOf(false) }
    var aliasInput by remember(device.alias) { mutableStateOf(device.alias.orEmpty()) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.alias ?: device.btAddress, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${device.model.displayName} • FW ${device.firmwareVersion} • ${device.sampleRateHz / 1000} kHz",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { renameOpen = true }) { Text("Rename") }
            Button(onClick = onConnect) { Text("Connect") }
            LongPressHint(text = "Remove this device from the saved list") {
                IconButton(onClick = onForget) {
                    Icon(Icons.Default.Delete, contentDescription = "Forget")
                }
            }
        }
    }

    if (renameOpen) {
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text("Rename device") },
            text = {
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    singleLine = true,
                    label = { Text("Friendly name") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(aliasInput.takeIf { it.isNotBlank() })
                    renameOpen = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameOpen = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PairedRow(
    paired: BluetoothPairedDevices.PairedDevice,
    onConnect: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(paired.name ?: paired.address, style = MaterialTheme.typography.titleMedium)
                Text(
                    paired.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onConnect) { Text("Connect") }
        }
    }
}

@Composable
private fun UsbDeviceRow(
    device: com.github.iscle.gladendsp.data.transport.UsbSerialDevices.Available,
    onConnect: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "USB · vid 0x%04x · pid 0x%04x".format(device.vendorId, device.productId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!device.hasPermission) {
                    Text(
                        "Permission will be requested on connect",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(onClick = onConnect) { Text("Connect") }
        }
    }
}
