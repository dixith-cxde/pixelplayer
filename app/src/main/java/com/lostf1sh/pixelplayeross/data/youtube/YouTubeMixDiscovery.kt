package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.NotInterestedStore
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
 * New songs for the Daily Mix: some of the mix's songs, each by another artist, get a few songs
 * from their YouTube Music radio, placed right after them so new songs sit next to the song they
 * sound like.
 */
@Singleton
class YouTubeMixDiscovery @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val songCatalog: YouTubeSongCatalog,
    private val notInterested: NotInterestedStore,
) {
    /**
     * About [wanted] official songs similar to songs in [mix], none of them in [exclude] (song
     * ids), keyed by the id of the song they are similar to. Those songs are spread over the first
     * [seedRange] songs of the mix. Empty when offline or slow.
     */
    suspend fun relatedFor(
        mix: List<Song>,
        exclude: Set<String>,
        wanted: Int,
        seedRange: Int = mix.size,
    ): Map<String, List<Song>> = withTimeoutOrNull(TIMEOUT_MS) {
        coroutineScope {
            val seeds = mix.take(seedRange).distinctBy { it.artist.trim().lowercase() }.spread(SEED_COUNT)
            if (seeds.isEmpty()) return@coroutineScope emptyMap()
            val perSeed = (wanted + seeds.size - 1) / seeds.size
            val radios = seeds.map { song -> async { song to safe { radioOf(song) } } }.awaitAll()
            val used = HashSet(exclude)
            // Also by title, so a song on the device isn't followed by its own YouTube copy.
            val usedKeys = mix.mapTo(HashSet()) { songKey(it.title, it.primaryArtist.name) }
            val kept = ArrayList<YtSong>()
            val result = LinkedHashMap<String, List<Song>>()
            for ((seed, radio) in radios) {
                val picks = radio
                    .filter { !it.isUserUpload && !notInterested.hides(it) && YouTubeSongUri.mediaId(it.videoId) !in used }
                    .filter { usedKeys.add(songKey(it.title, it.artists.firstOrNull()?.name.orEmpty())) }
                    .take(perSeed)
                if (picks.isEmpty()) continue
                picks.forEach { used += YouTubeSongUri.mediaId(it.videoId) }
                kept += picks
                result[seed.id] = picks.map(YtSong::toSong)
            }
            // So the saved mix finds these songs again after a restart.
            if (kept.isNotEmpty()) songCatalog.remember(kept)
            result
        }
    }.orEmpty()

    /** The radio of a song without the song itself; a song on the device is looked up first. */
    private suspend fun radioOf(song: Song): List<YtSong> {
        val videoId = YouTubeSongUri.parseMediaId(song.id)
            ?: innerTube.searchSongs("${song.title} ${song.primaryArtist.name}").firstOrNull()?.videoId
            ?: return emptyList()
        return innerTube.radio(videoId).drop(1)
    }

    private suspend fun safe(block: suspend () -> List<YtSong>): List<YtSong> = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e, "Mix discovery: radio request failed")
        emptyList()
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val SEED_COUNT = 6
    }
}

/** [count] items at even distances over the whole list, or all of a shorter list. */
internal fun <T> List<T>.spread(count: Int): List<T> =
    if (size <= count) this else List(count) { this[it * size / count] }
