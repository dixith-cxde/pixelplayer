package com.lostf1sh.pixelplayeross.presentation.youtube

import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.SharingStarted
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSearchCache
import com.lostf1sh.pixelplayeross.data.NotInterestedStore
import com.lostf1sh.pixelplayeross.di.DispatcherProvider
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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

@OptIn(FlowPreview::class)
@HiltViewModel
class YouTubeViewModel @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val recommender: YouTubeRecommender,
    private val interestProfile: com.lostf1sh.pixelplayeross.data.youtube.YouTubeInterestProfile,
    private val streamProxy: com.lostf1sh.pixelplayeross.data.youtube.YouTubeStreamProxy,
    private val songCatalog: com.lostf1sh.pixelplayeross.data.youtube.YouTubeSongCatalog,
    private val dispatchers: DispatcherProvider,
    private val searchCache: YouTubeSearchCache,
    private val notInterested: NotInterestedStore,
) : ViewModel() {

    /** Keeps these songs on the device so history, mixes, playlists and likes can show them. */
    fun rememberSongs(songs: Collection<YtSong>) = songCatalog.remember(songs)

    val recentSearches: StateFlow<List<String>> = interestProfile.recentSearches
    fun removeSearch(query: String) = interestProfile.removeSearch(query)


    private val query = MutableStateFlow("")
    /** The one search that may fill [search]; a newer one, typed or retried, replaces it. */
    private var searchJob: Job? = null
    private var searchingFor: String? = null
    private var loadSongsJob: Job? = null
    private val _search = MutableStateFlow(YtUiState<YtSearchPage>())
    val search: StateFlow<YtUiState<YtSearchPage>> = _search.asStateFlow()

    /** The query [search] holds the finished answer to, failed or not; null while one is loading. */
    private val _settledQuery = MutableStateFlow<String?>(null)
    val settledQuery: StateFlow<String?> = _settledQuery.asStateFlow()

    private val _home = MutableStateFlow(YtUiState<YtHomeFeed>())
    /** The home feed; songs marked "Not interested" leave it at once, and come back with Undo. */
    val home: StateFlow<YtUiState<YtHomeFeed>> = combine(_home, notInterested.hidden) { state, hidden ->
        val feed = state.data
        if (feed == null || hidden.isEmpty) state else state.copy(
            data = feed.copy(
                quickPicks = feed.quickPicks.filterNot(notInterested::hides),
                shelves = feed.shelves.map { it.copy(songs = it.songs.filterNot(notInterested::hides)) }.filter { it.songs.isNotEmpty() },
            )
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _home.value)

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    /** What YouTube Music suggests for the text typed so far. */
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    init {
        viewModelScope.launch {
            query.debounce(400).filter { it.isNotBlank() }
                .collect { startSearch(it) }
        }
        viewModelScope.launch {
            query.debounce(150).distinctUntilChanged().collectLatest { q ->
                _suggestions.value = if (q.length < 2) emptyList() else try {
                    innerTube.searchSuggestions(q)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Timber.e(e, "YouTube search: no suggestions")
                    emptyList()
                }
            }
        }
    }

    fun onQueryChanged(value: String) {
        val q = value.trim()
        query.value = q
        if (q == _settledQuery.value) return
        // Searched a moment ago: show it now, without waiting for the typing to end.
        searchCache.get(q)?.let { page ->
            searchJob?.cancel()
            _search.value = YtUiState(data = page)
            _settledQuery.value = q
        }
    }

    fun retrySearch() {
        val q = query.value
        if (q.isNotBlank()) startSearch(q)
    }

    private fun startSearch(q: String) {
        val shown = _search.value.data
        if (_settledQuery.value == q && shown != null) {
            finishSearch(q, shown)
            return
        }
        if (searchingFor == q && searchJob?.isActive == true) return
        searchJob?.cancel()
        searchingFor = q
        searchJob = viewModelScope.launch { runSearch(q) }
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
            withContext(dispatchers.default) { loadSearch(q) }
        }
        _settledQuery.value = q
    }

    private suspend fun loadSearch(q: String): YtSearchPage {
        val result = innerTube.search(q)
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
        return arranger.arrange(artistPage).also { page ->
            // An incomplete answer is worth asking for again.
            val isComplete = result.isComplete && (arranger.focusArtist == null || artistPage != null)
            if (isComplete && !page.isEmpty) searchCache.put(q, page)
            finishSearch(q, page)
        }
    }

    /** Saves the search to the history and gets the likely next songs ready to play. */
    private fun finishSearch(q: String, page: YtSearchPage) {
        if (!page.isEmpty) interestProfile.recordSearch(q)
        val first = if (page.focusArtistFirst) page.focusSongs + page.songs else page.songs + page.focusSongs
        streamProxy.prefetch(first.take(PREFETCH_COUNT).map(YtSong::videoId))
    }

    /** Loads the top songs of an artist found by a search, to play them without opening the page. */
    fun loadArtistSongs(browseId: String, onLoaded: (List<YtSong>) -> Unit) =
        loadSongs(onLoaded) { innerTube.artist(browseId).topSongs }

    /** Loads the songs of an album found by a search, to play them without opening the page. */
    fun loadAlbumSongs(browseId: String, onLoaded: (List<YtSong>) -> Unit) =
        loadSongs(onLoaded) { innerTube.album(browseId).songs }

    /** Calls [onLoaded] with an empty list when the songs can't be loaded; a newer load replaces this one. */
    private fun loadSongs(onLoaded: (List<YtSong>) -> Unit, load: suspend () -> List<YtSong>) {
        loadSongsJob?.cancel()
        loadSongsJob = viewModelScope.launch {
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
