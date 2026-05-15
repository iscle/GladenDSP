package com.github.iscle.gladendsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.navigation.GladenNavDisplay
import com.github.iscle.gladendsp.ui.navigation.StartupViewModel
import com.github.iscle.gladendsp.ui.theme.GladenDspTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val startupViewModel: StartupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Keep the splash screen visible until the initial route is resolved.
        splashScreen.setKeepOnScreenCondition { startupViewModel.initialRoute.value == null }

        enableEdgeToEdge()
        setContent {
            val startRoute by startupViewModel.initialRoute.collectAsStateWithLifecycle()

            GladenDspTheme {
                startRoute?.let { route ->
                    GladenNavDisplay(startRoute = route)
                }
            }
        }
    }
}
