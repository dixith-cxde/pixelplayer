package com.lostf1sh.pixelplayeross.presentation.settings.places

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.ShapeMorph
import com.lostf1sh.pixelplayeross.presentation.motion.SoftOutline
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.StageSpring
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.stageOutline
import com.lostf1sh.pixelplayeross.presentation.splash.BrandMark
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Live visual state snapshot reflected in the miniature Settings illustrations. */
data class PictureState(
    val isDark: Boolean = true,
    val isSystemTheme: Boolean = true,
    val libraryGrid: Boolean = true,
    val interfaceScale: Float = 1f,
    val showStatusBar: Boolean = true,
    val fullScreenCover: Boolean = true,
    val movingBackground: Boolean = true,
    val coverSize: Float = 0.92f,
    val coverFade: Float = 0.52f,
    val snow: Boolean = false,
    val equalizer: FloatArray = floatArrayOf(2.5f, 1.2f, -0.5f, 1.8f, 3.0f),
    val sameLoudness: Boolean = true,
    val spatial: Boolean = false,
    val pitch: Float = 0f,
    val mixSeconds: Float = 0.35f,
    val gapless: Boolean = true,
    val autoplay: Boolean = true,
    val skipBack: Int = 10,
    val skipForward: Int = 30,
    val haptics: Boolean = true,
    val headphonesResume: Boolean = true,
    val directOutput: Boolean = true,
    val outputUsbDac: Boolean = false,
    val outputUnchanged: Boolean = true,
    val lyricsScale: Float = 1f,
    val lyricLineCard: Boolean = true,
    val romanize: Boolean = true,
    val romanizedFirst: Boolean = false,
    val translate: Boolean = true,
    val scanning: Boolean = false,
    val serversConnected: Boolean = true,
    val deviceConnected: Boolean = true,
    val newEpisodes: Int = 3,
    val downloadsAtOnce: Int = 3,
    val qualityLevel: Int = 2, // 0 = small, 1 = cd, 2 = hiRes
    val fallback: Boolean = true,
    val writesTags: Boolean = true,
    val tagDetail: Int = 2, // 0 = crisp, 1 = medium, 2 = coarse
    val activeTab: Int = 0, // 0..3
    val backupRunning: Boolean = false,
    val backupDone: Boolean = true,
    val connectedAccounts: BooleanArray = booleanArrayOf(true, false, true, true),
    val versionLabel: String = "0.9.0",
    val outsideCountPercent: Boolean = false,
    val outsideShowCovers: Boolean = true,
    val lockStyleIndex: Int = 1, // 0..2
)

/**
 * Shared animation state for Settings bento tiles and open category header.
 * Keeps springs alive across grid -> page transitions so illustrations continue mid-motion.
 */
@Stable
class PlaceMotion(
    var still: Boolean = false,
) {
    private val start = 21.3f
    var now by mutableFloatStateOf(start)
        private set
    var frameTick by mutableFloatStateOf(0f)
        private set

    private val springs = HashMap<Any, StageSpring>()
    private val morphs = HashMap<Any, ShapeMorph>()
    private val rolls = HashMap<Any, RollingTextState>()

    private var lastTouchSec = 0f
    private var awakeUntilSec = 12f
    private var awakeCheckCount = 3

    fun wake() {
        awakeCheckCount = 3
        awakeUntilSec = now + 12f
    }

    val isSettling: Boolean
        get() = awakeCheckCount > 0 ||
            springs.values.any { !it.isResting } ||
            morphs.values.any { !it.isResting } ||
            rolls.values.any { it.time < RollingTextState.DURATION }

    val isDrifting: Boolean
        get() = !still && now < awakeUntilSec

    fun step(seconds: Float) {
        if (awakeCheckCount > 0) awakeCheckCount--
        val dt = if (still) Float.POSITIVE_INFINITY else seconds.coerceIn(0f, 0.05f)
        if (!still) {
            val driftFactor = if (now < awakeUntilSec) {
                clamped((awakeUntilSec - now) / 2f)
            } else {
                0f
            }
            now += dt * driftFactor
        }
        springs.values.forEach { it.step(dt) }
        morphs.values.forEach { it.step(dt) }
        rolls.values.forEach { if (it.time < RollingTextState.DURATION) it.time += seconds }
        frameTick += 1f
    }

    fun spring(
        key: Any,
        target: Float,
        stiffness: Float = 170f,
        damping: Float = 0.78f,
    ): Float {
        val sp = springs.getOrPut(key) { StageSpring(target, stiffness = stiffness, damping = damping) }
        if (still) sp.jump(target) else sp.target = target
        return sp.value
    }

    fun flag(key: Any, on: Boolean): Float = spring(key, if (on) 1f else 0f)

    fun nudge(key: Any, value: Float) {
        if (!still) springs[key]?.value = value
    }

    fun morph(key: Any, shape: SoftShape): ShapeMorph {
        val m = morphs.getOrPut(key) { ShapeMorph(shape) }
        m.to(shape)
        if (still) m.step(Float.POSITIVE_INFINITY)
        return m
    }

    fun rolling(key: Any, text: String): RollingTextState {
        val state = rolls.getOrPut(key) { RollingTextState(text) }
        if (state.text != text) {
            state.before = state.text
            state.text = text
            state.time = if (still) RollingTextState.DURATION else 0f
        }
        return state
    }

    fun notePainted() {
        lastTouchSec = now
    }
}

class RollingTextState(var text: String) {
    var before: String = text
    var time: Float = DURATION

    companion object {
        const val DURATION = 0.34f
    }
}

/**
 * Kotlin/Compose drawing kit mirroring Mornye's `PictureCanvas`.
 * Provides springs, shapes, rolling text, wavy lines, and 56 unique theme-matched procedural
 * miniature album covers (`8` large × `7` small [SoftShape] combos).
 */
class PictureCanvas(
    val motion: PlaceMotion,
    val scheme: ColorScheme,
    val state: PictureState,
    val onGround: Color,
    val isRtl: Boolean = false,
) {
    val onGround2: Color = onGround.copy(alpha = onGround.alpha * 0.72f)
    val now: Float get() = motion.now

    private var alphaMultiplier = 1f
    private val scratchPath = Path()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun ink(color: Color): Color =
        if (alphaMultiplier >= 0.999f) color else color.copy(alpha = (color.alpha * alphaMultiplier).coerceIn(0f, 1f))

    fun faded(scope: DrawScope, alpha: Float, draw: DrawScope.() -> Unit) {
        val share = alpha.coerceIn(0f, 1f)
        if (share < 0.01f) return
        val prev = alphaMultiplier
        alphaMultiplier *= share
        scope.draw()
        alphaMultiplier = prev
    }

    fun placed(
        scope: DrawScope,
        x: Float,
        y: Float,
        scale: Float = 1f,
        turnRad: Float = 0f,
        draw: DrawScope.() -> Unit,
    ) {
        scope.withTransform({
            translate(x, y)
            if (turnRad != 0f) rotate(turnRad * (180f / PI.toFloat()), pivot = Offset.Zero)
            if (scale != 1f) scale(scale, scale, pivot = Offset.Zero)
        }) {
            draw()
        }
    }

    fun dot(scope: DrawScope, x: Float, y: Float, radius: Float, color: Color) {
        if (radius <= 0f) return
        scope.drawCircle(color = ink(color), radius = radius, center = Offset(x, y))
    }

    fun box(
        scope: DrawScope,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        corner: Float,
        color: Color,
    ) {
        if (width <= 0f || height <= 0f) return
        val r = corner.coerceIn(0f, min(width, height) * 0.5f)
        scope.drawRoundRect(
            color = ink(color),
            topLeft = Offset(x, y),
            size = androidx.compose.ui.geometry.Size(width, height),
            cornerRadius = CornerRadius(r, r),
        )
    }

    fun line(scope: DrawScope, from: Offset, to: Offset, width: Float, color: Color) {
        scope.drawLine(
            color = ink(color),
            start = from,
            end = to,
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
    }

    fun stroke(scope: DrawScope, path: Path, width: Float, color: Color) {
        scope.drawPath(
            path = path,
            color = ink(color),
            style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    fun shape(
        scope: DrawScope,
        outline: SoftOutline,
        x: Float,
        y: Float,
        radius: Float,
        color: Color,
        turnRad: Float = 0f,
    ) {
        if (radius <= 0.2f) return
        val placed = placePath(outline.path, x, y, radius, turnRad, scratchPath)
        scope.drawPath(placed, ink(color))
    }

    fun mark(scope: DrawScope, x: Float, y: Float, height: Float, color: Color) {
        with(BrandMark) {
            scope.draw(center = Offset(x, y), height = height, color = ink(color))
        }
    }

    fun text(
        scope: DrawScope,
        value: String,
        x: Float,
        y: Float,
        sizePx: Float,
        color: Color,
        centered: Boolean = false,
        bold: Boolean = true,
        maxWidth: Float = Float.POSITIVE_INFINITY,
    ) {
        if (value.isEmpty() || sizePx <= 1f) return
        val c = ink(color)
        if (c.alpha <= 0.01f) return
        textPaint.color = c.toArgb()
        textPaint.textSize = sizePx
        textPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
        textPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val display = if (maxWidth.isFinite() && textPaint.measureText(value) > maxWidth) {
            var end = value.length
            while (end > 1 && textPaint.measureText(value.substring(0, end) + "…") > maxWidth) end--
            value.substring(0, end) + "…"
        } else {
            value
        }
        scope.drawContext.canvas.nativeCanvas.drawText(display, x, y, textPaint)
    }

    fun widthOf(value: String, sizePx: Float, bold: Boolean = true): Float {
        textPaint.textSize = sizePx
        textPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        return textPaint.measureText(value)
    }

    /** Rolling label swap: old text glides `-12` up and fades while new enters from `+12`. */
    fun rolling(
        scope: DrawScope,
        key: Any,
        words: String,
        x: Float,
        y: Float,
        sizePx: Float,
        color: Color,
        centered: Boolean = false,
        maxWidth: Float = Float.POSITIVE_INFINITY,
    ) {
        val state = motion.rolling(key, words)
        val along = (state.time / RollingTextState.DURATION).coerceIn(0f, 1f)
        if (along >= 1f) {
            text(scope, words, x, y, sizePx, color, centered = centered, maxWidth = maxWidth)
            return
        }
        val eased = easeOutCubic(along)
        faded(scope, 1f - along * 2.4f) {
            text(scope, state.before, x, y - sizePx * 0.8f * eased, sizePx, color, centered = centered, maxWidth = maxWidth)
        }
        faded(scope, along * 1.9f - 0.55f) {
            text(scope, words, x, y + sizePx * 0.8f * (1f - eased), sizePx, color, centered = centered, maxWidth = maxWidth)
        }
    }

    /** Animated sine playback line up to [share], straight rest line after. */
    fun wave(
        scope: DrawScope,
        x: Float,
        y: Float,
        width: Float,
        share: Float,
        height: Float,
        thickness: Float,
        length: Float,
        color: Color,
        rest: Color,
    ) {
        val end = x + width * share.coerceIn(0f, 1f)
        if (end + thickness * 2f < x + width) {
            line(scope, Offset(end + thickness * 2f, y), Offset(x + width, y), thickness, rest)
        }
        scratchPath.reset()
        scratchPath.moveTo(x, y)
        val step = maxOf(1.5f, length / 14f)
        var at = x
        while (at < end) {
            val edge = min(1f, min((at - x) / 9f, (end - at) / 9f)).coerceAtLeast(0f)
            val dy = sin((at - x - now * 26f) / length * FULL_TURN) * height * edge
            scratchPath.lineTo(at, y + dy)
            at += step
        }
        stroke(scope, scratchPath, thickness, color)
    }

    /** Procedural cover artwork painted strictly in theme roles (56 unique combos). */
    private fun paintCoverArt(scope: DrawScope, index: Int, s: ColorScheme = scheme) {
        val safe = ((index % COVER_COUNT) + COVER_COUNT) % COVER_COUNT
        val surface = s.surface
        val (back, front, small) = when (safe % 7) {
            0 -> Triple(lerp(surface, s.primary, 0.24f), s.primary, s.tertiaryContainer)
            1 -> Triple(lerp(surface, s.tertiary, 0.70f), lerp(surface, s.tertiary, 0.16f), s.primary)
            2 -> Triple(s.primary, s.primaryContainer, s.tertiary)
            3 -> Triple(lerp(surface, s.secondary, 0.20f), s.secondary, s.primaryContainer)
            4 -> Triple(lerp(surface, s.tertiary, 0.24f), s.tertiary, s.primaryContainer)
            5 -> Triple(s.inverseSurface, s.inversePrimary, s.tertiaryContainer)
            else -> Triple(s.tertiaryContainer, s.primary, s.tertiary)
        }
        scope.drawRect(color = ink(back), topLeft = Offset(-112f, -112f), size = androidx.compose.ui.geometry.Size(224f, 224f))
        val side = if (safe % 4 == 2) -1f else 1f
        shape(scope, LARGE_SHAPES[safe % LARGE_SHAPES.size], side * 32f, 6f, 92f, front, safe * 0.7f)
        shape(scope, SMALL_SHAPES[safe % SMALL_SHAPES.size], side * -44f, 46f, 38f, small, side * 0.3f)
    }

    fun cover(
        scope: DrawScope,
        index: Int,
        x: Float,
        y: Float,
        half: Float,
        corner: Float = 0f,
        round: Float = 0f,
        outline: SoftOutline = SoftShape.Cookie9,
        turnRad: Float = 0f,
        bite: Pair<Offset, Float>? = null,
        customScheme: ColorScheme = scheme,
    ) {
        if (half < 1f) return
        val scale = half / 100f
        val clip = Path()
        if (round >= 0.999f) {
            placePath(outline.path, 0f, 0f, 100f, turnRad, clip)
        } else if (bite != null && bite.second > 1f) {
            val localBite = Offset((bite.first.x - x) / scale, (bite.first.y - y) / scale)
            stageOutline(
                rect = Rect(-100f, -100f, 100f, 100f),
                corner = corner / scale,
                biteCenter = localBite,
                biteRadius = bite.second / scale,
                target = clip,
            )
        } else {
            val r = (corner / scale).coerceIn(0f, 100f)
            clip.addRoundRect(RoundRect(Rect(-100f, -100f, 100f, 100f), CornerRadius(r, r)))
        }
        scope.withTransform({
            translate(x, y)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            clipPath(clip) {
                paintCoverArt(this, index, customScheme)
            }
        }
    }

    fun coverIn(scope: DrawScope, index: Int, rect: Rect, alpha: Float = 1f) {
        val half = maxOf(rect.width, rect.height) * 0.5f
        if (half < 1f) return
        faded(scope, alpha) {
            clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                withTransform({
                    translate(rect.center.x, rect.center.y)
                    scale(half / 100f, half / 100f, pivot = Offset.Zero)
                }) {
                    paintCoverArt(this, index)
                }
            }
        }
    }

    fun fadingCover(
        scope: DrawScope,
        index: Int,
        rect: Rect,
        corner: Float,
        share: Float,
        strength: Float,
        pageColor: Color?,
    ) {
        val clip = Path().apply {
            val r = corner.coerceIn(0f, rect.minDimension * 0.5f)
            addRoundRect(RoundRect(rect, CornerRadius(r, r)))
        }
        scope.clipPath(clip) {
            coverIn(this, index, rect)
            val edgeTop = rect.bottom - rect.height * share.coerceIn(0.05f, 1f)
            val endColor = pageColor?.copy(alpha = strength) ?: Color.Black.copy(alpha = strength)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(endColor.copy(alpha = 0f), endColor),
                    startY = edgeTop,
                    endY = rect.bottom,
                ),
                topLeft = Offset(rect.left, edgeTop),
                size = androidx.compose.ui.geometry.Size(rect.width, rect.bottom - edgeTop + 2f),
                blendMode = if (pageColor == null) BlendMode.DstOut else BlendMode.SrcOver,
            )
        }
    }

    fun caption(scope: DrawScope, room: Rect, open: Float, id: String, words: String) {
        val alpha = open * clamped((room.width - 210f) / 90f)
        if (alpha < 0.02f || room.height < 100f || words.isEmpty()) return
        val h = 32f * (room.width / 360f).coerceIn(0.7f, 1.15f)
        val most = room.width - 24f
        val targetW = min(widthOf(words, h * 0.42f) + h * 0.84f, most)
        val w = motion.spring("caption_$id", targetW, stiffness = 260f, damping = 0.9f)
        val x = if (isRtl) room.right - 12f - w else room.left + 12f
        val y = room.bottom - h - 12f
        faded(scope, alpha) {
            box(scope, x, y, w, h, h * 0.5f, scheme.surface)
            rolling(scope, "caption_$id", words, x + h * 0.42f, y + h * 0.65f, h * 0.42f, scheme.onSurface, maxWidth = most - h * 0.8f)
        }
    }

    fun songBars(
        scope: DrawScope,
        index: Int,
        x: Float,
        y: Float,
        sizePx: Float,
        color: Color,
        artist: Boolean = false,
        maxWidth: Float = 120f,
    ) {
        val share = if (artist) 0.5f else 0.78f
        val w = min(sizePx * (if (artist) 5.4f else 7f) * (0.86f + (index % 3) * 0.12f), maxWidth * share)
        val h = sizePx * 0.52f
        box(scope, x, y - sizePx * 0.36f - h * 0.5f, w, h, h * 0.5f, color.copy(alpha = color.alpha * if (artist) 0.3f else 0.42f))
    }

    companion object {
        private val LARGE_SHAPES = arrayOf(
            SoftShape.Flower, SoftShape.Cookie9, SoftShape.Arch, SoftShape.Puff,
            SoftShape.Sun, SoftShape.Clover, SoftShape.Cookie4, SoftShape.Hexagon,
        )
        private val SMALL_SHAPES = arrayOf(
            SoftShape.Circle, SoftShape.Cookie12, SoftShape.RoundSquare, SoftShape.Clover,
            SoftShape.Pill, SoftShape.Cookie9, SoftShape.Hexagon,
        )
        val COVER_COUNT = LARGE_SHAPES.size * SMALL_SHAPES.size
    }
}

/** Miniature phone frame used inside Appearance (`theme`, `layout`, `player`). */
class SmallApp(
    val kit: PictureCanvas,
    val box: Rect,
    val unit: Float,
) {
    val x: Float get() = box.left
    val y: Float get() = box.top

    fun show(scope: DrawScope, color: Color, draw: DrawScope.() -> Unit) {
        val corner = 25f * unit
        val path = Path().apply {
            addRoundRect(RoundRect(box, CornerRadius(corner, corner)))
        }
        scope.drawRoundRect(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(box.left, box.top + 4f * unit),
            size = box.size,
            cornerRadius = CornerRadius(corner, corner),
        )
        kit.box(scope, box.left, box.top, box.width, box.height, corner, color)
        scope.clipPath(path) { draw() }
    }

    fun bar(scope: DrawScope, scheme: ColorScheme, activeIndex: Int = 0) {
        val u = unit
        val top = box.bottom - 46f * u
        kit.box(scope, x + 9f * u, top, box.width - 18f * u, 34f * u, 17f * u, scheme.surfaceContainer)
        for (i in 0 until 4) {
            val cx = x + (30f + i * 40f) * u
            if (i == activeIndex) {
                kit.box(scope, cx - 17f * u, top + 5f * u, 34f * u, 24f * u, 12f * u, scheme.secondaryContainer)
            }
            kit.dot(scope, cx, top + 17f * u, 3.8f * u, if (i == activeIndex) scheme.onSurface else scheme.onSurfaceVariant)
        }
    }

    fun home(scope: DrawScope, scheme: ColorScheme) {
        val u = unit
        val size = 152f * u
        val left = x + 14f * u
        val top = y + 46f * u
        val playX = left + size * 0.87f
        val playY = top + size * 0.87f
        kit.box(scope, x, y, box.width, box.height, 0f, scheme.surface)
        kit.text(scope, "Good evening", left, y + 31f * u, 15.5f * u, scheme.onSurface, maxWidth = box.right - left - 12f * u)
        kit.cover(
            scope = scope,
            index = 0,
            x = left + size * 0.5f,
            y = top + size * 0.5f,
            half = size * 0.5f,
            corner = 20f * u,
            bite = Offset(playX, playY) to (28f * u),
            customScheme = scheme,
        )
        kit.shape(scope, SoftShape.Cookie9, playX, playY, 22f * u, scheme.primary, kit.now * 0.25f)
        // Small triangular play glyph
        val tri = Path().apply {
            moveTo(playX - 4f * u, playY - 6f * u)
            lineTo(playX + 6f * u, playY)
            lineTo(playX - 4f * u, playY + 6f * u)
            close()
        }
        scope.drawPath(tri, scheme.onPrimary)
        kit.songBars(scope, 0, left + 2f * u, top + 173f * u, 14.5f * u, scheme.onSurface, maxWidth = size)
        kit.songBars(scope, 0, left + 2f * u, top + 190f * u, 11.5f * u, scheme.onSurfaceVariant, artist = true, maxWidth = size)
        for (i in 0 until 3) {
            kit.cover(scope, i * 3 + 1, left + (24f + i * 52f) * u, top + 228f * u, 23f * u, corner = 9f * u, customScheme = scheme)
        }
        bar(scope, scheme, activeIndex = 0)
    }

    companion object {
        fun of(kit: PictureCanvas, room: Rect, open: Float, above: Boolean = false): SmallApp {
            val width = if (above) {
                mix(min(room.width * 0.52f, room.height * 1.1f), min(min(room.width * 0.46f, room.height * 0.66f), 204f), open)
            } else {
                min(min(room.width * 0.46f, room.height * 0.66f), 204f)
            }
            val height = width * 2.02f
            val spare = room.height - height
            val beside = if (above) 0.5f else 0.67f
            val middle = mix(if (kit.isRtl) 1f - beside else beside, 0.5f, open)
            val rect = Rect(
                left = room.left + room.width * middle - width * 0.5f,
                top = room.top + if (spare > 24f) spare * 0.5f else maxOf(12f, room.height * 0.1f),
                right = room.left + room.width * middle + width * 0.5f,
                bottom = room.top + (if (spare > 24f) spare * 0.5f else maxOf(12f, room.height * 0.1f)) + height,
            )
            return SmallApp(kit, rect, width / 180f)
        }

        fun beforeWidth(tileWidth: Float, tileHeight: Float): Float =
            tileWidth * 0.67f - min(min(tileWidth * 0.46f, tileHeight * 0.66f), 204f) * 0.5f
    }
}

/** Ordered source shapes row used by Lyrics Sources & Downloads Extensions. */
class SourceRow(private val kit: PictureCanvas, private val id: String) {
    private val shapes = arrayOf(
        SoftShape.Cookie9, SoftShape.Clover, SoftShape.Sun,
        SoftShape.Flower, SoftShape.Puff, SoftShape.Cookie4,
    )
    private val sizes = floatArrayOf(1f, 0.74f, 0.58f)

    fun placeOf(index: Int, count: Int): Float = when (count) {
        1 -> 0.5f
        2 -> if (index == 0) 0.34f else 0.7f
        else -> floatArrayOf(0.25f, 0.56f, 0.8f)[index.coerceIn(0, 2)]
    }

    fun sizeOf(index: Int): Float = sizes[index.coerceIn(0, 2)]

    fun paint(
        scope: DrawScope,
        letters: List<String>,
        room: Rect,
        y: Float,
        radius: Float,
        bump: (Int) -> Float = { 0f },
    ) {
        val count = min(3, letters.size)
        for (i in 0 until count) {
            val x = room.left + room.width * kit.motion.spring("${id}_x_$i", placeOf(i, count), stiffness = 150f, damping = 0.72f)
            val s = radius * kit.motion.spring("${id}_s_$i", sizeOf(i), stiffness = 150f, damping = 0.72f)
            val first = clamped(kit.motion.flag("${id}_f_$i", i == 0))
            val bg = lerp(kit.scheme.surface, kit.scheme.primary, first)
            val fg = lerp(kit.scheme.onSurface, kit.scheme.onPrimary, first)
            kit.shape(
                scope,
                shapes[i % shapes.size],
                x,
                y,
                s * (1f + bump(i) * 0.12f),
                bg,
                kit.now * 0.12f * (if (i % 2 == 1) -1f else 1f),
            )
            kit.text(scope, letters[i], x, y + s * 0.3f, s * 0.86f, fg, centered = true)
        }
    }
}
