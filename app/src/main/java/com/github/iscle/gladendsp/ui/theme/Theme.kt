package com.github.iscle.gladendsp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors: ColorScheme = expressiveLightColorScheme().copy(
    primary = Magenta40,
    onPrimary = Slate95,
    primaryContainer = Magenta80,
    onPrimaryContainer = Slate10,
    secondary = Cyan40,
    onSecondary = Slate95,
    secondaryContainer = Cyan80,
    onSecondaryContainer = Slate10,
    tertiary = Amber40,
    onTertiary = Slate95,
    tertiaryContainer = Amber80,
    onTertiaryContainer = Slate10,
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = Magenta80,
    onPrimary = Slate10,
    primaryContainer = Magenta40,
    onPrimaryContainer = Slate95,
    secondary = Cyan80,
    onSecondary = Slate10,
    secondaryContainer = Cyan40,
    onSecondaryContainer = Slate95,
    tertiary = Amber80,
    onTertiary = Slate10,
    tertiaryContainer = Amber40,
    onTertiaryContainer = Slate95,
)

@Composable
fun GladenDspTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
