package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PickModelViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
) : ViewModel() {

    val models: List<DspModel> = DspModel.ALL

    fun pick(model: DspModel, onPicked: () -> Unit) = viewModelScope.launch {
        connectionRepo.enterOfflineMode(model)
        onPicked()
    }
}
