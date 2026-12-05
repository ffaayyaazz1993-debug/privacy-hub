package com.privacyhub.app.ui.animation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/** Short, GPU-only transitions: alpha + translation, no layout or canvas work. */
object IosMotion {
    val enterDuration = 180
    val pressSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 380f)
}

/**
 * Screen-enter transition.
 *
 * This used to fade + slide the whole screen inside an `AnimatedVisibility`.
 * On the Nokia C12 Pro (768 MHz, eight cores) that measurably increased janky
 * frames on every navigation — composing a full screen tree *inside* an active
 * animation window doubles the per-frame cost on a device that has almost no
 * headroom. The transition is now a passthrough: navigation is instant and the
 * CPU is spent composing the destination once instead.
 *
 * Kept as a function so call sites (and any future cheap fade) need no edit.
 */
@Composable
fun IosScreenEnter(content: @Composable () -> Unit) {
    content()
}

/** iOS-style press feedback without a ripple; only scale (graphicsLayer) animates. */
fun Modifier.iosPress(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, IosMotion.pressSpring, label = "iosPress")
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}
