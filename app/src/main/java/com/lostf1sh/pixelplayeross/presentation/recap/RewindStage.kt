package com.lostf1sh.pixelplayeross.presentation.recap

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.springAt
import com.lostf1sh.pixelplayeross.utils.LocalArtworkUri
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Side a cover is decoded at; the largest one is drawn about this wide on a phone. */
private const val COVER_PX = 512

/** The phone every length on the stage is written for. */
private const val STAGE_WIDTH = 412f
private const val STAGE_HEIGHT = 740f

/** The pictures the story draws, decoded once and shared between its pages and the entry card. */
internal class RewindCovers {
    private val images = mutableStateMapOf<String, ImageBitmap>()
    private val tones = HashMap<String, Color>()
    private val asked = HashSet<String>()

    operator fun get(url: String?): ImageBitmap? = url?.let { images[it] }

    /** Whether [url]'s picture would disappear on a page coloured [page]. */
    fun looksLike(url: String?, page: Color): Boolean {
        val tone = tones[url ?: return false] ?: return false
        return abs(tone.red - page.red) + abs(tone.green - page.green) + abs(tone.blue - page.blue) < 0.62f
    }

    suspend fun load(context: Context, urls: Iterable<String?>) = coroutineScope {
        for (url in urls) {
            if (url.isNullOrBlank() || !asked.add(url)) continue
            launch {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(COVER_PX)
                        // The average colour is read from the pixels.
                        .allowHardware(false)
                        .diskCachePolicy(
                            if (LocalArtworkUri.isLocalArtworkUri(url)) CachePolicy.DISABLED else CachePolicy.ENABLED
                        )
                        .build()
                    val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                    if (drawable != null) {
                        val (bitmap, tone) = withContext(Dispatchers.Default) {
                            val bitmap = drawable.toBitmap()
                            bitmap to bitmap.averageColor()
                        }
                        tones[url] = tone
                        images[url] = bitmap.asImageBitmap()
                    }
                } finally {
                    // Missing or cancelled ones may be asked for again.
                    if (url !in images) asked.remove(url)
                }
            }
        }
    }
}

private fun Bitmap.averageColor(): Color {
    val small = Bitmap.createScaledBitmap(this, 8, 8, true)
    var red = 0
    var green = 0
    var blue = 0
    for (y in 0 until 8) for (x in 0 until 8) {
        val pixel = small.getPixel(x, y)
        red += android.graphics.Color.red(pixel)
        green += android.graphics.Color.green(pixel)
        blue += android.graphics.Color.blue(pixel)
    }
    return Color(red / 64, green / 64, blue / 64)
}

/** The stage's font at each weight it writes in. */
@Composable
internal fun rememberRewindFonts(): Map<Int, FontFamily> {
    val medium = rememberRecapFlexFont(weight = 520, width = 104f)
    val bold = rememberRecapFlexFont(weight = 700, width = 108f)
    val heavy = rememberRecapFlexFont(weight = 860, width = 114f)
    val black = rememberRecapFlexFont(weight = 950, width = 100f)
    return remember(medium, bold, heavy, black) {
        mapOf(500 to medium, 700 to bold, 800 to heavy, 900 to black)
    }
}

/**
 * The surface the story is drawn on. Every length in the scenes is in stage units, sized for a
 * 412 x 740 phone; [scale] is how many pixels one of them takes on this screen.
 */
internal class RewindStage(
    widthPx: Float,
    heightPx: Float,
    topPx: Float,
    bottomPx: Float,
    val rtl: Boolean,
    /** No motion: every scene shows as it is once it has been told. */
    val still: Boolean,
    private val measurer: TextMeasurer,
    private val fonts: Map<Int, FontFamily>,
    val covers: RewindCovers,
    val scale: Float = min(widthPx / STAGE_WIDTH, heightPx / STAGE_HEIGHT),
) {
    val width = widthPx / scale
    val height = heightPx / scale
    val top = topPx / scale
    val bottom = bottomPx / scale

    /** Below 1 where the window leaves less room than the reference phone. */
    val k = ((height - top - bottom) / 620f).coerceIn(0.72f, 1f)
    val left = 24f
    val right = width - 24f

    /** The story's own clock in seconds, for what never stops moving. Set by the story. */
    var clock: () -> Float = { 0f }
    val now: Float get() = if (still) 0f else clock()

    private data class Key(
        val text: String,
        val size: Float,
        val weight: Int,
        val width: Int,
        val lines: Int,
        val leading: Float,
        val tracking: Float,
        val align: TextAlign,
    )

    private val laid = HashMap<Key, TextLayoutResult>()
    private val fitted = HashMap<Key, Float>()

    fun rise(t: Float, after: Float = 0f, stiffness: Float = 175f, damping: Float = 0.84f): Float =
        if (still) 1f else springAt(t - after, stiffness, damping)

    fun ramp(t: Float, after: Float, length: Float): Float =
        if (still) 1f else ((t - after) / length).coerceIn(0f, 1f)

    /** [x] from the reading-start edge, on whichever side that is. */
    fun flip(x: Float): Float = if (rtl) width - x else x

    fun lay(
        text: String,
        size: Float,
        weight: Int,
        maxWidth: Float = Float.POSITIVE_INFINITY,
        lines: Int = 1,
        leading: Float = 1.12f,
        tracking: Float = -0.02f,
        align: TextAlign = TextAlign.Unspecified,
        cached: Boolean = true,
    ): TextLayoutResult {
        val across = if (maxWidth.isInfinite()) Constraints.Infinity else ceil(maxWidth).toInt().coerceAtLeast(1)
        val key = Key(text, size, weight, across, lines, leading, tracking, align)
        if (cached) laid[key]?.let { return it }
        val result = measurer.measure(
            text = text,
            style = TextStyle(
                fontFamily = fonts[weight] ?: fonts.getValue(700),
                fontSize = size.sp,
                lineHeight = (size * leading).sp,
                letterSpacing = tracking.em,
                textAlign = align,
            ),
            overflow = if (across == Constraints.Infinity) TextOverflow.Visible else TextOverflow.Ellipsis,
            softWrap = lines > 1,
            maxLines = lines,
            // An aligned text needs the whole width to be aligned in.
            constraints = if (align == TextAlign.Unspecified || across == Constraints.Infinity) {
                Constraints(maxWidth = across)
            } else {
                Constraints.fixedWidth(across)
            },
        )
        if (cached) {
            if (laid.size > 300) laid.clear()
            laid[key] = result
        }
        return result
    }

    /** The largest size from [size] down to [least] at which [text] fits without breaking a word. */
    fun fit(
        text: String,
        size: Float,
        least: Float,
        maxWidth: Float,
        lines: Int = 1,
        weight: Int = 700,
        leading: Float = 1.12f,
        tracking: Float = -0.02f,
    ): Float {
        if (maxWidth.isInfinite()) return size
        val key = Key(text, size, weight, maxWidth.toInt(), lines, leading, tracking, TextAlign.Unspecified)
        fitted[key]?.let { return it }
        var at = size
        while (at > least) {
            val result = lay(text, at, weight, maxWidth, lines, leading, tracking, cached = false)
            val whole = result.multiParagraph.intrinsics.minIntrinsicWidth <= maxWidth + 1f
            if (whole && !result.multiParagraph.didExceedMaxLines && !result.didOverflowWidth &&
                (lines > 1 || result.multiParagraph.intrinsics.maxIntrinsicWidth <= maxWidth + 1f)
            ) break
            at = (at * 0.94f).coerceAtLeast(least)
        }
        if (fitted.size > 300) fitted.clear()
        fitted[key] = at
        return at
    }
}

/**
 * One line of free text with its middle (or baseline) at [y]. [anchor] says which part of it
 * stands at [x]: 0 its reading start, 0.5 its middle, 1 its end.
 */
internal fun DrawScope.label(
    stage: RewindStage,
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    weight: Int = 700,
    anchor: Float = 0f,
    maxWidth: Float = Float.POSITIVE_INFINITY,
    least: Float = size * 0.68f,
    tracking: Float = -0.02f,
    opacity: Float = 1f,
    onBaseline: Boolean = false,
    cached: Boolean = true,
) {
    if (opacity <= 0.01f || size < 1f || text.isEmpty()) return
    val fits = stage.fit(text, size, least, maxWidth, weight = weight, tracking = tracking)
    val laid = stage.lay(text, fits, weight, maxWidth, tracking = tracking, cached = cached)
    val across = laid.size.width
    val from = x - across * (if (stage.rtl) 1f - anchor else anchor)
    val top = if (onBaseline) y - laid.firstBaseline else y - laid.size.height / 2f
    drawText(laid, color = color, topLeft = Offset(from, top), alpha = opacity.coerceIn(0f, 1f))
}

/** The picture at [url] cropped square into [box], or [empty] while there is none. */
internal fun DrawScope.cover(
    stage: RewindStage,
    url: String?,
    box: Rect,
    empty: Color,
    opacity: Float = 1f,
    blend: BlendMode = BlendMode.SrcOver,
) {
    val image = stage.covers[url]
    if (image == null) {
        drawRect(empty, topLeft = box.topLeft, size = box.size, alpha = opacity, blendMode = blend)
        return
    }
    val side = min(image.width, image.height)
    drawIntoBox(image, side, box, opacity, blend)
}

private fun DrawScope.drawIntoBox(image: ImageBitmap, side: Int, box: Rect, opacity: Float, blend: BlendMode) {
    // Whole pixels only: draw a round number of them and let the canvas do the placing.
    val drawn = 512
    drawContext.canvas.save()
    drawContext.canvas.translate(box.left, box.top)
    drawContext.canvas.scale(box.width / drawn, box.height / drawn)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - side) / 2, (image.height - side) / 2),
        srcSize = IntSize(side, side),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(drawn, drawn),
        alpha = opacity.coerceIn(0f, 1f),
        blendMode = blend,
    )
    drawContext.canvas.restore()
}

/** A plain [shape] around [at]. */
internal fun DrawScope.fill(color: Color, shape: SoftShape, at: Offset, radius: Float, turn: Float = 0f) {
    if (radius <= 0.1f) return
    drawPath(placePath(shape.path, at.x, at.y, radius, turn), color)
}

/** The picture at [url] cut to [shape]; without one, [monogram] on [empty]. */
internal fun DrawScope.shaped(
    stage: RewindStage,
    url: String?,
    shape: SoftShape,
    at: Offset,
    radius: Float,
    empty: Color,
    turn: Float = 0f,
    monogram: String? = null,
    monogramColor: Color = Color.White,
) {
    if (radius <= 0.1f) return
    val outline = placePath(shape.path, at.x, at.y, radius, turn)
    clipPath(outline) {
        val reach = radius * 1.12f
        cover(stage, url, Rect(at.x - reach, at.y - reach, at.x + reach, at.y + reach), empty)
    }
    if (monogram != null && stage.covers[url] == null) {
        // Drawn at one size and scaled with the shape, so a growing one is measured only once.
        drawContext.canvas.save()
        drawContext.canvas.translate(at.x, at.y)
        drawContext.canvas.scale(radius / 100f, radius / 100f)
        label(stage, monogram, 0f, 0f, 78f, monogramColor, weight = 900, anchor = 0.5f, maxWidth = 150f)
        drawContext.canvas.restore()
    }
}

/** One paragraph of a page's words. */
internal class RewindLine(
    val text: String,
    val size: Float,
    val weight: Int = 700,
    val color: Color? = null,
    /** Room above it. */
    val gap: Float = 0f,
    /** Seconds into the page at which it comes. */
    val after: Float = 0.3f,
    val least: Float = min(size, 14f),
    val lines: Int = 1,
    val leading: Float = 1.14f,
    val tracking: Float = -0.02f,
    val align: TextAlign = TextAlign.Start,
    /** What it says right now, for a counting line; [text] is what it ends on. */
    val live: (() -> String)? = null,
) {
    companion object {
        fun headline(text: String, size: Float = 42f, after: Float = 0.3f, gap: Float = 0f, lines: Int = 3) =
            RewindLine(
                text, size, weight = 800, after = after, gap = gap, lines = lines,
                least = 24f, leading = 1.02f, tracking = -0.03f,
            )
    }
}

/** A page's words. Each row of them comes up from behind its own foot. */
internal class RewindWords(
    private val stage: RewindStage,
    lines: List<RewindLine>,
    private val width: Float,
) {
    private class Placed(val line: RewindLine, val laid: TextLayoutResult, val size: Float, val y: Float)

    private val placed: List<Placed>
    val height: Float

    init {
        var y = 0f
        placed = lines.map { line ->
            val size = stage.fit(
                line.text, line.size, line.least, width, line.lines, line.weight, line.leading, line.tracking,
            )
            if (y > 0f) y += line.gap
            val laid = lay(line, line.text, size)
            Placed(line, laid, size, y).also { y += laid.size.height }
        }
        height = y
    }

    private fun lay(line: RewindLine, text: String, size: Float): TextLayoutResult = stage.lay(
        text, size, line.weight, width, line.lines, line.leading, line.tracking,
        // By the reading direction of the app, not of each text.
        align = when (line.align) {
            TextAlign.Start -> if (stage.rtl) TextAlign.Right else TextAlign.Left
            else -> line.align
        },
        cached = line.live == null,
    )

    /** Where the line at [index] starts, below the top of the words. */
    fun topOf(index: Int): Float = placed[index].y

    fun DrawScope.paint(left: Float, top: Float, t: Float, ink: Color) {
        for (item in placed) {
            val line = item.line
            val from = line.after - 0.13f
            if (!stage.still && t <= from) continue
            val color = line.color ?: ink
            val laid = line.live?.let { lay(line, it(), item.size) } ?: item.laid
            val y = top + item.y
            val rows = laid.lineCount
            if (stage.still || t >= from + 0.95f + (rows - 1) * 0.09f) {
                drawText(laid, color = color, topLeft = Offset(left, y))
                continue
            }
            for (row in 0 until rows) {
                val risen = stage.rise(t, from + row * 0.09f)
                if (risen <= 0f) continue
                val rowTop = laid.getLineTop(row)
                val rowBottom = laid.getLineBottom(row)
                // Room for what hangs under the row, such as a g.
                val hang = item.size * 0.12f
                val foot = rowBottom + hang
                clipRect(left - item.size, y + rowTop - item.size * 0.3f, left + width + item.size, y + foot) {
                    translate(left, y + (1f - risen) * (foot - rowTop) * 1.12f) {
                        clipRect(
                            left = -item.size,
                            top = if (row == 0) -item.size * 0.3f else rowTop,
                            right = width + item.size,
                            bottom = if (row == rows - 1) foot else rowBottom,
                        ) {
                            drawText(laid, color = color)
                        }
                    }
                }
            }
        }
    }
}

/** A box with fully or partly round corners. */
internal fun DrawScope.roundBox(box: Rect, radius: Float, color: Color) {
    if (box.width <= 0f || box.height <= 0f) return
    val corner = min(radius, min(box.width, box.height) / 2f)
    drawRoundRect(
        color = color,
        topLeft = box.topLeft,
        size = Size(box.width, box.height),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner, corner),
    )
}

/** The body of water standing up to [level], its surface moving with [t]. */
internal fun waterPath(width: Float, height: Float, level: Float, t: Float, swell: Float, into: Path = Path()): Path {
    into.reset()
    into.moveTo(-4f, height + 60f)
    var x = -4f
    while (x <= width + 8f) {
        into.lineTo(
            x,
            level + kotlin.math.sin(x / 64f + t * 2.3f) * swell + kotlin.math.sin(x / 31f - t * 1.7f) * swell * 0.35f,
        )
        x += 8f
    }
    into.lineTo(width + 8f, height + 60f)
    into.close()
    return into
}

