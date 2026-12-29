package com.github.iscle.gladendsp.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import com.github.iscle.gladendsp.ui.feature.connecting.ConnectingScreen
import com.github.iscle.gladendsp.ui.feature.devices.DevicesScreen
import com.github.iscle.gladendsp.ui.feature.onboarding.OnboardingScreen
import com.github.iscle.gladendsp.ui.feature.pickmodel.PickModelScreen
import com.github.iscle.gladendsp.ui.feature.settings.SettingsScreen
import com.github.iscle.gladendsp.ui.feature.sync.SyncScreen
import com.github.iscle.gladendsp.ui.feature.workspace.WorkspaceScreen
import kotlinx.coroutines.flow.Flow

@Composable
fun AppNavigation(state: AppUiState, events: Flow<ConnectionEvent>) {
    @Suppress("UNCHECKED_CAST")
    val stack = rememberNavBackStack(state.startRoute) as NavBackStack<Route>
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val back: () -> Unit = { if (stack.size > 1) stack.removeLastOrNull() }

    LaunchedEffect(state.isLinked, state.hasSession) {
        val target = reconcile(stack.toList(), state.isLinked, state.hasSession)
        if (target != stack.toList()) stack.replaceWith(target)
    }
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is ConnectionEvent.Lost ->
                    snackbar.showSnackbar(UiText(R.string.connection_lost, listOf(event.reason.text)).resolve(resources))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = stack,
            onBack = back,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<Route.Onboarding> { OnboardingScreen(onContinue = { stack.replaceWith(listOf(Route.Devices)) }) }
                entry<Route.Devices> {
                    DevicesScreen(
                        onConnect = { address, name -> stack.add(Route.Connecting(address, name)) },
                        onWorkOffline = { stack.add(Route.PickModel) },
                    )
                }
                entry<Route.Connecting> { ConnectingScreen(it.address, it.name, onCancel = back) }
                entry<Route.PickModel> { PickModelScreen(onBack = back) }
                entry<Route.Sync> {
                    SyncScreen(
                        onDone = { stack.replaceWith(listOf(Route.Workspace)) },
                        // There is no workspace to go back to straight after connecting,
                        // nor once an upload has begun to replace its presets.
                        onBack = back.takeIf { stack.size > 1 && state.hasSession },
                    )
                }
                entry<Route.Workspace> { WorkspaceScreen(onOpenSettings = { stack.add(Route.Settings) }) }
                entry<Route.Settings> { SettingsScreen(onBack = back, onSyncAgain = { stack.add(Route.Sync) }) }
            },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }
}

/** Never leaves the stack empty in between, which NavDisplay does not allow. */
private fun MutableList<Route>.replaceWith(routes: List<Route>) {
    addAll(routes)
    subList(0, size - routes.size).clear()
}
