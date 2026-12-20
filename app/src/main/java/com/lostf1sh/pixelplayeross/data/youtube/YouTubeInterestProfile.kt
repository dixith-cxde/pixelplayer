package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.min

@Serializable
data class YtSearchEntry(val query: String, val searchedAt: Long)

/**
 * A small on-device interest profile built from the user's YouTube searches and plays. It never
 * leaves the phone. It only re-orders what YouTube returns: songs and artists you search for or
 * play move up, while YouTube's own relevance order still counts.
 */
@Singleton
class YouTubeInterestProfile @Inject constructor(
    @ApplicationContext context: Context,
    private val listenStore: YouTubeListenStore,
) {
    private val file = File(context.filesDir, "youtube_searches.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var searches: List<YtSearchEntry> = emptyList()

    private val _recentSearches = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    /** Saved search history, newest first. */
    val recentSearches: kotlinx.coroutines.flow.StateFlow<List<String>> = _recentSearches

    init {
        scope.launch {
            mutex.withLock {
                searches = runCatching { json.decodeFromString<List<YtSearchEntry>>(file.readText()) }.getOrDefault(emptyList())
                _recentSearches.value = recentQueries
            }
        }
    }

    val recentQueries: List<String> get() = searches.map { it.query }.distinct()

    fun removeSearch(query: String) {
        scope.launch {
            mutex.withLock {
                searches = searches.filter { it.query != query }
                _recentSearches.value = recentQueries
                runCatching { file.writeText(json.encodeToString(searches)) }
            }
        }
    }

    /**
     * Records a finished search. Search runs while typing, so a query that extends the previous one
     * within a minute ("ari" -> "arijit") replaces it instead of adding a new entry.
     */
    fun recordSearch(rawQuery: String) {
        val query = normalize(rawQuery).takeIf { it.length >= 3 } ?: return
        scope.launch {
            mutex.withLock {
                val now = System.currentTimeMillis()
                val last = searches.firstOrNull()
                val base = if (last != null && now - last.searchedAt < 60_000 &&
                    (query.startsWith(last.query) || last.query.startsWith(query))
                ) searches.drop(1) else searches
                searches = (listOf(YtSearchEntry(query, now)) + base.filter { it.query != query }).take(MAX_SEARCHES)
                _recentSearches.value = recentQueries
                runCatching { file.writeText(json.encodeToString(searches)) }
            }
        }
    }

    /** Interest weights, computed once per ranking call. */
    private class Snapshot(
        val songWeights: Map<String, Double>,
        val artistWeights: Map<String, Double>,
        val queryWeights: List<Pair<List<String>, Double>>,
    )

    private fun snapshot(): Snapshot {
        val now = System.currentTimeMillis()
        val listens = listenStore.listens.value
        val songWeights = HashMap<String, Double>()
        val artistWeights = HashMap<String, Double>()
        listens.forEach { listen ->
            val w = decay(now - listen.playedAt, LISTEN_HALF_LIFE_DAYS)
            songWeights.merge(listen.song.videoId, w, Double::plus)
            listen.song.artists.forEach { artistWeights.merge(normalize(it.name), w, Double::plus) }
        }
        val queryWeights = searches.map { tokens(it.query) to decay(now - it.searchedAt, SEARCH_HALF_LIFE_DAYS) }
        return Snapshot(songWeights, artistWeights, queryWeights)
    }

    private fun Snapshot.affinity(text: String, artistNames: List<String>, videoId: String? = null): Double {
        val haystack = normalize(text)
        val searchScore = queryWeights.sumOf { (queryTokens, w) ->
            if (queryTokens.isNotEmpty() && queryTokens.all { haystack.contains(it) }) w else 0.0
        }
        val artistScore = artistNames.sumOf { artistWeights[normalize(it)] ?: 0.0 }
        val songScore = videoId?.let { songWeights[it] } ?: 0.0
        return min(searchScore, 3.0) + min(artistScore, 3.0) + min(songScore, 2.0)
    }

    /** Re-ranks search results: interest score minus a small penalty for YouTube's own position. */
    fun rank(result: YtSearchResult): YtSearchResult {
        val s = snapshot()
        return YtSearchResult(
            songs = result.songs.rankedBy { song ->
                s.affinity("${song.title} ${song.artistText}", song.artists.map { it.name }, song.videoId)
            },
            albums = result.albums.rankedBy { s.affinity("${it.title} ${it.subtitle}", emptyList()) },
            artists = result.artists.rankedBy { s.affinity(it.name, listOf(it.name)) },
        )
    }

    /** Interest score for one song, used to boost recommendation candidates. */
    fun songAffinity(song: YtSong): Double = snapshot().affinity(
        "${song.title} ${song.artistText}", song.artists.map { it.name }, song.videoId
    )

    private fun <T> List<T>.rankedBy(score: (T) -> Double): List<T> =
        withIndex().sortedByDescending { (index, item) -> score(item) - index * POSITION_PENALTY }.map { it.value }

    private fun decay(ageMs: Long, halfLifeDays: Double): Double =
        exp(-ageMs / DAY_MS * (Math.log(2.0) / halfLifeDays))

    private fun tokens(query: String): List<String> = query.split(' ').filter { it.length >= 2 }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(NON_WORD, " ").trim().replace(SPACES, " ")

    private companion object {
        const val MAX_SEARCHES = 200
        const val DAY_MS = 24.0 * 60 * 60 * 1000
        const val LISTEN_HALF_LIFE_DAYS = 14.0
        const val SEARCH_HALF_LIFE_DAYS = 30.0
        /** Roughly: one unit of interest lifts an item about 12 places. */
        const val POSITION_PENALTY = 0.08
        val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
        val SPACES = Regex("\\s+")
    }
}
