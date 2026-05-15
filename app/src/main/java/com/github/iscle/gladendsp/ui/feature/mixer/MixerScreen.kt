package com.github.iscle.gladendsp.ui.feature.mixer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint

/**
 * Each preset has four routing **scenes**. The DSP runs the [Main] scene by
 * default and auto-switches to one of the trigger scenes ([Aux5], [Aux6],
 * [Optical]) when audio is detected at the matching physical input above
 * that scene's sensitivity threshold. When the trigger signal drops, the DSP
 * falls back to Main.
 *
 * Wire-wise all four scenes share the same opcode (port 1..4 → 16-byte
 * matrix) — the "trigger" semantics come from the threshold opcode (0x4F).
 */
internal enum class MixerSceneKind(
    val index: Int,
    val chipLabel: String,
    val sceneTitle: String,
    val sceneDescription: String,
    val sensitivityHint: String?,
) {
    Main(
        index = 0,
        chipLabel = "Main",
        sceneTitle = "Main routing",
        sceneDescription = "The default routing. The DSP plays this whenever none of the " +
            "trigger scenes below are active.",
        sensitivityHint = null,
    ),
    Aux5(
        index = 1,
        chipLabel = "Aux 5",
        sceneTitle = "Auto-switch on Input 5",
        sceneDescription = "When enabled, the DSP swaps to this routing as soon as it detects " +
            "audio on Input 5. It falls back to Main when the signal stops.",
        sensitivityHint = "Sensitivity — lower needs a stronger signal before the DSP will switch.",
    ),
    Aux6(
        index = 2,
        chipLabel = "Aux 6",
        sceneTitle = "Auto-switch on Input 6",
        sceneDescription = "When enabled, the DSP swaps to this routing as soon as it detects " +
            "audio on Input 6. It falls back to Main when the signal stops.",
        sensitivityHint = "Sensitivity — lower needs a stronger signal before the DSP will switch.",
    ),
    Optical(
        index = 3,
        chipLabel = "Optical",
        sceneTitle = "Auto-switch on SP-DIF",
        sceneDescription = "When enabled, the DSP swaps to this routing as soon as it detects " +
            "audio on the optical (SP-DIF) input. It falls back to Main when the signal stops.",
        sensitivityHint = "Sensitivity — lower needs a stronger digital signal before the DSP will switch.",
    ),
}

private val MIXER_SCENES = MixerSceneKind.entries.sortedBy { it.index }

@Composable
fun MixerScreen(
    onBack: () -> Unit,
    viewModel: MixerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Mixer",
        subtitle = "Default routing + auto-switch scenes",
        onBack = onBack,
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                !state.isEditable -> NotReadyMessage("Connect a DSP or pick a model to edit offline.")
                else -> MixerContent(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NotReadyMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MixerContent(state: MixerUiState, viewModel: MixerViewModel) {
    val selectedScene = MIXER_SCENES.firstOrNull { it.index == state.selectedInput }
        ?: MixerSceneKind.Main
    val input = state.mixer.inputs[selectedScene.index]

    // The whole screen is a single vertical scroller so that small handsets
    // (and landscape) never clip the matrix. Padding is applied here rather
    // than on the Scaffold's inner Box so the scroll bar sits flush with the
    // screen edge.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HowItWorksCard()

        SceneChipRow(
            selected = selectedScene,
            onSelect = { viewModel.selectInput(it.index) },
        )

        SceneControlsCard(
            scene = selectedScene,
            input = input,
            volumeAdaption = state.mixer.volumeAdaption,
            onSetEnabled = { viewModel.setInputEnabled(selectedScene.index, it) },
            onSetThreshold = { viewModel.setInputThreshold(selectedScene.index, it) },
            onSetVolumeAdaption = viewModel::setVolumeAdaption,
        )

        Text(
            "Routing for this scene",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "For every output channel pair, choose how much of each input channel pair " +
                "to mix in. Values are percentages — 100 % means \"all of it\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RoutingGroups(
            values = input.matrix,
            onChange = { cell, value -> viewModel.setMatrixCell(selectedScene.index, cell, value) },
        )

        // Tail spacer so the last row clears system bars on edge-to-edge
        // layouts. The Scaffold-supplied insets only cover the top.
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun HowItWorksCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "How the mixer works",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Each preset has four routing \"scenes\". The DSP plays the Main routing by " +
                    "default, and can auto-switch to one of the others when it detects audio " +
                    "at Input 5, Input 6, or the optical (SP-DIF) input. Pick a scene below " +
                    "to edit its trigger and routing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SceneChipRow(
    selected: MixerSceneKind,
    onSelect: (MixerSceneKind) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScrollableIfNeeded(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MIXER_SCENES.forEach { scene ->
            FilterChip(
                selected = scene == selected,
                onClick = { onSelect(scene) },
                label = { Text(scene.chipLabel) },
            )
        }
    }
}

/**
 * Lets the chip strip scroll sideways when the row is genuinely wider than
 * the screen (e.g. on a 320 dp phone in portrait the four chips can overflow
 * once the chip text grows with system font scaling).
 */
@Composable
private fun Modifier.horizontalScrollableIfNeeded(): Modifier =
    this.then(
        Modifier.horizontalScroll(rememberScrollState()),
    )

@Composable
private fun SceneControlsCard(
    scene: MixerSceneKind,
    input: MixerSettings.MixerInput,
    volumeAdaption: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSetVolumeAdaption: (Boolean) -> Unit,
) {
    val isTriggerScene = scene != MixerSceneKind.Main
    val showVolumeAdaption = scene == MixerSceneKind.Optical

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    scene.sceneTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (isTriggerScene) {
                    Switch(
                        checked = input.enabled,
                        onCheckedChange = onSetEnabled,
                    )
                }
            }
            Text(
                scene.sceneDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isTriggerScene) {
                val tMin = MixerSettings.THRESHOLD_MIN
                val tMax = MixerSettings.THRESHOLD_MAX
                val displayed = input.threshold.coerceIn(tMin, tMax)
                Text(
                    scene.sensitivityHint ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = displayed.toFloat(),
                    onValueChange = { onSetThreshold(it.toInt().coerceIn(tMin, tMax)) },
                    valueRange = tMin.toFloat()..tMax.toFloat(),
                    enabled = input.enabled,
                )
            }

            if (showVolumeAdaption) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Match head-unit volume on switch",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "When the DSP auto-switches to this scene, keep the perceived " +
                                "loudness in line with the head-unit's volume knob.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LongPressHint(
                        text = "Compensates per-channel gain automatically as the " +
                                "head-unit volume changes.",
                    ) {
                        Switch(
                            checked = volumeAdaption,
                            onCheckedChange = onSetVolumeAdaption,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One card per output channel pair, each containing 4 labeled sliders for
 * the contribution from each input pair. Reads more like a routing
 * description ("Outputs 1&2 ← 100% of Inputs 1&2") than the original 16-cell
 * grid did.
 */
@Composable
private fun RoutingGroups(values: IntArray, onChange: (cell: Int, value: Int) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (output in 0 until MixerSettings.MATRIX_DIM) {
            OutputRoutingCard(
                outputLabel = MixerRouting.outputLabels[output],
                inputValues = IntArray(MixerSettings.MATRIX_DIM) { input ->
                    values[MixerRouting.cellIndex(output, input)]
                },
                onInputChange = { input, value ->
                    onChange(MixerRouting.cellIndex(output, input), value)
                },
            )
        }
    }
}

@Composable
private fun OutputRoutingCard(
    outputLabel: String,
    inputValues: IntArray,
    onInputChange: (input: Int, value: Int) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                outputLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            for (input in 0 until MixerSettings.MATRIX_DIM) {
                RoutingSliderRow(
                    inputLabel = MixerRouting.inputLabels[input],
                    value = inputValues[input],
                    onValueChange = { onInputChange(input, it) },
                )
            }
        }
    }
}

@Composable
private fun RoutingSliderRow(
    inputLabel: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    val pMin = MixerSettings.MATRIX_PERCENT_MIN
    val pMax = MixerSettings.MATRIX_PERCENT_MAX
    val displayed = value.coerceIn(pMin, pMax)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            inputLabel,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(96.dp),
        )
        Slider(
            value = displayed.toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(pMin, pMax)) },
            valueRange = pMin.toFloat()..pMax.toFloat(),
            modifier = Modifier.weight(1f),
        )
        Text(
            "$displayed%",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(44.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}
