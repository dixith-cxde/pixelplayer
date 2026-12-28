package com.lostf1sh.pixelplayeross.presentation.recap

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Period palettes matching Mornye's `RewindLook` (Material Expressive vivid solid colors). */
enum class RewindLook(
    val ground: Color,
    val ink: Color,
    val accent: Color,
) {
    Year(ground = Color(0xFFFF6A3D), ink = Color(0xFF2A0C04), accent = Color(0xFFFFB499)),
    Weeks(ground = Color(0xFF8EA6FF), ink = Color(0xFF13214A), accent = Color(0xFFC7D3FF)),
    Quarter(ground = Color(0xFFFFCB2F), ink = Color(0xFF2B2205), accent = Color(0xFFFFE58A)),
    HalfYear(ground = Color(0xFFFFB4CB), ink = Color(0xFF4A0F2B), accent = Color(0xFFFFD9E5)),
}

/**
 * Shared-element origin captured when tapping a Recap entry card so the story screen expands
 * cleanly out of the card's exact rect and corner radius.
 */
data class RewindOrigin(
    val cardRect: Rect,
    val cornerRadiusPx: Float,
    val look: RewindLook,
    val digitsText: String,
)

@Stable
class RewindOriginState {
    var active by mutableStateOf<RewindOrigin?>(null)
        private set

    fun start(origin: RewindOrigin) {
        active = origin
    }

    fun clear() {
        active = null
    }
}

object RewindOriginBus {
    val state = RewindOriginState()
}

/**
 * Cover-masked rolling digit display (`RewindNumber` / `RewindDigit`):
 * - Draws each digit silhouette into an offscreen layer, then fills with rolling geometric
 *   blocks via `BlendMode.SrcAtop`.
 * - Idle rolls every `4200 ms` (`stiffness = 90, damping = 0.74`).
 * - Pointer/touch proximity inflates digits with Gaussian falloff
 *   `1 + 0.2 * exp(-(dx / (digit * 0.55))^2)`.
 */
@Composable
fun RewindCoverDigits(
    digits: String,
    look: RewindLook,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    inkOverride: Color? = null,
    accentOverride: Color? = null,
) {
    val reduced = rememberReducedMotion()
    var pointerX by remember { mutableFloatStateOf(Float.NaN) }
    val rollAnim = remember { Animatable(0f) }

    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        var step = 0f
        while (true) {
            delay(4200L)
            step += 1f
            rollAnim.animateTo(step, spring(dampingRatio = 0.74f, stiffness = 90f))
        }
    }

    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val resolvedInk = inkOverride ?: look.ink
    val resolvedAccent = accentOverride ?: look.accent
    val cellColors = remember(resolvedInk, resolvedAccent) {
        listOf(
            resolvedInk,
            resolvedInk.copy(alpha = 0.78f),
            resolvedAccent,
            resolvedInk.copy(alpha = 0.92f),
        )
    }
    val glyphShapes = remember { arrayOf(SoftShape.Cookie9, SoftShape.Clover, SoftShape.Flower, SoftShape.Sun) }
    val scratch = remember { Path() }

    Canvas(
        modifier = modifier
            .height(height)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(digits) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> pointerX = offset.x },
                    onHorizontalDrag = { change, _ ->
                        pointerX = change.position.x
                    },
                    onDragEnd = { pointerX = Float.NaN },
                    onDragCancel = { pointerX = Float.NaN },
                )
            },
    ) {
        if (digits.isEmpty()) return@Canvas
        val count = digits.length
        val slotW = (size.width / count).coerceAtMost(size.height * 0.85f)
        val totalW = slotW * count
        val startX = (size.width - totalW) * 0.5f
        val baseTextSize = size.height * 0.96f
        val roll = rollAnim.value

        for (i in 0 until count) {
            val ch = digits[i].toString()
            val cx = startX + i * slotW + slotW * 0.5f
            val mag = if (pointerX.isFinite()) {
                val dx = (cx - pointerX) / (slotW * 0.55f).coerceAtLeast(1f)
                1f + 0.2f * exp(-dx * dx)
            } else {
                1f
            }
            textPaint.textSize = baseTextSize * mag
            textPaint.color = resolvedInk.toArgb()
            val fm = textPaint.fontMetrics
            val baseline = size.height * 0.5f - (fm.ascent + fm.descent) * 0.5f
            drawContext.canvas.nativeCanvas.drawText(ch, cx, baseline, textPaint)
        }

        // Mask rolling stylized art inside the digit silhouettes via SrcAtop
        val tileH = size.height
        for (i in 0 until count) {
            val cx = startX + i * slotW + slotW * 0.5f
            val phase = (roll + i * 0.35f) % 4f
            val baseIdx = phase.toInt()
            val frac = phase - baseIdx
            for (k in 0..1) {
                val yOffset = (k - frac) * tileH
                val shapeIdx = (baseIdx + k + i) % glyphShapes.size
                val color = cellColors[(baseIdx + k + i) % cellColors.size]
                val path = placePath(glyphShapes[shapeIdx].path, cx, size.height * 0.5f + yOffset, slotW * 0.72f, (i + k) * 0.4f, scratch)
                drawPath(path, color, blendMode = BlendMode.SrcAtop)
            }
        }
    }
}

/**
 * Animated card-to-story reveal wrapper (`RewindRoute` / `_Opening`):
 * - Forward spring: `stiffness = 96, dampingRatio = 0.95`
 * - Reverse dismissal fades opacity over the final `22%` (`(v / 0.22).coerceIn(0, 1)`)
 */
@Composable
fun RewindRouteClipContainer(
    origin: RewindOrigin?,
    progress: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val p = progress.coerceIn(0f, 1f)
    val fade = (p / 0.22f).coerceIn(0f, 1f)
    val clipShape = if (origin != null && p < 0.999f) {
        remember(origin, p) {
            object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                    val r = Rect(
                        left = mix(origin.cardRect.left, 0f, p),
                        top = mix(origin.cardRect.top, 0f, p),
                        right = mix(origin.cardRect.right, size.width, p),
                        bottom = mix(origin.cardRect.bottom, size.height, p),
                    )
                    val corner = origin.cornerRadiusPx * (1f - p).coerceAtLeast(0f)
                    val path = Path().apply {
                        addRoundRect(RoundRect(r, CornerRadius(corner, corner)))
                    }
                    return Outline.Generic(path)
                }
            }
        }
    } else {
        null
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (origin != null) fade else 1f
                if (clipShape != null) {
                    clip = true
                    shape = clipShape
                }
            },
    ) {
        content()
    }
}
