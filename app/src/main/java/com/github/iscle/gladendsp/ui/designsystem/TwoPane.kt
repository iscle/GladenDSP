package com.github.iscle.gladendsp.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

/**
 * A picture of the sound and the controls that shape it. They share the width
 * when there is enough of it; on a phone the picture stays put while the
 * controls scroll below, unless the window is too low for that.
 *
 * @param picture gets the height its graph or faders should have.
 */
@Composable
fun TwoPane(
    picture: @Composable ColumnScope.(height: Dp) -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = Arrangement.spacedBy(12.dp)
    BoxWithConstraints(modifier.fillMaxSize()) {
        when {
            maxWidth >= SideBySideWidth -> Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    spacing,
                ) { picture((this@BoxWithConstraints.maxHeight * 0.45f).coerceIn(PictureHeight, MaxPictureHeight)) }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    spacing,
                    content = controls,
                )
            }

            maxHeight >= PinnedPictureHeight -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), spacing) { picture(PictureHeight) }
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                    spacing,
                    content = controls,
                )
            }

            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                spacing,
            ) {
                picture(PictureHeight)
                controls()
            }
        }
    }
}

private val SideBySideWidth = 760.dp
private val PinnedPictureHeight = 500.dp
private val PictureHeight = 196.dp
private val MaxPictureHeight = 420.dp
