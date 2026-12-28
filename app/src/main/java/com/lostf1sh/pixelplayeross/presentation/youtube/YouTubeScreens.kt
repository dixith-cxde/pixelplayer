package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Artist
import com.lostf1sh.pixelplayeross.data.model.SearchFilterType
import com.lostf1sh.pixelplayeross.data.youtube.YtAlbum
import com.lostf1sh.pixelplayeross.data.youtube.YtArtist
import com.lostf1sh.pixelplayeross.data.youtube.YtSearchPage
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import com.lostf1sh.pixelplayeross.presentation.components.PRESS_GROW_CARD
import com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.PressBounceGroup
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionHeroPage
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionSummaryRow
import com.lostf1sh.pixelplayeross.presentation.components.hero.FavoriteAllPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroCoverFlightBus
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroGlassButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroMenuButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.collectionQueueItems
import com.lostf1sh.pixelplayeross.presentation.components.hero.shareText
import com.lostf1sh.pixelplayeross.presentation.components.pressBounce
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafely
import com.lostf1sh.pixelplayeross.presentation.screens.search.components.SearchAlbumCard
import com.lostf1sh.pixelplayeross.presentation.screens.search.components.SearchAlbumCarousel
import com.lostf1sh.pixelplayeross.presentation.screens.search.components.SearchResultArtistItem
import com.lostf1sh.pixelplayeross.presentation.screens.search.components.SearchResultSectionHeader
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel
import com.lostf1sh.pixelplayeross.ui.theme.LocalPixelPlayerDarkTheme
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.flowOf

private val ListBottomPadding = 160.dp

/** How many artists "All" lists; the Artists filter lists every one. */
private const val ALL_ARTISTS = 3

/** The search filters that include YouTube results. */
val SearchFilterType.searchesYouTube: Boolean
    get() = this != SearchFilterType.PLAYLISTS && this != SearchFilterType.LYRICS

/** Live YouTube search state for [query], shared by every filter that searches YouTube. */
@Immutable
class YouTubeSearchSlot(
    /** YouTube has answered [query], or failed to. */
    val settled: Boolean,
    val state: YtUiState<YtSearchPage>,
    val playerViewModel: PlayerViewModel,
    val actions: YtSongActions,
    val onPlayArtist: (YtArtist) -> Unit,
    val onPlayAlbum: (YtAlbum) -> Unit,
    val retry: () -> Unit,
) {
    /** The artists "All" adds under the [local] ones: those not in the library already. */
    fun artistsBeside(local: List<String>): List<YtArtist> {
        val artists = state.data?.artists.orEmpty()
        val names = local.mapTo(HashSet()) { it.trim().lowercase() }
        val online = artists.filterNot { it.name.trim().lowercase() in names }
        // The best match always shows, however many library artists also match.
        val atLeast = if (online.isNotEmpty() && online.first() == artists.first()) 1 else 0
        return online.take((ALL_ARTISTS - local.size).coerceAtLeast(atLeast))
    }
}

@Composable
fun rememberYouTubeSearch(
    query: String,
    playerViewModel: PlayerViewModel,
    navController: NavController,
    viewModel: YouTubeViewModel = hiltViewModel(),
): YouTubeSearchSlot {
    LaunchedEffect(query) { viewModel.onQueryChanged(query) }
    val state by viewModel.search.collectAsStateWithLifecycle()
    val settledQuery by viewModel.settledQuery.collectAsStateWithLifecycle()
    // A tapped result plays as a radio, so the actions don't need the lists themselves.
    val actions = rememberYtSongActions(emptyList(), "YouTube: $query", playerViewModel, viewModel, navController, playAsRadio = true)
    YtSongOptionsHost(actions, playerViewModel, viewModel)
    val loadFailed = stringResource(R.string.youtube_load_failed)
    fun play(name: String): (List<YtSong>) -> Unit {
        val requestId = playerViewModel.playRequestId
        return { songs ->
            when {
                // The user played something else while these songs were loading.
                playerViewModel.playRequestId != requestId -> Unit
                songs.isEmpty() -> playerViewModel.sendToast(loadFailed)
                else -> playerViewModel.playYouTube(songs, songs.first(), name)
            }
        }
    }
    return YouTubeSearchSlot(
        settled = settledQuery == query.trim(),
        state = state,
        playerViewModel = playerViewModel,
        actions = actions,
        onPlayArtist = { viewModel.loadArtistSongs(it.browseId, play(it.name)) },
        onPlayAlbum = { viewModel.loadAlbumSongs(it.browseId, play(it.title)) },
        retry = viewModel::retrySearch,
    )
}

/** YouTube artists, as the same rows as the library's. */
fun LazyListScope.youTubeArtistRows(artists: List<YtArtist>, slot: YouTubeSearchSlot) {
    items(artists, key = { "yt_artist_${it.browseId}" }, contentType = { "search_artist" }) { artist ->
        Box(Modifier.padding(bottom = 12.dp)) {
            SearchResultArtistItem(
                artist = remember(artist) { Artist(id = -1L, name = artist.name, songCount = 0, imageUrl = artist.thumbnail) },
                subtitle = stringResource(R.string.youtube_source_name),
                onOpenClick = { slot.actions.onArtist(artist.browseId) },
                onPlayClick = { slot.onPlayArtist(artist) },
            )
        }
    }
}

private fun LazyListScope.youTubeAlbums(albums: List<YtAlbum>, slot: YouTubeSearchSlot, query: String) {
    item(key = "yt_albums_$query", contentType = "search_albums") {
        SearchAlbumCarousel(
            albums = remember(albums, slot) {
                albums.map { album ->
                    SearchAlbumCard(
                        key = album.browseId,
                        title = album.title,
                        subtitle = album.subtitle,
                        artwork = album.thumbnail,
                        onOpen = { slot.actions.onAlbum(album.browseId) },
                        onPlay = { slot.onPlayAlbum(album) },
                    )
                }
            },
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

private fun LazyListScope.youTubeSongRows(key: String, found: List<YtSong>, slot: YouTubeSearchSlot) {
    val songs = found.distinctBy { it.videoId }
    itemsIndexed(songs, key = { _, song -> "${key}_${song.videoId}" }, contentType = { _, _ -> "yt_song" }) { index, song ->
        YtSongRow(
            song, slot.actions, slot.playerViewModel, index, songs.size,
            modifier = if (index == songs.lastIndex) Modifier.padding(bottom = 12.dp) else Modifier,
        )
    }
}

private fun LazyListScope.searchHeader(key: String, title: Int) {
    item(key = key, contentType = "search_header") { SearchResultSectionHeader(stringResource(title)) }
}

/**
 * What YouTube found for [filter], under the library's results. [page] is the slot's page without
 * the songs the library already lists. "All" and "YouTube" show their artists apart, at the top of
 * the list, with [youTubeArtistRows].
 */
fun LazyListScope.youTubeSearchItems(slot: YouTubeSearchSlot, page: YtSearchPage?, filter: SearchFilterType, query: String) {
    // Under the YouTube filter everything is from YouTube, so the heading names the songs instead.
    fun header() = searchHeader("yt_header", if (filter == SearchFilterType.YOUTUBE) R.string.library_tab_songs else R.string.youtube_from_youtube)
    if (page == null) {
        header()
        item(key = "yt_status") { YtInlineStatus(slot.state.loading, slot.retry) }
        return
    }
    fun YtSearchPage.hasResults() = when (filter) {
        SearchFilterType.ARTISTS -> artists.isNotEmpty()
        SearchFilterType.ALBUMS -> albums.isNotEmpty()
        SearchFilterType.SONGS -> songs.isNotEmpty() || focusSongs.isNotEmpty() || moreSongs.isNotEmpty()
        else -> songs.isNotEmpty() || focusSongs.isNotEmpty() || moreSongs.isNotEmpty() || albums.isNotEmpty()
    }
    if (!page.hasResults()) {
        // YouTube only found what the library already lists above.
        if (slot.state.data?.hasResults() == true) return
        header()
        item(key = "yt_empty") {
            Text(
                stringResource(R.string.youtube_no_results),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        return
    }
    val best = if (page.focusArtistFirst) page.focusSongs else page.songs + page.focusSongs
    val others = if (page.focusArtistFirst) page.songs + page.moreSongs else page.moreSongs
    header()
    when (filter) {
        SearchFilterType.ARTISTS -> youTubeArtistRows(page.artists, slot)
        SearchFilterType.ALBUMS -> youTubeAlbums(page.albums, slot, query)
        SearchFilterType.SONGS -> youTubeSongRows("yt_songs", best + others, slot)
        else -> {
            // An artist page that failed to load leaves only the other songs.
            youTubeSongRows("yt_songs", best.ifEmpty { others }, slot)
            if (page.albums.isNotEmpty()) {
                searchHeader("yt_albums_header", R.string.library_tab_albums)
                youTubeAlbums(page.albums, slot, query)
            }
            if (best.isNotEmpty() && others.isNotEmpty()) {
                searchHeader("yt_others_header", R.string.library_tab_songs)
                youTubeSongRows("yt_others", others, slot)
            }
        }
    }
}

@Composable
private fun YtInlineStatus(loading: Boolean, onRetry: () -> Unit) {
    if (loading) {
        SongRowsSkeleton(count = 4)
        return
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.youtube_load_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.youtube_retry)) }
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
    val feed = state.data
    if (feed == null) {
        if (state.loading) HomeFeedSkeleton()
        return
    }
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
            val quickPickActions = rememberYtSongActions(feed.quickPicks, "Quick picks", playerViewModel, viewModel, navController, playAround = true)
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
    // The subtitle names the artist and the year around bullets, sometimes with "Album" first.
    val parts = remember(page) { page?.album?.subtitle.orEmpty().split("•", "·").map { it.trim() }.filter { it.isNotEmpty() } }
    val year = parts.lastOrNull { YEAR.matches(it) }
    val artist = remember(page) {
        page?.songs?.firstOrNull()?.artists?.firstOrNull { ref -> parts.any { it.contains(ref.name, ignoreCase = true) } }
            ?: page?.songs?.firstOrNull()?.artists?.firstOrNull()
    }
    YtCollectionScreen(
        browseId = viewModel.browseId,
        title = page?.album?.title,
        thumbnail = page?.album?.thumbnail,
        supporting = artist?.name ?: parts.firstOrNull { it != year },
        artistId = artist?.id?.takeIf { it.isNotBlank() },
        meta = year,
        songs = page?.songs,
        shareUrl = "https://music.youtube.com/browse/${viewModel.browseId}",
        loading = state.loading,
        onRetry = viewModel::reload,
        navController = navController,
        playerViewModel = playerViewModel,
        youTubeViewModel = youTubeViewModel,
    )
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
    YtCollectionScreen(
        browseId = viewModel.browseId,
        title = page?.playlist?.title,
        thumbnail = page?.playlist?.thumbnail,
        supporting = page?.playlist?.subtitle,
        artistId = null,
        meta = null,
        songs = page?.songs,
        shareUrl = "https://music.youtube.com/playlist?list=" + viewModel.browseId.removePrefix("VL"),
        loading = state.loading,
        onRetry = viewModel::reload,
        navController = navController,
        playerViewModel = playerViewModel,
        youTubeViewModel = youTubeViewModel,
    )
}

private val YEAR = Regex("""(19|20)\d{2}""")
private val GOOGLE_ART_SIZE = Regex("""=w\d+-h\d+""")

/**
 * An album or playlist from YouTube, on the same page as the library's. [title] and [songs] are
 * null until they have loaded; a page opened from a cover shows that cover meanwhile.
 */
@Composable
private fun YtCollectionScreen(
    browseId: String,
    title: String?,
    thumbnail: String?,
    supporting: String?,
    artistId: String?,
    meta: String?,
    songs: List<YtSong>?,
    shareUrl: String,
    loading: Boolean,
    onRetry: () -> Unit,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    youTubeViewModel: YouTubeViewModel,
) {
    val opener = remember(browseId) { HeroCoverFlightBus.state.activeOrigin?.takeIf { it.key == browseId } }
    val art = thumbnail ?: opener?.artworkModel as? String
    val name = title ?: opener?.title.orEmpty()

    if (songs == null && (opener == null || !loading)) {
        YtDetailScaffold(title = name, onBack = { navController.popBackStack() }) { YtLoadingOrError(loading, onRetry) }
        return
    }

    val dark = LocalPixelPlayerDarkTheme.current
    val schemes by remember(art) {
        art?.let { playerViewModel.themeStateHolder.getAlbumColorSchemeFlow(it, eager = false) } ?: flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(art) { art?.let(playerViewModel.themeStateHolder::ensureAlbumColorScheme) }

    MaterialTheme(
        colorScheme = schemes?.let { if (dark) it.dark else it.light } ?: MaterialTheme.colorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        val context = LocalContext.current
        val ytSongs = songs.orEmpty()
        val librarySongs = remember(ytSongs) { ytSongs.map { it.toSong() } }
        val ids = remember(librarySongs) { librarySongs.mapTo(HashSet()) { it.id } }
        val player by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
        val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
        val isCurrent = player.currentSong?.id in ids
        val actions = rememberYtSongActions(ytSongs, name, playerViewModel, youTubeViewModel, navController)
        var addingToPlaylist by remember { mutableStateOf(false) }
        // Queue, playlists and likes look the songs up later, so they are remembered up front.
        LaunchedEffect(ytSongs) { if (ytSongs.isNotEmpty()) youTubeViewModel.rememberSongs(ytSongs) }

        CollectionHeroPage(
            title = name,
            supporting = supporting,
            onSupportingClick = artistId?.let { id -> { actions.onArtist(id) } },
            meta = meta,
            art = {
                // The small picture is already in memory; the sharp one replaces it once loaded.
                AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                AsyncImage(
                    model = art?.replace(GOOGLE_ART_SIZE, "=w1080-h1080"),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            playing = isCurrent && player.isPlaying,
            canPlay = ytSongs.isNotEmpty(),
            onPlay = {
                if (isCurrent) playerViewModel.playPause() else ytSongs.firstOrNull()?.let(actions.onPlay)
            },
            onBack = { navController.popBackStack() },
            flightKey = browseId,
            bottomPadding = PaddingValues(bottom = ListBottomPadding),
            topActions = {
                HeroGlassButton(Icons.Rounded.Share, stringResource(R.string.cd_share_all), onClick = { shareText(context, shareUrl) })
                HeroMenuButton(collectionQueueItems(librarySongs, playerViewModel))
            },
            pills = {
                HeroPill(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.detail_hero_add_to_playlist),
                    enabled = librarySongs.isNotEmpty(),
                    onClick = { addingToPlaylist = true },
                )
                FavoriteAllPill(librarySongs, favoriteIds, playerViewModel)
            },
        ) {
            if (songs == null) {
                item(key = "yt_loading") { Box(Modifier.padding(horizontal = 16.dp)) { SongRowsSkeleton(count = 5) } }
                return@CollectionHeroPage
            }
            item(key = "yt_summary") {
                CollectionSummaryRow(
                    songCount = ytSongs.size,
                    durationMs = remember(ytSongs) { ytSongs.sumOf { it.durationMs } },
                    onShuffle = { playerViewModel.playSongsShuffled(librarySongs, name, startAtZero = true) },
                ) {
                    FilledTonalIconButton(onClick = { ytSongs.firstOrNull()?.let(actions.onRadio) }, enabled = ytSongs.isNotEmpty()) {
                        Icon(Icons.Rounded.Radio, contentDescription = stringResource(R.string.youtube_start_radio))
                    }
                }
            }
            itemsIndexed(ytSongs, key = { index, song -> "$index-${song.videoId}" }) { index, song ->
                YtSongRow(song, actions, playerViewModel, index, ytSongs.size, Modifier.padding(horizontal = 16.dp))
            }
        }

        YtSongOptionsHost(actions, playerViewModel, youTubeViewModel)
        if (addingToPlaylist) {
            val playlistViewModel: PlaylistViewModel = hiltViewModel()
            val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
            PlaylistBottomSheet(
                playlistUiState = playlistUiState,
                songs = remember(librarySongs) { librarySongs.toImmutableList() },
                onDismiss = { addingToPlaylist = false },
                bottomBarHeight = 0.dp,
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel,
            )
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
            YtLoadingOrError(state.loading, onRetry = viewModel::reload, circular = true)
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
                itemsIndexed(page.topSongs, key = { _, song -> song.videoId }) { index, song ->
                    YtSongRow(song, actions, playerViewModel, index, page.topSongs.size, Modifier.padding(horizontal = 16.dp))
                }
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
        PressBounceGroup {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                val playPress = remember { MutableInteractionSource() }
                val shufflePress = remember { MutableInteractionSource() }
                val radioPress = remember { MutableInteractionSource() }
                val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                Button(
                    onClick = { first?.let(actions.onPlay) },
                    enabled = first != null,
                    contentPadding = buttonPadding,
                    interactionSource = playPress,
                    modifier = Modifier.weight(1f).pressBounce(playPress, PRESS_GROW_CARD),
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
                    interactionSource = shufflePress,
                    modifier = Modifier.weight(1f).pressBounce(shufflePress, PRESS_GROW_CARD),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.youtube_shuffle), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
                FilledTonalButton(
                    onClick = { first?.let(actions.onRadio) },
                    enabled = first != null,
                    contentPadding = buttonPadding,
                    interactionSource = radioPress,
                    modifier = Modifier.weight(1f).pressBounce(radioPress, PRESS_GROW_CARD),
                ) {
                    Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.youtube_radio), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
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
private fun YtLoadingOrError(loading: Boolean, onRetry: () -> Unit, circular: Boolean = false) {
    if (loading) {
        DetailSkeleton(circular)
        return
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.youtube_load_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.youtube_retry)) }
        }
    }
}
