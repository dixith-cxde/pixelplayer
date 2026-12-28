package com.lostf1sh.pixelplayeross.presentation.recap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lostf1sh.pixelplayeross.data.repository.MusicRepository
import com.lostf1sh.pixelplayeross.data.stats.PlaybackStatsRepository
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSongCatalog
import com.lostf1sh.pixelplayeross.di.DispatcherProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Finds the covers that roll through the number on a recap's entry card. */
@HiltViewModel
internal class RewindCardCoversViewModel @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val youTubeSongCatalog: YouTubeSongCatalog,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _covers = MutableStateFlow<Map<Int, List<String>>>(emptyMap())

    /** Covers of each asked-for year's most played songs, most played first. */
    val covers: StateFlow<Map<Int, List<String>>> = _covers.asStateFlow()

    private val asked = HashSet<Int>()

    fun load(year: Int) {
        if (!asked.add(year)) return
        viewModelScope.launch {
            try {
                val songs = withContext(dispatchers.io) {
                    val streamed = playbackStatsRepository.loadPlayedSongIds()
                        .filter { it.startsWith(YOUTUBE_ID_PREFIX) }
                        .mapNotNull { youTubeSongCatalog.songForId(it) }
                    musicRepository.getAllSongsOnce() + streamed
                }
                val found = playbackStatsRepository.loadRecap(year, songs)
                    ?.summary
                    ?.topSongs
                    .orEmpty()
                    .mapNotNull { it.albumArtUri?.takeIf(String::isNotBlank) }
                    .distinct()
                    .take(MAX_COVERS)
                _covers.value = _covers.value + (year to found)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (e: Exception) {
                // The digits show plain faces instead.
                Timber.w(e, "No covers for the %d recap card", year)
            }
        }
    }

    private companion object {
        const val YOUTUBE_ID_PREFIX = "youtube_"
        const val MAX_COVERS = 12
    }
}
