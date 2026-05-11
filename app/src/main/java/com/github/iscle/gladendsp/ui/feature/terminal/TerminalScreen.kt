package com.github.iscle.gladendsp.ui.feature.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TerminalScreen(
    onBack: () -> Unit,
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(msg); viewModel.dismissError() }
    }
    LaunchedEffect(state.entries.size) {
        if (state.entries.isNotEmpty()) listState.scrollToItem(state.entries.lastIndex)
    }

    FeatureScaffold(
        title = "Terminal",
        subtitle = "Status: ${state.statusLabel}",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Live frame log and raw-hex composer. Useful for reverse-engineering the protocol" +
                        " or sending one-off commands.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(modifier = Modifier
                .weight(1f)
                .fillMaxWidth()) {
                Box(Modifier
                    .fillMaxSize()
                    .padding(8.dp)) {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(state.entries) { entry ->
                            EntryRow(entry)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.composeInput,
                onValueChange = viewModel::setComposeInput,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Raw hex (e.g. 07 80 00 00 36 74 6F 38 0D 1F)") },
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.sendComposedFrame() }) { Text("Send") }
                OutlinedButton(onClick = { viewModel.clear() }) { Text("Clear log") }
            }

            SnackbarHost(snackbar)
        }
    }
}

@Composable
private fun EntryRow(entry: TerminalViewModel.LogEntry) {
    val arrow = if (entry.direction == TerminalViewModel.Direction.Tx) "→" else "←"
    val color = if (entry.direction == TerminalViewModel.Direction.Tx) {
        MaterialTheme.colorScheme.primary
    } else MaterialTheme.colorScheme.tertiary
    val bytes = entry.frame.encode().joinToString(" ") { String.format("%02X", it) }
    Text(
        text = "${formatTime(entry.timestamp)} $arrow $bytes",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = color,
    )
}

private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
private fun formatTime(ms: Long): String = timeFormat.format(Date(ms))
