package com.github.iscle.gladendsp.ui.feature.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold

/**
 * Sits between Devices (connect) and Home. Prompts the user to choose how the
 * just-connected device should reconcile with the phone's stored config:
 *   - Download: copy device → phone
 *   - Keep: copy phone → device
 *   - Reset: factory-default both sides
 * Back navigation disconnects and returns to the Devices screen.
 */
@Composable
fun SyncOnConnectScreen(
    onCompleted: () -> Unit,
    onCancelled: () -> Unit,
    viewModel: SyncOnConnectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmKeep by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    LaunchedEffect(state.completed) {
        if (state.completed) onCompleted()
    }

    val backDisabled = state.runningAction != null
    BackHandler(enabled = !backDisabled) {
        viewModel.cancelAndDisconnect()
        onCancelled()
    }

    FeatureScaffold(
        title = "Sync configuration",
        subtitle = "Choose which side wins",
        onBack = {
            if (!backDisabled) {
                viewModel.cancelAndDisconnect()
                onCancelled()
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "A device is connected. The configuration on the device may differ " +
                    "from what's stored on this phone — pick which side should be kept.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ActionCard(
                icon = Icons.Default.CloudDownload,
                title = "Download from device",
                description = "Replace the phone's saved presets with what's currently on the device.",
                actionLabel = "Download",
                running = state.runningAction == SyncOnConnectViewModel.Action.Download,
                enabled = state.runningAction == null,
                onClick = { viewModel.run(SyncOnConnectViewModel.Action.Download) },
            )
            ActionCard(
                icon = Icons.Default.PhoneAndroid,
                title = "Keep phone configuration",
                description = "Upload this phone's saved presets to the device, overwriting what's there.",
                actionLabel = "Upload",
                running = state.runningAction == SyncOnConnectViewModel.Action.Keep,
                enabled = state.runningAction == null,
                onClick = { confirmKeep = true },
            )
            ActionCard(
                icon = Icons.Default.RestartAlt,
                title = "Reset to factory defaults",
                description = "Erase presets on both the device and this phone. Cannot be undone.",
                actionLabel = "Reset",
                running = state.runningAction == SyncOnConnectViewModel.Action.Reset,
                enabled = state.runningAction == null,
                destructive = true,
                onClick = { confirmReset = true },
            )

            Spacer(Modifier.height(8.dp))

            state.error?.let { msg ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Something went wrong",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(msg, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = viewModel::dismissError) { Text("Dismiss") }
                        }
                    }
                }
            }
        }
    }

    if (confirmKeep) {
        ConfirmDialog(
            title = "Overwrite device?",
            message = "The device's current configuration will be replaced with the one on this phone.",
            confirmLabel = "Upload",
            destructive = false,
            onConfirm = {
                confirmKeep = false
                viewModel.run(SyncOnConnectViewModel.Action.Keep)
            },
            onDismiss = { confirmKeep = false },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset to factory defaults?",
            message = "All four presets on the device will be reset and the phone's saved " +
                "configuration will be erased. This cannot be undone.",
            confirmLabel = "Reset",
            destructive = true,
            onConfirm = {
                confirmReset = false
                viewModel.run(SyncOnConnectViewModel.Action.Reset)
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun ActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String,
    running: Boolean,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(if (running) "…" else actionLabel)
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
