package com.lostf1sh.pixelplayeross.presentation.recap

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.StageSpring
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import kotlin.math.PI
import kotlin.math.floor
import timber.log.Timber

/** The yearly recap's own colours, on its card and on the page the card opens into. */
internal object RewindLook {
    val Ground = Color(0xFFFF6A3D)
    val Ink = Color(0xFF2A0C04)

    /** A digit's face while it has no cover. */
    val Empty = lerp(Ground, Ink, 0.28f)
}

/** Where a digit stands: the middle of its height, and how large it is. */
internal data class DigitPlace(val at: Offset, val size: Float)

/**
 * The number of a recap. Each digit is a window onto album covers that roll by behind it. The
 * card hands its number to the story it opens, which goes on with the same covers.
 */
internal class RewindNumber(val text: String, val covers: RewindCovers = RewindCovers()) {
    val digits: List<RewindDigit> = text.map { RewindDigit(it.toString()) }

    val hasFaces: Boolean get() = digits.any { it.faces.isNotEmpty() }
    val isResting: Boolean get() = digits.all { it.isResting }

    /** Deals [urls] out over the digits, like cards. */
    fun deal(urls: List<String>) {
        if (urls.isEmpty()) return
        val each = maxOf(1, 6 / digits.size + 1)
        digits.forEachIndexed { i, digit ->
            digit.faces = List(each) { j -> urls[(i + j * digits.size) % urls.size] }.distinct()
        }
    }

    fun step(seconds: Float) = digits.forEach { it.step(seconds) }
}

internal class RewindDigit(val glyph: String) {
    // State, so that covers dealt to a number at rest are drawn at once.
    var faces: List<String> by mutableStateOf(emptyList())
    private val roll = StageSpring(0f, stiffness = 90f, damping = 0.74f)
    private val grow = StageSpring(1f, stiffness = 300f, damping = 0.6f)

    val isResting: Boolean get() = roll.isResting && grow.isResting

    /** How much larger it is while a finger is near. */
    var growth: Float
        get() = grow.value
        set(value) {
            grow.target = value
        }

    fun roll() {
        roll.target = floor(roll.target + 0.5f) + 1f
    }

    fun step(seconds: Float) {
        roll.step(seconds)
        grow.step(seconds)
    }

    /** Draws the digit [size] tall around [at]: first its shape, then covers only inside it. */
    fun DrawScope.paint(stage: RewindStage, at: Offset, size: Float, turn: Float, page: Color, empty: Color) {
        if (size < 1f) return
        val drawn = 200f
        val text = stage.lay(glyph, drawn, weight = 900, tracking = 0f)
        val canvas = drawContext.canvas
        canvas.save()
        canvas.translate(at.x, at.y)
        if (turn != 0f) canvas.rotate(turn * 180f / PI.toFloat())
        canvas.scale(size / drawn, size / drawn)
        canvas.saveLayer(Rect(Offset.Zero, drawn * 0.6f), Paint())
        drawText(
            text,
            color = Color.Black,
            topLeft = Offset(-text.size.width / 2f, drawn * 0.345f - text.firstBaseline),
        )
        val side = drawn * 0.93f
        val first = floor(roll.value).toInt()
        for (i in first - 1..first + 1) {
            val top = (i - roll.value) * side - side / 2f
            if (top >= side / 2f || top <= -side * 1.5f) continue
            val box = Rect(-side / 2f, top, side / 2f, top + side + 0.6f)
            val face = faces.getOrNull(i.mod(faces.size.coerceAtLeast(1)))
            // Without covers the faces still differ, or rolling would not show.
            val blank = if (i.mod(2) == 0) empty else lerp(empty, page, 0.22f)
            cover(stage, face, box, blank, blend = BlendMode.SrcAtop)
            // A digit must not melt into its page.
            if (stage.covers.looksLike(face, page)) {
                drawRect(
                    empty.copy(alpha = 0.62f),
                    topLeft = box.topLeft,
                    size = box.size,
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
        canvas.restore()
        canvas.restore()
    }
}

/** The card a story opens out of and closes back into, in the pixels of its window. */
internal class RewindOrigin(
    val year: Int,
    val card: Rect,
    val cornerPx: Float,
    val digits: List<DigitPlace>,
    val number: RewindNumber,
    /** What the window showed when the card was tapped; it stays behind the growing card. */
    val backdrop: ImageBitmap?,
)

/** Hands the tapped card over to the screen it opens. */
internal object RewindOriginBus {
    private var waiting: RewindOrigin? = null

    fun offer(origin: RewindOrigin) {
        waiting = origin
    }

    /** The origin for [year], once: a recap opened any other way must not find an old one. */
    fun take(year: Int): RewindOrigin? = waiting?.takeIf { it.year == year }.also { waiting = null }
}

/** Takes a picture of the window [view] is in, or null where that is not possible. */
internal fun captureWindow(view: View, onDone: (ImageBitmap?) -> Unit) {
    val window = view.context.findActivity()?.window
    val root = view.rootView
    if (window == null || root.width <= 0 || root.height <= 0) {
        onDone(null)
        return
    }
    try {
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(
            window,
            bitmap,
            { result -> onDone(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null) },
            Handler(Looper.getMainLooper()),
        )
    } catch (e: IllegalArgumentException) {
        Timber.w(e, "No picture of the window to open the recap over")
        onDone(null)
    }
}

/** The part of the window the story fills, from its card to all of it. */
private class OpeningShape(
    private val card: Rect?,
    private val cornerPx: Float,
    private val opened: Float,
    private val pulledCornerPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val from = card ?: Rect(0f, 0f, size.width, size.height)
        val corner = maxOf(cornerPx * (1f - opened), pulledCornerPx)
        return Outline.Rounded(
            RoundRect(
                left = mix(from.left, 0f, opened),
                top = mix(from.top, 0f, opened),
                right = mix(from.right, size.width, opened),
                bottom = mix(from.bottom, size.height, opened),
                cornerRadius = CornerRadius(corner, corner),
            )
        )
    }
}

/**
 * Clips the story to its card while it opens and closes, and lets it hang from the finger that
 * pulls it down. Everything is read in the draw phase.
 *
 * @param opened 0 on the card, 1 filling the window.
 * @param pulled how far down it has been pulled, in pixels.
 */
@Composable
internal fun RewindRouteClipContainer(
    origin: RewindOrigin?,
    opened: () -> Float,
    closing: () -> Boolean,
    pulled: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val backdrop = origin?.backdrop ?: return@drawBehind
                if (opened() < 0.9995f || pulled() > 0f) drawImage(backdrop)
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val along = if (origin == null) 1f else opened().coerceIn(0f, 1f)
                    val down = pulled()
                    val away = if (size.height > 0f) (down / size.height).coerceIn(0f, 1f) else 0f
                    // Lands on the card rather than vanishing over it.
                    alpha = if (origin != null && closing()) (along / 0.22f).coerceIn(0f, 1f) else 1f
                    translationY = down
                    scaleX = 1f - away * 0.14f
                    scaleY = 1f - away * 0.14f
                    if (along < 0.9995f || down > 0f) {
                        clip = true
                        shape = OpeningShape(
                            card = origin?.card,
                            cornerPx = origin?.cornerPx ?: 0f,
                            opened = along,
                            pulledCornerPx = (away * 6f).coerceAtMost(1f) * 28.dp.toPx(),
                        )
                    }
                }
        ) {
            content()
        }
    }
}
