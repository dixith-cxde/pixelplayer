package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.model.Song
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Radio-style autoplay: when the queue runs low, finds songs similar to the one playing through
 * YouTube Music's own radio for it. Works for local songs too, by matching them to a YouTube
 * upload first. Songs already heard this session are skipped, so the queue keeps discovering.
 */
@Singleton
class YouTubeAutoplay @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val songCatalog: YouTubeSongCatalog,
) {
    /** Video ids already queued or played by autoplay this session, newest last. */
    private val seen = LinkedHashSet<String>()

    /** YouTube match for a local song, so a seed isn't searched twice. */
    private val localMatches = HashMap<String, String?>()

    /**
     * Up to [count] songs similar to the seed, none of them in [exclude] or heard recently.
     * [seedVideoId] is used when the seed is a YouTube song; otherwise [title] and [artist]
     * are searched on YouTube Music. Returns an empty list when offline or nothing matches.
     */
    suspend fun related(
        seedVideoId: String?,
        title: String?,
        artist: String?,
        exclude: Set<String>,
        count: Int = BATCH_SIZE,
    ): List<Song> {
        return try {
            val videoId = seedVideoId ?: matchLocal(title, artist) ?: return emptyList()
            val radio = innerTube.radio(videoId)
            val skip = exclude + seen + videoId
            val picks = radio.filter { it.videoId !in skip }.take(count)
            if (picks.isEmpty()) return emptyList()
            songCatalog.remember(picks)
            picks.forEach { seen += it.videoId }
            seen += videoId
            while (seen.size > SEEN_LIMIT) seen.remove(seen.first())
            picks.map(YtSong::toSong)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "Autoplay: could not load related songs")
            emptyList()
        }
    }

    private suspend fun matchLocal(title: String?, artist: String?): String? {
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return null
        val cleanArtist = artist?.trim()?.takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()
        val query = "$cleanTitle $cleanArtist".trim()
        localMatches[query]?.let { return it }
        if (localMatches.containsKey(query)) return null
        val match = innerTube.search(query).songs.firstOrNull()?.videoId
        localMatches[query] = match
        return match
    }

    companion object {
        const val BATCH_SIZE = 20
        private const val SEEN_LIMIT = 500
    }
}
