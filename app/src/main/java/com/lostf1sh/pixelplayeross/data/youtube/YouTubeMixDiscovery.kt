package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * New songs for the Daily Mix, the way YouTube Music's own mixes mix favourites with discovery:
 * each of the mix's first few YouTube songs gets a couple of songs from its radio, placed right
 * after it, so new songs sit next to the song they sound like.
 */
@Singleton
class YouTubeMixDiscovery @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val songCatalog: YouTubeSongCatalog,
) {
    /**
     * For each of the first [seedCount] YouTube songs in [mix], up to [perSeed] official songs from
     * its radio that are not in [exclude] (song ids), keyed by the seed's song id. Empty when
     * offline or slow.
     */
    suspend fun relatedFor(
        mix: List<Song>,
        exclude: Set<String>,
        seedCount: Int = 5,
        perSeed: Int = 2,
    ): Map<String, List<Song>> = withTimeoutOrNull(TIMEOUT_MS) {
        coroutineScope {
            val seeds = mix.mapNotNull { song -> YouTubeSongUri.parseMediaId(song.id)?.let { song.id to it } }
                .take(seedCount)
            val radios = seeds.map { (songId, videoId) ->
                async { songId to safe { innerTube.radio(videoId) } }
            }.awaitAll()
            val used = HashSet(exclude)
            val kept = ArrayList<YtSong>()
            val result = LinkedHashMap<String, List<Song>>()
            for ((songId, radio) in radios) {
                // The radio starts with its seed.
                val picks = radio.drop(1)
                    .filter { !it.isUserUpload && used.add(YouTubeSongUri.mediaId(it.videoId)) }
                    .take(perSeed)
                if (picks.isEmpty()) continue
                kept += picks
                result[songId] = picks.map(YtSong::toSong)
            }
            // So the saved mix finds these songs again after a restart.
            if (kept.isNotEmpty()) songCatalog.remember(kept)
            result
        }
    }.orEmpty()

    private suspend fun safe(block: suspend () -> List<YtSong>): List<YtSong> = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e, "Mix discovery: radio request failed")
        emptyList()
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
