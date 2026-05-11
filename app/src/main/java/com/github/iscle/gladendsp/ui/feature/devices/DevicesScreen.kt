package com.github.iscle.gladendsp.ui.feature.devices

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import kotlinx.coroutines.launch

@Composable
fun DevicesScreen(
    onConnected: () -> Unit,
    onPickModel: () -> Unit,
    viewModel: DevicesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ -> viewModel.refreshPaired() }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(message); viewModel.dismissError() }
    }
    LaunchedEffect(state.connection) {
        if (state.connection is com.github.iscle.gladendsp.domain.connection.ConnectionState.Connected) {
            onConnected()
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Devices",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold
            )

            OfflineEntryCard(onPick = onPickModel)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.hasBtPermission && Build.VERSION.SDK_INT >= 31) {
                    Button(onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.BLUETOOTH_CONNECT,
                                Manifest.permission.BLUETOOTH_SCAN,
                            ),
                        )
                    }) { Text("Grant Bluetooth access") }
                }
                if (state.isConnecting) CircularProgressIndicator()
            }

            if (state.saved.isNotEmpty()) {
                Section("Remembered devices") {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.saved, key = { it.btAddress }) { dev ->
                            SavedDeviceRow(
                                device = dev,
                                onConnect = { viewModel.connect(dev.btAddress, dev.alias) },
                                onRename = { viewModel.rename(dev.btAddress, it) },
                                onForget = { viewModel.forget(dev.btAddress) },
                            )
                        }
                    }
                }
            }

            if (state.paired.isNotEmpty()) {
                Section("Paired Bluetooth devices") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.paired.forEach { paired ->
                            PairedRow(
                                paired = paired,
                                isAlreadySaved = state.saved.any { it.btAddress == paired.address },
                                onConnect = { viewModel.connect(paired.address, paired.name) },
                            )
                        }
                    }
                }
            } else if (state.hasBtPermission) {
                Text(
                    "No paired Bluetooth devices found. Pair your DSP in the system Bluetooth settings first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SnackbarHost(snackbar)
        }
    }
}

@Composable
private fun OfflineEntryCard(onPick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Use without a device",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Pick a DSP variant and set up presets offline. Sync when you connect later.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(onClick = onPick) { Text("Pick model") }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        content()
    }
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
            IconButton(onClick = onForget) {
                Icon(Icons.Filled.Delete, contentDescription = "Forget")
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
    isAlreadySaved: Boolean,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isAlreadySaved) {
                Text(
                    "Already saved",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Button(onClick = onConnect) { Text("Connect") }
            }
        }
    }
}
