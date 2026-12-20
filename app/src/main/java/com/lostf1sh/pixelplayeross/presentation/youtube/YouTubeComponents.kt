package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel
import com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.SongInfoBottomSheet
import com.lostf1sh.pixelplayeross.data.model.Song
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.ImmutableList
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.youtube.YtAlbum
import com.lostf1sh.pixelplayeross.data.youtube.YtArtist
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafely
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel

/** Plays [songs] starting at [start] through the app's normal queue. */
fun PlayerViewModel.playYouTube(songs: List<YtSong>, start: YtSong, queueName: String) {
    val mapped = songs.map { it.toSong() }
    val startSong = mapped.firstOrNull { it.id == start.toSong().id } ?: return
    playSongs(songsToPlay = mapped, startSong = startSong, queueName = queueName)
}

/** Song actions shared by every YouTube list: play, start radio, open album or artist. */
class YtSongActions(
    val onPlay: (YtSong) -> Unit,
    val onRadio: (YtSong) -> Unit,
    val onAlbum: (String) -> Unit,
    val onArtist: (String) -> Unit,
    /** The song whose options sheet is open; shown by [YtSongOptionsHost]. */
    val selected: MutableState<YtSong?>,
) {
    fun onMore(song: YtSong) {
        selected.value = song
    }
}

@Composable
fun rememberYtSongActions(
    songs: List<YtSong>,
    queueName: String,
    playerViewModel: PlayerViewModel,
    youTubeViewModel: YouTubeViewModel,
    navController: NavController,
): YtSongActions = remember(songs, queueName) {
    YtSongActions(
        onPlay = {
            youTubeViewModel.rememberSongs(songs)
            playerViewModel.playYouTube(songs, it, queueName)
        },
        onRadio = { seed ->
            youTubeViewModel.startRadio(seed) { radio ->
                youTubeViewModel.rememberSongs(radio)
                playerViewModel.playYouTube(radio, seed, "Radio: ${seed.title}")
            }
        },
        onAlbum = { navController.navigateSafely(Screen.YouTubeAlbum.createRoute(it)) },
        onArtist = { navController.navigateSafely(Screen.YouTubeArtist.createRoute(it)) },
        selected = mutableStateOf(null),
    )
}

/**
 * The app's regular song options sheet for a YouTube song: play, play next, add to queue, add to
 * playlist, like, share link, album and artist pages, plus Start radio. File-only actions are hidden.
 */
@Composable
fun YtSongOptionsHost(
    actions: YtSongActions,
    playerViewModel: PlayerViewModel,
    youTubeViewModel: YouTubeViewModel,
) {
    val yt = actions.selected.value ?: return
    // Remembered as soon as the sheet opens, so queue, playlists and likes can resolve it later.
    LaunchedEffect(yt.videoId) { youTubeViewModel.rememberSongs(listOf(yt)) }
    val song = remember(yt) { yt.toSong() }
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    var playlistSongs by remember { mutableStateOf<ImmutableList<Song>?>(null) }
    val dismiss = { actions.selected.value = null }
    val albumId = yt.album?.id?.takeIf { it.isNotBlank() }
    val artistId = yt.artists.firstOrNull { it.id.isNotBlank() }?.id

    SongInfoBottomSheet(
        song = song,
        isFavorite = song.id in favoriteIds,
        onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(song) },
        onDismiss = dismiss,
        onPlaySong = { actions.onPlay(yt); dismiss() },
        onAddToQueue = { playerViewModel.addSongToQueue(song); dismiss() },
        onAddNextToQueue = { playerViewModel.addSongNextToQueue(song); dismiss() },
        onAddToPlayList = { playlistSongs = persistentListOf(song) },
        onDeleteFromDevice = { _, _, onResult -> onResult(false) },
        onNavigateToAlbum = { albumId?.let(actions.onAlbum); dismiss() },
        onNavigateToArtist = { artistId?.let(actions.onArtist); dismiss() },
        onNavigateToGenre = {},
        onEditSong = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
        removeFromListTrigger = {},
        extraActions = {
            item {
                FilledTonalButton(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp),
                    shape = CircleShape,
                    onClick = { actions.onRadio(yt); dismiss() },
                ) {
                    Icon(Icons.Rounded.Radio, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.youtube_start_radio))
                }
            }
        },
    )

    playlistSongs?.let { songs ->
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = songs,
            onDismiss = { playlistSongs = null },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel,
        )
    }
}

@Composable
fun YtSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun YtSongRow(song: YtSong, actions: YtSongActions, isCurrent: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = { actions.onPlay(song) }, onLongClick = { actions.onMore(song) })
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        AsyncImage(
            model = song.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(song.artistText.ifBlank { null }, song.album?.name).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { actions.onMore(song) }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.youtube_more_options))
        }
    }
}

@Composable
fun YtSongCarousel(songs: List<YtSong>, actions: YtSongActions) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(songs, key = { it.videoId }) { song ->
            YtCard(
                title = song.title,
                subtitle = song.artistText,
                thumbnail = song.thumbnail,
                onClick = { actions.onPlay(song) },
                onLongClick = { actions.onMore(song) },
            )
        }
    }
}

@Composable
fun YtAlbumCarousel(albums: List<YtAlbum>, onClick: (YtAlbum) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums, key = { it.browseId }) { album ->
            YtCard(album.title, album.subtitle, album.thumbnail, onClick = { onClick(album) })
        }
    }
}

@Composable
fun YtArtistCarousel(artists: List<YtArtist>, onClick: (YtArtist) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(artists, key = { it.browseId }) { artist ->
            YtCard(artist.name, null, artist.thumbnail, circular = true, onClick = { onClick(artist) })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun YtCard(
    title: String,
    subtitle: String?,
    thumbnail: String?,
    circular: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier.width(144.dp).clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(144.dp).clip(if (circular) CircleShape else RoundedCornerShape(20.dp)),
        )
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


/**
 * Saved searches as a chip row. With an empty query it shows the latest ones; while typing it shows
 * past searches that contain the text. Tap fills the search, the x removes it from history.
 */
@androidx.compose.runtime.Composable
fun YtRecentSearches(
    query: String,
    onPick: (String) -> Unit,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    viewModel: YouTubeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
) {
    val all by viewModel.recentSearches.collectAsState()
    val q = query.trim().lowercase()
    val shown = androidx.compose.runtime.remember(all, q) {
        if (q.isEmpty()) all.take(10) else all.filter { it != q && it.contains(q) }.take(6)
    }
    if (shown.isEmpty()) return
    LazyRow(
        modifier = modifier,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
    ) {
        items(shown.size, key = { shown[it] }) { i ->
            val entry = shown[i]
            androidx.compose.material3.InputChip(
                selected = false,
                onClick = { onPick(entry) },
                label = { Text(entry, maxLines = 1) },
                leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.History, contentDescription = null, modifier = androidx.compose.ui.Modifier.size(18.dp)) },
                trailingIcon = {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.Close,
                        contentDescription = "Remove from history",
                        modifier = androidx.compose.ui.Modifier.size(18.dp).clickable { viewModel.removeSearch(entry) },
                    )
                },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
            )
        }
    }
}


/**
 * YouTube playlists for the Daily Mix screen, made from the personalised home feed (quick picks
 * and each shelf). Tapping one plays the whole list.
 */
@Composable
fun YtMixPlaylists(
    playerViewModel: PlayerViewModel,
    viewModel: YouTubeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
) {
    val home by viewModel.home.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { if (home.data == null) viewModel.loadHome() }
    val feed = home.data ?: return
    val playlists = androidx.compose.runtime.remember(feed) {
        buildList {
            if (feed.quickPicks.isNotEmpty()) add("Quick picks" to feed.quickPicks)
            feed.shelves.filter { it.songs.size >= 3 }.forEach { add(it.title to it.songs) }
        }
    }
    if (playlists.isEmpty()) return
    Column {
        YtSectionHeader("Playlists from YouTube")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(playlists, key = { it.first }) { (title, songs) ->
                YtCard(
                    title = title,
                    subtitle = "${songs.size} songs",
                    thumbnail = songs.first().thumbnail,
                    onClick = {
                        viewModel.rememberSongs(songs)
                        playerViewModel.playYouTube(songs, songs.first(), title)
                    },
                )
            }
        }
    }
}
