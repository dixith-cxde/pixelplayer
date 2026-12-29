package com.lostf1sh.pixelplayeross.presentation.screens.search.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Artist
import com.lostf1sh.pixelplayeross.data.model.Playlist
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.presentation.components.HomeSongCard
import com.lostf1sh.pixelplayeross.presentation.components.PlaylistCover
import com.lostf1sh.pixelplayeross.presentation.components.PressBounceGroup
import com.lostf1sh.pixelplayeross.presentation.components.SmartImage
import com.lostf1sh.pixelplayeross.presentation.components.SmartImageListTargetSize
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroCoverFlightBus
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroCoverOrigin
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroCoverSource
import com.lostf1sh.pixelplayeross.ui.theme.ShapeCache
import com.lostf1sh.pixelplayeross.utils.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/** The heading of a section of search results, from the library or from YouTube. */
@Composable
fun SearchResultSectionHeader(title: String, isFirst: Boolean = false) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier
            .fillMaxWidth()
            // Between sections the heading keeps more distance from the section above it.
            .padding(start = 4.dp, end = 4.dp, top = if (isFirst) 8.dp else 16.dp, bottom = 8.dp)
    )
}

/** One album of a [SearchAlbumCarousel], from the library or from YouTube. */
class SearchAlbumCard(
    val key: String,
    val title: String,
    val subtitle: String,
    val artwork: String?,
    val onOpen: () -> Unit,
    /** Null while albums are being selected. */
    val onPlay: (() -> Unit)?,
    val onLongPress: (() -> Unit)? = null,
    val isSelected: Boolean = false,
    val selectionIndex: Int? = null,
)

/** Albums side by side, scrolling sideways, as the same cards as the home screen's rows. */
@Composable
fun SearchAlbumCarousel(albums: List<SearchAlbumCard>, modifier: Modifier = Modifier) {
    PressBounceGroup {
        LazyRow(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums, key = { it.key }) { album ->
                val art = remember { arrayOf(Rect.Zero) }
                val corner = with(LocalDensity.current) { 12.dp.toPx() }
                HomeSongCard(
                    title = album.title,
                    subtitle = album.subtitle,
                    artModel = album.artwork,
                    onArtPlaced = { art[0] = it },
                    onClick = {
                        if (album.onPlay != null) {
                            HeroCoverFlightBus.state.start(HeroCoverOrigin(album.key, album.artwork, art[0], corner, album.title))
                        }
                        album.onOpen()
                    },
                    onLongClick = album.onLongPress,
                    isCurrent = album.isSelected,
                ) {
                    if (album.isSelected) {
                        SearchSelectionBadge(album.selectionIndex, Modifier.align(Alignment.TopEnd))
                    }
                    if (album.onPlay != null) FilledIconButton(
                        onClick = album.onPlay,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(36.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_album), modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultArtistItem(
    artist: Artist,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    subtitle: String = formatSongCount(artist.songCount),
    /** The page [onOpenClick] opens, so the artist's picture can fly there. */
    flightKey: String? = null
) {
    val picture = remember { HeroCoverSource() }
    val itemShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentTL = 60
        )
    }

    Card(
        onClick = {
            if (flightKey != null) picture.start(flightKey, artist.effectiveImageUrl?.takeIf { it.isNotBlank() }, artist.name)
            onOpenClick()
        },
        shape = itemShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!artist.effectiveImageUrl.isNullOrBlank()) {
                SmartImage(
                    model = artist.effectiveImageUrl,
                    contentDescription = stringResource(R.string.cd_artist_format, artist.name),
                    targetSize = SmartImageListTargetSize,
                    modifier = Modifier
                        .size(56.dp)
                        .onGloballyPositioned { picture.placed(it.boundsInWindow()) }
                        .clip(ShapeCache.expressiveAvatar)
                )
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.rounded_artist_24),
                    contentDescription = stringResource(R.string.cd_artist_icon),
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.tertiaryContainer, ShapeCache.expressiveAvatar)
                        .padding(12.dp),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onPlayClick,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f),
                    contentColor = MaterialTheme.colorScheme.onTertiary
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_artist), modifier = Modifier.size(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultPlaylistItem(
    playlist: Playlist,
    playlistSongs: ImmutableList<Song>,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {}
) {
    val itemShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentTL = 60
        )
    }

    val selectionScale by animateSelectionScale(isSelected)
    val selectionBorderWidth by animateSelectionBorderWidth(isSelected)

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .searchResultSelection(
                shape = itemShape,
                scale = selectionScale,
                borderWidth = selectionBorderWidth,
                borderColor = MaterialTheme.colorScheme.primary,
                isSelected = isSelected,
                isSelectionMode = isSelectionMode,
                onClick = onOpenClick,
                onLongPress = onLongPress,
                onSelectionToggle = onSelectionToggle
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistCover(
                    playlist = playlist,
                    playlistSongs = playlistSongs,
                    size = 56.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatSongCount(playlist.songIds.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_playlist), modifier = Modifier.size(24.dp))
                }
            }
            if (isSelectionMode && isSelected) {
                SearchSelectionBadge(
                    selectionIndex = selectionIndex,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}

@Composable
private fun animateSelectionScale(isSelected: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (isSelected) 0.98f else 1f,
    animationSpec = tween(durationMillis = 200),
    label = "searchSelectionScale"
)

@Composable
private fun animateSelectionBorderWidth(isSelected: Boolean): State<Dp> = animateDpAsState(
    targetValue = if (isSelected) 2.dp else 0.dp,
    animationSpec = tween(durationMillis = 200),
    label = "searchSelectionBorder"
)

private fun Modifier.searchResultSelection(
    shape: Shape,
    scale: Float,
    borderWidth: Dp,
    borderColor: Color,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onSelectionToggle: () -> Unit
): Modifier = this
    .scale(scale)
    .then(if (isSelected) Modifier.border(borderWidth, borderColor, shape) else Modifier)
    .clip(shape)
    .combinedClickable(
        onClick = if (isSelectionMode) onSelectionToggle else onClick,
        onLongClick = onLongPress
    )

@Composable
private fun SearchSelectionBadge(
    selectionIndex: Int?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(8.dp)
            .size(24.dp)
            .background(
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = selectionIndex?.toString() ?: "✓",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}
