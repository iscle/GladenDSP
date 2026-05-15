package com.github.iscle.gladendsp.ui.feature.connecting

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.data.transport.UsbSerialTransport
import com.github.iscle.gladendsp.domain.connection.ConnectionState

/**
 * Full-screen replacement for the old connect-time spinner. Watches
 * [ConnectionState] and routes onward when [ConnectionState.Connected] arrives,
 * or surfaces an inline error with retry / cancel buttons otherwise.
 */
@Composable
fun ConnectingScreen(
    address: String,
    alias: String?,
    onConnected: () -> Unit,
    onCancelled: () -> Unit,
    viewModel: ConnectingViewModel = hiltViewModel(),
) {
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()

    LaunchedEffect(address) { viewModel.start(address, alias) }
    LaunchedEffect(connection) {
        if (connection is ConnectionState.Connected) onConnected()
    }

    val cancel = {
        viewModel.cancel()
        onCancelled()
    }
    BackHandler(onBack = cancel)

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 32.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val isUsb = address.startsWith(UsbSerialTransport.USB_ADDRESS_PREFIX)
            val isError = connection is ConnectionState.Error

            PulsingIcon(
                icon = when {
                    isError -> Icons.Default.ErrorOutline
                    isUsb -> Icons.Default.Usb
                    else -> Icons.Default.Bluetooth
                },
                paused = isError,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )

            Spacer(Modifier.height(28.dp))

            AnimatedContent(
                targetState = phaseTitle(connection),
                transitionSpec = {
                    (fadeIn(tween(220)) togetherWith fadeOut(tween(180)))
                },
                label = "phase-title",
            ) { title ->
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = alias ?: address,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(28.dp))

            when (val c = connection) {
                is ConnectionState.Error -> ErrorBlock(
                    message = c.message,
                    onRetry = { viewModel.retry(address, alias) },
                    onCancel = cancel,
                )
                ConnectionState.Disconnected -> CancelOnlyBlock(onCancel = cancel)
                else -> ProgressBlock(onCancel = cancel)
            }
        }
    }
}

private fun phaseTitle(state: ConnectionState): String = when (state) {
    is ConnectionState.Connecting -> "Opening connection…"
    is ConnectionState.Handshaking -> "Identifying device…"
    is ConnectionState.Connected -> "Connected"
    is ConnectionState.OfflineEditing -> "Offline editing"
    is ConnectionState.Error -> "Couldn't connect"
    ConnectionState.Disconnected -> "Starting…"
}

@Composable
private fun PulsingIcon(icon: ImageVector, paused: Boolean, tint: androidx.compose.ui.graphics.Color) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val alpha by infinite.animateFloat(
        initialValue = if (paused) 1f else 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alpha",
    )
    val scale by infinite.animateFloat(
        initialValue = if (paused) 1f else 0.9f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scale",
    )
    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(72.dp)
                .scale(if (paused) 1f else scale)
                .graphicsLayer { this.alpha = if (paused) 1f else alpha },
        )
    }
}

@Composable
private fun ProgressBlock(onCancel: () -> Unit) {
    LinearProgressIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp),
    )
    Spacer(Modifier.height(20.dp))
    TextButton(onClick = onCancel) { Text("Cancel") }
}

@Composable
private fun CancelOnlyBlock(onCancel: () -> Unit) {
    TextButton(onClick = onCancel) { Text("Back") }
}

@Composable
private fun ErrorBlock(message: String, onRetry: () -> Unit, onCancel: () -> Unit) {
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onCancel) { Text("Back") }
        OutlinedButton(onClick = onRetry) { Text("Try again") }
    }
}
