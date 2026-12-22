package com.lostf1sh.pixelplayeross.ui.glancewidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lostf1sh.pixelplayeross.MainActivity
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.PlayerInfo
import timber.log.Timber

/**
 * The app's one home screen widget: a round "record" of the current song's
 * artwork, with play/pause and like buttons sitting on its edge.
 *
 * - Square sizes (2x2 and up) show only the record.
 * - Wide sizes add title, artist and skip buttons beside it on a pill card.
 * - Tall sizes add title and artist under it on a card.
 *
 * Shapes come from oval/rounded drawables and a pre-cropped circular bitmap,
 * not from cornerRadius, so they stay round on Android 11 too.
 *
 * MusicService writes [PlayerInfo] into the widget state on every song,
 * play/pause, like and artwork change, so the widget follows playback on its own.
 */
class PixelPlayerGlanceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            val albumColors = remember(playerInfo.themeColors) {
                playerInfo.themeColors?.toGlanceColorProviders()
            }
            if (albumColors != null) {
                GlanceTheme(colors = albumColors) { NowPlaying(playerInfo) }
            } else {
                GlanceTheme { NowPlaying(playerInfo) }
            }
        }
    }
}

private val CARD_PADDING = 10.dp
private val TEXT_BLOCK_HEIGHT = 46.dp

@Composable
private fun NowPlaying(info: PlayerInfo) {
    val size = LocalSize.current
    val isWide = size.width >= size.height * 1.6f
    val isTall = !isWide && size.height - size.width >= 64.dp

    when {
        isWide -> WideLayout(info)
        isTall -> TallLayout(info)
        else -> Box(
            modifier = GlanceModifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Record(info = info, diameter = min(size.width, size.height) - 4.dp)
        }
    }
}

@Composable
private fun WideLayout(info: PlayerInfo) {
    val size = LocalSize.current
    val diameter = size.height - CARD_PADDING * 2
    val big = size.height >= 150.dp
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                imageProvider = ImageProvider(R.drawable.widget_np_pill),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.surface),
            )
            .clickable(openApp())
            .padding(CARD_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Record(info = info, diameter = diameter)
        Spacer(GlanceModifier.width(14.dp))
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SongText(info = info, big = big, align = TextAlign.Start)
            Spacer(GlanceModifier.height(if (big) 12.dp else 6.dp))
            val skipSize = if (big) 44.dp else (diameter * 0.32f).coerceIn(30.dp, 40.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleButton(
                    diameter = skipSize,
                    background = GlanceTheme.colors.secondaryContainer,
                    iconTint = GlanceTheme.colors.onSecondaryContainer,
                    icon = R.drawable.rounded_skip_previous_filled_24,
                    description = LocalContext.current.getString(R.string.previous_track),
                    action = playerAction(PlayerActions.PREVIOUS),
                )
                Spacer(GlanceModifier.width(8.dp))
                CircleButton(
                    diameter = skipSize,
                    background = GlanceTheme.colors.secondaryContainer,
                    iconTint = GlanceTheme.colors.onSecondaryContainer,
                    icon = R.drawable.rounded_skip_next_filled_24,
                    description = LocalContext.current.getString(R.string.next_track),
                    action = playerAction(PlayerActions.NEXT),
                )
            }
        }
        Spacer(GlanceModifier.width(8.dp))
    }
}

@Composable
private fun TallLayout(info: PlayerInfo) {
    val size = LocalSize.current
    val diameter = min(
        size.width - CARD_PADDING * 2,
        size.height - CARD_PADDING * 2 - TEXT_BLOCK_HEIGHT - 8.dp,
    )
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                imageProvider = ImageProvider(R.drawable.widget_np_card),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.surface),
            )
            .clickable(openApp())
            .padding(CARD_PADDING),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Record(info = info, diameter = diameter)
        Spacer(GlanceModifier.height(8.dp))
        SongText(info = info, big = size.width >= 200.dp, align = TextAlign.Center)
    }
}

@Composable
private fun SongText(info: PlayerInfo, big: Boolean, align: TextAlign) {
    val context = LocalContext.current
    val title = info.songTitle.ifBlank { context.getString(R.string.widget_nothing_playing) }
    val artist = info.artistName.ifBlank { context.getString(R.string.widget_tap_to_open) }
    Text(
        text = title,
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth(),
        style = TextStyle(
            color = GlanceTheme.colors.onSurface,
            fontSize = if (big) 18.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = align,
        ),
    )
    Text(
        text = artist,
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth(),
        style = TextStyle(
            color = GlanceTheme.colors.onSurfaceVariant,
            fontSize = if (big) 14.sp else 13.sp,
            textAlign = align,
        ),
    )
}

/**
 * The record: artwork cropped to a circle inside a thin rim, play/pause on the
 * lower-right edge and like on the upper-right edge. Tapping the art opens the app.
 *
 * The buttons are placed in the corners of the record's square box; a circle
 * of 0.29 x diameter in a corner has its centre on the record's edge.
 */
@Composable
private fun Record(info: PlayerInfo, diameter: Dp) {
    if (diameter <= 0.dp) return
    val context = LocalContext.current
    val playSize = diameter * 0.29f
    val likeSize = diameter * 0.21f
    val likeInset = diameter * 0.04f

    Box(modifier = GlanceModifier.size(diameter)) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(
                    imageProvider = ImageProvider(R.drawable.widget_np_circle),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.surfaceVariant),
                )
                .clickable(openApp()),
            contentAlignment = Alignment.Center,
        ) {
            RecordArt(info = info, diameter = diameter * 0.94f)
        }

        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            CircleButton(
                diameter = playSize,
                background = GlanceTheme.colors.primary,
                iconTint = GlanceTheme.colors.onPrimary,
                ring = GlanceTheme.colors.surface,
                icon = if (info.isPlaying) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24,
                description = context.getString(if (info.isPlaying) R.string.cd_pause else R.string.cd_play),
                action = playerAction(PlayerActions.PLAY_PAUSE),
            )
        }

        Box(
            modifier = GlanceModifier.fillMaxSize().padding(top = likeInset, end = likeInset),
            contentAlignment = Alignment.TopEnd,
        ) {
            CircleButton(
                diameter = likeSize,
                background = GlanceTheme.colors.secondaryContainer,
                iconTint = GlanceTheme.colors.onSecondaryContainer,
                ring = GlanceTheme.colors.surface,
                icon = if (info.isFavorite) R.drawable.round_favorite_24 else R.drawable.round_favorite_border_24,
                description = context.getString(if (info.isFavorite) R.string.widget_unlike else R.string.widget_like),
                action = playerAction(PlayerActions.FAVORITE),
            )
        }
    }
}

@Composable
private fun RecordArt(info: PlayerInfo, diameter: Dp) {
    val context = LocalContext.current
    val px = (diameter.value * context.resources.displayMetrics.density).toInt().coerceIn(48, 560)
    val art = remember(info.albumArtBitmapData, info.albumArtUri, px) {
        circularArtwork(context, info.albumArtBitmapData, info.albumArtUri, px)
    }
    if (art != null) {
        Image(
            provider = ImageProvider(art),
            contentDescription = context.getString(R.string.widget_album_art),
            modifier = GlanceModifier.size(diameter),
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(
            modifier = GlanceModifier
                .size(diameter)
                .background(
                    imageProvider = ImageProvider(R.drawable.widget_np_circle),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_music_placeholder),
                contentDescription = context.getString(R.string.widget_album_art_placeholder),
                modifier = GlanceModifier.size(diameter * 0.42f),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
            )
        }
    }
}

@Composable
private fun CircleButton(
    diameter: Dp,
    background: ColorProvider,
    iconTint: ColorProvider,
    icon: Int,
    description: String,
    action: Action,
    ring: ColorProvider? = null,
) {
    val inner = if (ring != null) diameter * 0.86f else diameter
    Box(
        modifier = GlanceModifier
            .size(diameter)
            .let { m ->
                if (ring != null) {
                    m.background(
                        imageProvider = ImageProvider(R.drawable.widget_np_circle),
                        colorFilter = ColorFilter.tint(ring),
                    )
                } else m
            }
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = GlanceModifier
                .size(inner)
                .background(
                    imageProvider = ImageProvider(R.drawable.widget_np_circle),
                    colorFilter = ColorFilter.tint(background),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = description,
                modifier = GlanceModifier.size(inner * 0.5f),
                colorFilter = ColorFilter.tint(iconTint),
            )
        }
    }
}

private fun openApp(): Action = actionStartActivity<MainActivity>()

private fun playerAction(action: String): Action =
    actionRunCallback<PlayerControlActionCallback>(actionParametersOf(PlayerActions.key to action))

/** Artwork center-cropped into a circle of [px] pixels; cached per song and size. */
private fun circularArtwork(context: Context, bytes: ByteArray?, uri: String?, px: Int): Bitmap? {
    val source = bytes?.let { "b:" + AlbumArtBitmapCache.getKey(it) } ?: uri?.let { "u:$it" } ?: return null
    val key = "np:$source:$px"
    AlbumArtBitmapCache.getBitmap(key)?.let { return it }

    return try {
        val decoded = bytes?.let { decodeSampled(it, px) }
            ?: uri?.let { decodeWidgetAlbumArtBitmap(context, it, px, px) }
            ?: return null
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val side = minOf(decoded.width, decoded.height).toFloat()
        val scale = px / side
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                (px - decoded.width * scale) / 2f,
                (px - decoded.height * scale) / 2f,
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(matrix) }
        }
        Canvas(out).drawCircle(px / 2f, px / 2f, px / 2f, paint)
        if (decoded !== out) decoded.recycle()
        AlbumArtBitmapCache.putBitmap(key, out)
        out
    } catch (e: Exception) {
        Timber.tag("NowPlayingWidget").e(e, "Could not build record artwork")
        null
    }
}

private fun decodeSampled(data: ByteArray, targetPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) {
        sample *= 2
    }
    return BitmapFactory.decodeByteArray(
        data, 0, data.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}
