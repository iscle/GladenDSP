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
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.ConfirmDialog
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.PrimaryButton
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton
import com.github.iscle.gladendsp.ui.designsystem.text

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
            title = stringResource(if (transfer.isUpload) R.string.sync_sending else R.string.sync_loading),
            subtitle = stringResource(R.string.sync_transfer_text),
            footer = { SecondaryButton(stringResource(R.string.cancel), onCancel, Modifier.fillMaxWidth()) },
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
            stringResource(R.string.sync_erased)
        } else {
            stringResource(R.string.sync_subtitle)
        },
        onBack = onLeave,
        footer = {
            state.error?.let { Text(it.text(), color = MaterialTheme.colorScheme.error) }
            if (state.isErased) {
                PrimaryButton(stringResource(R.string.sync_write_factory), { onSend(TuningSource.Defaults) })
            } else {
                PrimaryButton(stringResource(R.string.sync_load), onLoad)
            }
        },
    ) {
        Panel(title = stringResource(R.string.sync_replace)) {
            Hint(stringResource(R.string.sync_replace_text))
            state.copies.thisDeviceEditedAt?.let { editedAt ->
                val age = DateUtils.getRelativeTimeSpanString(editedAt)
                ActionRow(
                    title = stringResource(R.string.sync_send_phone),
                    description = stringResource(
                        if (state.copies.thisDeviceUnsent) R.string.sync_send_phone_unsent else R.string.sync_send_phone_text,
                        age,
                    ),
                    icon = Icons.Rounded.PhoneAndroid,
                    onClick = { confirming = TuningSource.ThisDevice },
                )
            }
            state.copies.offlineEditedAt?.let { editedAt ->
                ActionRow(
                    title = stringResource(R.string.sync_send_offline),
                    description = stringResource(R.string.sync_send_offline_text, DateUtils.getRelativeTimeSpanString(editedAt)),
                    icon = Icons.Rounded.UploadFile,
                    onClick = { confirming = TuningSource.Offline },
                )
            }
            if (!state.isErased) {
                ActionRow(
                    title = stringResource(R.string.sync_scratch),
                    description = stringResource(R.string.sync_scratch_text),
                    icon = Icons.Rounded.RestartAlt,
                    onClick = { confirming = TuningSource.Defaults },
                )
            }
        }
    }
    confirming?.let { source ->
        ConfirmDialog(
            title = stringResource(R.string.sync_overwrite_title),
            text = when (source) {
                TuningSource.Defaults ->
                    stringResource(R.string.sync_overwrite_defaults)
                else -> stringResource(R.string.sync_overwrite_text)
            },
            confirmLabel = stringResource(R.string.sync_overwrite),
            destructive = true,
            onConfirm = { onSend(source) },
            onDismiss = { confirming = null },
        )
    }
}
