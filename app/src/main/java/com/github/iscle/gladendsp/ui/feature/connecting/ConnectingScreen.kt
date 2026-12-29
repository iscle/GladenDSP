package com.github.iscle.gladendsp.ui.feature.connecting

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.PinField
import com.github.iscle.gladendsp.ui.designsystem.PrimaryButton
import com.github.iscle.gladendsp.ui.designsystem.SecondaryButton
import com.github.iscle.gladendsp.ui.designsystem.text
import com.github.iscle.gladendsp.ui.feature.connecting.ConnectingUiState.Phase

/** Shown from choosing an adapter until the processor behind it is ready to use. */
@Composable
fun ConnectingScreen(
    address: String,
    name: String?,
    onCancel: () -> Unit,
    viewModel: ConnectingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(address) { viewModel.start(address, name) }
    val cancel = {
        viewModel.cancel()
        onCancel()
    }
    BackHandler(onBack = cancel)
    ConnectingContent(state, name, viewModel::enterPin, viewModel::retry, cancel)
}

@Composable
private fun ConnectingContent(
    state: ConnectingUiState,
    name: String?,
    onPinChange: (String) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val phase = state.phase
    FlowScreen(
        title = when (phase) {
            is Phase.Failed -> stringResource(R.string.connecting_failed)
            Phase.PinNeeded -> stringResource(R.string.connecting_pin)
            else -> stringResource(R.string.connecting_title)
        },
        subtitle = when (phase) {
            is Phase.Failed -> phase.problem.text.text()
            Phase.PinNeeded -> stringResource(R.string.connecting_pin_text)
            else -> name
        },
        onBack = onCancel,
        footer = {
            if (phase is Phase.Failed) PrimaryButton(stringResource(R.string.connecting_retry), onRetry)
            SecondaryButton(
                stringResource(if (phase is Phase.Failed) R.string.connecting_other_device else R.string.cancel),
                onCancel,
                Modifier.fillMaxWidth(),
            )
        },
    ) {
        when (phase) {
            Phase.Opening, Phase.Identifying -> Panel {
                Step(stringResource(R.string.connecting_open_adapter), done = phase == Phase.Identifying, active = phase == Phase.Opening)
                Step(stringResource(R.string.connecting_find_processor), done = false, active = phase == Phase.Identifying)
            }

            Phase.PinNeeded -> {
                PinField(state.pin, onPinChange, isError = state.isPinWrong)
                if (state.isPinWrong) {
                    Text(stringResource(R.string.connecting_pin_wrong), color = MaterialTheme.colorScheme.error)
                }
            }

            is Phase.Failed -> Panel(title = stringResource(R.string.connecting_check)) {
                Hint(stringResource(R.string.connecting_check_power))
                Hint(stringResource(R.string.connecting_check_adapter))
                Hint(stringResource(R.string.connecting_check_others))
            }
        }
    }
}

@Composable
private fun Step(text: String, done: Boolean, active: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (active) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = if (done) stringResource(R.string.connecting_step_done) else null,
                Modifier.size(22.dp),
                tint = if (done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = if (done || active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
