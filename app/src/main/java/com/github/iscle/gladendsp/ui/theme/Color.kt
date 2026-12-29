package com.github.iscle.gladendsp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Graphite with a copper accent, like the front panel of an amplifier. */
internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF231000),
    primaryContainer = Color(0xFF3A2212),
    onPrimaryContainer = Color(0xFFFFC9A3),
    secondary = Color(0xFFD8CFC6),
    onSecondary = Color(0xFF26211C),
    secondaryContainer = Color(0xFF2B2622),
    onSecondaryContainer = Color(0xFFF0E6DC),
    tertiary = Color(0xFF59D499),
    onTertiary = Color(0xFF00301C),
    tertiaryContainer = Color(0xFF10301F),
    onTertiaryContainer = Color(0xFFA5EFC8),
    error = Color(0xFFFF6B5E),
    onError = Color(0xFF330400),
    errorContainer = Color(0xFF3D1512),
    onErrorContainer = Color(0xFFFFC2BB),
    background = Color(0xFF0E0F11),
    onBackground = Color(0xFFF2F0EC),
    surface = Color(0xFF0E0F11),
    onSurface = Color(0xFFF2F0EC),
    onSurfaceVariant = Color(0xFFA3A7AD),
    surfaceContainerLowest = Color(0xFF0A0B0C),
    surfaceContainerLow = Color(0xFF131517),
    surfaceContainer = Color(0xFF17191C),
    surfaceContainerHigh = Color(0xFF1F2226),
    surfaceContainerHighest = Color(0xFF292D32),
    outline = Color(0xFF5B6169),
    outlineVariant = Color(0xFF2A2E33),
)

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFFB84A08),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFBE3D3),
    onPrimaryContainer = Color(0xFF6B2800),
    secondary = Color(0xFF5E564E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECE5DD),
    onSecondaryContainer = Color(0xFF2C2620),
    tertiary = Color(0xFF0E7A4B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD3F0E0),
    onTertiaryContainer = Color(0xFF00492A),
    error = Color(0xFFC02B1D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFADDD9),
    onErrorContainer = Color(0xFF7A1409),
    background = Color(0xFFF6F4F1),
    onBackground = Color(0xFF1B1A18),
    surface = Color(0xFFF6F4F1),
    onSurface = Color(0xFF1B1A18),
    onSurfaceVariant = Color(0xFF625E58),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFAF8),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEFECE7),
    surfaceContainerHighest = Color(0xFFE4E0DA),
    outline = Color(0xFF8B867F),
    outlineVariant = Color(0xFFDDD8D1),
)

/** One hue per output, so that a channel is recognizable on every screen. */
private val DarkChannels = listOf(
    Color(0xFFFF8A3D), Color(0xFFFFC857), Color(0xFF59D499), Color(0xFF4CC9F0),
    Color(0xFF6F9BFF), Color(0xFFB08CFF), Color(0xFFFF7AB8), Color(0xFFF2F0EC),
)

private val LightChannels = listOf(
    Color(0xFFC2500B), Color(0xFF946200), Color(0xFF0E7A4B), Color(0xFF00708F),
    Color(0xFF2F5BD0), Color(0xFF7443CF), Color(0xFFB8296F), Color(0xFF3B3936),
)

@Composable
@ReadOnlyComposable
fun channelColor(channel: Int): Color =
    (if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkChannels else LightChannels)[channel]
