package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Per-channel colors shared between the chart, the EQ curve, and the levels
 * channel rows. Index `i` is the colour for output channel `i`. The palette
 * has 8 hues — the 8-output DSPs are exactly covered; smaller models use a
 * prefix.
 *
 * Single source of truth on purpose: the chip legend, the EQ curve, and any
 * future per-channel UI must all agree on "Channel N → this colour", or the
 * legend lies about which curve is which.
 */
private val CHANNEL_PALETTE: List<Color> = listOf(
    Color(0xFFEF5350), // red
    Color(0xFF42A5F5), // blue
    Color(0xFF66BB6A), // green
    Color(0xFFFFCA28), // amber
    Color(0xFFAB47BC), // purple
    Color(0xFF26A69A), // teal
    Color(0xFFEC407A), // pink
    Color(0xFF7E57C2), // deep purple
)

/** Always-positive lookup; channels beyond 8 wrap modulo the palette. */
fun colorForChannel(channel: Int): Color =
    CHANNEL_PALETTE[channel.mod(CHANNEL_PALETTE.size)]

/** Tiny filled circle in the channel's color, suitable for chip leading icons or row prefixes. */
@Composable
fun ChannelColorSwatch(channel: Int, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 12.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colorForChannel(channel)),
    )
}
