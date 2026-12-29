package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.components.SmartImage
import com.lostf1sh.pixelplayeross.presentation.motion.stageOutline

private val ButtonRadius = 44.dp
private val ButtonDrop = 22.dp
private val ButtonMargin = 16.dp

/**
 * The top of a song's sheet, in the style of [CollectionHeroPage]: the cover edge to edge, bitten
 * around the play button, with the title and [pills] under it.
 */
@Composable
fun SongHeroHeader(
    title: String,
    artist: String,
    meta: String?,
    artwork: Any?,
    artHeight: Dp,
    onPlay: () -> Unit,
    onArtistClick: () -> Unit,
    modifier: Modifier = Modifier,
    artActions: @Composable RowScope.() -> Unit = {},
    pills: @Composable RowScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(artHeight)) {
            val outline = remember { Path() }
            val screenWidth = LocalWindowInfo.current.containerSize.width
            val coverSize = remember(screenWidth) { Size(screenWidth, screenWidth) }
            SmartImage(
                model = artwork,
                contentDescription = stringResource(R.string.widget_album_art),
                contentScale = ContentScale.Crop,
                targetSize = coverSize,
                trimBars = true,
                modifier = Modifier.fillMaxSize().drawWithContent {
                    val radius = ButtonRadius.toPx()
                    val fromEnd = radius + ButtonMargin.toPx()
                    val button = Offset(
                        x = if (layoutDirection == LayoutDirection.Rtl) fromEnd else size.width - fromEnd,
                        y = size.height + ButtonDrop.toPx() - radius,
                    )
                    stageOutline(Rect(Offset.Zero, size), 32.dp.toPx(), button, radius + 9.dp.toPx(), outline)
                    clipPath(outline) {
                        this@drawWithContent.drawContent()
                        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent), endY = 88.dp.toPx()))
                    }
                },
            )
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(width = 36.dp, height = 4.dp),
            ) {}
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                content = artActions,
            )
            HeroMainButton(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.cd_play_song_action),
                onClick = onPlay,
                size = ButtonRadius * 2,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = ButtonMargin).offset(y = ButtonDrop),
            )
        }
        HeroWords(
            title = title,
            supporting = artist,
            meta = meta,
            onSupportingClick = onArtistClick,
            titleMaxLines = 2,
            pills = pills,
        )
    }
}
