package com.github.iscle.gladendsp.ui.navigation

import androidx.lifecycle.ViewModel
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Activity-scoped passthrough for the navigation layer. Lets the top-level
 * NavDisplay observe [ConnectionState] transitions (to bounce the user back
 * to Devices when the transport drops) and [ConnectionEvent]s (to show a
 * global "connection lost" snackbar) without any specific feature ViewModel
 * needing to know about it.
 */
@HiltViewModel
class ConnectionMonitorViewModel @Inject constructor(
    connectionRepo: ConnectionRepository,
) : ViewModel() {
    val state: StateFlow<ConnectionState> = connectionRepo.state
    val events: Flow<ConnectionEvent> = connectionRepo.events
}
