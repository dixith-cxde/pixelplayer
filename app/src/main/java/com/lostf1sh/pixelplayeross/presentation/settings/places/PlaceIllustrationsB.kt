package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import com.lostf1sh.pixelplayeross.presentation.splash.SplashGlyph
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/** The pictures of the Behavior, Downloads, Accounts, Backup, Developer, Updates and About tiles. */
internal object PlaceIllustrationsB {

    // ---- Downloads ----

    fun quality(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val line = room.top + room.height * mix(0.54f, 0.34f, open)
        val large = min(room.height * 0.35f, room.width * 0.26f)
        val small = large * 0.45f
        val tileLeft = room.center.x - large * 1.1f - small
        val count = kit.state.downloadsAtOnce.coerceIn(1, 3)
        for (i in 0 until count) {
            val half = mix(if (i == 0) large else small, min(room.height * 0.22f, 48f), open)
            val tx = if (i == 0) tileLeft + large else tileLeft + large * 2.2f + small
            val ty = when (i) {
                0 -> line
                1 -> line - (large - small)
                else -> line + (large - small)
            }
            val openX = room.center.x + (i - (count - 1) * 0.5f) * (half * 2f + 10f)
            drawFillingCover(scope, kit, i, Offset(mix(tx, openX, open), mix(ty, line, open)), half)
        }
        if (open > 0.1f && room.height > 150f) {
            val step = when (kit.state.qualityLevel) {
                0 -> 13f
                1 -> 3.2f
                else -> 0f
            }
            val wy = room.top + room.height * 0.65f
            val amp = min(room.height * 0.05f, 16f)
            val path = Path()
            var x = room.left + 26f
            var first = true
            while (x <= room.right - 26f) {
                val at = if (step > 1.5f) floor(x / step) * step else x
                val fine = 1f - clamped(step / 6f)
                val dy = sin(at / 13f - kit.now * 1.4f) * amp + sin(at / 5f - kit.now * 2f) * amp * 0.3f * fine
                if (first) { path.moveTo(x, wy + dy); first = false } else path.lineTo(x, wy + dy)
                x += 1.5f
            }
            kit.faded(scope, open) {
                kit.stroke(this, path, 5f, kit.scheme.primary)
            }
        }
        kit.caption(scope, room, open, "quality", when (kit.state.qualityLevel) {
            0 -> "MP3 · 6.4 MB"
            1 -> "FLAC · 28 MB"
            else -> "Hi-Res · 54 MB"
        })
    }

    private fun drawFillingCover(scope: DrawScope, kit: PictureCanvas, i: Int, center: Offset, half: Float) {
        val box = Rect(center.x - half, center.y - half, center.x + half, center.y + half)
        val done = (kit.now * (0.13f + i * 0.023f) + i * 0.31f) % 1.25f
        val r = half * 0.32f
        val clip = Path().apply { addRoundRect(RoundRect(box, CornerRadius(r, r))) }
        scope.clipPath(clip) {
            drawRect(kit.scheme.surface, topLeft = box.topLeft, size = box.size)
            kit.coverIn(this, i, box, alpha = 0.32f)
            val level = box.bottom - box.height * clamped(done)
            val swell = if (done < 1f) 2.4f else 0f
            val wave = Path().apply {
                moveTo(box.left, box.bottom)
                for (j in 0..12) {
                    val x = box.left + (j / 12f) * box.width
                    lineTo(x, level + sin(x / 9f + kit.now * 5f + i) * swell)
                }
                lineTo(box.right, box.bottom)
                close()
            }
            clipPath(wave) {
                kit.coverIn(this, i, box)
            }
        }
    }

    // ---- App ----

    fun general(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val h = (room.height * 0.34f).coerceIn(40f, 64f)
        val w = min(room.width - 36f, 400f)
        val left = room.center.x - w * 0.5f
        val y = room.center.y
        val tabCount = 4
        val active = kit.state.activeTab.coerceIn(0, tabCount - 1)
        val sel = kit.motion.spring("gen_tab", active.toFloat(), stiffness = 190f, damping = 0.74f)
        val pillW = min(w * 0.32f, 108f)
        val free = (w - 16f - pillW).coerceAtLeast(1f)
        kit.box(scope, left, y - h * 0.5f, w, h, h * 0.5f, kit.scheme.surface)
        val pillCenter = left + 8f + pillW * 0.5f + free * (sel / (tabCount - 1))
        kit.box(scope, pillCenter - pillW * 0.5f, y - h * 0.38f, pillW, h * 0.76f, h * 0.38f, kit.scheme.primary)
        val names = listOf("Home", "Library", "Search", "Settings")
        for (i in 0 until tabCount) {
            val isHere = i == active
            val px = left + 8f + (if (i > active) pillW else if (i == active) pillW * 0.5f else 0f) + free * (i.toFloat() / (tabCount - 1))
            if (isHere) {
                kit.text(scope, names[i], pillCenter, y + h * 0.14f, h * 0.3f, kit.scheme.onPrimary, centered = true)
            } else {
                kit.dot(scope, px, y, h * 0.13f, kit.scheme.onSurfaceVariant)
            }
        }
    }

    fun backup(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = min(room.height * mix(0.4f, 0.3f, open), 78f)
        val cx = room.center.x
        val cy = room.top + room.height * mix(0.53f, 0.47f, open)
        val ringR = size * 1.2f
        if (kit.state.backupRunning) {
            scope.drawCircle(kit.scheme.surface.copy(alpha = 0.8f), ringR, Offset(cx, cy), style = Stroke(6f))
            scope.drawArc(
                color = kit.scheme.primary,
                startAngle = (kit.now * 140f) % 360f,
                sweepAngle = 110f + 45f * sin(kit.now * 1.7f),
                useCenter = false,
                topLeft = Offset(cx - ringR, cy - ringR),
                size = Size(ringR * 2f, ringR * 2f),
                style = Stroke(6f),
            )
        }
        val bg = if (kit.state.backupDone || kit.state.backupRunning) kit.scheme.primary else kit.scheme.surface
        val fg = if (kit.state.backupDone || kit.state.backupRunning) kit.scheme.onPrimary else kit.scheme.onSurfaceVariant
        kit.shape(scope, if (kit.state.backupRunning) SoftShape.Cookie12 else SoftShape.Cookie9, cx, cy, size, bg, kit.now * 0.15f)
        // Checkmark stroke
        val check = Path().apply {
            moveTo(cx - size * 0.32f, cy + size * 0.02f)
            lineTo(cx - size * 0.08f, cy + size * 0.26f)
            lineTo(cx + size * 0.34f, cy - size * 0.22f)
        }
        kit.stroke(scope, check, size * 0.14f, fg)
    }

    private val ACCOUNT_SHAPES = arrayOf(SoftShape.Hexagon, SoftShape.Clover, SoftShape.Cookie9)

    /** Navidrome, Jellyfin and ListenBrainz: the services this app can link. */
    private val ACCOUNT_LABELS = arrayOf("N", "J", "L")

    fun accounts(scope: DrawScope, kit: PictureCanvas, room: Rect) {
        val size = min(min(room.height * 0.33f, room.width * 0.2f), 58f)
        val x = room.left + room.width * 0.3f
        val y = room.top + room.height * 0.54f
        val radius = min(min(room.height * 0.16f, room.width * 0.1f), 28f)
        for (i in ACCOUNT_LABELS.indices) {
            val ox = room.left + room.width * (if (i == 1) 0.84f else 0.7f)
            val oy = y + (i - 1) * radius * 1.95f
            for (j in 0 until 4) {
                val along = (j / 4f + kit.now * 0.3f + i * 0.13f) % 1f
                kit.dot(scope, mix(x + size, ox - radius, along), mix(y, oy, smooth(along)), 3.2f * sin(along * PI.toFloat()), kit.scheme.primary)
            }
            kit.shape(scope, ACCOUNT_SHAPES[i], ox, oy, radius, kit.scheme.primary, kit.now * 0.2f)
            kit.text(scope, ACCOUNT_LABELS[i], ox, oy + radius * 0.26f, radius * 0.72f, kit.scheme.onPrimary, centered = true)
        }
        kit.cover(scope, 0, x, y, size, round = 1f, turnRad = kit.now * 0.3f)
    }

    private val CODE_LINES = arrayOf(
        floatArrayOf(0f, 0.34f, 0.26f),
        floatArrayOf(0.14f, 0.2f, 0.4f),
        floatArrayOf(0.14f, 0.44f, 0f),
        floatArrayOf(0f, 0.18f, 0f),
    )

    /** A small editor window typing the same four lines, one after another. */
    fun developer(scope: DrawScope, kit: PictureCanvas, room: Rect) {
        val w = room.width - 40f
        val h = min(room.height * 0.72f, 132f)
        val left = room.center.x - w * 0.5f
        val top = room.top + (room.height - h) * 0.6f
        kit.box(scope, left, top, w, h, 18f, kit.scheme.surface)
        val lights = listOf(kit.scheme.primary, kit.scheme.tertiary, kit.scheme.outlineVariant)
        lights.forEachIndexed { i, color -> kit.dot(scope, left + 17f + i * 12f, top + 16f, 3.6f, color) }

        val step = (h - 42f) / CODE_LINES.size
        val bar = min(step * 0.46f, 9f)
        val typed = (kit.now * 0.55f) % (CODE_LINES.size + 1.6f)
        var caret = Offset(left + 16f, top + 36f)
        CODE_LINES.forEachIndexed { i, line ->
            val share = clamped(typed - i)
            if (share <= 0f) return@forEachIndexed
            val y = top + 32f + i * step
            var x = left + 16f + line[0] * w * 0.8f
            var budget = (line[1] + line[2]) * share
            for (part in 1..2) {
                val length = min(line[part], budget)
                budget -= length
                if (length <= 0f) continue
                val color = if (part == 1) kit.scheme.primary else kit.scheme.secondary
                kit.box(scope, x, y, length * w * 0.8f, bar, bar * 0.5f, color.copy(alpha = if (i % 2 == 0) 1f else 0.7f))
                x += length * w * 0.8f + 6f
            }
            caret = Offset(x, y + bar * 0.5f)
        }
        if (sin(kit.now * 6f) > -0.2f) {
            kit.box(scope, caret.x, caret.y - bar, 2.5f, bar * 2f, 1.2f, kit.scheme.onSurface)
        }
    }

    /** A turning shape taking in one arrow after another, inside a ring that fills as they land. */
    fun updates(scope: DrawScope, kit: PictureCanvas, room: Rect) {
        val size = min(min(room.height * 0.34f, room.width * 0.27f), 72f)
        val center = Offset(room.center.x, room.top + room.height * 0.54f)
        val share = (kit.now % 2.6f) / 2.6f
        val ring = size * 1.24f
        scope.drawCircle(kit.scheme.outlineVariant, ring, center, style = Stroke(4f))
        scope.drawArc(
            color = kit.scheme.tertiary,
            startAngle = -90f,
            sweepAngle = 360f * smooth(clamped(share * 1.3f)),
            useCenter = false,
            topLeft = Offset(center.x - ring, center.y - ring),
            size = Size(ring * 2f, ring * 2f),
            style = Stroke(4f, cap = StrokeCap.Round),
        )
        kit.shape(scope, SoftShape.Cookie12, center.x, center.y, size, kit.scheme.primary, kit.now * 0.18f)

        val fall = smooth(segment(share, 0f, 0.42f))
        val gone = segment(share, 0.82f, 1f)
        val y = center.y + mix(-size * 0.34f, 0f, fall)
        kit.faded(scope, fall * (1f - gone)) {
            val arrow = Path().apply {
                moveTo(center.x, y - size * 0.4f)
                lineTo(center.x, y + size * 0.34f)
                moveTo(center.x - size * 0.3f, y + size * 0.06f)
                lineTo(center.x, y + size * 0.36f)
                lineTo(center.x + size * 0.3f, y + size * 0.06f)
            }
            kit.stroke(this, arrow, size * 0.14f, kit.scheme.onPrimary)
        }
    }

    private val ABOUT_SHAPES = arrayOf(SoftShape.Cookie9, SoftShape.Clover, SoftShape.Sun, SoftShape.Flower)

    /** This app's own mark, on a shape that keeps changing. */
    fun about(scope: DrawScope, kit: PictureCanvas, room: Rect, glyph: SplashGlyph) {
        val size = min(min(room.height * 0.4f, room.width * 0.32f), 84f)
        val cx = room.center.x
        val cy = room.top + room.height * 0.53f
        val at = floor(kit.now / 2.6f).toInt() % ABOUT_SHAPES.size
        kit.shape(scope, kit.motion.morph("about", ABOUT_SHAPES[at]), cx, cy, size, kit.scheme.primary, kit.now * 0.25f)
        val beat = maxOf(0f, sin(kit.now * 2.4f))
        glyph.draw(scope, Offset(cx, cy), size * 1.08f, kit.scheme.onPrimary, beat)
    }

    /** Paints the picture of [place] inside [room]. Everything here is measured in dp. */
    fun paint(scope: DrawScope, place: SettingsPlace, kit: PictureCanvas, room: Rect, glyph: SplashGlyph) {
        when (place) {
            SettingsPlace.Appearance -> PlaceIllustrationsA.theme(scope, kit, room, 0f)
            SettingsPlace.Library -> PlaceIllustrationsA.folders(scope, kit, room, 0f)
            SettingsPlace.Playback -> PlaceIllustrationsA.upNext(scope, kit, room, 0f)
            SettingsPlace.Equalizer -> PlaceIllustrationsA.sound(scope, kit, room, 0f)
            SettingsPlace.Lyrics -> PlaceIllustrationsA.reading(scope, kit, room, 0f)
            SettingsPlace.Behavior -> general(scope, kit, room, 0f)
            SettingsPlace.Downloads -> quality(scope, kit, room, 0f)
            SettingsPlace.Accounts -> accounts(scope, kit, room)
            SettingsPlace.Backup -> backup(scope, kit, room, 0f)
            SettingsPlace.Device -> PlaceIllustrationsA.output(scope, kit, room, 0f)
            SettingsPlace.Developer -> developer(scope, kit, room)
            SettingsPlace.Updates -> updates(scope, kit, room)
            SettingsPlace.About -> about(scope, kit, room, glyph)
        }
    }
}
