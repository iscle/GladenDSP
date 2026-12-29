package com.github.iscle.gladendsp.ui.feature.sync

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.PrimaryButton
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton

/**
 * Decides which side is right when phone and processor meet: the presets in the
 * processor or the ones on the phone.
 */
@Composable
fun SyncScreen(onDone: () -> Unit, onBack: (() -> Unit)?, viewModel: SyncViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isDone) { if (state.isDone) onDone() }
    val leave = onBack ?: viewModel::disconnect
    BackHandler { if (state.transfer == null) leave() }
    SyncContent(state, viewModel::load, viewModel::send, viewModel::cancel, leave)
}

@Composable
private fun SyncContent(
    state: SyncUiState,
    onLoad: () -> Unit,
    onSend: (TuningSource) -> Unit,
    onCancel: () -> Unit,
    onLeave: () -> Unit,
) {
    val transfer = state.transfer
    if (transfer != null) {
        FlowScreen(
            title = if (transfer.isUpload) "Sending presets" else "Loading presets",
            subtitle = "The outputs are muted for a moment. Keep the phone connected.",
            footer = { SecondaryButton("Cancel", onCancel, Modifier.fillMaxWidth()) },
        ) {
            Panel {
                Text("${(transfer.progress * 100).toInt()} %", style = MaterialTheme.typography.displaySmall)
                LinearProgressIndicator(
                    progress = { transfer.progress },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
        return
    }

    var confirming by remember { mutableStateOf<TuningSource?>(null) }
    FlowScreen(
        title = state.deviceName,
        subtitle = if (state.isErased) {
            "This processor has no presets yet. Choose what to put on it."
        } else {
            "Load the presets from the processor and start tuning."
        },
        onBack = onLeave,
        footer = {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.isErased) {
                PrimaryButton("Write factory presets", { onSend(TuningSource.Defaults) })
            } else {
                PrimaryButton("Load from processor", onLoad)
            }
        },
    ) {
        Panel(title = "Or replace what is on it") {
            Hint("All four presets of the processor are overwritten.")
            state.copies.thisDeviceEditedAt?.let { editedAt ->
                val age = DateUtils.getRelativeTimeSpanString(editedAt)
                ActionRow(
                    title = "Send this phone's copy",
                    description = "Saved $age" + if (state.copies.thisDeviceUnsent) " · has changes that never arrived" else "",
                    icon = Icons.Rounded.PhoneAndroid,
                    onClick = { confirming = TuningSource.ThisDevice },
                )
            }
            state.copies.offlineEditedAt?.let { editedAt ->
                ActionRow(
                    title = "Send the offline setup",
                    description = "Prepared for this model ${DateUtils.getRelativeTimeSpanString(editedAt)}",
                    icon = Icons.Rounded.UploadFile,
                    onClick = { confirming = TuningSource.Offline },
                )
            }
            if (!state.isErased) {
                ActionRow(
                    title = "Start from scratch",
                    description = "No filters, no delays, everything flat",
                    icon = Icons.Rounded.RestartAlt,
                    onClick = { confirming = TuningSource.Defaults },
                )
            }
        }
    }
    confirming?.let { source ->
        ConfirmDialog(
            title = "Overwrite the processor?",
            text = when (source) {
                TuningSource.Defaults ->
                    "All four presets are erased, crossovers included. Tweeters without a crossover can be damaged: " +
                        "turn the volume down first."
                else -> "All four presets on the processor are replaced. This cannot be undone."
            },
            confirmLabel = "Overwrite",
            destructive = true,
            onConfirm = { onSend(source) },
            onDismiss = { confirming = null },
        )
    }
}
