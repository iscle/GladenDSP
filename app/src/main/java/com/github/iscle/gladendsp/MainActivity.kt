package com.github.iscle.gladendsp

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.navigation.AppNavigation
import com.github.iscle.gladendsp.ui.navigation.AppViewModel
import com.github.iscle.gladendsp.ui.theme.GladenDspTheme
import com.github.iscle.gladendsp.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { viewModel.uiState.value == null }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val state = uiState ?: return@setContent
            val isDark = state.theme.isDark()
            // The app's theme decides about the icons in the system bars, not the phone's.
            LaunchedEffect(isDark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                enableEdgeToEdge(style, style)
            }
            GladenDspTheme(isDark) { AppNavigation(state, viewModel.events) }
        }
    }
}
