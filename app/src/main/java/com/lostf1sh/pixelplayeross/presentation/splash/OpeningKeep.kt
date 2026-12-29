package com.lostf1sh.pixelplayeross.presentation.splash

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The covers of the Your Mix collage from the last session, kept small on disk so the opening can
 * circle them before Home has loaded.
 */
object OpeningKeep {
    private const val FILE_NAME = "opening_covers"
    private const val THUMB_PX = 256
    const val MAX_COVERS = 6

    suspend fun load(context: Context): List<ImageBitmap> = withContext(Dispatchers.IO) {
        val file = File(context.noBackupFilesDir, FILE_NAME)
        if (!file.isFile) return@withContext emptyList()
        val covers = ArrayList<ImageBitmap>(MAX_COVERS)
        runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                repeat(input.readInt().coerceIn(0, MAX_COVERS)) {
                    val length = input.readInt()
                    require(length in 1..1_000_000)
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    BitmapFactory.decodeByteArray(bytes, 0, length)?.let { covers += it.asImageBitmap() }
                }
            }
        }
        covers
    }

    /** Keeps the covers at [artworks] for the next launch. */
    suspend fun keep(context: Context, artworks: List<String>) {
        val covers = artworks.take(MAX_COVERS).mapNotNull { fetch(context, it, THUMB_PX) }
        if (covers.isEmpty()) return
        withContext(Dispatchers.IO) {
            val target = File(context.noBackupFilesDir, FILE_NAME)
            val fresh = File(context.noBackupFilesDir, "$FILE_NAME.new")
            runCatching {
                DataOutputStream(fresh.outputStream().buffered()).use { out ->
                    out.writeInt(covers.size)
                    covers.forEach { cover ->
                        val bytes = ByteArrayOutputStream()
                            .also { cover.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                            .toByteArray()
                        out.writeInt(bytes.size)
                        out.write(bytes)
                    }
                }
                check(fresh.renameTo(target))
            }.onFailure { fresh.delete() }
        }
    }

    /** The cover at [artwork], cut to a square of [side] pixels. */
    suspend fun fetch(context: Context, artwork: String, side: Int): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(artwork)
            .size(side)
            .allowHardware(false)
            .build()
        val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val whole = drawable.toBitmap()
                val edge = min(whole.width, whole.height)
                val square = Bitmap.createBitmap(whole, (whole.width - edge) / 2, (whole.height - edge) / 2, edge, edge)
                if (edge <= side) square else Bitmap.createScaledBitmap(square, side, side, true)
            }.getOrNull()
        }
    }
}

/** Where one cover of the Your Mix collage rests on the screen, and its outline there. */
class OpeningSlot(
    val center: Offset,
    val size: Size,
    val rotation: Float,
    val shape: Shape,
    val artwork: String?,
    /** How far the outline reaches from its middle, clockwise from the top. */
    val radii: FloatArray,
)

/**
 * Draws a cover on its way to [OpeningSlot], in the opening's space. The collage calls it, so the
 * cover flies in the collage's own layer.
 */
fun interface OpeningFlight {
    fun DrawScope.drawCover(index: Int, slot: OpeningSlot)
}

/** Lets the Your Mix collage tell the opening where its covers belong. */
@Stable
class OpeningLanding(playing: Boolean) {
    val slots = mutableStateMapOf<Int, OpeningSlot>()

    /** Home is the page behind the opening, so covers will have somewhere to land. */
    var homeShown by mutableStateOf(false)

    /** The opening still holds the covers: the collage leaves their places empty. */
    var holdsCovers by mutableStateOf(playing)

    /** Set from the moment the covers leave the ring until they have settled in the collage. */
    var flight by mutableStateOf<OpeningFlight?>(null)

    fun report(
        index: Int,
        center: Offset,
        size: Size,
        rotation: Float,
        shape: Shape,
        artwork: String?,
        density: Density,
    ) {
        if (!holdsCovers || size.minDimension < 1f) return
        val known = slots[index]
        val sameOutline = known != null && known.shape === shape && known.size == size
        if (sameOutline && known.center == center && known.artwork == artwork && known.rotation == rotation) return
        val radii = if (sameOutline) known.radii else outlineRadii(shape, size, density)
        slots[index] = OpeningSlot(center, size, rotation, shape, artwork, radii)
    }
}

val LocalOpeningLanding = compositionLocalOf<OpeningLanding?> { null }

internal const val OUTLINE_POINTS = 240

/** Samples [shape] at [size] as distances from its middle, so it can be mixed with other shapes. */
private fun outlineRadii(shape: Shape, size: Size, density: Density): FloatArray {
    val path = when (val outline = shape.createOutline(size, LayoutDirection.Ltr, density)) {
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Generic -> outline.path
    }
    val measure = PathMeasure().apply { setPath(path, true) }
    val radii = FloatArray(OUTLINE_POINTS)
    val samples = OUTLINE_POINTS * 4
    for (i in 0 until samples) {
        val point = measure.getPosition(measure.length * i / samples)
        val x = point.x - size.width / 2f
        val y = point.y - size.height / 2f
        val turn = atan2(x, -y) / (2f * PI.toFloat())
        val at = ((turn + 1f) * OUTLINE_POINTS).toInt() % OUTLINE_POINTS
        radii[at] = max(radii[at], hypot(x, y))
    }
    // Directions no sample fell in take the reach of the one before them.
    var last = radii.lastOrNull { it > 0f } ?: (size.minDimension / 2f)
    for (i in radii.indices) if (radii[i] > 0f) last = radii[i] else radii[i] = last
    return radii
}
