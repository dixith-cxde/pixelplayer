package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.MotionPresets
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.softPath
import kotlin.math.max

/**
 * Primary collection hero action living inside the concave corner bite of the album artwork.
 *
 * Polar-radius morphs smoothly (`stiffness = 300, dampingRatio = 0.62`):
 * - **Idle** → [SoftShape.Cookie9]
 * - **Playing** → [SoftShape.Cookie4] rotating continuously (`18 s` per revolution)
 * - **Downloading** (`progress != null`) → plain circle with a gliding progress arc (`400 ms`)
 *
 * Also rolls proportionally to [scrollRollRad] (`offset * 0.004 rad`), presses to `0.92×`, and
 * crossfades late-arriving palette colors over `200 ms`.
 */
@Composable
fun HeroMainButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    playing: Boolean = false,
    progress: Float? = null,
    scrollRollRad: Float = 0f,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val reduced = rememberReducedMotion()
    val busy = progress != null
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val shapeAnim = remember { Animatable(if (playing) 1f else 0f) }
    val roundAnim = remember { Animatable(if (busy) 1f else 0f) }
    val doneAnim = remember { Animatable(progress?.coerceIn(0f, 1f) ?: 0f) }
    val popIn = remember { Animatable(if (reduced) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!reduced) {
            popIn.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 230f))
        }
    }
    LaunchedEffect(playing) {
        val target = if (playing) 1f else 0f
        if (reduced) shapeAnim.snapTo(target)
        else shapeAnim.animateTo(target, spring(dampingRatio = 0.62f, stiffness = 300f))
    }
    LaunchedEffect(busy) {
        val target = if (busy) 1f else 0f
        if (reduced) roundAnim.snapTo(target)
        else roundAnim.animateTo(target, spring(dampingRatio = 0.62f, stiffness = 300f))
    }
    LaunchedEffect(progress) {
        if (progress != null) {
            val target = progress.coerceIn(0f, 1f)
            if (reduced) doneAnim.snapTo(target)
            else doneAnim.animateTo(target, tween(400, easing = FastOutSlowInEasing))
        }
    }

    val spin = rememberInfiniteTransition(label = "HeroMainSpin")
    val spinRad by spin.animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "HeroMainSpinAngle",
    )
    val activeSpin = if (playing && !busy && !reduced) spinRad else 0f

    val bg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(MotionPresets.EFFECTS_FADE_MS),
        label = "HeroMainBg",
    )
    val fg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(MotionPresets.EFFECTS_FADE_MS),
        label = "HeroMainFg",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "HeroMainPress",
    )

    val cookie9 = remember { SoftShape.Cookie9.radii }
    val cookie4 = remember { SoftShape.Cookie4.radii }
    val blendedRadii = remember { FloatArray(cookie9.size) }
    val morphPath = remember { Path() }
    val placedPath = remember { Path() }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = popIn.value * pressScale
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val along = shapeAnim.value
            val circle = roundAnim.value.coerceIn(0f, 1f)
            val basePath = when {
                circle >= 0.999f -> {
                    blendedRadii.fill(0.96f)
                    softPath(blendedRadii, morphPath)
                }
                circle <= 0.001f && along <= 0.001f -> SoftShape.Cookie9.path
                circle <= 0.001f && along >= 0.999f -> SoftShape.Cookie4.path
                else -> {
                    for (i in cookie9.indices) {
                        blendedRadii[i] = mix(mix(cookie9[i], cookie4[i], along), 0.96f, circle)
                    }
                    softPath(blendedRadii, morphPath)
                }
            }
            val radius = this.size.minDimension * 0.5f
            val finalPath = placePath(
                path = basePath,
                x = center.x,
                y = center.y,
                radius = radius * 1.02f,
                turnRad = activeSpin + scrollRollRad,
                into = placedPath,
            )
            drawPath(finalPath, bg)

            if (circle > 0.01f) {
                val ringRadius = radius * 0.58f
                val stroke = Stroke(width = radius * 0.11f, cap = StrokeCap.Round)
                drawCircle(
                    color = fg.copy(alpha = 0.24f * circle),
                    radius = ringRadius,
                    center = center,
                    style = stroke,
                )
                drawArc(
                    color = fg.copy(alpha = circle),
                    startAngle = -90f,
                    sweepAngle = max(0.02f, doneAnim.value) * 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = stroke,
                )
            }
        }

        AnimatedContent(
            targetState = if (busy) null else icon,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)))
                    .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
            },
            label = "HeroMainGlyphSwap",
        ) { currentIcon ->
            if (currentIcon != null) {
                Icon(
                    imageVector = currentIcon,
                    contentDescription = contentDescription,
                    tint = fg,
                    modifier = Modifier.size(size * 0.38f),
                )
            }
        }
    }
}

/**
 * Trailing download button state switcher: dual-curve fade + scale (`0.8 -> 1.0`) wrapped in
 * `animateContentSize(Alignment.CenterEnd)` so row widths glide without jumping.
 */
@Composable
fun <S> DownloadStateSwitcher(
    state: S,
    modifier: Modifier = Modifier,
    content: @Composable (S) -> Unit,
) {
    Box(
        modifier = modifier.animateContentSize(
            animationSpec = spring(dampingRatio = 1f, stiffness = 460f),
            alignment = Alignment.CenterEnd,
        ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                val enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.8f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                    )
                val exit = fadeOut(tween(120, easing = { easeOutCubic(it) }))
                enter.togetherWith(exit)
            },
            label = "DownloadStateSwitcher",
        ) { target ->
            content(target)
        }
    }
}
