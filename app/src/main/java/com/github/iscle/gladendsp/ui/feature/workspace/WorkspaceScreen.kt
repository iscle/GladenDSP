package com.github.iscle.gladendsp.ui.feature.workspace

import androidx.annotation.StringRes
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.ui.designsystem.FittingText
import com.github.iscle.gladendsp.ui.designsystem.Segmented
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import com.github.iscle.gladendsp.ui.feature.channels.ChannelsScreen
import com.github.iscle.gladendsp.ui.feature.inputs.InputsScreen
import com.github.iscle.gladendsp.ui.feature.overview.OverviewScreen
import com.github.iscle.gladendsp.ui.feature.presets.PresetsScreen
import com.github.iscle.gladendsp.ui.feature.sound.SoundScreen
import com.github.iscle.gladendsp.ui.feature.sound.SoundViewModel

private enum class Tab(@param:StringRes val label: Int, val icon: ImageVector) {
    Overview(R.string.tab_overview, Icons.AutoMirrored.Rounded.ShowChart),
    Channels(R.string.tab_channels, Icons.Rounded.Tune),
    Sound(R.string.tab_sound, Icons.Rounded.GraphicEq),
    Inputs(R.string.tab_inputs, Icons.Rounded.Cable),
    Presets(R.string.tab_presets, Icons.Rounded.Bookmarks),
}

/** Where all the tuning happens. */
@Composable
fun WorkspaceScreen(onOpenSettings: () -> Unit, viewModel: WorkspaceViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Overview) }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it.resolve(resources))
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
                    TabContent(tab, onTab = { tab = it }, viewModel::selectSlot, onMessage = { snackbar.showSnackbar(it.resolve(resources)) })
                }
            }
        }
    }
}

private val RailWidth = 600.dp

@Composable
private fun TabContent(tab: Tab, onTab: (Tab) -> Unit, onSlot: (PresetSlot) -> Unit, onMessage: suspend (UiText) -> Unit) {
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
                label = { FittingText(stringResource(tab.label), MaterialTheme.typography.labelMedium) },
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
                    label = { FittingText(stringResource(tab.label), MaterialTheme.typography.labelMedium) },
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
            IconButton(onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title)) }
        }
        if (!isWide) SlotPicker(state.activeSlot, onSlot, Modifier.padding(top = 8.dp, end = 8.dp))
        (state.sync as? SyncStatus.Failed)?.let { Failure(it.reason, onRetry) }
    }
}

@Composable
private fun SlotPicker(active: PresetSlot, onSlot: (PresetSlot) -> Unit, modifier: Modifier) =
    Segmented(PresetSlot.entries, active, onSlot, { stringResource(R.string.preset, it.number) }, modifier)

@Composable
private fun Status(sync: SyncStatus?) {
    val colors = MaterialTheme.colorScheme
    val (text, color) = when (sync) {
        null -> stringResource(R.string.status_offline) to colors.outline
        SyncStatus.InSync -> stringResource(R.string.status_in_sync) to colors.tertiary
        SyncStatus.Sending -> stringResource(R.string.status_sending) to colors.primary
        is SyncStatus.Failed -> stringResource(R.string.status_failed) to colors.error
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Failure(reason: Problem, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, end = 8.dp)
            .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.medium)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.workspace_changes_failed, reason.text.text()),
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        TextButton(onRetry) { Text(stringResource(R.string.workspace_retry)) }
    }
}
