package com.github.iscle.gladendsp.ui.feature.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.ui.designsystem.FittingText
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.feature.channels.ChannelsScreen
import com.github.iscle.gladendsp.ui.feature.inputs.InputsScreen
import com.github.iscle.gladendsp.ui.feature.overview.OverviewScreen
import com.github.iscle.gladendsp.ui.feature.presets.PresetsScreen
import com.github.iscle.gladendsp.ui.feature.sound.SoundScreen
import com.github.iscle.gladendsp.ui.feature.sound.SoundViewModel

private enum class Tab(val label: String, val icon: ImageVector) {
    Overview("Overview", Icons.AutoMirrored.Rounded.ShowChart),
    Channels("Channels", Icons.Rounded.Tune),
    Sound("Sound", Icons.Rounded.GraphicEq),
    Inputs("Inputs", Icons.Rounded.Cable),
    Presets("Presets", Icons.Rounded.Bookmarks),
}

/** Where all the tuning happens. */
@Composable
fun WorkspaceScreen(onOpenSettings: () -> Unit, viewModel: WorkspaceViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Overview) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    BoxWithConstraints {
        val isWide = maxWidth >= RailWidth
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (isWide) Rail(tab) { tab = it }
            Scaffold(
                topBar = { Header(state, isWide, viewModel::selectSlot, viewModel::retry, onOpenSettings) },
                bottomBar = { if (!isWide) BottomBar(tab) { tab = it } },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    TabContent(tab, onTab = { tab = it }, viewModel::selectSlot, onMessage = { snackbar.showSnackbar(it) })
                }
            }
        }
    }
}

private val RailWidth = 600.dp

@Composable
private fun TabContent(tab: Tab, onTab: (Tab) -> Unit, onSlot: (PresetSlot) -> Unit, onMessage: suspend (String) -> Unit) {
    val sound = hiltViewModel<SoundViewModel>()
    when (tab) {
        Tab.Overview -> OverviewScreen(
            hiltViewModel(),
            onOpenOutput = {
                sound.selectPair(ChannelLayout.pairOf(it))
                onTab(Tab.Sound)
            },
        )
        Tab.Channels -> ChannelsScreen(hiltViewModel())
        Tab.Sound -> SoundScreen(sound)
        Tab.Inputs -> InputsScreen(hiltViewModel())
        Tab.Presets -> PresetsScreen(hiltViewModel(), onSlot, onMessage)
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { FittingText(tab.label, MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

@Composable
private fun Rail(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxHeight(), Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Tab.entries.forEach { tab ->
                NavigationRailItem(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { FittingText(tab.label, MaterialTheme.typography.labelMedium) },
                )
            }
        }
    }
}

@Composable
private fun Header(
    state: WorkspaceUiState,
    isWide: Boolean,
    onSlot: (PresetSlot) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.modelName, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Status(state.sync)
            }
            if (isWide) SlotPicker(state.activeSlot, onSlot, Modifier.width(380.dp))
            IconButton(onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
        }
        if (!isWide) SlotPicker(state.activeSlot, onSlot, Modifier.padding(top = 8.dp, end = 8.dp))
        (state.sync as? SyncStatus.Failed)?.let { Failure(it.reason, onRetry) }
    }
}

@Composable
private fun SlotPicker(active: PresetSlot, onSlot: (PresetSlot) -> Unit, modifier: Modifier) =
    Segmented(PresetSlot.entries, active, onSlot, { "Preset ${it.number}" }, modifier)

@Composable
private fun Status(sync: SyncStatus?) {
    val colors = MaterialTheme.colorScheme
    val (text, color) = when (sync) {
        null -> "Offline · saved on this phone" to colors.outline
        SyncStatus.InSync -> "Everything is on the processor" to colors.tertiary
        SyncStatus.Sending -> "Sending…" to colors.primary
        is SyncStatus.Failed -> "Not on the processor" to colors.error
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Failure(reason: String, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, end = 8.dp)
            .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.medium)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Your last changes did not arrive: $reason",
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        TextButton(onRetry) { Text("Retry") }
    }
}
