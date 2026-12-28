package com.lostf1sh.pixelplayeross.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import kotlinx.collections.immutable.ImmutableList

private const val HomeRecentlyAddedLimit = 20
private val HomeRecentlyAddedCardWidth = 136.dp
private val HomeRecentlyAddedArtTargetSize = Size(320, 320)

@Composable
fun RecentlyAddedSection(
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayAllClick: () -> Unit,
    currentSongId: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    modifier: Modifier = Modifier
) {
    val visibleSongs = remember(songs) { songs.take(HomeRecentlyAddedLimit) }
    if (visibleSongs.isEmpty()) return

    val listState = rememberLazyListState()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.padding(start = 6.dp),
                text = stringResource(R.string.home_recently_added_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            FilledIconButton(
                modifier = Modifier
                    .height(40.dp)
                    .width(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                onClick = onPlayAllClick
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.home_recently_added_play_cd),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        PressBounceGroup {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = visibleSongs,
                    key = { it.id },
                    contentType = { "recently_added_card" }
                ) { song ->
                    HomeSongCard(
                        title = song.title,
                        subtitle = song.displayArtist,
                        artModel = song.albumArtUriString,
                        isCurrent = currentSongId == song.id,
                        onClick = { onSongClick(song) },
                        onLongClick = { onSongLongClick(song) }
                    )
                }
            }
        }
    }
}

/**
 * The home screen's one card style: artwork inset in a tonal card, title and subtitle under it
 * inside the card's padding. Every card row on the home screen uses it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeSongCard(
    title: String,
    subtitle: String?,
    artModel: Any?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    circularArt: Boolean = false,
    /** Told where the artwork is in the window, for a page that flies it from there. */
    onArtPlaced: ((Rect) -> Unit)? = null,
    /** Drawn over the artwork, such as a play button. */
    artOverlay: @Composable BoxScope.() -> Unit = {},
) {
    val isCurrentSong = isCurrent
    val cardShape = RoundedCornerShape(18.dp)
    val containerColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val titleColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val artistColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (isCurrentSong) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    val interaction = remember { MutableInteractionSource() }
    Card(
        modifier = Modifier
            .width(HomeRecentlyAddedCardWidth)
            .pressBounce(interaction, PRESS_GROW_CARD)
            .clip(cardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box {
                SmartImage(
                    model = artModel,
                    contentDescription = stringResource(R.string.cd_album_art_for_title, title),
                    targetSize = HomeRecentlyAddedArtTargetSize,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(HomeRecentlyAddedCardWidth - 16.dp)
                        .then(if (onArtPlaced == null) Modifier else Modifier.onGloballyPositioned { onArtPlaced(it.boundsInWindow()) })
                        .clip(if (circularArt) CircleShape else RoundedCornerShape(12.dp))
                )
                artOverlay()
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            // Kept even when empty, so cards in a row stay the same height.
            Text(
                text = subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = artistColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
