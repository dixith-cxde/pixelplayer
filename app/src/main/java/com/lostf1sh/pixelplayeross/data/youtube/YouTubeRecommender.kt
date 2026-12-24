package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.NotInterestedStore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.lostf1sh.pixelplayeross.data.ListeningHistory
import com.lostf1sh.pixelplayeross.data.PlayedMix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.Random
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp

/**
 * Builds the Home feed from the user's YouTube listens only.
 *
 * Quick picks mix the songs played most lately, songs played several times that have not come up
 * for a while, and songs by the most played artists; songs the seeds' radios suggest fill the rest.
 * The shelves come from the radios of the top songs and the pages of the top artists, scored with
 * a 7-day recency decay.
 * Falls back to YouTube Music's signed-out home feed when there is no history yet.
 */
@Singleton
class YouTubeRecommender @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val listenStore: YouTubeListenStore,
    private val interestProfile: YouTubeInterestProfile,
    private val listeningHistory: ListeningHistory,
    private val notInterested: NotInterestedStore,
) {
    private val mutex = Mutex()
    private var cached: YtHomeFeed? = null
    private var cachedAt = 0L
    private var cachedListenCount = -1

    suspend fun homeFeed(force: Boolean = false): YtHomeFeed = mutex.withLock {
        val listens = listenStore.listens.value
        val current = cached
        val fresh = current != null &&
            System.currentTimeMillis() - cachedAt < CACHE_MS &&
            listens.size - cachedListenCount < REFRESH_AFTER_LISTENS
        if (!force && fresh) return current!!
        // Off the main thread: scoring every candidate takes long enough to drop frames.
        withContext(Dispatchers.Default) { build(listens) }.also {
            cached = it
            cachedAt = System.currentTimeMillis()
            cachedListenCount = listens.size
        }
    }

    private suspend fun build(allListens: List<YtListen>): YtHomeFeed = coroutineScope {
        fun List<YtSong>.wanted() = filterNot(notInterested::hides)
        val listens = allListens.filterNot { notInterested.hides(it.song) }
        if (listens.isEmpty()) {
            // No plays yet: start from what the user searched for, else YouTube's own home feed.
            val fromSearches = interestProfile.recentQueries.take(3)
                .map { q -> async { safe { innerTube.search(q).songs.take(7) } } }
                .awaitAll().flatten().distinctBy { it.videoId }.wanted()
            val picks = fromSearches.ifEmpty { safe { innerTube.homeSongs() } }.wanted()
            return@coroutineScope YtHomeFeed(quickPicks = picks.take(QUICK_PICKS), isColdStart = fromSearches.isEmpty())
        }
        val now = System.currentTimeMillis()
        val weight = { playedAt: Long -> exp(-(now - playedAt) / DAY_MS / 7.0) }

        val songScores = listens.groupBy { it.song.videoId }
            .mapValues { (_, plays) -> plays.sumOf { weight(it.playedAt) } }
        val songsById = listens.associate { it.song.videoId to it.song }
        val seedSongs = songScores.entries.sortedByDescending { it.value }.take(SEED_SONGS).mapNotNull { songsById[it.key] }

        val artistScores = listens.flatMap { listen -> listen.song.artists.map { it.name to weight(listen.playedAt) } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }
        val seedArtists = artistScores.entries.sortedByDescending { it.value }.take(SEED_ARTISTS).map { it.key }

        val radios = seedSongs.map { seed -> async { seed to safe { innerTube.radio(seed.videoId) }.drop(1).wanted() } }.awaitAll()
        val artistPages = seedArtists.map { name ->
            async {
                safeOrNull {
                    val match = innerTube.search(name).artists.firstOrNull() ?: return@safeOrNull null
                    innerTube.artist(match.browseId).let { it.copy(topSongs = it.topSongs.wanted()) }
                }
            }
        }.awaitAll().filterNotNull()

        val recentlyHeard = listens.filter { now - it.playedAt < 7 * DAY_MS }.map { it.song.videoId }.toSet()

        // Rank: one point per seed that suggests a song, plus a bonus for appearing early in a radio.
        val candidateScores = HashMap<String, Double>()
        val candidates = HashMap<String, YtSong>()
        radios.forEach { (_, radio) ->
            radio.forEachIndexed { index, song ->
                if (song.videoId in recentlyHeard) return@forEachIndexed
                candidates.putIfAbsent(song.videoId, song)
                candidateScores[song.videoId] = (candidateScores[song.videoId] ?: 0.0) + 1.0 + (1.0 - index / 50.0)
            }
        }
        // Songs matching the user's searches and favourite artists get a boost.
        val interest = interestProfile.searchInterest()
        candidates.forEach { (id, song) ->
            candidateScores[id] = (candidateScores[id] ?: 0.0) + 0.5 * interest.song(song)
        }
        val suggested = candidateScores.entries.sortedByDescending { it.value }.mapNotNull { candidates[it.key] }
        val known = PlayedMix.pick(
            entries = safe { listeningHistory.played() }.mapNotNull { played ->
                val song = played.youTube?.takeUnless(notInterested::hides) ?: return@mapNotNull null
                PlayedMix.Entry(song, song.artists.firstOrNull()?.name.orEmpty(), played.plays, played.lastPlayedAt)
            },
            rotationSize = PICKS_ROTATION,
            buriedSize = PICKS_BURIED,
            maxPerArtist = MAX_PER_ARTIST,
            now = now,
            random = Random(),
        )
        val fromArtists = PlayedMix.alternate(
            *artistPages.map { page -> page.topSongs.filter { !it.isUserUpload && it.videoId !in recentlyHeard } }.toTypedArray()
        ).take(PICKS_FROM_ARTISTS)
        val perArtist = HashMap<String, Int>()
        val quickPicks = (PlayedMix.alternate(known.rotation, known.buried, fromArtists) + suggested)
            .distinctBy { songKey(it.title, it.artists.firstOrNull()?.name.orEmpty()) }
            .filter { song -> perArtist.merge(song.artists.firstOrNull()?.name.orEmpty(), 1, Int::plus)!! <= MAX_PER_ARTIST }
            .take(QUICK_PICKS)

        val shelves = buildList {
            radios.take(2).forEach { (seed, radio) ->
                val songs = radio.filter { it.videoId !in recentlyHeard }.take(SHELF_SIZE)
                if (songs.isNotEmpty()) add(YtShelf("Because you listened to ${seed.title}", songs))
            }
            artistPages.take(SHELF_ARTISTS).forEach { page ->
                val songs = page.topSongs.take(SHELF_SIZE)
                if (songs.isNotEmpty()) add(YtShelf("More from ${page.artist.name}", songs))
            }
        }

        YtHomeFeed(
            quickPicks = quickPicks,
            shelves = shelves,
            recent = allListens.map { it.song }.distinctBy { it.videoId }.take(SHELF_SIZE),
            isColdStart = false,
        )
    }

    private suspend fun <T> safe(block: suspend () -> List<T>): List<T> = safeOrNull(block).orEmpty()

    private suspend fun <T> safeOrNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e, "YouTubeRecommender: request failed")
        null
    }

    private companion object {
        const val DAY_MS = 24.0 * 60 * 60 * 1000
        const val CACHE_MS = 6L * 60 * 60 * 1000
        const val REFRESH_AFTER_LISTENS = 5
        const val SEED_SONGS = 5
        const val SEED_ARTISTS = 4
        const val SHELF_ARTISTS = 2
        const val QUICK_PICKS = 20
        const val SHELF_SIZE = 15
        const val MAX_PER_ARTIST = 3
        const val PICKS_ROTATION = 8
        const val PICKS_BURIED = 6
        const val PICKS_FROM_ARTISTS = 6
    }
}
