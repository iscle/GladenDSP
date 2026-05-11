package com.github.iscle.gladendsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.github.iscle.gladendsp.ui.navigation.GladenNavDisplay
import com.github.iscle.gladendsp.ui.theme.GladenDspTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GladenDspTheme {
                GladenNavDisplay()
            }
        }
    }
}
