package com.github.iscle.gladendsp.ui.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.dsp.FrequencyResponse
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.ui.designsystem.FlowScreen
import com.github.iscle.gladendsp.ui.designsystem.GraphCurve
import com.github.iscle.gladendsp.ui.designsystem.Hint
import com.github.iscle.gladendsp.ui.designsystem.Panel
import com.github.iscle.gladendsp.ui.designsystem.PrimaryButton
import com.github.iscle.gladendsp.ui.designsystem.ResponseGraph
import com.github.iscle.gladendsp.ui.theme.channelColor

@Composable
fun OnboardingScreen(onContinue: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    FlowScreen(
        title = stringResource(R.string.onboarding_title),
        subtitle = stringResource(R.string.onboarding_subtitle),
        footer = {
            PrimaryButton(stringResource(R.string.onboarding_start), onClick = {
                viewModel.complete()
                onContinue()
            })
        },
    ) {
        Panel { SampleGraph() }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Feature(Icons.Rounded.Cable, stringResource(R.string.onboarding_connect), stringResource(R.string.onboarding_connect_text))
            Feature(Icons.Rounded.GraphicEq, stringResource(R.string.onboarding_live), stringResource(R.string.onboarding_live_text))
            Feature(Icons.Rounded.CloudOff, stringResource(R.string.onboarding_offline), stringResource(R.string.onboarding_offline_text))
        }
    }
}

@Composable
private fun SampleGraph() {
    val axis = remember { FrequencyResponse.logAxis(120) }
    val curves = remember {
        val response = FrequencyResponse(48_000.0, axis)
        val preset = CrossoverTemplate.ThreeWaySub.applyTo(Preset())
        (0..3).map { response.ofChannel(preset, DspModel.Mode6to8, channel = it * 2) }
    }
    ResponseGraph(
        frequenciesHz = axis,
        curves = curves.mapIndexed { i, curve -> GraphCurve(curve, channelColor(i * 2), filled = true) },
        range = -36..12,
        description = stringResource(R.string.onboarding_graph),
        modifier = Modifier.fillMaxWidth().height(190.dp),
    )
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(text)
        }
    }
}
