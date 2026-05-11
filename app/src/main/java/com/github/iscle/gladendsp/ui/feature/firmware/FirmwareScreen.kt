package com.github.iscle.gladendsp.ui.feature.firmware

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch

@Composable
fun FirmwareScreen(
    onBack: () -> Unit,
    viewModel: FirmwareViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmOpen by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.setPickedFile(uri)
    }

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(msg); viewModel.dismissError() }
    }

    FeatureScaffold(
        title = "Firmware update",
        subtitle = "Requires a real device connection",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Streams a firmware image to the connected DSP over opcode 0xB0.\n" +
                        "Treat this as risky: keep the device powered and the Bluetooth link" +
                        " in range until the upload completes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Image", style = MaterialTheme.typography.titleMedium)
                    if (state.pickedUri == null) {
                        Text("No file selected", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(
                            state.pickedName ?: "(unknown name)",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            "${state.pickedSize} bytes",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                            Text(if (state.pickedUri == null) "Pick file…" else "Replace…")
                        }
                        Button(
                            onClick = { confirmOpen = true },
                            enabled = state.isConnected && state.pickedUri != null && !state.isUploading,
                        ) { Text("Upload to DSP") }
                    }
                }
            }

            if (state.isUploading || state.isDone) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Progress", style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(
                            progress = { state.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = if (state.isDone) "Upload complete." else
                                "${state.sentBytes} / ${state.pickedSize} bytes",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            SnackbarHost(snackbar)
        }
    }

    if (confirmOpen) {
        AlertDialog(
            onDismissRequest = { confirmOpen = false },
            title = { Text("Flash firmware?") },
            text = {
                Text(
                    "This will overwrite the firmware on the connected DSP." +
                            " Make sure the device is powered and the link will stay" +
                            " stable for the next few minutes. A failed update can" +
                            " require manual recovery.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmOpen = false
                    viewModel.upload()
                }) { Text("Flash") }
            },
            dismissButton = { TextButton(onClick = { confirmOpen = false }) { Text("Cancel") } },
        )
    }
}
