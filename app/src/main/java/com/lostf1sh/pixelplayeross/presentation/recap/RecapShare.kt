package com.lostf1sh.pixelplayeross.presentation.recap

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import com.lostf1sh.pixelplayeross.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RECAP_SHARE_DIRECTORY = "recap"

/**
 * Stamp for a full story card: the page colour behind it and a small brand line in the empty
 * band at the top, where the progress bar sits on screen.
 */
internal data class RecapCardStamp(
    val background: Int,
    val ink: Int,
    val brand: String,
    /** Baseline of the brand line and its start inset, in pixels. */
    val brandBaselinePx: Float,
    val brandStartPx: Float,
    val brandSizePx: Float
)

/**
 * Saves what [layer] last recorded as a PNG in the cache and opens the share sheet for it.
 * Each card of each year overwrites its previous image, so the cache never collects old copies.
 */
internal suspend fun shareRecapImage(
    context: Context,
    layer: GraphicsLayer,
    year: Int,
    cardKey: String = "summary",
    stamp: RecapCardStamp? = null
) {
    val captured = layer.toImageBitmap().asAndroidBitmap()
    val uri = withContext(Dispatchers.IO) {
        // Recorded layers come back as hardware bitmaps, which cannot be encoded directly.
        val software = if (captured.config == Bitmap.Config.HARDWARE) {
            captured.copy(Bitmap.Config.ARGB_8888, stamp != null)
        } else {
            captured
        }
        val bitmap = if (stamp == null) software else stampCard(software, stamp)
        val directory = File(context.cacheDir, RECAP_SHARE_DIRECTORY).apply { mkdirs() }
        val file = File(directory, "recap_${year}_$cardKey.png")
        file.outputStream().use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "PNG encoding failed" }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    }

    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.recap_share_text, year))
        // ClipData lets the share sheet preview the image and carries the read grant.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.recap_share_chooser_title))
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

private fun stampCard(content: Bitmap, stamp: RecapCardStamp): Bitmap {
    val out = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(stamp.background)
    canvas.drawBitmap(content, 0f, 0f, null)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = stamp.ink
        textSize = stamp.brandSizePx
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.12f
    }
    canvas.drawText(stamp.brand, stamp.brandStartPx, stamp.brandBaselinePx, paint)
    return out
}
