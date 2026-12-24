package com.lostf1sh.pixelplayeross.data

import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.repository.MusicRepository
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSongCatalog
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import javax.inject.Inject
import javax.inject.Singleton

/** A song the user has really listened to; [youTube] is set when it was streamed. */
data class PlayedSong(
    val song: Song,
    val plays: Int,
    val lastPlayedAt: Long,
    val youTube: YtSong? = null,
)

/** Everything the user has listened to, from the library and from YouTube, for recommendations. */
@Singleton
class ListeningHistory @Inject constructor(
    private val dailyMixManager: DailyMixManager,
    private val musicRepository: MusicRepository,
    private val songCatalog: YouTubeSongCatalog,
) {
    suspend fun played(): List<PlayedSong> {
        val stats = dailyMixManager.getAllEngagementStats().filterValues { it.realPlays > 0 }
        if (stats.isEmpty()) return emptyList()
        return musicRepository.getSongsByIdsOnce(stats.keys).mapNotNull { song ->
            val songStats = stats[song.id] ?: return@mapNotNull null
            PlayedSong(song, songStats.realPlays, songStats.lastPlayedTimestamp, songCatalog.ytSongForId(song.id))
        }
    }
}

/**
 * Plays that were more than a skip: any 5 seconds count as a play, so songs skipped again and
 * again would otherwise look like favourites. Old entries without a listening time count in full.
 */
val DailyMixManager.SongEngagementStats.realPlays: Int
    get() = if (totalPlayDurationMs <= 0L) playCount
    else minOf(playCount.toLong(), totalPlayDurationMs / REAL_PLAY_MS).toInt()

private const val REAL_PLAY_MS = 30_000L
