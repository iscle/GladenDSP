package com.github.iscle.gladendsp.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.snapshot.collectAsStateWithLifecycle()

    FeatureScaffold(title = "Settings", onBack = onBack) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Appearance") {
                LabeledRow("Theme")
                ThemeChooser(state.themeMode, viewModel::setThemeMode)
                ToggleRow(
                    title = "Dynamic colour",
                    subtitle = "Use the device's wallpaper palette on Android 12+.",
                    checked = state.dynamicColor,
                    onChange = viewModel::setDynamicColor,
                )
            }

            Section("Units") {
                LabeledRow("Frequency")
                UnitChooser(
                    options = SettingsDataStore.FrequencyUnit.entries,
                    current = state.frequencyUnit,
                    label = { it.name },
                    onChange = viewModel::setFrequencyUnit,
                )
                LabeledRow("Delay")
                UnitChooser(
                    options = SettingsDataStore.DelayDisplayUnit.entries,
                    current = state.delayUnit,
                    label = { it.name },
                    onChange = viewModel::setDelayUnit,
                )
                LabeledRow("Level")
                UnitChooser(
                    options = SettingsDataStore.LevelDisplayUnit.entries,
                    current = state.levelUnit,
                    label = { it.name },
                    onChange = viewModel::setLevelUnit,
                )
            }

            Section("Advanced") {
                ToggleRow(
                    title = "Advanced features",
                    subtitle = "Unlocks firmware updates, factory reset, and the debug terminal.",
                    checked = state.advancedUnlocked,
                    onChange = viewModel::setAdvancedUnlocked,
                )
                ToggleRow(
                    title = "Verbose protocol log",
                    subtitle = "Logs every wire byte for support. Increases battery use.",
                    checked = state.verboseProtocolLog,
                    onChange = viewModel::setVerboseProtocolLog,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun LabeledRow(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ThemeChooser(
    current: SettingsDataStore.ThemeMode,
    onChange: (SettingsDataStore.ThemeMode) -> Unit
) {
    SingleChoiceSegmentedButtonRow {
        SettingsDataStore.ThemeMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = current == mode,
                onClick = { onChange(mode) },
                shape = SegmentedButtonDefaults.itemShape(
                    index,
                    SettingsDataStore.ThemeMode.entries.size
                ),
            ) { Text(mode.name) }
        }
    }
}

@Composable
private fun <T> UnitChooser(
    options: List<T>,
    current: T,
    label: (T) -> String,
    onChange: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = current == option,
                onClick = { onChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
