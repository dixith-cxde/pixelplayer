package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material.icons.rounded.Search
import com.lostf1sh.pixelplayeross.presentation.components.PressBounceGroup
import com.lostf1sh.pixelplayeross.presentation.components.pressBounce
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.lostf1sh.pixelplayeross.presentation.screens.LibraryPlaybackAwareSongItem
import com.lostf1sh.pixelplayeross.presentation.utils.getSegmentedItemShape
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroCoverSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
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
    /**
     * Tapping a song starts its radio, as YouTube Music does for search results and
     * recommendations. Off for albums and artist pages, which play their own list.
     */
    playAsRadio: Boolean = false,
    /**
     * Tapping a song plays the whole list from there and then round from its start, so every
     * song of a short list plays before autoplay takes over.
     */
    playAround: Boolean = false,
): YtSongActions = remember(songs, queueName, playAsRadio, playAround) {
    YtSongActions(
        onPlay = {
            if (playAsRadio) {
                youTubeViewModel.rememberSongs(listOf(it))
                playerViewModel.startYouTubeRadio(it.toSong())
            } else {
                youTubeViewModel.rememberSongs(songs)
                val start = songs.indexOfFirst { song -> song.videoId == it.videoId }.coerceAtLeast(0)
                val queue = if (playAround) songs.drop(start) + songs.take(start) else songs
                playerViewModel.playYouTube(queue, it, queueName)
            }
        },
        onRadio = { seed ->
            youTubeViewModel.rememberSongs(listOf(seed))
            playerViewModel.startYouTubeRadio(seed.toSong())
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
        // Start radio is built into the sheet for every YouTube song.
        removeFromListTrigger = {},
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
        modifier = modifier.padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    )
}

/** A YouTube song as the library shows its songs: one card of a group of [count]. */
@Composable
fun YtSongRow(
    song: YtSong,
    actions: YtSongActions,
    playerViewModel: PlayerViewModel,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
) {
    LibraryPlaybackAwareSongItem(
        song = remember(song) { song.toSong() },
        playerViewModel = playerViewModel,
        modifier = modifier.padding(bottom = if (index == count - 1) 0.dp else 4.dp),
        customShape = getSegmentedItemShape(index, count),
        onLongPress = { actions.onMore(song) },
        onMoreOptionsClick = { actions.onMore(song) },
        onClick = { actions.onPlay(song) },
    )
}

@Composable
fun YtSongCarousel(songs: List<YtSong>, actions: YtSongActions) {
    PressBounceGroup {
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
}

@Composable
fun YtAlbumCarousel(albums: List<YtAlbum>, onClick: (YtAlbum) -> Unit) {
    PressBounceGroup {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums, key = { it.browseId }) { album ->
                YtCard(album.title, album.subtitle, album.thumbnail, flightKey = album.browseId, onClick = { onClick(album) })
            }
        }
    }
}

@Composable
fun YtArtistCarousel(artists: List<YtArtist>, onClick: (YtArtist) -> Unit) {
    PressBounceGroup {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(artists, key = { it.browseId }) { artist ->
                YtCard(artist.name, null, artist.thumbnail, circular = true, flightKey = artist.browseId, onClick = { onClick(artist) })
            }
        }
    }
}

/** Same card as the home screen's Recently added row, so every home row looks alike. */
@Composable
private fun YtCard(
    title: String,
    subtitle: String?,
    thumbnail: String?,
    circular: Boolean = false,
    /** The page [onClick] opens, so the picture can fly there. */
    flightKey: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val picture = remember { HeroCoverSource() }
    val corner = with(LocalDensity.current) { 12.dp.toPx() }
    com.lostf1sh.pixelplayeross.presentation.components.HomeSongCard(
        title = title,
        subtitle = subtitle,
        artModel = thumbnail,
        onArtPlaced = if (flightKey == null) null else picture::placed,
        onClick = {
            if (flightKey != null) {
                if (circular) picture.start(flightKey, thumbnail, title) else picture.start(flightKey, thumbnail, title, corner)
            }
            onClick()
        },
        onLongClick = onLongClick,
        circularArt = circular,
    )
}

/**
 * Saved searches as a chip row. With an empty query it shows the latest ones; while typing it shows
 * past searches that contain the text, then YouTube Music's suggestions. Tap fills the search, the
 * x removes a past one from history.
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
        if (q.isEmpty()) all.take(10) else all.filter { it != q && it.contains(q) }.take(3)
    }
    val suggested by viewModel.suggestions.collectAsState()
    val suggestions = remember(suggested, shown, q) {
        if (q.isEmpty()) emptyList() else suggested.filter { it.lowercase() != q && it.lowercase() !in shown }
    }
    if (shown.isEmpty() && suggestions.isEmpty()) return
    // The search is complete, so the keyboard makes way for its results.
    val keyboard = LocalSoftwareKeyboardController.current
    val pick: (String) -> Unit = { keyboard?.hide(); onPick(it) }
    PressBounceGroup {
        LazyRow(
            modifier = modifier,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
        ) {
            items(shown.size, key = { shown[it] }) { i ->
                val entry = shown[i]
                val interaction = remember { MutableInteractionSource() }
                androidx.compose.material3.InputChip(
                    selected = false,
                    onClick = { pick(entry) },
                    interactionSource = interaction,
                    modifier = Modifier.pressBounce(interaction),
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
            items(suggestions, key = { "suggestion_$it" }) { entry ->
                val interaction = remember { MutableInteractionSource() }
                androidx.compose.material3.InputChip(
                    selected = false,
                    onClick = { pick(entry) },
                    interactionSource = interaction,
                    modifier = Modifier.pressBounce(interaction),
                    label = { Text(entry, maxLines = 1) },
                    leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                )
            }
        }
    }
}
