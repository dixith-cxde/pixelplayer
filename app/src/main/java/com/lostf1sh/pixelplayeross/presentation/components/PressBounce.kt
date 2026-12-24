package com.lostf1sh.pixelplayeross.presentation.components

import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/** The app's springy press, first used by the player's buttons: a quick swell with one bounce. */
fun <T> pressSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.5f, stiffness = 600f)

/**
 * True while the button is held, and for a short moment after a quick tap, so even a fast tap
 * shows the full expand-and-bounce.
 *
 * It follows the presses themselves rather than `collectIsPressedAsState`: in a scrolling list a
 * fast tap reports press and release together, and a "held" state read once per frame misses both.
 */
@Composable
fun rememberPressPulse(interaction: InteractionSource): Boolean {
    var pressed by remember(interaction) { mutableStateOf(false) }
    LaunchedEffect(interaction) {
        interaction.interactions.filterIsInstance<PressInteraction>().collectLatest { press ->
            if (press is PressInteraction.Press) {
                pressed = true
            } else {
                delay(PRESS_PULSE_MS)
                pressed = false
            }
        }
    }
    return pressed
}

/** Which item of a [PressBounceGroup] is pressed. */
@Stable
class PressBounceGroupState {
    internal var pressed by mutableStateOf<Any?>(null)
}

private val LocalPressBounceGroup = compositionLocalOf<PressBounceGroupState?> { null }

/** Items in here that use [pressBounce] shrink a little while one of the others is pressed. */
@Composable
fun PressBounceGroup(content: @Composable () -> Unit) {
    val state = remember { PressBounceGroupState() }
    CompositionLocalProvider(LocalPressBounceGroup provides state, content = content)
}

/**
 * Grows by [grow] while pressed and springs back; inside a [PressBounceGroup] the others shrink
 * meanwhile. Only the drawing scales, so nothing around it is laid out again.
 */
@Composable
fun Modifier.pressBounce(interaction: InteractionSource, grow: Float = PRESS_GROW_CHIP): Modifier {
    val group = LocalPressBounceGroup.current
    val me = remember { Any() }
    val pressed = rememberPressPulse(interaction)
    LaunchedEffect(pressed, group) {
        if (pressed) group?.pressed = me else if (group?.pressed === me) group.pressed = null
    }
    DisposableEffect(group) {
        onDispose { if (group?.pressed === me) group.pressed = null }
    }
    val other = group?.pressed
    val scale = animateFloatAsState(
        targetValue = when {
            pressed -> grow
            other != null && other !== me -> PRESS_SHRINK_NEIGHBOUR
            else -> 1f
        },
        animationSpec = pressSpring(),
        label = "pressBounce",
    )
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

private const val PRESS_PULSE_MS = 140L

/** Chips and other small controls. */
const val PRESS_GROW_CHIP = 1.08f
/** Cards and wide buttons. */
const val PRESS_GROW_CARD = 1.04f
/** Rows as wide as the screen. */
const val PRESS_GROW_ROW = 1.02f
private const val PRESS_SHRINK_NEIGHBOUR = 0.95f
