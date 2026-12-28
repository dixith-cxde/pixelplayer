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
import com.lostf1sh.pixelplayeross.presentation.motion.springAt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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

    fun layout(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val app = SmallApp.of(kit, room, open, above = true)
        val u = app.unit
        val grid = kit.motion.flag("layout_grid", kit.state.libraryGrid)
        val scale = kit.motion.spring("layout_scale", kit.state.interfaceScale)
        val status = clamped(kit.motion.flag("layout_status", kit.state.showStatusBar))
        app.show(scope, kit.scheme.surface) {
            kit.placed(this, app.x, app.y, scale = scale) {
                val left = 14f
                val top = 12f * status * u
                kit.faded(this, status) {
                    kit.text(this, "9:12", 16f * u, 15f * u, 8.5f * u, kit.scheme.onSurface)
                    kit.box(this, 154f * u, 8f * u, 13f * u, 7f * u, 2.4f * u, kit.scheme.onSurface)
                    kit.box(this, 167.6f * u, 10f * u, 1.6f * u, 3f * u, 0.8f * u, kit.scheme.onSurface)
                }
                kit.text(this, "Library", left * u, top + 32f * u, 18f * u, kit.scheme.onSurface)
                val size = 73f
                val cell = size + 6f
                for (i in 0 until 8) {
                    val song = i + 1
                    val x = mix(left, left + (i % 2) * cell, grid) * u
                    val y = top + mix(46f + i * 41f, 46f + (i / 2) * cell, grid) * u
                    val side = mix(34f, size, grid) * u
                    if (y * scale > app.box.height) break
                    kit.cover(this, song, x + side * 0.5f, y + side * 0.5f, side * 0.5f, corner = mix(8f, 13f, clamped(grid)) * u)
                    kit.faded(this, 1f - grid * 1.6f) {
                        kit.songBars(this, song, x + 43f * u, y + 15f * u, 12f * u, kit.scheme.onSurface, maxWidth = 104f * u)
                        kit.songBars(this, song, x + 43f * u, y + 29f * u, 10f * u, kit.scheme.onSurfaceVariant, artist = true, maxWidth = 104f * u)
                    }
                }
            }
            app.bar(this, kit.scheme, activeIndex = 1)
        }
    }

    fun text(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val aspect = room.height / room.width.coerceAtLeast(1f)
        val stack = smooth(segment(aspect, 0.8f, 0.88f))
        val center = smooth(segment(aspect, 0.88f, 0.96f))
        val size = min(room.height * mix(0.5f, 0.34f, stack), room.width * 0.3f)
        val side = if (kit.isRtl) -1f else 1f
        fun across(share: Float) = room.center.x + side * room.width * (share - 0.5f)
        kit.text(
            scope, "Aa",
            across(mix(0.3f, 0.5f, center)),
            room.top + room.height * mix(0.55f, 0.42f, stack) + size * 0.34f,
            size,
            kit.onGround,
            centered = true,
        )
        val hop = kit.now * 0.85f
        val turn = floor(hop).toInt()
        val along = springAt((hop - turn) * 1.5f, stiffness = 90f, damping = 0.62f)
        val reach = room.width * mix(0.13f, 0.26f, center)
        val cx = across(mix(0.74f, 0.5f, center))
        val cy = room.top + room.height * mix(0.5f, 0.74f, stack)
        val radius = min(room.height * 0.13f, 34f)
        kit.box(scope, cx - reach - radius, cy - radius, (reach + radius) * 2f, radius * 2f, radius, kit.scheme.surface.copy(alpha = 0.5f))
        val dir = if (turn % 2 == 1) 1f else -1f
        kit.shape(
            scope,
            kit.motion.morph("hop", HOP_SHAPES[((turn % HOP_SHAPES.size) + HOP_SHAPES.size) % HOP_SHAPES.size]),
            cx + dir * mix(-reach, reach, along),
            cy,
            radius * 0.86f,
            kit.scheme.primary,
            hop * 0.8f,
        )
        kit.faded(scope, kit.motion.flag("snow", kit.state.snow)) {
            val c = kit.onGround.copy(alpha = 0.55f)
            for (i in 0 until 40) {
                val fall = kit.now * (16f + (i % 5) * 7f) + i * 53f
                val px = room.left + ((i * 37) % 41) / 41f * room.width + sin(kit.now + i) * 7f
                val py = room.top + (fall % (room.height + 20f)) - 10f
                kit.dot(this, px, py, 1.6f + (i % 3), c)
            }
        }
    }

    fun player(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val app = SmallApp.of(kit, room, open, above = true)
        val page = lerp(kit.scheme.surface, kit.scheme.primaryContainer, 0.55f)
        val full = clamped(kit.motion.flag("player_full", kit.state.fullScreenCover))
        val moving = clamped(kit.motion.flag("player_moving", kit.state.movingBackground))
        app.show(scope, page) {
            if (moving > 0.01f) {
                val b = app.box
                for (i in 0 until 3) {
                    val angle = kit.now * 0.35f * (if (i % 2 == 1) 1f else -1f) + i * 2.1f
                    kit.dot(
                        this,
                        b.left + b.width * (0.5f + 0.42f * cos(angle)),
                        b.top + b.height * (0.5f + 0.36f * sin(angle * 1.2f)),
                        b.width * 0.42f,
                        (if (i == 1) kit.scheme.primary else kit.scheme.primaryContainer).copy(alpha = (if (i == 1) 0.2f else 0.34f) * moving),
                    )
                }
            }
            val u = app.unit
            val share = kit.state.coverSize
            val w = mix(156f * share, 180f, full) * u
            val h = w * mix(1f, 1.22f, full)
            val rect = Rect(
                left = app.x + (app.box.width - w) * 0.5f,
                top = app.y + mix(40f + (156f - 156f * share) * 0.5f, 0f, full) * u,
                right = app.x + (app.box.width + w) * 0.5f,
                bottom = app.y + mix(40f + (156f - 156f * share) * 0.5f, 0f, full) * u + h,
            )
            if (full > 0.02f) {
                kit.fadingCover(this, 0, rect, mix(18f, 0f, full) * u, kit.state.coverFade, full, if (moving > 0.01f) null else page)
            } else {
                kit.cover(this, 0, rect.center.x, rect.center.y, w * 0.5f, corner = 18f * u)
            }
            kit.songBars(this, 0, app.x + 14f * u, app.y + 238f * u, 17f * u, kit.scheme.onSurface, maxWidth = 152f * u)
            kit.songBars(this, 0, app.x + 14f * u, app.y + 255f * u, 12f * u, kit.scheme.onSurfaceVariant, artist = true, maxWidth = 152f * u)
            kit.wave(this, app.x + 14f * u, app.y + 276f * u, 152f * u, 0.4f, 3f * u, 3f * u, 16f * u, kit.scheme.primary, kit.scheme.outlineVariant)
            val rowY = app.y + 315f * u
            kit.shape(this, SoftShape.Cookie9, app.x + 90f * u, rowY, 23f * u, kit.scheme.primary, kit.now * 0.3f)
            // Pause bars
            kit.box(this, app.x + 84f * u, rowY - 8f * u, 4f * u, 16f * u, 2f * u, kit.scheme.onPrimary)
            kit.box(this, app.x + 92f * u, rowY - 8f * u, 4f * u, 16f * u, 2f * u, kit.scheme.onPrimary)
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

    fun controls(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = min(min(room.height * 0.2f, room.width * 0.13f), 54f)
        val middle = room.center
        val reach = min(room.width * 0.3f, 122f)
        listOf(-1 to kit.state.skipBack, 1 to kit.state.skipForward).forEach { (side, sec) ->
            val x = middle.x + side * reach
            kit.dot(scope, x, middle.y, size, kit.scheme.surface.copy(alpha = 0.6f))
            kit.rolling(scope, "skip_$side", "$sec", x, middle.y + size * 0.24f, size * 0.48f, kit.onGround, centered = true)
        }
        val pulse = if (kit.state.haptics) max(0f, sin(kit.now * 7f)) * 0.07f else 0f
        kit.shape(scope, SoftShape.Cookie9, middle.x, middle.y, size * 1.24f * (1f + pulse), kit.scheme.primary, kit.now * 0.3f)
        kit.box(scope, middle.x - size * 0.28f, middle.y - size * 0.36f, size * 0.18f, size * 0.72f, size * 0.09f, kit.scheme.onPrimary)
        kit.box(scope, middle.x + size * 0.10f, middle.y - size * 0.36f, size * 0.18f, size * 0.72f, size * 0.09f, kit.scheme.onPrimary)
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

    fun language(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = (room.height * 0.12f).coerceIn(14f, 24f)
        val x = room.left + 20f
        val y = room.center.y - size * 0.6f
        kit.text(scope, "夜が明けるまで", x, y, size, kit.onGround, maxWidth = room.width - 36f)
        if (kit.state.romanize) {
            kit.text(scope, "Yoru ga akeru made", x, y + size * 1.05f, size * 0.68f, kit.onGround2, bold = false, maxWidth = room.width - 36f)
        }
        if (kit.state.translate) {
            kit.text(scope, "Until the night breaks", x, y + size * 2.0f, size * 0.66f, kit.scheme.tertiary, bold = false, maxWidth = room.width - 36f)
        }
    }

    fun sources(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val row = SourceRow(kit, "lyrics_src")
        val y = room.top + room.height * 0.38f
        val radius = min(min(room.height * 0.21f, room.width * 0.14f), 64f)
        val share = (kit.now / 3.4f) % 1f
        val push = sin(clamped(share / 0.24f) * PI.toFloat())
        val out = smooth(segment(share, 0.06f, 0.3f))
        val gone = segment(share, 0.86f, 1f)
        kit.faded(scope, out * (1f - gone)) {
            val from = room.left + room.width * row.placeOf(0, 3)
            kit.text(this, "Keep the rhythm", mix(from, room.center.x, out), mix(y, room.top + room.height * 0.82f, out), 14f, kit.onGround, centered = true)
        }
        row.paint(scope, listOf("L", "M", "G"), room, y, radius) { i -> if (i == 0) push else 0f }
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

    fun network(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val y = room.top + room.height * 0.47f
        val size = min(room.height * 0.2f, room.width * 0.135f)
        val server = room.left + room.width * 0.24f
        val phone = room.left + room.width * 0.75f
        val from = server + size * 1.3f
        val to = phone - size * 0.9f
        if (kit.state.serversConnected) {
            for (i in 0 until 7) {
                val along = (i / 7f + kit.now * 0.16f) % 1f
                kit.dot(
                    scope,
                    mix(from, to, along),
                    y + sin(along * FULL_TURN * 1.5f + kit.now * 2f) * 6f,
                    (3.5f * sin(along * PI.toFloat()) + 1.5f),
                    kit.scheme.primary,
                )
            }
        }
        for (i in 0 until 3) {
            val top = y - size + i * size * 0.7f
            val lit = kit.state.serversConnected && sin(kit.now * 5f + i * 2f) > -0.2f
            kit.box(scope, server - size, top, size * 2f, size * 0.58f, size * 0.2f, kit.scheme.surface)
            kit.dot(scope, server - size * 0.68f, top + size * 0.29f, size * 0.1f, if (lit) kit.scheme.primary else kit.scheme.outlineVariant)
            kit.box(scope, server - size * 0.4f, top + size * 0.23f, size * 1.1f, size * 0.12f, 4f, kit.scheme.outlineVariant)
        }
        // Phone device
        kit.box(scope, phone - size * 0.56f, y - size * 1.08f, size * 1.12f, size * 2.16f, size * 0.24f, kit.scheme.surface)
        kit.cover(scope, 2, phone, y - size * 0.3f, size * 0.42f, corner = size * 0.14f)
        kit.box(scope, phone - size * 0.42f, y + size * 0.32f, size * 0.6f, size * 0.14f, 4f, kit.scheme.onSurface)
        kit.box(scope, phone - size * 0.42f, y + size * 0.56f, size * 0.4f, size * 0.1f, 4f, kit.scheme.outlineVariant)
    }

    fun devices(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val y = room.top + room.height * mix(0.53f, 0.47f, open)
        val size = min(min(room.height * 0.3f, room.width * 0.15f), 58f)
        val left = room.left + room.width * 0.28f
        val right = room.left + room.width * 0.72f
        val along = smooth((sin(kit.now * 1.3f) + 0.8f) / 1.6f)
        if (kit.state.deviceConnected) {
            for (i in 0 until 5) {
                val p = (i / 5f + kit.now * 0.22f) % 1f
                kit.dot(scope, mix(left + size * 0.8f, right - size * 0.8f, p), y - sin(p * PI.toFloat()) * 14f, 3f * sin(p * PI.toFloat()) + 1.2f, kit.scheme.primary)
            }
        }
        listOf(left, right).forEach { cx ->
            kit.box(scope, cx - size * 0.54f, y - size * 1.0f, size * 1.08f, size * 2.0f, size * 0.22f, kit.scheme.surface)
            kit.cover(scope, 2, cx, y - size * 0.25f, size * 0.38f, corner = size * 0.12f)
        }
        if (kit.state.deviceConnected) {
            kit.cover(scope, 0, mix(left, right, along), y - size * 0.25f - sin(along * PI.toFloat()) * size * 0.65f, size * 0.38f, round = sin(along * PI.toFloat()), turnRad = kit.now)
        }
    }

    fun spoken(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = min(min(room.height * mix(0.37f, 0.27f, open), room.width * 0.17f), 78f)
        val x = room.center.x
        val y = room.top + room.height * mix(0.52f, 0.48f, open)
        val badge = (size / 50f).coerceIn(0.5f, 1f)
        val bx = x + size * 0.8f
        val by = y + size * 0.8f
        listOf(-1 to 1, 1 to 2, 0 to 0).forEach { (side, idx) ->
            kit.cover(
                scope = scope,
                index = idx + 4,
                x = x + side * size * 1.42f,
                y = y + abs(side) * size * 0.1f,
                half = size * (if (side == 0) 1f else 0.8f),
                corner = min(22f, size * 0.36f),
                bite = if (side == 0) Offset(bx, by) to (26f * badge) else null,
            )
        }
        kit.shape(scope, SoftShape.Cookie9, bx, by, 21f * badge, kit.scheme.primary, kit.now * 0.3f)
        val label = if (kit.state.newEpisodes > 9) "9+" else "${kit.state.newEpisodes}"
        kit.text(scope, label, bx, by + 6.5f * badge, 18f * badge, kit.scheme.onPrimary, centered = true)
    }
}
