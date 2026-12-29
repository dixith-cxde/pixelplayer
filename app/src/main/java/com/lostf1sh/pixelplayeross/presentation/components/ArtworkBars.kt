package com.lostf1sh.pixelplayeross.presentation.components

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.abs
import kotlin.math.max

/**
 * Cuts off the plain bars baked into some covers (video stills above all), so that a cropped cover
 * fills its shape to every edge instead of leaving an empty strip.
 */
object TrimBarsTransformation : Transformation {
    /** Marks memory cache keys of trimmed pictures, so they never stand in for the untouched ones. */
    const val KEY = "trimmed_bars"

    override val cacheKey: String = KEY

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val inside = insideBars(input.width, input.height) { x, y -> input.getPixel(x, y) }
        if (inside.width == input.width && inside.height == input.height) return input
        return Bitmap.createBitmap(input, inside.left, inside.top, inside.width, inside.height)
    }
}

internal data class PictureArea(val left: Int, val top: Int, val width: Int, val height: Int)

/** The part of a [width] x [height] picture between its bars; all of it when there are none. */
internal fun insideBars(width: Int, height: Int, pixel: (x: Int, y: Int) -> Int): PictureArea {
    val rows = barLength(height, width) { along, across -> pixel(across, along) }
    val top = rows.first
    val tall = height - rows.first - rows.second
    val columns = barLength(width, tall) { along, across -> pixel(along, top + across) }
    return PictureArea(columns.first, top, width - columns.first - columns.second, tall)
}

private const val SAMPLES = 48
private const val TOLERANCE = 18
private const val DARK = 24

/**
 * The bars at the start and the end of one axis. To leave plain-coloured covers alone, bars only
 * count when both ends have one of the same size and colour, and the picture begins at a straight
 * edge across them.
 */
private fun barLength(length: Int, breadth: Int, pixel: (along: Int, across: Int) -> Int): Pair<Int, Int> {
    val none = 0 to 0
    if (length < 32 || breadth < 32) return none
    fun sample(along: Int, index: Int) = pixel(along, (index * (breadth - 1)) / (SAMPLES - 1))

    val color = sample(0, SAMPLES / 2)
    fun plain(along: Int) = (0 until SAMPLES).all { near(sample(along, it), color) }

    val furthest = length * 2 / 5
    val start = (0 until furthest).firstOrNull { !plain(it) } ?: return none
    val end = (0 until furthest).firstOrNull { !plain(length - 1 - it) } ?: return none
    if (minOf(start, end) < 2 || abs(start - end) > max(3, length / 25)) return none

    // Compression smears the edge, so the picture is judged and cut a little further in.
    val inset = max(2, length / 100)
    fun covered(along: Int) = (0 until SAMPLES).count { !near(sample(along, it), color) }
    // Parts of a picture are often as dark as a black bar, but seldom match one of another colour.
    val needed = if (max(color.red, max(color.green, color.blue)) <= DARK) SAMPLES * 2 / 5 else SAMPLES * 9 / 10
    if (covered(start + inset) < needed || covered(length - 1 - end - inset) < needed) return none
    return start + inset to end + inset
}

private fun near(a: Int, b: Int): Boolean =
    abs(a.red - b.red) <= TOLERANCE && abs(a.green - b.green) <= TOLERANCE && abs(a.blue - b.blue) <= TOLERANCE

private val Int.red get() = (this shr 16) and 0xFF
private val Int.green get() = (this shr 8) and 0xFF
private val Int.blue get() = this and 0xFF
