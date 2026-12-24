package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lostf1sh.pixelplayeross.data.youtube.InnerTubeClient
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeRecommender
import com.lostf1sh.pixelplayeross.data.youtube.YtAlbumPage
import com.lostf1sh.pixelplayeross.data.youtube.YtArtistPage
import com.lostf1sh.pixelplayeross.data.youtube.YtHomeFeed
import com.lostf1sh.pixelplayeross.data.youtube.YtPlaylistPage
import com.lostf1sh.pixelplayeross.data.youtube.YtSearchPage
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSearchArranger
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@Immutable
data class YtUiState<T>(val loading: Boolean = false, val data: T? = null, val failed: Boolean = false)

private suspend fun <T> MutableStateFlow<YtUiState<T>>.load(block: suspend () -> T) {
    value = value.copy(loading = true, failed = false)
    value = try {
        YtUiState(data = block())
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        // Error level: some phones, vivo included, drop warnings from the log.
        Timber.e(e, "YouTube request failed")
        YtUiState(data = value.data, failed = true)
    }
}

/** How many likely-next songs get their stream URL resolved ahead of a tap. */
private const val PREFETCH_COUNT = 3

private const val SEARCH_RETRY_DELAY_MS = 500L

@OptIn(FlowPreview::class)
@HiltViewModel
class YouTubeViewModel @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val recommender: YouTubeRecommender,
    private val interestProfile: com.lostf1sh.pixelplayeross.data.youtube.YouTubeInterestProfile,
    private val streamProxy: com.lostf1sh.pixelplayeross.data.youtube.YouTubeStreamProxy,
    private val songCatalog: com.lostf1sh.pixelplayeross.data.youtube.YouTubeSongCatalog,
) : ViewModel() {

    /** Keeps these songs on the device so history, mixes, playlists and likes can show them. */
    fun rememberSongs(songs: Collection<YtSong>) = songCatalog.remember(songs)

    val recentSearches: StateFlow<List<String>> = interestProfile.recentSearches
    fun removeSearch(query: String) = interestProfile.removeSearch(query)


    private val query = MutableStateFlow("")
    private val _search = MutableStateFlow(YtUiState<YtSearchPage>())
    val search: StateFlow<YtUiState<YtSearchPage>> = _search.asStateFlow()

    /** The query [search] holds the finished answer to, failed or not; null while one is loading. */
    private val _settledQuery = MutableStateFlow<String?>(null)
    val settledQuery: StateFlow<String?> = _settledQuery.asStateFlow()

    private val _home = MutableStateFlow(YtUiState<YtHomeFeed>())
    val home: StateFlow<YtUiState<YtHomeFeed>> = _home.asStateFlow()

    init {
        viewModelScope.launch {
            query.debounce(400).distinctUntilChanged().filter { it.isNotBlank() }
                .collectLatest(::runSearch)
        }
    }

    fun onQueryChanged(value: String) {
        query.value = value.trim()
    }

    fun retrySearch() {
        val q = query.value
        if (q.isNotBlank()) viewModelScope.launch { runSearch(q) }
    }

    /**
     * Searches YouTube, adds the top songs and albums of the artist the results are about, and
     * orders everything by how well it matches (see [YouTubeSearchArranger]).
     */
    private suspend fun runSearch(q: String) {
        _settledQuery.value = null
        // Results of the previous query must not pass for results of this one, even if it fails.
        _search.value = YtUiState()
        _search.load {
            // One dropped request would leave the whole search empty, so it gets a second try.
            val result = try {
                innerTube.search(q)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "YouTube search failed, trying once more")
                delay(SEARCH_RETRY_DELAY_MS)
                innerTube.search(q)
            }
            val arranger = YouTubeSearchArranger(q, result, interestProfile.searchInterest())
            val artistPage = arranger.focusArtist?.let { artist ->
                try {
                    innerTube.artist(artist.browseId)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Timber.w(e, "YouTube search: artist page failed")
                    null
                }
            }
            arranger.arrange(artistPage).also { page ->
                if (!page.isEmpty) interestProfile.recordSearch(q)
                val first = if (page.focusArtistFirst) page.focusSongs + page.songs else page.songs + page.focusSongs
                streamProxy.prefetch(first.take(PREFETCH_COUNT).map(YtSong::videoId))
            }
        }
        _settledQuery.value = q
    }

    /** Loads the top songs of an artist found by a search, to play them without opening the page. */
    fun loadArtistSongs(browseId: String, onLoaded: (List<YtSong>) -> Unit) =
        loadSongs(onLoaded) { innerTube.artist(browseId).topSongs }

    /** Loads the songs of an album found by a search, to play them without opening the page. */
    fun loadAlbumSongs(browseId: String, onLoaded: (List<YtSong>) -> Unit) =
        loadSongs(onLoaded) { innerTube.album(browseId).songs }

    /** Calls [onLoaded] with an empty list when the songs can't be loaded. */
    private fun loadSongs(onLoaded: (List<YtSong>) -> Unit, load: suspend () -> List<YtSong>) {
        viewModelScope.launch {
            val songs = try {
                load()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "YouTube search: songs failed to load")
                emptyList()
            }
            rememberSongs(songs)
            onLoaded(songs)
        }
    }

    fun loadHome(force: Boolean = false) {
        if (_home.value.loading) return
        viewModelScope.launch {
            _home.load {
                recommender.homeFeed(force).also { streamProxy.prefetch(it.quickPicks.take(PREFETCH_COUNT).map(YtSong::videoId)) }
            }
        }
    }
}

@HiltViewModel
class YouTubeAlbumViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val innerTube: InnerTubeClient,
) : ViewModel() {
    private val browseId: String = checkNotNull(savedStateHandle["browseId"])
    private val _state = MutableStateFlow(YtUiState<YtAlbumPage>())
    val state: StateFlow<YtUiState<YtAlbumPage>> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch { _state.load { innerTube.album(browseId) } }
    }
}

@HiltViewModel
class YouTubeArtistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val innerTube: InnerTubeClient,
) : ViewModel() {
    private val browseId: String = checkNotNull(savedStateHandle["browseId"])
    private val _state = MutableStateFlow(YtUiState<YtArtistPage>())
    val state: StateFlow<YtUiState<YtArtistPage>> = _state.asStateFlow()

    /** Every song of the artist (the "See all" playlist), for Play and Shuffle; empty until loaded. */
    private val _allSongs = MutableStateFlow<List<YtSong>>(emptyList())
    val allSongs: StateFlow<List<YtSong>> = _allSongs.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            _state.load { innerTube.artist(browseId) }
            val playlistId = _state.value.data?.songsPlaylistId ?: return@launch
            _allSongs.value = try {
                innerTube.playlist(playlistId).songs
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "YouTube artist songs failed")
                emptyList()
            }
        }
    }
}

@HiltViewModel
class YouTubePlaylistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val innerTube: InnerTubeClient,
) : ViewModel() {
    private val browseId: String = checkNotNull(savedStateHandle["browseId"])
    private val _state = MutableStateFlow(YtUiState<YtPlaylistPage>())
    val state: StateFlow<YtUiState<YtPlaylistPage>> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch { _state.load { innerTube.playlist(browseId) } }
    }
}
