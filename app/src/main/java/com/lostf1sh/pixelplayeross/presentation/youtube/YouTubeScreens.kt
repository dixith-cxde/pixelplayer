package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.youtube.YtSearchResult
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafely
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel

private val ListBottomPadding = 160.dp

/** Live YouTube search state for [query], shared by the YouTube filter and the "All" filter. */
@Immutable
class YouTubeSearchSlot(
    val query: String,
    val state: YtUiState<YtSearchResult>,
    val actions: YtSongActions,
    val retry: () -> Unit,
)

@Composable
fun rememberYouTubeSearch(
    query: String,
    playerViewModel: PlayerViewModel,
    navController: NavController,
    viewModel: YouTubeViewModel = hiltViewModel(),
): YouTubeSearchSlot {
    LaunchedEffect(query) { viewModel.onQueryChanged(query) }
    val state by viewModel.search.collectAsStateWithLifecycle()
    val songs = state.data?.songs.orEmpty()
    val actions = rememberYtSongActions(songs, "YouTube: $query", playerViewModel, viewModel, navController, playAsRadio = true)
    YtSongOptionsHost(actions, playerViewModel, viewModel)
    return YouTubeSearchSlot(query, state, actions, viewModel::retrySearch)
}

/** YouTube result rows; [showSourceHeader] adds a "From YouTube" heading when shown under local results. */
fun LazyListScope.youTubeSearchItems(slot: YouTubeSearchSlot, showSourceHeader: Boolean) {
    if (slot.query.isBlank()) return
    val result = slot.state.data
    if (showSourceHeader) {
        item(key = "yt_source_header") {
            Text(
                stringResource(R.string.youtube_from_youtube),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
            )
        }
    }
    when {
        result == null -> item(key = "yt_status") { YtInlineStatus(slot.state.loading, slot.retry) }
        result.isEmpty -> item(key = "yt_empty") {
            Text(
                stringResource(R.string.youtube_no_results),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        else -> {
            if (result.artists.isNotEmpty()) {
                item(key = "yt_artists_header") { YtSectionHeader(stringResource(R.string.library_tab_artists)) }
                item(key = "yt_artists") { YtArtistCarousel(result.artists) { slot.actions.onArtist(it.browseId) } }
            }
            if (result.songs.isNotEmpty()) {
                item(key = "yt_songs_header") { YtSectionHeader(stringResource(R.string.library_tab_songs)) }
                items(result.songs, key = { "yt_song_${it.videoId}" }) { YtSongRow(it, slot.actions) }
            }
            if (result.albums.isNotEmpty()) {
                item(key = "yt_albums_header") { YtSectionHeader(stringResource(R.string.library_tab_albums)) }
                item(key = "yt_albums") { YtAlbumCarousel(result.albums) { slot.actions.onAlbum(it.browseId) } }
            }
        }
    }
}

/** YouTube results for the Search screen's "YouTube" filter. */
@Composable
fun YouTubeSearchResults(query: String, playerViewModel: PlayerViewModel, navController: NavController) {
    val slot = rememberYouTubeSearch(query, playerViewModel, navController)
    LazyColumn(contentPadding = PaddingValues(bottom = ListBottomPadding), modifier = Modifier.fillMaxSize()) {
        youTubeSearchItems(slot, showSourceHeader = false)
    }
}

@Composable
private fun YtInlineStatus(loading: Boolean, onRetry: () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
        if (loading) {
            CircularProgressIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.youtube_load_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.youtube_retry)) }
            }
        }
    }
}

/** Home screen block: recommendations built from the user's YouTube listens only. */
@Composable
fun YouTubeHomeSection(
    playerViewModel: PlayerViewModel,
    navController: NavController,
    viewModel: YouTubeViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.loadHome() }
    val state by viewModel.home.collectAsStateWithLifecycle()
    val feed = state.data ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        if (feed.quickPicks.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                YtSectionHeader(
                    stringResource(if (feed.isColdStart) R.string.youtube_trending else R.string.youtube_quick_picks),
                    Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.loadHome(force = true) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.youtube_refresh))
                }
            }
            val quickPickActions = rememberYtSongActions(feed.quickPicks, "Quick picks", playerViewModel, viewModel, navController, playAsRadio = true)
            YtSongCarousel(feed.quickPicks, quickPickActions)
            YtSongOptionsHost(quickPickActions, playerViewModel, viewModel)
        }
        feed.shelves.forEach { shelf ->
            YtSectionHeader(shelf.title)
            val shelfActions = rememberYtSongActions(shelf.songs, shelf.title, playerViewModel, viewModel, navController, playAsRadio = true)
            YtSongCarousel(shelf.songs, shelfActions)
            YtSongOptionsHost(shelfActions, playerViewModel, viewModel)
        }
        if (feed.recent.isNotEmpty()) {
            YtSectionHeader(stringResource(R.string.youtube_recent))
            val recentActions = rememberYtSongActions(feed.recent, "Recent on YouTube", playerViewModel, viewModel, navController, playAsRadio = true)
            YtSongCarousel(feed.recent, recentActions)
            YtSongOptionsHost(recentActions, playerViewModel, viewModel)
        }
    }
}

@Composable
fun YouTubeAlbumScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: YouTubeAlbumViewModel = hiltViewModel(),
    youTubeViewModel: YouTubeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page = state.data
    YtDetailScaffold(title = page?.album?.title.orEmpty(), onBack = { navController.popBackStack() }) {
        if (page == null) {
            YtLoadingOrError(state.loading, onRetry = viewModel::reload)
            return@YtDetailScaffold
        }
        val actions = rememberYtSongActions(page.songs, page.album.title, playerViewModel, youTubeViewModel, navController)
        YtSongOptionsHost(actions, playerViewModel, youTubeViewModel)
        LazyColumn(contentPadding = PaddingValues(bottom = ListBottomPadding), modifier = Modifier.fillMaxSize()) {
            ytHeader(page.album.thumbnail, page.album.title, page.album.subtitle, circular = false, page.songs, page.album.title, actions, playerViewModel, youTubeViewModel)
            items(page.songs, key = { it.videoId }) { YtSongRow(it, actions) }
        }
    }
}

@Composable
fun YouTubePlaylistScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: YouTubePlaylistViewModel = hiltViewModel(),
    youTubeViewModel: YouTubeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page = state.data
    YtDetailScaffold(title = page?.playlist?.title.orEmpty(), onBack = { navController.popBackStack() }) {
        if (page == null) {
            YtLoadingOrError(state.loading, onRetry = viewModel::reload)
            return@YtDetailScaffold
        }
        val actions = rememberYtSongActions(page.songs, page.playlist.title, playerViewModel, youTubeViewModel, navController)
        YtSongOptionsHost(actions, playerViewModel, youTubeViewModel)
        LazyColumn(contentPadding = PaddingValues(bottom = ListBottomPadding), modifier = Modifier.fillMaxSize()) {
            ytHeader(page.playlist.thumbnail, page.playlist.title, page.playlist.subtitle, circular = false, page.songs, page.playlist.title, actions, playerViewModel, youTubeViewModel)
            items(page.songs, key = { it.videoId }) { YtSongRow(it, actions) }
        }
    }
}

@Composable
fun YouTubeArtistScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: YouTubeArtistViewModel = hiltViewModel(),
    youTubeViewModel: YouTubeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val page = state.data
    YtDetailScaffold(title = page?.artist?.name.orEmpty(), onBack = { navController.popBackStack() }) {
        if (page == null) {
            YtLoadingOrError(state.loading, onRetry = viewModel::reload)
            return@YtDetailScaffold
        }
        val actions = rememberYtSongActions(page.topSongs, page.artist.name, playerViewModel, youTubeViewModel, navController)
        // Play and Shuffle cover every song of the artist once that list has loaded.
        val headerSongs = allSongs.ifEmpty { page.topSongs }
        val headerActions = rememberYtSongActions(headerSongs, page.artist.name, playerViewModel, youTubeViewModel, navController)
        YtSongOptionsHost(actions, playerViewModel, youTubeViewModel)
        LazyColumn(contentPadding = PaddingValues(bottom = ListBottomPadding), modifier = Modifier.fillMaxSize()) {
            ytHeader(page.artist.thumbnail, page.artist.name, null, circular = true, headerSongs, page.artist.name, headerActions, playerViewModel, youTubeViewModel)
            if (page.topSongs.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        YtSectionHeader(stringResource(R.string.youtube_top_songs), Modifier.weight(1f))
                        page.songsPlaylistId?.let { playlistId ->
                            TextButton(
                                onClick = { navController.navigateSafely(Screen.YouTubePlaylist.createRoute(playlistId)) },
                                modifier = Modifier.padding(end = 8.dp),
                            ) { Text(stringResource(R.string.youtube_see_all)) }
                        }
                    }
                }
                items(page.topSongs, key = { it.videoId }) { YtSongRow(it, actions) }
            }
            if (page.albums.isNotEmpty()) {
                item { YtSectionHeader(stringResource(R.string.library_tab_albums)) }
                item { YtAlbumCarousel(page.albums) { actions.onAlbum(it.browseId) } }
            }
            if (page.similarArtists.isNotEmpty()) {
                item { YtSectionHeader(stringResource(R.string.youtube_similar_artists)) }
                item { YtArtistCarousel(page.similarArtists) { actions.onArtist(it.browseId) } }
            }
        }
    }
}

private fun LazyListScope.ytHeader(
    thumbnail: String?,
    title: String,
    subtitle: String?,
    circular: Boolean,
    songs: List<YtSong>,
    queueName: String,
    actions: YtSongActions,
    playerViewModel: PlayerViewModel,
    youTubeViewModel: YouTubeViewModel,
) = item(key = "header") {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        AsyncImage(
            model = thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(220.dp).clip(if (circular) CircleShape else RoundedCornerShape(28.dp)),
        )
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val first = songs.firstOrNull()
        // Play the list, shuffle it, or start a YouTube Music radio from its first song.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
            val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            Button(
                onClick = { first?.let(actions.onPlay) },
                enabled = first != null,
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.youtube_play), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
            FilledTonalButton(
                onClick = {
                    youTubeViewModel.rememberSongs(songs)
                    playerViewModel.playSongsShuffled(songs.map { it.toSong() }, queueName, startAtZero = true)
                },
                enabled = first != null,
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.youtube_shuffle), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
            FilledTonalButton(
                onClick = { first?.let(actions.onRadio) },
                enabled = first != null,
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.youtube_radio), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YtDetailScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) }
                },
            )
        },
    ) { padding -> Box(Modifier.padding(top = padding.calculateTopPadding())) { content() } }
}

@Composable
private fun YtLoadingOrError(loading: Boolean, onRetry: () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        if (loading) {
            CircularProgressIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.youtube_load_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.youtube_retry)) }
            }
        }
    }
}
