package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.flow.first
import com.lostf1sh.pixelplayeross.data.preferences.UserPreferencesRepository
import com.lostf1sh.pixelplayeross.data.NotInterestedStore
import android.content.Context
import com.lostf1sh.pixelplayeross.data.ListeningHistory
import com.lostf1sh.pixelplayeross.data.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Enough of a radio to pick it up again after the app was closed. */
@Serializable
private data class SavedRadio(val seedSongId: String, val seedVideoId: String, val queued: List<String>)

/** How many songs at the end of a queue show which radio filled it. */
private const val RADIO_TAIL = 10

/**
 * Whether [queue] was filled by the radio of [seedSongId], which has queued [queued], rather than
 * sharing a few songs with it. A radio always adds to the end, so most of the end must be its own;
 * the list it was started from can come before. A lone song is only the radio's when it is the seed.
 */
internal fun isRadioQueue(seedSongId: String, queued: Set<String>, songId: String, queue: List<String>): Boolean {
    fun belongs(id: String) = id == seedSongId || id in queued
    if (!belongs(songId)) return false
    if (queue.size <= 1) return songId == seedSongId
    val tail = queue.takeLast(RADIO_TAIL)
    return tail.count(::belongs) * 2 > tail.size
}

/**
 * Radio and autoplay. A radio stays with the song it was started from until the user picks
 * something else: it mixes that artist's songs and album, similar artists the user listens to,
 * and well-known songs by similar artists (see [RadioStation]).
 *
 * YouTube Music's own radio wanders off after its first page, and starting a new one from
 * whatever plays when the queue runs low drifts one step further each time. So its radio is only
 * used to find similar songs, and later top-ups come from the seed's similar artists.
 */
@Singleton
class YouTubeAutoplay @Inject constructor(
    @ApplicationContext context: Context,
    private val innerTube: InnerTubeClient,
    private val songCatalog: YouTubeSongCatalog,
    private val listeningHistory: ListeningHistory,
    private val notInterested: NotInterestedStore,
    private val userPreferences: UserPreferencesRepository,
) {
    private class Session(
        val seedSongId: String,
        val seedVideoId: String,
        val station: RadioStation,
        /** Similar artists whose top songs have not been loaded yet, closest first. */
        val moreArtists: ArrayDeque<YtArtist>,
        var continuation: String?,
        /** Song ids this radio has queued. */
        val queued: LinkedHashSet<String>,
    )

    private val savedFile = File(context.filesDir, "youtube_radio.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var session: Session? = null

    /** Set when the user starts another list; the radio is dropped the next time songs are needed. */
    @Volatile
    private var ended = false

    /** Song ids queued by recent radios, oldest first, so a new radio suggests something else. */
    private val recentlyQueued = LinkedHashSet<String>()

    /** YouTube match for a local song, so a seed isn't searched twice. */
    private val localMatches = HashMap<String, String?>()

    private val _queuedIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    /** Reactive view of songs queued by the current radio, for queue UI separation. */
    val queuedIdsFlow: StateFlow<Set<String>> = _queuedIdsFlow.asStateFlow()

    /** Songs the current radio has queued, for telling them from songs the user queued. */
    val queuedIds: Set<String>
        get() = _queuedIdsFlow.value

    /** The user started playing something else, so the queue that follows is not this radio's. */
    fun endRadio() {
        ended = true
        _queuedIdsFlow.value = emptySet()
    }

    /**
     * Starts a new radio for [song] and returns the songs to play after it. A song on the device
     * is matched to a YouTube Music song by title and artist first.
     */
    suspend fun startRadio(song: Song): List<Song> = guarded {
        mutex.withLock {
            ended = false
            session = null
            val radio = newSession(song.id, song.title, song.artist) ?: return@withLock emptyList()
            take(radio, listOf(song.id), FIRST_BATCH_SIZE)
        }
    }

    /**
     * Up to [count] songs to add to the end of [queue] (song ids), while [songId] is playing.
     * Continues the current radio when this is its queue, otherwise starts one for the playing song.
     * Returns an empty list when offline or nothing matches.
     */
    suspend fun related(
        songId: String,
        title: String?,
        artist: String?,
        queue: List<String>,
        count: Int = BATCH_SIZE,
    ): List<Song> = guarded {
        mutex.withLock {
            val wasEnded = ended
            if (wasEnded) {
                ended = false
                session = null
            }
            val radio = session?.takeIf { isRadioQueue(it.seedSongId, it.queued, songId, queue) }
                ?: (if (wasEnded) null else restoreFor(songId, queue))
                ?: newSession(songId, title, artist)
                ?: return@withLock emptyList()
            take(radio, queue, count)
        }
    }

    /**
     * Songs to play instead of [dropped], songs of the current radio that were still to come; used
     * when the radio's style changes. [queue] is the queue without them. Empty when there is no
     * radio or nothing else was found, and then the queue should stay as it is.
     */
    suspend fun replaceUpcoming(queue: List<String>, dropped: Set<String>): List<Song> = guarded {
        mutex.withLock {
            val radio = session?.takeUnless { ended } ?: return@withLock emptyList()
            radio.queued -= dropped
            recentlyQueued -= dropped
            radio.station.putBack(dropped)
            take(radio, queue, maxOf(BATCH_SIZE, dropped.size)).ifEmpty {
                radio.queued += dropped
                emptyList()
            }
        }
    }

    private suspend fun restoreFor(songId: String, queue: List<String>): Session? {
        if (session != null) return null
        val saved = withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString<SavedRadio>(savedFile.readText()) }.getOrNull()
        } ?: return null
        if (!isRadioQueue(saved.seedSongId, saved.queued.toSet(), songId, queue)) return null
        return build(saved.seedSongId, saved.seedVideoId, saved.queued)
    }

    private suspend fun newSession(songId: String, title: String?, artist: String?): Session? {
        val videoId = YouTubeSongUri.parseMediaId(songId) ?: matchLocal(title, artist) ?: return null
        return build(songId, videoId, emptyList())
    }

    private suspend fun build(seedSongId: String, videoId: String, queued: List<String>): Session = coroutineScope {
        val page = innerTube.radioPage(videoId)
        val seed = page.songs.firstOrNull { it.videoId == videoId } ?: songCatalog.get(videoId) ?: page.songs.first()
        val seedArtistId = seed.artists.firstOrNull()?.id?.takeIf { it.isNotBlank() }
        val artistPage = async { seedArtistId?.let { id -> safeOrNull { innerTube.artist(id) } } }
        val album = async {
            seed.album?.id?.takeIf { it.isNotBlank() }?.let { id -> safeOrNull { innerTube.album(id).songs } }.orEmpty()
        }
        val played = async { safeOrNull { listeningHistory.played() }.orEmpty() }

        val radioSongs = page.songs.filterNot { it.videoId == seed.videoId }.officialOnly()
        val fansAlsoLike = artistPage.await()?.similarArtists.orEmpty()
        // The start of YouTube's radio is close to the seed; further down it widens.
        val closeSongs = radioSongs.take(if (fansAlsoLike.isEmpty()) CLOSE_RADIO_SONGS_ALONE else CLOSE_RADIO_SONGS)
        val station = RadioStation(
            seed = RadioCandidate.of(seed),
            similarArtists = closeSongs.mapNotNullTo(HashSet()) { it.artists.firstOrNull()?.name } + fansAlsoLike.map { it.name },
            played = played.await(),
            album = album.await(),
            artistTopSongs = artistPage.await()?.topSongs.orEmpty().officialOnly(),
            isHidden = { notInterested.hidden.value.hidesKey(it.key, it.artistKeys) },
        )
        station.offer(radioSongs)
        Session(seedSongId, videoId, station, ArrayDeque(fansAlsoLike), page.continuation, LinkedHashSet(queued))
            .also { session = it }
    }

    private suspend fun take(radio: Session, queue: List<String>, count: Int): List<Song> {
        val skip = queue.toHashSet().apply { add(radio.seedSongId); addAll(radio.queued) }
        val style = userPreferences.youTubeRadioStyleFlow.first()
        loadMoreSimilar(radio, skip + recentlyQueued, wanted = if (style == RadioStyle.DISCOVER) count * 2 else count)
        var picks = radio.station.next(count, skip, recentlyQueued, style)
        if (picks.size < count / 2) {
            // Nearly everything close to the seed has played: go round again rather than leave the circle.
            radio.station.startOver()
            val justPlayed = queue.takeLast(REPEAT_GAP) + picks.map { it.song.id } + radio.seedSongId
            picks = picks + radio.station.next(count - picks.size, justPlayed.toHashSet(), style = style)
        }
        if (picks.isEmpty()) return emptyList()
        songCatalog.remember(picks.mapNotNull { it.youTube })
        val songs = picks.map { it.song }
        songs.forEach { song ->
            radio.queued += song.id
            // Moved to the end when queued again.
            recentlyQueued -= song.id
            recentlyQueued += song.id
        }
        _queuedIdsFlow.value = radio.queued.toSet()
        while (recentlyQueued.size > RECENT_LIMIT) recentlyQueued.remove(recentlyQueued.first())
        save(radio)
        return songs
    }

    /** Tops up the radio's similar songs: more of the seed's similar artists, then YouTube's radio. */
    private suspend fun loadMoreSimilar(radio: Session, skip: Set<String>, wanted: Int) {
        repeat(MAX_LOADS) {
            if (radio.station.similarLeft(skip) >= wanted) return
            val artists = generateSequence { radio.moreArtists.removeFirstOrNull() }.take(ARTISTS_PER_LOAD).toList()
            if (artists.isNotEmpty()) {
                val topSongs = coroutineScope {
                    artists.map { async { safeOrNull { innerTube.artist(it.browseId).topSongs }.orEmpty() } }.awaitAll()
                }.map { it.officialOnly().take(SONGS_PER_ARTIST) }
                radio.station.offer((0 until SONGS_PER_ARTIST).flatMap { i -> topSongs.mapNotNull { it.getOrNull(i) } })
            } else {
                val token = radio.continuation ?: return
                val page = safeOrNull { innerTube.radioPage(radio.seedVideoId, token) } ?: return
                radio.continuation = page.continuation?.takeIf { it != token }
                radio.station.offer(page.songs.officialOnly())
            }
        }
    }

    private suspend fun save(radio: Session) = withContext(Dispatchers.IO) {
        val saved = SavedRadio(radio.seedSongId, radio.seedVideoId, radio.queued.toList().takeLast(RECENT_LIMIT))
        runCatching { savedFile.writeText(json.encodeToString(saved)) }
            .onFailure { Timber.w(it, "Autoplay: could not save the radio") }
        Unit
    }

    /** Drops fan re-uploads (often another edit or a wrong title) unless there is nothing else. */
    private fun List<YtSong>.officialOnly(): List<YtSong> = filterNot { it.isUserUpload }.ifEmpty { this }

    private suspend fun matchLocal(title: String?, artist: String?): String? {
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return null
        val cleanArtist = artist?.trim()?.takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()
        val query = "$cleanTitle $cleanArtist".trim()
        if (localMatches.containsKey(query)) return localMatches[query]
        val match = innerTube.searchSongs(query).firstOrNull()?.videoId
        localMatches[query] = match
        return match
    }

    /** Off the main thread: going through the whole listening history would make the app stutter. */
    private suspend fun guarded(block: suspend () -> List<Song>): List<Song> =
        withContext(Dispatchers.Default) { safeOrNull(block).orEmpty() }

    private suspend fun <T> safeOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e, "Autoplay: could not load related songs")
        null
    }

    companion object {
        const val BATCH_SIZE = 20
        private const val FIRST_BATCH_SIZE = 30
        private const val CLOSE_RADIO_SONGS = 15
        private const val CLOSE_RADIO_SONGS_ALONE = 25
        private const val ARTISTS_PER_LOAD = 4
        private const val SONGS_PER_ARTIST = 5
        private const val MAX_LOADS = 2
        private const val RECENT_LIMIT = 300
        private const val REPEAT_GAP = 40
    }
}
