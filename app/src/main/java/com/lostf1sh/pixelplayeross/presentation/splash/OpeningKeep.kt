package com.lostf1sh.pixelplayeross.presentation.splash

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Atomic length-prefixed binary disk cache storing up to [MAX_COVERS] `192×192` PNG cover
 * thumbnails so the cold-start opening ring can animate before Home finishes loading.
 */
object OpeningKeep {
    private const val FILE_NAME = "opening_covers"
    const val THUMB_PX = 192
    const val MAX_COVERS = 12

    suspend fun load(context: Context): List<ImageBitmap> = withContext(Dispatchers.IO) {
        val file = File(context.noBackupFilesDir, FILE_NAME)
        if (!file.isFile) return@withContext emptyList()
        runCatching {
            DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
                val count = input.readInt().coerceIn(0, MAX_COVERS)
                val out = ArrayList<ImageBitmap>(count)
                repeat(count) {
                    val len = input.readInt()
                    if (len <= 0 || len > 512_000) return@use out
                    val bytes = ByteArray(len)
                    input.readFully(bytes)
                    BitmapFactory.decodeByteArray(bytes, 0, len)?.let { bmp ->
                        out.add(bmp.asImageBitmap())
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(context: Context, bitmaps: List<Bitmap>) = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext
        val dir = context.noBackupFilesDir
        val target = File(dir, FILE_NAME)
        val tmp = File(dir, "$FILE_NAME.new")
        runCatching {
            val capped = bitmaps.take(MAX_COVERS)
            DataOutputStream(BufferedOutputStream(tmp.outputStream())).use { out ->
                out.writeInt(capped.size)
                val baos = ByteArrayOutputStream()
                for (bmp in capped) {
                    val scaled = if (bmp.width == THUMB_PX && bmp.height == THUMB_PX) {
                        bmp
                    } else {
                        Bitmap.createScaledBitmap(bmp, THUMB_PX, THUMB_PX, true)
                    }
                    baos.reset()
                    scaled.compress(Bitmap.CompressFormat.PNG, 90, baos)
                    val bytes = baos.toByteArray()
                    out.writeInt(bytes.size)
                    out.write(bytes)
                    if (scaled !== bmp) scaled.recycle()
                }
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }.onFailure {
            tmp.delete()
        }
    }
}

/**
 * Lightweight registry allowing Home cards and the brand title / tab icon to publish their
 * live window bounds so [PixelPlayerSplash] can fly covers and the mark into place.
 */
@Stable
class OpeningLandingRegistry {
    val coverRects = mutableStateMapOf<Int, Rect>()
    var brandLanding: Rect? = null
    var bottomBarTopPx: Float = Float.POSITIVE_INFINITY

    fun reportCover(index: Int, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            coverRects[index] = rect
        }
    }

    fun clearCover(index: Int) {
        coverRects.remove(index)
    }

    fun sortedCoverRects(): List<Rect> =
        coverRects.entries.sortedBy { it.key }.map { it.value }
}

val LocalOpeningLandingRegistry = compositionLocalOf<OpeningLandingRegistry?> { null }
