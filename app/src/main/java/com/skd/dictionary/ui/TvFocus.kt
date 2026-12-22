package com.skd.dictionary.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** The gold of the ring round what the TV remote is on, as on the older screens. */
val FocusGold = Color(0xFFFFC203)

/**
 * On a TV the remote moves from button to button: the one it is on grows a little and gets a gold
 * ring, so a child across the room can see it. Put it before the clickable.
 */
fun Modifier.remoteFocus(shape: Shape): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (focused) 1.08f else 1f, label = "focus")
    this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .graphicsLayer { scaleX = grow; scaleY = grow }
        .then(if (focused) Modifier.border(4.dp, FocusGold, shape) else Modifier)
}
