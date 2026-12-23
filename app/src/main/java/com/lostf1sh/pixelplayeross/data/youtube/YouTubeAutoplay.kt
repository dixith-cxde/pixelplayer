package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Radio-style autoplay that works the way YouTube Music's own does.
 *
 * Playing a song starts its radio (the "RDAMVM<videoId>" queue YouTube Music builds from listeners'
 * co-plays: the same genre, the artist's well-known songs and similar artists). When the queue runs
 * low, the same radio is extended with its next page, so it stays close to the song you started
 * from. The old way, a new radio from whatever song happened to be playing, drifted further from
 * the starting song with each top-up.
 *
 * A new radio starts only when the playing song is not part of the current one (you picked
 * something else). Local songs are matched to a YouTube Music song first. Fan re-uploads are left
 * out while official songs are available, and songs already queued or played by recent radios are
 * skipped.
 */
@Singleton
class YouTubeAutoplay @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val songCatalog: YouTubeSongCatalog,
) {
    private class RadioSession(val seedVideoId: String) {
        /** Every song this radio has returned so far, the seed included. */
        val members = LinkedHashSet<String>()
        /** Songs fetched but not handed out yet, in the radio's order. */
        val pending = ArrayDeque<YtSong>()
        var continuation: String? = null
        var emptyPages = 0
    }

    private val mutex = Mutex()
    private var session: RadioSession? = null

    /** Video ids handed out by recent radios, oldest first, so a new radio doesn't replay them. */
    private val recentlyQueued = LinkedHashSet<String>()

    /** YouTube match for a local song, so a seed isn't searched twice. */
    private val localMatches = HashMap<String, String?>()

    /**
     * Starts a new radio for [videoId] (the Start radio action, or tapping a song in search) and
     * returns its first page without the seed: about 50 songs.
     */
    suspend fun startRadio(videoId: String): List<YtSong> = guarded {
        mutex.withLock {
            val radio = newSession(videoId)
            take(radio, exclude = setOf(videoId), count = FIRST_PAGE_SIZE, skipRecent = false)
        }
    }

    /**
     * Start radio for a song from the device: it is matched to a YouTube Music song by [title]
     * and [artist] first. The local song keeps playing; the radio follows it.
     */
    suspend fun startRadioForLocal(title: String?, artist: String?): List<YtSong> = guarded {
        val videoId = matchLocal(title, artist) ?: return@guarded emptyList()
        mutex.withLock {
            val radio = newSession(videoId)
            take(radio, exclude = setOf(videoId), count = FIRST_PAGE_SIZE, skipRecent = false)
        }
    }

    /**
     * Up to [count] songs to play after the current song, none of them in [exclude]. Continues the
     * current radio when [seedVideoId] belongs to it, otherwise starts a radio for that song.
     * [seedVideoId] is used for a YouTube song; for a local song [title] and [artist] are searched
     * on YouTube Music. Returns an empty list when offline or nothing matches.
     */
    suspend fun related(
        seedVideoId: String?,
        title: String?,
        artist: String?,
        exclude: Set<String>,
        count: Int = BATCH_SIZE,
    ): List<Song> = guarded {
        val videoId = seedVideoId ?: matchLocal(title, artist) ?: return@guarded emptyList()
        mutex.withLock {
            val current = session
            if (current != null && videoId in current.members) {
                // Same radio: keep extending it. When it has run out, carry on from the playing song.
                take(current, exclude + videoId, count).ifEmpty { take(newSession(videoId), exclude + videoId, count) }
            } else {
                take(newSession(videoId), exclude + videoId, count)
            }
        }.map(YtSong::toSong)
    }

    private suspend fun newSession(videoId: String): RadioSession {
        val radio = RadioSession(videoId)
        radio.members += videoId
        session = radio
        val page = innerTube.radioPage(videoId)
        radio.continuation = page.continuation
        addPage(radio, page.songs)
        return radio
    }

    /** Next [count] songs of [radio], loading more pages as needed (a few at most per call). */
    private suspend fun take(
        radio: RadioSession,
        exclude: Set<String>,
        count: Int,
        skipRecent: Boolean = true,
    ): List<YtSong> {
        val picks = ArrayList<YtSong>(count)
        val skip = if (skipRecent) exclude + recentlyQueued else exclude
        var pagesLoaded = 0
        while (picks.size < count) {
            val next = radio.pending.removeFirstOrNull()
            if (next != null) {
                if (next.videoId !in skip && picks.none { it.videoId == next.videoId }) picks += next
                continue
            }
            val token = radio.continuation ?: break
            if (pagesLoaded >= MAX_PAGES_PER_CALL || radio.emptyPages >= MAX_EMPTY_PAGES) break
            pagesLoaded++
            val page = innerTube.radioPage(radio.seedVideoId, token)
            radio.continuation = page.continuation?.takeIf { it != token }
            if (addPage(radio, page.songs) == 0) radio.emptyPages++ else radio.emptyPages = 0
        }
        if (picks.isEmpty()) return emptyList()
        songCatalog.remember(picks)
        picks.forEach { recentlyQueued += it.videoId }
        while (recentlyQueued.size > RECENT_LIMIT) recentlyQueued.remove(recentlyQueued.first())
        return picks
    }

    /**
     * Adds a page's new songs to [radio] in the radio's order and returns how many were new. Fan
     * re-uploads are dropped when the page has official songs: YouTube Music sometimes mixes in a
     * fan's copy of a song, often with a different edit or the wrong title.
     */
    private fun addPage(radio: RadioSession, songs: List<YtSong>): Int {
        val fresh = songs.filter { it.videoId !in radio.members }
        val official = fresh.filterNot { it.isUserUpload }
        val keep = official.ifEmpty { fresh }
        fresh.forEach { radio.members += it.videoId }
        radio.pending.addAll(keep)
        return keep.size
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

    private suspend fun <T> guarded(block: suspend () -> List<T>): List<T> = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e, "Autoplay: could not load related songs")
        emptyList()
    }

    companion object {
        const val BATCH_SIZE = 20
        private const val FIRST_PAGE_SIZE = 50
        private const val MAX_PAGES_PER_CALL = 3
        private const val MAX_EMPTY_PAGES = 2
        private const val RECENT_LIMIT = 300
    }
}
