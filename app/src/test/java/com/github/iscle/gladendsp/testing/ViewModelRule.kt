package com.github.iscle.gladendsp.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Runs viewModelScope inline, so that a state is up to date as soon as it was
 * changed. Declare it before the ViewModel: a scope keeps the dispatcher it was
 * created with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelRule(val dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    init {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) = Dispatchers.resetMain()

    /** Stands in for the screen: states are only kept current while something collects them. */
    fun <T : ViewModel> T.shown(state: (T) -> StateFlow<*>): T = apply {
        viewModelScope.launch { state(this@shown).collect {} }
    }
}
