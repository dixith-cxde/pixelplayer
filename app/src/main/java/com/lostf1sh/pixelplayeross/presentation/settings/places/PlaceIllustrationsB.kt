package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Miniature illustrations for Downloads, App (General/Storage/Backup/Accounts/About),
 * Outside (Notifications), and Lock Screen — directly modeled on
 * `lib/screens/settings/places/pictures/{download,app,outside,lock}_pictures.dart`.
 */
object PlaceIllustrationsB {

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

    fun extensions(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val row = SourceRow(kit, "ext_src")
        val y = room.top + room.height * mix(0.53f, 0.46f, open)
        val radius = min(min(room.height * 0.32f, room.width * 0.16f), 64f)
        if (kit.state.fallback) {
            for (gapIdx in 0..1) {
                val from = room.left + room.width * row.placeOf(gapIdx, 3) + radius * row.sizeOf(gapIdx) * 1.12f
                val to = room.left + room.width * row.placeOf(gapIdx + 1, 3) - radius * row.sizeOf(gapIdx + 1) * 1.12f
                if (to > from + 6f) {
                    for (j in 1..3) {
                        kit.dot(scope, mix(from, to, j / 4f), y, 2.5f, kit.onGround.copy(alpha = 0.5f))
                    }
                }
            }
        }
        val share = (kit.now / 3.4f) % 1f
        row.paint(scope, listOf("Y", "J", "M"), room, y, radius) { i ->
            if (i == 0) max(0f, sin(clamped((share - 0.34f) / 0.3f) * PI.toFloat())) else 0f
        }
        val first = smooth(segment(share, 0.08f, 0.34f))
        val bx = mix(room.left - 10f, room.left + room.width * row.placeOf(0, 3), first)
        val by = y - sin(first * PI.toFloat()) * 36f
        val gone = segment(share, 0.34f, 0.42f)
        kit.cover(scope, 0, bx, by, 12f * (1f - gone), corner = 6f)
    }

    fun files(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val items = listOf("Artist", "Album", "01 Track.flac", "folder.jpg")
        val rowH = ((room.height - 28f) / 5.2f).coerceIn(16f, 34f)
        val step = rowH + 6f
        val totalH = items.size * step - 6f
        val top = room.center.y - totalH * 0.5f
        val baseLeft = room.left + room.width * 0.14f
        items.forEachIndexed { idx, label ->
            val indent = min(idx, 2) * rowH * 0.72f
            val isSong = idx == 2
            val w = (kit.widthOf(label, rowH * 0.45f) + rowH * 1.4f).coerceAtMost(room.width * 0.76f - indent)
            val y = top + idx * step
            kit.box(scope, baseLeft + indent, y, w, rowH, rowH * 0.36f, if (isSong) kit.scheme.primary else kit.scheme.surface)
            kit.dot(scope, baseLeft + indent + rowH * 0.52f, y + rowH * 0.5f, rowH * 0.16f, if (isSong) kit.scheme.onPrimary else kit.scheme.onSurfaceVariant)
            kit.text(scope, label, baseLeft + indent + rowH * 0.92f, y + rowH * 0.66f, rowH * 0.45f, if (isSong) kit.scheme.onPrimary else kit.scheme.onSurface, maxWidth = w - rowH * 1.1f)
        }
    }

    fun tags(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val half = min(min(room.height * 0.34f, room.width * 0.2f), 74f)
        val cx = room.left + 22f + half
        val cy = room.center.y
        kit.cover(scope, 0, cx, cy, half, corner = min(20f, half * 0.36f))
        val tags = listOf("Title", "Genre", "Label", "Year", "ISRC")
        var tx = cx + half + 16f
        var ty = room.top + 22f
        val h = 26f
        for ((i, label) in tags.withIndex()) {
            val w = kit.widthOf(label, 12f) + 20f
            if (tx + w > room.right - 14f) {
                tx = cx + half + 16f
                ty += h + 6f
            }
            if (ty + h > room.bottom - 10f) break
            kit.box(scope, tx, ty, w, h, h * 0.5f, if (i == 0) kit.scheme.primary else kit.scheme.surface)
            kit.text(scope, label, tx + w * 0.5f, ty + h * 0.68f, 12f, if (i == 0) kit.scheme.onPrimary else kit.scheme.onSurface, centered = true)
            tx += w + 6f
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

    private val STORAGE_BUBBLES = arrayOf(SoftShape.Sun, SoftShape.Clover, SoftShape.Hexagon, SoftShape.Flower)

    fun storage(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val mid = room.center
        val radius = min(room.height * mix(0.42f, 0.34f, open), room.width * 0.27f)
        kit.shape(scope, SoftShape.Cookie9, mid.x, mid.y, radius, lerp(kit.scheme.tertiary, kit.scheme.primary, open), kit.now * 0.1f)
        if (radius > 34f) {
            kit.text(scope, "4.2 GB", mid.x, mid.y + radius * 0.1f, radius * 0.34f, lerp(kit.scheme.onTertiary, kit.scheme.onPrimary, open), centered = true)
        }
        val angles = floatArrayOf(-2.78f, -0.36f, 2.78f, 0.42f)
        val shares = floatArrayOf(0.30f, 0.25f, 0.20f, 0.16f)
        for (i in STORAGE_BUBBLES.indices) {
            val size = radius * shares[i]
            val away = radius * 0.93f + size + 5f
            val ax = mid.x + cos(angles[i]) * away
            val ay = (mid.y + sin(angles[i]) * away * 0.9f + sin(kit.now * 1.3f + i * 2f) * 3f).coerceIn(room.top + size, room.bottom - size)
            val color = if (i % 2 == 1) lerp(kit.scheme.secondary, kit.scheme.tertiary, open) else lerp(kit.scheme.primary, kit.onGround2, open)
            kit.shape(scope, STORAGE_BUBBLES[i], ax, ay, size, color, kit.now * 0.2f * (if (i % 2 == 1) 1f else -1f))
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

    private val ACCOUNT_SHAPES = arrayOf(SoftShape.Hexagon, SoftShape.Sun, SoftShape.Clover, SoftShape.Cookie9)
    private val ACCOUNT_LABELS = arrayOf("L", "Lb", "B", "D")

    fun accounts(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = min(min(room.height * mix(0.35f, 0.23f, open), room.width * 0.2f), 58f)
        val x = room.left + room.width * 0.28f
        val y = room.center.y
        val radius = min(min(room.height * mix(0.17f, 0.105f, open), room.width * 0.09f), 28f)
        val step = min(room.height * 0.22f, 68f)
        for (i in 0 until 4) {
            val on = if (kit.state.connectedAccounts.getOrElse(i) { false }) 1f else 0f
            val ox = room.left + room.width * mix(if (i % 2 == 0) 0.62f else 0.83f, 0.74f, open)
            val oy = y + mix((if (i < 2) -1f else 1f) * radius * 1.22f, (i - 1.5f) * step, open)
            if (on > 0.5f) {
                for (j in 0 until 4) {
                    val along = (j / 4f + kit.now * 0.3f + i * 0.13f) % 1f
                    kit.dot(scope, mix(x + size, ox - radius, along), mix(y, oy, smooth(along)), 3.2f * sin(along * PI.toFloat()), kit.scheme.primary)
                }
            }
            kit.shape(scope, ACCOUNT_SHAPES[i], ox, oy, radius * mix(0.86f, 1f, on), lerp(kit.scheme.surface, kit.scheme.primary, on), kit.now * 0.2f * on)
            kit.text(scope, ACCOUNT_LABELS[i], ox, oy + radius * 0.26f, radius * 0.72f, lerp(kit.scheme.onSurfaceVariant, kit.scheme.onPrimary, on), centered = true)
        }
        kit.cover(scope, 0, x, y, size, round = 1f, turnRad = kit.now * 0.3f)
    }

    private val ABOUT_SHAPES = arrayOf(SoftShape.Cookie9, SoftShape.Clover, SoftShape.Sun, SoftShape.Flower)

    fun about(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val size = min(room.height * mix(0.41f, 0.32f, open), 84f)
        val cx = room.center.x
        val cy = room.top + room.height * mix(0.53f, 0.47f, open)
        val idx = (floor(kit.now / 2.6f).toInt() % ABOUT_SHAPES.size + ABOUT_SHAPES.size) % ABOUT_SHAPES.size
        kit.shape(scope, kit.motion.morph("about", ABOUT_SHAPES[idx]), cx, cy, size, kit.scheme.primary, kit.now * 0.25f)
        kit.mark(scope, cx, cy, size * 0.68f, kit.scheme.onPrimary)
        kit.caption(scope, room, open, "about", "v${kit.state.versionLabel}")
    }

    // ---- Outside (Notifications) ----

    fun outside(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val baseW = 340f
        val scale = (min(room.width / (baseW + 28f), room.height / 210f)).coerceIn(0.32f, 1.1f)
        val songs = 5
        val at = (kit.now * 0.2f + 3.1f) % songs
        val i = floor(at).toInt()
        kit.placed(scope, room.center.x, room.center.y, scale = scale) {
            // Pill counter
            val pillW = 76f
            kit.box(this, -pillW * 0.5f, -94f, pillW, 30f, 15f, kit.scheme.surface)
            kit.cover(this, i, -pillW * 0.5f + 16f, -79f, 9f, corner = 5f)
            kit.text(this, "${i + 1}/$songs", 10f, -74f, 13f, kit.scheme.onSurface, centered = true)
            // Download progress card
            kit.box(this, -baseW * 0.5f, -54f, baseW, 92f, 24f, kit.scheme.surface)
            kit.cover(this, i, -baseW * 0.5f + 44f, -18f, 22f, corner = 10f)
            kit.songBars(this, i, -baseW * 0.5f + 78f, -22f, 14f, kit.scheme.onSurface, maxWidth = 180f)
            kit.songBars(this, i, -baseW * 0.5f + 78f, -4f, 11f, kit.scheme.onSurfaceVariant, artist = true, maxWidth = 180f)
            val gap = 4f
            val segW = (baseW - 36f - gap * (songs - 1)) / songs
            for (p in 0 until songs) {
                val sx = -baseW * 0.5f + 18f + p * (segW + gap)
                kit.box(this, sx, 16f, segW, 8f, 4f, kit.scheme.surfaceContainerHighest)
                val fill = clamped(at - p)
                if (fill > 0f) {
                    kit.box(this, sx, 16f, max(8f, segW * fill), 8f, 4f, if (p % 2 == 0) kit.scheme.primary else kit.scheme.tertiary)
                }
            }
            // Completion strip
            if (kit.state.outsideShowCovers) {
                kit.box(this, -baseW * 0.5f, 48f, baseW, 48f, 20f, kit.scheme.surface)
                for (c in 0 until 5) {
                    kit.cover(this, c, -baseW * 0.5f + 36f + c * 42f, 72f, 15f, round = 1f, outline = ABOUT_SHAPES[c % ABOUT_SHAPES.size])
                }
            }
        }
    }

    // ---- Lock screen ----

    fun lock(scope: DrawScope, kit: PictureCanvas, room: Rect, open: Float) {
        val ratio = 360f / 776f
        val gap = 12f
        val active = kit.state.lockStyleIndex.coerceIn(0, 2)
        val sum = (0..2).sumOf { if (it == active) 1.0 else 0.84 }.toFloat()
        val maxH = min(room.height * 0.86f, (room.width - gap * 4f) / sum / ratio)
        var x = room.center.x - (maxH * ratio * sum + gap * 2f) * 0.5f
        for (i in 0..2) {
            val isSel = i == active
            val h = maxH * (if (isSel) 1f else 0.84f)
            val w = h * ratio
            val top = room.center.y - h * 0.5f
            val corner = h * 0.08f
            val bg = if (isSel) kit.scheme.primaryContainer else kit.scheme.surface
            kit.faded(scope, if (isSel) 1f else 0.72f) {
                kit.box(this, x, top, w, h, corner, bg)
                kit.text(this, "08:26", x + w * 0.5f, top + h * 0.24f, h * 0.14f, kit.scheme.onSurface, centered = true)
                kit.cover(this, i, x + w * 0.5f, top + h * 0.52f, w * 0.34f, corner = w * 0.12f)
                kit.box(this, x + w * 0.18f, top + h * 0.8f, w * 0.64f, h * 0.03f, h * 0.015f, kit.scheme.primary)
            }
            x += w + gap
        }
    }

    /** Dispatcher routing every [SettingsPart] enum value to its miniature illustration. */
    fun paintPart(
        scope: DrawScope,
        part: SettingsPart,
        kit: PictureCanvas,
        room: Rect,
        open: Float,
    ) {
        when (part) {
            SettingsPart.Theme -> PlaceIllustrationsA.theme(scope, kit, room, open)
            SettingsPart.Layout -> PlaceIllustrationsA.layout(scope, kit, room, open)
            SettingsPart.Text -> PlaceIllustrationsA.text(scope, kit, room, open)
            SettingsPart.Player -> PlaceIllustrationsA.player(scope, kit, room, open)
            SettingsPart.Lock -> lock(scope, kit, room, open)
            SettingsPart.Sound -> PlaceIllustrationsA.sound(scope, kit, room, open)
            SettingsPart.UpNext -> PlaceIllustrationsA.upNext(scope, kit, room, open)
            SettingsPart.Controls -> PlaceIllustrationsA.controls(scope, kit, room, open)
            SettingsPart.Output -> PlaceIllustrationsA.output(scope, kit, room, open)
            SettingsPart.Reading -> PlaceIllustrationsA.reading(scope, kit, room, open)
            SettingsPart.Language -> PlaceIllustrationsA.language(scope, kit, room, open)
            SettingsPart.Sources -> PlaceIllustrationsA.sources(scope, kit, room, open)
            SettingsPart.Folders -> PlaceIllustrationsA.folders(scope, kit, room, open)
            SettingsPart.Network -> PlaceIllustrationsA.network(scope, kit, room, open)
            SettingsPart.Devices -> PlaceIllustrationsA.devices(scope, kit, room, open)
            SettingsPart.Spoken -> PlaceIllustrationsA.spoken(scope, kit, room, open)
            SettingsPart.Quality -> quality(scope, kit, room, open)
            SettingsPart.Extensions -> extensions(scope, kit, room, open)
            SettingsPart.Files -> files(scope, kit, room, open)
            SettingsPart.Tags -> tags(scope, kit, room, open)
            SettingsPart.Storage -> storage(scope, kit, room, open)
            SettingsPart.General -> general(scope, kit, room, open)
            SettingsPart.Outside -> outside(scope, kit, room, open)
            SettingsPart.Backup -> backup(scope, kit, room, open)
            SettingsPart.Accounts -> accounts(scope, kit, room, open)
            SettingsPart.About -> about(scope, kit, room, open)
        }
    }
}
