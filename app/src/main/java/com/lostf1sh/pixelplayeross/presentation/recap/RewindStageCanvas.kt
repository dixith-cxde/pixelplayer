package com.lostf1sh.pixelplayeross.presentation.recap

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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The scenes of the story. [seconds] is how long one stays by itself, and [edges] the two
 * colours that run ahead of it as it comes in.
 */
internal enum class RewindSlideKind(val seconds: Float, val edges: List<Color>) {
    Intro(5.5f, emptyList()),
    FirstSong(6.5f, listOf(Color(0xFFFF9B54), Color(0xFFFFE58A))),
    Quiz(7f, listOf(Color(0xFFFFB0A5), Color(0xFF7C4DFF))),
    Minutes(7f, listOf(Color(0xFF50CDDD), Color(0xFFFF6A3D))),
    Months(8.5f, listOf(Color(0xFFEAF4FF), Color(0xFFFFCB2F))),
    Clock(7.5f, listOf(Color(0xFFFFCB80), Color(0xFFFFB0A5))),
    Streak(7f, listOf(Color(0xFFFBB308), Color(0xFFA5C4FB))),
    Discoveries(7.5f, listOf(Color(0xFF7C4DFF), Color(0xFFFFD9A8))),
    Taste(7f, listOf(Color(0xFFFFD9A8), Color(0xFF7C4DFF))),
    Replay(6.5f, listOf(Color(0xFF95F9E3), Color(0xFFFF4FA3))),
    Album(7f, listOf(Color(0xFF50CDDD), Color(0xFFFFCB80))),
    Artists(7f, listOf(Color(0xFFFFD9A8), Color(0xFF7C4DFF))),
    TopArtist(6.5f, listOf(Color(0xFFFFCB2F), Color(0xFFFFB0A5))),
    Songs(7f, listOf(Color(0xFFEAE1FA), Color(0xFF6B52D6))),
    TopSong(6.5f, listOf(Color(0xFFFFD166), Color(0xFFEAE1FA))),
    Persona(7f, listOf(Color(0xFFA5C4FB), Color(0xFFFBB308))),
    Closing(7f, listOf(Color(0xFFFFB0A5), Color(0xFFFF6A3D))),
}

/** Slow at first and then all at once. */
private fun grow(f: Float): Float = f * f * (1.6f - 0.6f * f)

/** A door with a round top. */
internal fun Path.addArch(box: Rect) {
    val round = CornerRadius(box.width / 2f, box.width / 2f)
    addRoundRect(
        RoundRect(
            box,
            topLeft = round,
            topRight = round,
            bottomRight = CornerRadius.Zero,
            bottomLeft = CornerRadius.Zero,
        )
    )
}

/**
 * The part of the stage a page of [kind] fills at [f] of the way in, coming over [before]. All of
 * it is in stage units. Pages that follow from one another grow out of what the one before them
 * shows: its middle door, its first band, its first cover, the end of its tunnel.
 */
internal fun buildRewindRevealPath(
    kind: RewindSlideKind,
    size: Size,
    f: Float,
    before: RewindScene? = null,
    now: Float = 0f,
    target: Path = Path(),
): Path {
    target.reset()
    val w = size.width
    val h = size.height
    val reach = hypot(w, h)

    // A circle that comes up from the foot of the window.
    fun sunrise() {
        placePath(SoftShape.Circle.path, w / 2f, h + 40f, reach * 1.24f * grow(f), into = target)
    }

    when (kind) {
        RewindSlideKind.Intro -> target.addRect(Rect(0f, 0f, w, h))
        RewindSlideKind.FirstSong -> sunrise()
        RewindSlideKind.Quiz ->
            placePath(SoftShape.Cookie9.path, w / 2f, h * 0.56f, reach * 0.72f * grow(f), f * 1.4f, target)
        RewindSlideKind.Minutes -> {
            // The water stands over the edge of the page as it comes in from above.
            val level = mix(-60f, h + 60f, f)
            target.moveTo(-4f, -60f)
            var x = -4f
            while (x <= w + 8f) {
                target.lineTo(x, level + sin(x / 64f + f * 5.5f) * 34f * sin(f * PI.toFloat()))
                x += 8f
            }
            target.lineTo(w + 8f, -60f)
            target.close()
        }
        RewindSlideKind.Months -> if (before is MinutesScene) {
            // The water of the page before rises to the top.
            waterPath(w, h, mix(before.waterLevel, -60f, f), now, 7f + 20f * sin(f * PI.toFloat()), target)
        } else {
            sunrise()
        }
        RewindSlideKind.Clock -> {
            val row = h / 7f
            for (i in 0 until 7) {
                val late = ((i * 3) % 7) * 0.055f
                val reached = (w + 230f) * smooth(segment(f, late, late + 0.66f))
                if (reached < 1f) continue
                val left = if (i % 2 == 1) -90f else w + 90f - reached
                val round = min(reached, row) / 2f
                target.addRoundRect(
                    RoundRect(left, i * row - 0.6f, left + reached, (i + 1) * row + 0.6f, CornerRadius(round, round))
                )
            }
        }
        RewindSlideKind.Streak -> {
            target.addPath(
                placePath(SoftShape.Puff.path, mix(w + 88f, w * 0.72f, f), h / 2f, reach * 1.1f * grow(f), -f)
            )
            target.addPath(placePath(SoftShape.Puff.path, w + 58f, h * 0.1f, reach * 0.62f * grow(f), f * 2f))
        }
        RewindSlideKind.Discoveries -> {
            val late = floatArrayOf(0.12f, 0f, 0.22f)
            val third = w / 3f
            for (i in 0 until 3) {
                val up = (h + third * 0.6f) * smooth(segment(f, late[i], late[i] + 0.76f))
                if (up < 1f) continue
                target.addArch(Rect(i * third - 0.5f, h - up, (i + 1) * third + 0.5f, h + 30f))
            }
        }
        RewindSlideKind.Taste -> if (before is GenresScene) {
            // Through the open door in the middle.
            val door = before.middleDoor
            val along = smooth(f)
            target.addArch(
                Rect(
                    mix(door.left, -24f, along),
                    mix(door.top, -w * 0.52f, along),
                    mix(door.right, w + 24f, along),
                    mix(door.bottom, h + 60f, along),
                )
            )
        } else {
            sunrise()
        }
        RewindSlideKind.Replay ->
            placePath(SoftShape.Burst.path, w / 2f, h * 0.5f, reach * 1.4f * grow(f), f * 1.2f, target)
        RewindSlideKind.Album -> {
            val at = (before as? DecadeScene)?.middle ?: Offset(w / 2f, h * 0.6f)
            // Half a side reaches a corner of the outline at 1.41 of the radius.
            val radius = reach * 0.92f * f.pow(1.6f) + 30f * f
            placePath(SoftShape.RoundSquare.path, at.x, at.y, radius, -0.9f * (1f - f), target)
        }
        RewindSlideKind.Artists -> sunrise()
        RewindSlideKind.TopArtist -> if (before is ArtistsScene) {
            val box = before.band(0)
            val along = smooth(f)
            target.addRect(
                Rect(
                    mix(box.left, -1f, along),
                    mix(box.top, -1f, along),
                    mix(box.right, w + 1f, along),
                    h + 1f,
                )
            )
        } else {
            sunrise()
        }
        RewindSlideKind.Songs -> {
            // Dots all over the page swell until they meet.
            val grown = f.pow(1.7f)
            for (i in 0 until 18) {
                val share = if (i % 5 == 0) 1f else 0.26f + (i % 3) * 0.06f
                target.addOval(
                    Rect(
                        Offset((i * 7 % 18 + 0.5f) / 18f * w, (i + 0.5f) / 18f * h),
                        (4f * min(1f, f * 12f)) + reach * share * grown,
                    )
                )
            }
        }
        RewindSlideKind.TopSong -> if (before is SongsScene) {
            // The first song's cover grows until it is the page.
            val box = before.cover(0)
            val grown = f.pow(1.6f)
            val half = mix(box.width, reach * 1.6f, grown) / 2f
            val along = smooth(f)
            val at = Offset(mix(box.center.x, w / 2f, along), mix(box.center.y, h * 0.36f, along))
            val round = box.width * 0.17f + 120f * grown
            target.addRoundRect(
                RoundRect(at.x - half, at.y - half, at.x + half, at.y + half, CornerRadius(round, round))
            )
        } else {
            sunrise()
        }
        RewindSlideKind.Persona ->
            placePath(SoftShape.Flower.path, w / 2f, h * 0.42f, reach * 1.05f * grow(f), f * FULL_TURN * 0.16f, target)
        RewindSlideKind.Closing -> {
            // Bars grow until they stand side by side.
            val wide = w / 7f
            for (i in 0 until 7) {
                val late = abs(i - 4) * 0.05f
                val up = smooth(segment(f, late, late + 0.7f))
                if (f <= 0.001f || up <= 0f) continue
                val across = mix(wide * 0.72f, w / 4f, smooth(up * 1.6f - 0.5f))
                val middle = (i + 0.5f) * wide
                val head = CornerRadius(across / 2f, across / 2f)
                val foot = CornerRadius(across / 2f * (1f - up), across / 2f * (1f - up))
                target.addRoundRect(
                    RoundRect(
                        Rect(
                            middle - across / 2f,
                            mix(h, -90f, up),
                            middle + across / 2f,
                            max(h * 1.1f, mix(h, h + 60f, smooth(up * 3f))),
                        ),
                        topLeft = head,
                        topRight = head,
                        bottomRight = foot,
                        bottomLeft = foot,
                    )
                )
            }
        }
    }
    return target
}

/** How far ahead of the page its two edge colours run at [along] of the way in. */
internal fun rewindEdgeLead(index: Int, along: Float): Float =
    (if (index == 0) 0.12f else 0.06f) * sin(along * PI.toFloat())

/** The story's segmented progress. [position] and [fraction] are read in the draw phase. */
@Composable
internal fun RewindProgressBars(
    count: Int,
    position: () -> Int,
    fraction: () -> Float,
    color: () -> Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(4.dp)) {
        if (count <= 0) return@Canvas
        val gap = 4.dp.toPx()
        val across = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val round = CornerRadius(size.height / 2f, size.height / 2f)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val ink = color()
        val at = position()
        for (i in 0 until count) {
            val left = (if (rtl) count - 1 - i else i) * (across + gap)
            drawRoundRect(ink.copy(alpha = 0.28f), Offset(left, 0f), Size(across, size.height), round)
            val full = when {
                i < at -> 1f
                i == at -> fraction().coerceIn(0f, 1f)
                else -> 0f
            }
            if (full <= 0f) continue
            val done = (across * full).coerceAtLeast(min(size.height, across))
            drawRoundRect(
                ink,
                Offset(if (rtl) left + across - done else left, 0f),
                Size(done, size.height),
                round,
            )
        }
    }
}
