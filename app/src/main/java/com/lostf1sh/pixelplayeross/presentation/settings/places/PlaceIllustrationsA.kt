package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Miniature illustrations for Appearance, Playback, Lyrics, and Library — directly modeled
 * on `lib/screens/settings/places/pictures/{appearance,playback,lyrics,library}_pictures.dart`.
 */
object PlaceIllustrationsA {

    // ---- Appearance ----

    private val HOP_SHAPES = arrayOf(
        SoftShape.Cookie9, SoftShape.Clover, SoftShape.Sun, SoftShape.Hexagon, SoftShape.Flower,
    )

    fun theme(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val app = SmallApp.of(kit, room, open)
        val both = kit.motion.flag("theme_both", kit.state.isSystemTheme)
        val otherScheme: ColorScheme = if (kit.state.isDark) {
            lightColorScheme(primary = kit.scheme.primary, primaryContainer = kit.scheme.primaryContainer)
        } else {
            darkColorScheme(primary = kit.scheme.primary, primaryContainer = kit.scheme.primaryContainer)
        }
        app.show(scope, kit.scheme.surface) {
            app.home(this, kit.scheme)
            if (both > 0.01f) {
                val b = app.box
                val middle = b.left + b.width * mix(1.35f, 0.5f, both)
                val lean = b.width * 0.2f
                val diag = Path().apply {
                    moveTo(middle + lean, b.top)
                    lineTo(b.right + lean * 2f, b.top)
                    lineTo(b.right + lean * 2f, b.bottom)
                    lineTo(middle - lean, b.bottom)
                    close()
                }
                clipPath(diag) {
                    app.home(this, otherScheme)
                }
            }
        }
    }

    // ---- Playback ----

    private fun beat(i: Int, time: Float): Float =
        0.34f + 0.66f * abs(sin(i * 1.7f + time * 2.7f) * sin(i * 0.63f - time * 1.6f + 2f))

    fun sound(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val spacing = 1.62f
        val barW = (room.width / 40f).coerceIn(7f, 10f)
        val step = barW * spacing
        val margin = mix(18f, 24f, open)
        val count = max(3, ((room.width - margin * 2f + step - barW) / step).toInt())
        val span = (count - 1) * step + barW
        val left = room.center.x - span * 0.5f
        val middle = room.top + room.height * mix(0.56f, 0.5f, open) - kit.state.pitch * 1.6f * open
        val tall = min(room.height * 0.4f, 150f)
        val levels = floatArrayOf(1f, 0.38f, 0.68f)
        val eq = kit.state.equalizer
        val level = kit.motion.flag("same_loudness", kit.state.sameLoudness)
        val spatial = clamped(kit.motion.flag("spatial", kit.state.spatial))
        for (i in 0 until count) {
            val along = i.toFloat() / max(1, count - 1)
            val eqIdx = (along * (eq.size - 1)).toInt().coerceIn(0, eq.size - 1)
            val gain = (1f + eq[eqIdx] * 0.065f).coerceIn(0.35f, 1.7f)
            val seg = min(2, (i * 3) / max(1, count - 1))
            val loud = mix(1f, mix(levels[seg], 1f, level), open)
            val h = max(barW, tall * gain * beat(i, kit.now) * loud * 1.25f)
            val x = left + i * step
            val tint = if (seg == 1) open else 0f
            val color = if (tint > 0f) lerp(kit.scheme.primary, kit.scheme.tertiary, tint) else kit.scheme.primary
            if (spatial > 0.01f) {
                kit.box(scope, x - 1f, middle - h * (0.5f + 0.22f * spatial), barW + 2f, h * (1f + 0.44f * spatial), 9f, color.copy(alpha = 0.24f * spatial))
            }
            kit.box(scope, x, middle - h * 0.5f, barW, h, barW * 0.5f, color)
        }
    }

    fun upNext(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val bar = 6f
        val step = 10f
        val left = room.left + 22f
        val width = (room.width - 44f).coerceAtLeast(20f)
        val overlap = width * 0.34f * kit.state.mixSeconds
        val blend = max(1f, overlap)
        val change = left + width * 0.5f
        val middle = room.top + room.height * 0.55f
        val half = min(room.height * 0.3f, 88f)
        val cursor = mix(left + 10f, left + width - 10f, (kit.now % 6f) / 6f)
        val count = ((width + 4f) / step).toInt()
        val autoplayStart = if (kit.state.autoplay) (count * 0.84f).toInt() else count
        for (i in 0 until count) {
            val x = left + i * step + bar * 0.5f
            val away = (x - cursor) / 26f
            val near = 1f + exp(-away * away) * 0.25f
            val first = clamped((change + overlap * 0.5f - x) / blend)
            val second = clamped((x - change + overlap * 0.5f) / blend)
            val level = beat(i, 3f) * 0.85f + 0.1f
            if (first > 0.02f) {
                val h = max(bar, half * 2f * first * level * near)
                kit.box(scope, x - bar * 0.5f, middle - h * 0.5f, bar, h, 3f, kit.scheme.primary.copy(alpha = if (second > 0f) 0.85f else 1f))
            }
            if (second > 0.02f && i < autoplayStart) {
                val h = max(bar, half * 2f * second * (beat(i + 40, 3f) * 0.85f + 0.1f) * near)
                kit.box(scope, x - bar * 0.5f, middle - h * 0.5f, bar, h, 3f, kit.scheme.tertiary.copy(alpha = if (first > 0f) 0.8f else 1f))
            }
            if (i >= autoplayStart) {
                val h = max(bar, half * 2f * (beat(i + 80, 3f) * 0.85f + 0.1f) * near)
                kit.box(scope, x - bar * 0.5f, middle - h * 0.5f, bar, h, 3f, kit.onGround.copy(alpha = 0.32f))
            }
        }
        kit.line(scope, Offset(cursor, middle - half - 10f), Offset(cursor, middle + half + 10f), 2.5f, kit.onGround)
        kit.dot(scope, cursor, middle - half - 10f, 5f, kit.onGround)
    }

    fun output(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val y = room.top + room.height * 0.44f
        val size = min(room.height * 0.19f, room.width * 0.135f)
        val from = room.left + room.width * 0.16f + 6f
        val to = room.left + room.width * 0.84f - 6f
        val stepped = if (kit.state.outputUnchanged) 0f else 1f
        val mid = (from + to) * 0.5f
        val path = Path()
        var x = from
        var first = true
        while (x <= to - size * 0.7f) {
            val step = if (x > mid) mix(0.5f, 13f, stepped) else 0.5f
            val at = if (step > 2f) floor(x / step) * step else x
            val edge = clamped(min((x - from) / 30f, (to - size * 0.7f - x) / 30f))
            val dy = sin(at / 17f - kit.now * 4f) * size * 0.42f * edge
            if (first) { path.moveTo(x, y + dy); first = false } else path.lineTo(x, y + dy)
            x += 1.5f
        }
        kit.stroke(scope, path, mix(5f, 8f, 1f - stepped), kit.scheme.primary)
        kit.cover(scope, 0, from, y, size, round = 1f, turnRad = kit.now * 0.25f)
        kit.shape(
            scope,
            if (kit.state.outputUsbDac) SoftShape.RoundSquare else SoftShape.Clover,
            to,
            y,
            size,
            kit.scheme.surface,
            -((kit.now * 0.2f) % (FULL_TURN / 4f)),
        )
        if (kit.state.outputUsbDac) {
            kit.box(scope, to - size * 0.6f, y - size * 0.55f, size * 1.2f, size * 0.45f, size * 0.12f, kit.scheme.primaryContainer)
            kit.text(scope, "96 kHz", to, y - size * 0.25f, size * 0.26f, kit.scheme.onPrimaryContainer, centered = true)
            kit.dot(scope, to - size * 0.15f, y + size * 0.34f, size * 0.32f, kit.scheme.surfaceContainerHighest)
            kit.dot(scope, to + size * 0.45f, y + size * 0.34f, size * 0.1f, kit.scheme.primary)
        } else {
            kit.dot(scope, to, y, size * 0.28f, kit.scheme.primary)
        }
        if (kit.state.directOutput) {
            kit.caption(scope, room, open, "output", if (kit.state.outputUnchanged) "96 kHz → 96 kHz" else "96 kHz → 48 kHz")
        }
    }

    // ---- Lyrics ----

    private val SAMPLE_LYRICS = arrayOf(
        "The lights stay low tonight",
        "Echoes fade across the room",
        "Keep the rhythm turning on",
        "Every note remembers you",
    )

    fun reading(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = (min(room.height * 0.15f, room.width * 0.085f)).coerceIn(14f, 28f) * mix(1f, kit.state.lyricsScale, open)
        val margin = mix(18f, 24f, open)
        val time = kit.now / 3.4f
        val sung = floor(time).toInt()
        val along = clamped((time - sung) * 1.3f)
        val scrolled = kit.motion.spring("lyrics_line", sung.toFloat(), stiffness = 120f, damping = 0.86f)
        val top = floor(scrolled).toInt()
        val lineH = size * 1.75f
        var y = room.top + room.height * mix(0.24f, 0.36f, open) - (scrolled - top) * lineH
        for (i in top until top + 5) {
            val line = SAMPLE_LYRICS[((i % SAMPLE_LYRICS.size) + SAMPLE_LYRICS.size) % SAMPLE_LYRICS.size]
            val words = line.split(" ")
            var x = room.left + margin
            words.forEachIndexed { wi, word ->
                val alpha = when {
                    i == sung -> mix(0.36f, 1f, clamped(along * words.size - wi))
                    i < sung -> mix(1f, 0.2f, smooth(scrolled - i))
                    else -> 0.36f
                }
                kit.text(scope, word, x, y, size, kit.onGround.copy(alpha = alpha))
                x += kit.widthOf(word, size) + size * 0.28f
            }
            y += lineH
        }
        if (kit.state.lyricLineCard && open > 0.3f && room.height > 150f) {
            val cardW = min(room.width - 28f, 320f)
            val cardH = 44f
            val cx = room.center.x - cardW * 0.5f
            val cy = room.bottom - cardH - 12f
            kit.faded(scope, smooth(segment(open, 0.3f, 0.85f))) {
                kit.box(this, cx, cy, cardW, cardH, 16f, kit.scheme.surface)
                kit.cover(this, 0, cx + 22f, cy + 22f, 14f, corner = 7f)
                kit.rolling(this, "lyric_card", SAMPLE_LYRICS[((sung % 4) + 4) % 4], cx + 46f, cy + 27f, 13.5f, kit.scheme.onSurface, maxWidth = cardW - 60f)
            }
        }
    }

    // ---- Library ----

    fun folders(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val gap = 8f
        val size = (room.height / 2.25f).coerceIn(48f, 112f)
        val cell = size + gap
        val columns = (room.width / cell).toInt() + 2
        val origin = room.center.y - (1f + open * 0.5f) * cell
        val drift = (kit.now * 7f / cell) % (PictureCanvas.COVER_COUNT * 3)
        val sweep = mix(-60f, room.width + 60f, (kit.now % 1.8f) / 1.6f)
        for (row in -1..2) {
            val y = origin + row * cell
            val moved = if (row % 2 != 0) drift else -drift
            val first = floor(-moved).toInt()
            for (i in -1 until columns) {
                val col = i + first
                val x = room.left + (col + moved) * cell + size * 0.5f
                if (x + cell * 0.5f < room.left || x - cell * 0.5f > room.right) continue
                val away = (x - room.left - sweep) / 46f
                val wave = if (kit.state.scanning) exp(-away * away) else 0f
                kit.cover(scope, col * 5 + row * 7, x, y, size * 0.5f * (1f + 0.1f * wave), corner = mix(14f, 26f, wave))
            }
        }
    }

}
