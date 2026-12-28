package com.lostf1sh.pixelplayeross.presentation.recap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.springAt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The 14 chained Recap story slides and their geometric `Path reveal()` transitions, ported from
 * Mornye's `listening_rewind` visual blueprint in Material Expressive style.
 */
enum class RewindSlideKind(val defaultDurationSec: Float, val edgeColors: Pair<Color, Color>) {
    Intro(5.5f, Color(0xFFFF6A3D) to Color(0xFFFFCB2F)),
    FirstSong(6.5f, Color(0xFFFF9B54) to Color(0xFFFFE58A)),
    Minutes(6.5f, Color(0xFF4F8BFF) to Color(0xFFA6C8FF)),
    Months(8.0f, Color(0xFF2EC4B6) to Color(0xFF9BF6FF)),
    Discoveries(6.5f, Color(0xFFFF5D8F) to Color(0xFFFFC2D4)),
    Artists(6.5f, Color(0xFF9B5DE5) to Color(0xFFD7B8FF)),
    TopArtist(6.0f, Color(0xFFF15BB5) to Color(0xFFFFB4CB)),
    Loyal(6.5f, Color(0xFF00BBF9) to Color(0xFF90E0EF)),
    Songs(6.5f, Color(0xFFFFB703) to Color(0xFFFFE082)),
    TopSong(6.5f, Color(0xFFFB8500) to Color(0xFFFFD166)),
    Replay(6.5f, Color(0xFF06D6A0) to Color(0xFF95F9E3)),
    Album(6.5f, Color(0xFFEF476F) to Color(0xFFFF9EBB)),
    Week(6.5f, Color(0xFF8EA6FF) to Color(0xFFC7D3FF)),
    Closing(Float.POSITIVE_INFINITY, Color(0xFFFF6A3D) to Color(0xFFFFB4CB)),
}

/**
 * Builds the chained geometric reveal [Path] for [kind] at transition progress `f` (`0 -> 1`).
 */
fun buildRewindRevealPath(kind: RewindSlideKind, size: Size, f: Float, target: Path = Path()): Path {
    target.reset()
    val p = f.coerceIn(0f, 1f)
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val diag = hypot(w, h)

    when (kind) {
        RewindSlideKind.Intro -> {
            target.addRect(Rect(0f, 0f, w, h))
        }
        RewindSlideKind.FirstSong -> {
            // Sunrise circle rising from (w/2, h + 40)
            val r = (1f - exp(-2.1f * p * 2.2f) * (1f + 2.1f * p * 2.2f)) * diag * 1.15f
            target.addOval(Rect(cx - r, h + 40f - r, cx + r, h + 40f + r))
        }
        RewindSlideKind.Minutes -> {
            // Undulating sine wave pouring down from top
            val yBase = mix(-40f, h + 60f, easeOutCubic(p))
            val swell = (7f + 13f * exp(-maxOf(0f, p - 0.35f) * 2.4f)) * (1f - p * 0.5f)
            target.moveTo(0f, 0f)
            target.lineTo(w, 0f)
            for (i in 16 downTo 0) {
                val x = w * (i / 16f)
                val y = yBase + sin(i * 0.7f + p * 6f) * swell
                target.lineTo(x, y)
            }
            target.close()
        }
        RewindSlideKind.Months -> {
            // Wave rising back up off top
            val yBase = mix(h + 60f, -40f, easeOutCubic(p))
            target.moveTo(0f, h)
            target.lineTo(w, h)
            for (i in 16 downTo 0) {
                val x = w * (i / 16f)
                val y = yBase + sin(i * 0.8f - p * 6f) * 16f
                target.lineTo(x, y)
            }
            target.close()
        }
        RewindSlideKind.Discoveries -> {
            // 3 staggered arched doors rising from bottom
            val doorW = w / 3f + 4f
            for (d in 0..2) {
                val dp = smoothStep(segment(p, d * 0.14f, 0.72f + d * 0.14f))
                val top = mix(h + 40f, -40f, dp)
                val left = d * (w / 3f) - 2f
                target.addRoundRect(RoundRect(left, top, left + doorW, h + 40f, CornerRadius(doorW * 0.5f, doorW * 0.5f)))
            }
        }
        RewindSlideKind.Artists -> {
            // Expands directly out of middle arch
            val r = mix(w * 0.16f, diag, easeOutCubic(p))
            target.addRoundRect(RoundRect(cx - r, cy - r * 1.25f, cx + r, cy + r * 1.25f, CornerRadius(r * 0.4f, r * 0.4f)))
        }
        RewindSlideKind.TopArtist -> {
            // Expanding oval mask peel from bottom rank-1 band
            val rx = mix(w * 0.25f, diag, easeOutCubic(p))
            val ry = mix(h * 0.18f, diag, easeOutCubic(p))
            target.addOval(Rect(cx - rx, h * 0.82f - ry, cx + rx, h * 0.82f + ry))
        }
        RewindSlideKind.Loyal -> {
            // Two rotating SoftShape.Puff blobs uniting from right edge
            val r = mix(40f, diag * 0.9f, easeOutCubic(p))
            val b1 = placePath(SoftShape.Puff.path, mix(w + 40f, cx, p), cy - h * 0.18f * (1f - p), r, p * 1.6f)
            val b2 = placePath(SoftShape.Puff.path, mix(w + 20f, cx, p), cy + h * 0.18f * (1f - p), r * 0.92f, -p * 1.4f)
            target.addPath(b1)
            target.addPath(b2)
        }
        RewindSlideKind.Songs -> {
            // Seed dots swelling into overlapping circles
            for (i in 0 until 12) {
                val angle = (i / 12f) * FULL_TURN
                val dist = min(w, h) * 0.28f * (1f - p * 0.5f)
                val sx = cx + cos(angle) * dist
                val sy = cy + sin(angle) * dist
                val r = mix(6f, diag * 0.65f, easeOutCubic(segment(p, i * 0.02f, 1f)))
                target.addOval(Rect(sx - r, sy - r, sx + r, sy + r))
            }
        }
        RewindSlideKind.TopSong -> {
            // Rounded square expanding into spinning vinyl disc
            val r = mix(64f, diag * 0.78f, easeOutCubic(p))
            val corner = mix(r * 0.35f, r, p)
            target.addRoundRect(RoundRect(cx - r, cy - r, cx + r, cy + r, CornerRadius(corner, corner)))
        }
        RewindSlideKind.Replay -> {
            // Rotating SoftShape.Burst from center
            val r = mix(24f, diag * 0.95f, easeOutCubic(p))
            placePath(SoftShape.Burst.path, cx, cy, r, p * 2.2f, target)
        }
        RewindSlideKind.Album -> {
            // Rotating rounded-square sleeve expanding from center
            val r = mix(36f, diag * 0.85f, easeOutCubic(p))
            target.addRoundRect(RoundRect(cx - r, cy - r, cx + r, cy + r, CornerRadius(r * 0.28f, r * 0.28f)))
        }
        RewindSlideKind.Week, RewindSlideKind.Closing -> {
            // 7 alternating horizontal pill slats wiping left/right
            val slatH = h / 7f + 2f
            for (i in 0 until 7) {
                val sp = easeOutCubic(segment(p, i * 0.05f, 0.7f + i * 0.05f))
                val fromLeft = i % 2 == 0
                val left = if (fromLeft) 0f else w * (1f - sp)
                val right = if (fromLeft) w * sp else w
                target.addRoundRect(RoundRect(left, i * slatH, right, (i + 1) * slatH, CornerRadius(slatH * 0.5f, slatH * 0.5f)))
            }
        }
    }
    return target
}

private fun smoothStep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Draws a chained Recap transition overlay with **2 leading colored edge ribbons** slightly ahead
 * of the reveal clip path (`(i == 0 ? 0.12 : 0.06) * sin(along * pi)`).
 */
fun DrawScope.drawRewindEdgeRibbons(
    kind: RewindSlideKind,
    along: Float,
    scratch: Path = Path(),
) {
    val p = along.coerceIn(0f, 1f)
    if (p <= 0.01f || p >= 0.99f) return
    val ribbonBoost = sin(p * PI.toFloat())
    val colors = listOf(kind.edgeColors.first, kind.edgeColors.second)
    colors.forEachIndexed { idx, color ->
        val lead = (if (idx == 0) 0.12f else 0.06f) * ribbonBoost
        buildRewindRevealPath(kind, size, (p + lead).coerceIn(0f, 1f), scratch)
        drawPath(scratch, color.copy(alpha = 0.85f * ribbonBoost))
    }
}

/**
 * Draws a decorative slide-specific visual backdrop on a virtual phone stage (`min(w/412, h/740)`).
 */
fun DrawScope.drawRewindSlideVisual(
    kind: RewindSlideKind,
    elapsedSec: Float,
    primaryColor: Color,
    accentColor: Color,
) {
    val scale = min(size.width / 412f, size.height / 740f).coerceAtLeast(0.5f)
    val cx = size.width * 0.5f
    val cy = size.height * 0.58f
    when (kind) {
        RewindSlideKind.FirstSong -> {
            // 3 breathing concentric glow rings
            floatArrayOf(0.07f, 0.13f, 0.22f).forEachIndexed { i, alpha ->
                val pulse = 1f + sin(elapsedSec * 1.4f + i * 0.9f) * 0.06f
                drawCircle(primaryColor.copy(alpha = alpha), radius = (110f + i * 38f) * scale * pulse, center = Offset(cx, cy))
            }
        }
        RewindSlideKind.Months -> {
            // 12-month radial wheel with pride pop on peak month
            val pride = springAt(elapsedSec - 3.2f, stiffness = 190f, damping = 0.5f)
            for (m in 0 until 12) {
                val angle = (m / 12f) * FULL_TURN - PI.toFloat() * 0.5f
                val pop = springAt(elapsedSec - m * 0.22f, stiffness = 190f, damping = 0.5f).coerceIn(0f, 1.3f)
                val isPeak = m == 8
                val r = (if (isPeak) mix(24f, 34f, pride) else 18f) * scale * pop
                val dist = (if (isPeak) mix(118f, 134f, pride) else 118f) * scale
                drawCircle(
                    color = if (isPeak) accentColor else primaryColor.copy(alpha = 0.35f + (m % 3) * 0.15f),
                    radius = r,
                    center = Offset(cx + cos(angle) * dist, cy + sin(angle) * dist),
                )
            }
        }
        RewindSlideKind.Replay -> {
            // 16-layer infinite zoom tunnel under Cookie12 play badge
            val largest = min(size.width, size.height) * 0.62f
            for (layer in 0 until 16) {
                val side = largest * 0.77f.pow(layer.toFloat())
                val path = placePath(SoftShape.RoundSquare.path, cx, cy, side * 0.5f, elapsedSec * 0.25f + layer * 0.12f)
                drawPath(path, (if (layer % 2 == 0) primaryColor else accentColor).copy(alpha = 0.12f))
            }
            val badge = placePath(SoftShape.Cookie12.path, cx, cy, 48f * scale * (1f + 0.08f * sin(elapsedSec * 4f)), elapsedSec * 0.4f)
            drawPath(badge, accentColor)
        }
        RewindSlideKind.Album -> {
            // Damped cosine boomerang with 4-frame ghost trail (0.22, 0.40, 0.65, 1.0)
            val alphas = floatArrayOf(0.22f, 0.40f, 0.65f, 1.0f)
            alphas.forEachIndexed { idx, alpha ->
                val t = (elapsedSec - (3 - idx) * 0.045f).coerceAtLeast(0f)
                val swing = 140f * scale * exp(-0.62f * t) * (0.5f + 0.5f * cos(3.9f * t))
                val path = placePath(SoftShape.RoundSquare.path, cx + swing, cy, 78f * scale, swing * 0.004f)
                drawPath(path, accentColor.copy(alpha = alpha * 0.55f))
            }
        }
        RewindSlideKind.TopSong -> {
            // Subtly wavy concentric vinyl rings around center
            for (i in 1..12) {
                drawCircle(
                    color = accentColor.copy(alpha = if (i % 4 == 0) 0.35f else 0.14f),
                    radius = (48f + i * 16f) * scale + sin(elapsedSec * 2f + i) * 3f,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (i % 4 == 0) 2.5f else 1.2f),
                )
            }
        }
        RewindSlideKind.Week -> {
            // 7 bouncing weekday capsule bars
            val barW = 28f * scale
            val gap = 14f * scale
            val totalW = 7 * barW + 6 * gap
            val startX = cx - totalW * 0.5f
            val heights = floatArrayOf(0.55f, 0.42f, 0.68f, 0.62f, 0.85f, 1.0f, 0.78f)
            for (d in 0 until 7) {
                val pop = springAt(elapsedSec - d * 0.08f, stiffness = 180f, damping = 0.5f).coerceIn(0f, 1.25f)
                val h = 150f * scale * heights[d] * pop
                val left = startX + d * (barW + gap)
                drawRoundRect(
                    color = if (d == 5) accentColor else primaryColor.copy(alpha = 0.5f),
                    topLeft = Offset(left, cy + 75f * scale - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                )
            }
        }
        else -> {
            // Subtle breathing ambient circle
            val pulse = 1f + sin(elapsedSec * 1.1f) * 0.05f
            drawCircle(accentColor.copy(alpha = 0.12f), radius = 140f * scale * pulse, center = Offset(cx, cy))
        }
    }
}

/**
 * Segmented capsule progress bars (`RewindProgress`: `gap = 4 dp`, `thickness = 4 dp`,
 * background alpha `0.28f`).
 */
@Composable
fun RewindProgressBars(
    count: Int,
    currentIndex: Int,
    currentFraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp),
    ) {
        if (count <= 0) return@Canvas
        val gapPx = 4.dp.toPx()
        val segW = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(2f)
        val r = size.height * 0.5f
        for (i in 0 until count) {
            val left = i * (segW + gapPx)
            drawRoundRect(
                color = color.copy(alpha = 0.28f),
                topLeft = Offset(left, 0f),
                size = Size(segW, size.height),
                cornerRadius = CornerRadius(r, r),
            )
            val fill = when {
                i < currentIndex -> 1f
                i == currentIndex -> currentFraction.coerceIn(0f, 1f)
                else -> 0f
            }
            if (fill > 0f) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, 0f),
                    size = Size((segW * fill).coerceAtLeast(size.height), size.height),
                    cornerRadius = CornerRadius(r, r),
                )
            }
        }
    }
}
