package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.ui.designsystem.ActionRow
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.Panel

@Composable
fun PickModelScreen(onBack: () -> Unit, viewModel: PickModelViewModel = hiltViewModel()) {
    FlowScreen(
        title = "Which processor?",
        subtitle = "Prepare a setup now and send it when you are connected. Each model keeps its own.",
        onBack = onBack,
    ) {
        Panel {
            DspModel.entries.forEach { model ->
                ActionRow(model.displayName, { viewModel.pick(model) }, description = model.summary)
            }
        }
    }
}

private val DspModel.summary: String
    get() = listOfNotNull(
        "$outputChannels outputs",
        "input equalizer".takeIf { hasInputEq },
        "optical input".takeIf { hasOptical },
    ).joinToString(" · ")
