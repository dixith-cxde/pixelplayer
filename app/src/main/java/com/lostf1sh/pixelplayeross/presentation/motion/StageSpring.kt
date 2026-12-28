package com.lostf1sh.pixelplayeross.presentation.motion

import android.provider.Settings
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val FULL_TURN = (PI * 2.0).toFloat()

/** Maps [t] from `[a, b]` into `[0, 1]`. */
fun segment(t: Float, a: Float, b: Float): Float =
    if (b == a) 0f else ((t - a) / (b - a)).coerceIn(0f, 1f)

/** Cubic Hermite smoothstep on `[0, 1]`. */
fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Cubic ease-out `1 - (1 - x)^3` on `[0, 1]`. */
fun easeOutCubic(x: Float): Float =
    1f - (1f - x.coerceIn(0f, 1f)).pow(3)

/** Cubic ease-in `x^3` on `[0, 1]`. */
fun easeInCubic(x: Float): Float =
    x.coerceIn(0f, 1f).pow(3)

/** Linear interpolation between [a] and [b]. */
fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Convenience coerceIn for float bounds. */
fun clamped(value: Float, min: Float = 0f, max: Float = 1f): Float =
    value.coerceIn(min, max)

/**
 * Sub-stepped damped harmonic oscillator (`dt <= 0.004 s`) that can be retargeted mid-flight
 * without restarting. Passing [Float.POSITIVE_INFINITY] snaps directly to [target] for
 * reduced-motion mode.
 */
class StageSpring(
    initial: Float,
    val stiffness: Float = 380f,
    val damping: Float = 0.8f,
    var topSpeed: Float = Float.POSITIVE_INFINITY,
) {
    var value: Float = initial
    var target: Float = initial
    var velocity: Float = 0f

    val isResting: Boolean
        get() = value == target && velocity == 0f

    fun step(seconds: Float): Float {
        if (isResting || seconds <= 0f) return value
        if (seconds.isInfinite()) {
            jump(target)
            return value
        }
        val dt = seconds.coerceAtMost(0.1f)
        val count = max(1, kotlin.math.ceil(dt / 0.004f).toInt())
        val h = dt / count
        val twoZetaOmega = 2f * damping * sqrt(stiffness)
        for (i in 0 until count) {
            val accel = -stiffness * (value - target) - twoZetaOmega * velocity
            velocity = (velocity + accel * h).coerceIn(-topSpeed, topSpeed)
            value += velocity * h
        }
        if (abs(value - target) < 1e-4f && abs(velocity) < 1e-3f) {
            jump(target)
        }
        return value
    }

    fun jump(to: Float) {
        value = to
        target = to
        velocity = 0f
    }
}

/**
 * Closed-form analytic step response for a spring moving from `0` at rest toward `1`.
 */
fun springAt(t: Float, stiffness: Float = 260f, damping: Float = 0.62f): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    if (damping >= 1f) {
        val x = w * t
        return 1f - (1f + x) * exp(-x)
    }
    val q = w * sqrt(1f - damping * damping)
    return 1f - exp(-damping * w * t) * (cos(q * t) + (damping * w / q) * sin(q * t))
}

/**
 * Material Expressive motion presets mirroring the spring parameters from Mornye's motion system.
 */
object MotionPresets {
    /** Small controls, hover, checkmarks (250 ms, no bounce). */
    fun <T> fastSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

    /** Panels, rows, selections (350 ms, no bounce). */
    fun <T> standardSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 380f)

    /** Full-screen surfaces (500 ms, no bounce). */
    fun <T> slowSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 190f)

    /** Switch thumbs, tactile controls (350 ms, bounce 0.15). */
    fun <T> snappySpring(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 380f)

    /** Material surface expanding from a smaller one. */
    fun <T> growSpring(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 260f)

    /** Critically damped shrink back (~330 ms, no overshoot). */
    fun <T> shrinkSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 460f)

    /** Full-screen sheet dragged shut with momentum. */
    fun <T> landingSpring(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 190f)

    /** Route open spring (GrownPageRoute: mass 1, stiffness 150, ratio 0.88). */
    const val ROUTE_OPEN_STIFFNESS = 150f
    const val ROUTE_OPEN_DAMPING = 0.88f

    /** Route close spring (critically damped: stiffness 210, ratio 1). */
    const val ROUTE_CLOSE_STIFFNESS = 210f
    const val ROUTE_CLOSE_DAMPING = 1f

    /** Effects fade duration for scroll edge fade and tone swaps. */
    const val EFFECTS_FADE_MS = 200
}

/**
 * Returns `true` when system animator duration scale is disabled (`0f`).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}
