package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Panel

@Composable
fun PickModelScreen(onBack: () -> Unit, viewModel: PickModelViewModel = hiltViewModel()) {
    FlowScreen(
        title = stringResource(R.string.model_title),
        subtitle = stringResource(R.string.model_subtitle),
        onBack = onBack,
    ) {
        Panel {
            DspModel.entries.forEach { model ->
                ActionRow(model.displayName, { viewModel.pick(model) }, description = model.summary())
            }
        }
    }
}

@Composable
private fun DspModel.summary(): String = listOfNotNull(
    pluralStringResource(R.plurals.model_outputs, outputChannels, outputChannels),
    stringResource(R.string.model_input_equalizer).takeIf { hasInputEq },
    stringResource(R.string.model_optical_input).takeIf { hasOptical },
).joinToString(" · ")
