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
import com.lostf1sh.pixelplayeross.data.youtube.YtPlaylist
import com.lostf1sh.pixelplayeross.data.youtube.YtPlaylistPage
import com.lostf1sh.pixelplayeross.data.youtube.YtSearchResult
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
        Timber.w(e, "YouTube request failed")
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
) : ViewModel() {

    /** Keeps these songs on the device so history, mixes, playlists and likes can show them. */
    fun rememberSongs(songs: Collection<YtSong>) = songCatalog.remember(songs)

    val recentSearches: StateFlow<List<String>> = interestProfile.recentSearches
    fun removeSearch(query: String) = interestProfile.removeSearch(query)


    private val query = MutableStateFlow("")
    private val _search = MutableStateFlow(YtUiState<YtSearchResult>())
    val search: StateFlow<YtUiState<YtSearchResult>> = _search.asStateFlow()

    private val _home = MutableStateFlow(YtUiState<YtHomeFeed>())
    val home: StateFlow<YtUiState<YtHomeFeed>> = _home.asStateFlow()

    /** Real playlists from YouTube Music's home feed (moods, charts, mixes). */
    private val _playlists = MutableStateFlow<List<YtPlaylist>>(emptyList())
    val playlists: StateFlow<List<YtPlaylist>> = _playlists.asStateFlow()

    fun loadPlaylists() {
        if (_playlists.value.isNotEmpty()) return
        viewModelScope.launch {
            _playlists.value = try {
                innerTube.homePlaylists()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "YouTube playlists failed")
                emptyList()
            }
        }
    }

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

    /** Searches YouTube, re-orders results by the local interest profile, then remembers the query. */
    private suspend fun runSearch(q: String) {
        _search.load {
            interestProfile.rank(innerTube.search(q)).also {
                if (!it.isEmpty) interestProfile.recordSearch(q)
                streamProxy.prefetch(it.songs.take(PREFETCH_COUNT).map(YtSong::videoId))
            }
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

    /** Fetches a song's radio (similar songs), seed first, and hands it to [onReady] for playback. */}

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
