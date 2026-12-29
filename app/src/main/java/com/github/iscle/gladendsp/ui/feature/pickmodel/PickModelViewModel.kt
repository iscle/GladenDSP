package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PickModelViewModel @Inject constructor(private val connection: ConnectionRepository) : ViewModel() {
    fun pick(model: DspModel) {
        viewModelScope.launch { connection.enterOfflineMode(model) }
    }
}
