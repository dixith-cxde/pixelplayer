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
import androidx.compose.ui.unit.DpSize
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
 * artwork, with a big play/pause button on its lower-left edge and a like
 * button on its upper-right edge.
 *
 * - Every size that isn't clearly wide (2x2, 3x3, and tall cells too) shows
 *   only the record, with no background, the artwork filling the cell edge to
 *   edge. The buttons may get clipped at the cell's edge; that's fine.
 * - Wide sizes add title, artist and skip buttons beside it on a pill card.
 *
 * Shapes come from oval/rounded drawables and a pre-cropped circular bitmap,
 * not from cornerRadius, so they stay round on Android 11 too.
 *
 * Sizing is [SizeMode.Responsive]: Glance builds one layout per size below and
 * Android itself picks the largest one that fits the widget. With Exact the
 * app only redraws when the launcher reports a resize, and many launchers
 * don't, so the record stayed at its first size.
 *
 * MusicService writes [PlayerInfo] into the widget state on every song,
 * play/pause, like and artwork change, so the widget follows playback on its own.
 */
class PixelPlayerGlanceWidget : GlanceAppWidget() {

    // At most 16 sizes (RemoteViews limit).
    override val sizeMode = SizeMode.Responsive(
        setOf(
            // Record only, 2x2 and up (also picked for tall cells).
            DpSize(100.dp, 100.dp),
            DpSize(115.dp, 115.dp),
            DpSize(130.dp, 130.dp),
            DpSize(145.dp, 145.dp),
            DpSize(160.dp, 160.dp),
            DpSize(175.dp, 175.dp),
            DpSize(190.dp, 190.dp),
            DpSize(210.dp, 210.dp),
            DpSize(230.dp, 230.dp),
            DpSize(255.dp, 255.dp),
            DpSize(280.dp, 280.dp),
            DpSize(310.dp, 310.dp),
            // Wide pill with text and skip buttons.
            DpSize(250.dp, 110.dp),
            DpSize(320.dp, 110.dp),
            DpSize(300.dp, 150.dp),
            DpSize(380.dp, 170.dp),
        )
    )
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
private const val ART_PX = 420

@Composable
private fun NowPlaying(info: PlayerInfo) {
    val size = LocalSize.current
    if (size.width >= size.height * 1.6f) {
        WideLayout(info)
    } else {
        FullRecord(info)
    }
}

/**
 * The record alone, no background. The artwork is drawn at fillMaxSize with Fit,
 * so it reaches the real cell edge even when the cell is a bit bigger than the
 * size bucket Android picked; the buttons sit on a square of the bucket's size.
 */
@Composable
private fun FullRecord(info: PlayerInfo) {
    val size = LocalSize.current
    val side = min(size.width, size.height)
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(openApp()),
        contentAlignment = Alignment.Center,
    ) {
        RecordArt(info = info, modifier = GlanceModifier.fillMaxSize(), placeholderSide = side)
        Box(modifier = GlanceModifier.size(side)) {
            RecordButtons(info = info, side = side)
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
        Record(info = info, side = diameter)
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
 * The record in a square box of [side] (used by the wide layout): circular
 * artwork filling the box, a rounded-square play button (0.365) in the
 * lower-left corner and a round like button (0.29) in the upper-right corner,
 * both overlapping the artwork's edge. The play button turns into a circle
 * while playing, like the player screen's button.
 */
@Composable
private fun Record(info: PlayerInfo, side: Dp) {
    if (side <= 0.dp) return
    Box(modifier = GlanceModifier.size(side)) {
        Box(modifier = GlanceModifier.fillMaxSize().clickable(openApp())) {
            RecordArt(info = info, modifier = GlanceModifier.fillMaxSize(), placeholderSide = side)
        }
        RecordButtons(info = info, side = side)
    }
}

@Composable
private fun RecordButtons(info: PlayerInfo, side: Dp) {
    if (side <= 0.dp) return
    val context = LocalContext.current
    val playSize = side * 0.365f
    val likeSize = side * 0.29f

    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        ShapeButton(
            size = playSize,
            shape = if (info.isPlaying) R.drawable.widget_np_circle else R.drawable.widget_np_squircle,
            background = GlanceTheme.colors.primaryContainer,
            iconTint = GlanceTheme.colors.onPrimaryContainer,
            iconScale = 0.42f,
            icon = if (info.isPlaying) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24,
            description = context.getString(if (info.isPlaying) R.string.cd_pause else R.string.cd_play),
            action = playerAction(PlayerActions.PLAY_PAUSE),
        )
    }

    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
        ShapeButton(
            size = likeSize,
            shape = R.drawable.widget_np_circle,
            background = GlanceTheme.colors.tertiaryContainer,
            iconTint = GlanceTheme.colors.onTertiaryContainer,
            iconScale = 0.46f,
            icon = if (info.isFavorite) R.drawable.round_favorite_24 else R.drawable.round_favorite_border_24,
            description = context.getString(if (info.isFavorite) R.string.widget_unlike else R.string.widget_like),
            action = playerAction(PlayerActions.FAVORITE),
        )
    }
}

@Composable
private fun ShapeButton(
    size: Dp,
    shape: Int,
    background: ColorProvider,
    iconTint: ColorProvider,
    iconScale: Float,
    icon: Int,
    description: String,
    action: Action,
) {
    Box(
        modifier = GlanceModifier
            .size(size)
            .background(
                imageProvider = ImageProvider(shape),
                colorFilter = ColorFilter.tint(background),
            )
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size(size * iconScale),
            colorFilter = ColorFilter.tint(iconTint),
        )
    }
}

@Composable
private fun RecordArt(info: PlayerInfo, modifier: GlanceModifier, placeholderSide: Dp) {
    val context = LocalContext.current
    // One fixed size for every layout and widget size: the responsive variants
    // then share one cached Bitmap instead of carrying one each.
    val px = ART_PX
    val art = remember(info.albumArtBitmapData, info.albumArtUri, px) {
        circularArtwork(context, info.albumArtBitmapData, info.albumArtUri, px)
    }
    if (art != null) {
        Image(
            provider = ImageProvider(art),
            contentDescription = context.getString(R.string.widget_album_art),
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(
            modifier = GlanceModifier
                .size(placeholderSide)
                .background(
                    imageProvider = ImageProvider(R.drawable.widget_np_circle),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_music_placeholder),
                contentDescription = context.getString(R.string.widget_album_art_placeholder),
                modifier = GlanceModifier.size(placeholderSide * 0.42f),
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
) = ShapeButton(
    size = diameter,
    shape = R.drawable.widget_np_circle,
    background = background,
    iconTint = iconTint,
    iconScale = 0.5f,
    icon = icon,
    description = description,
    action = action,
)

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
