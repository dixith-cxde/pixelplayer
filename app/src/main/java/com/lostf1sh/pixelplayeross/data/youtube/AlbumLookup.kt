package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.stats.PlaybackStatsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Finds the album of songs tagged without one ("Unknown album", blank), by searching YouTube
 * Music for the title and artist. A result only counts when both its title and one of its
 * artists match the song, so a wrong album is never shown; without a match the song keeps
 * its unknown album.
 *
 * Answers, found or not, are kept on the device: each song costs at most one search, and a
 * miss is retried after [MISS_RETRY_MS].
 */
@Singleton
class AlbumLookup @Inject constructor(
    @ApplicationContext context: Context,
    private val innerTube: InnerTubeClient,
    private val catalog: YouTubeSongCatalog,
) {
    @Serializable
    private data class Entry(val album: String? = null, val albumId: String = "", val checkedAt: Long)

    private val file = File(context.filesDir, "album_lookup.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cache: MutableMap<String, Entry>? = null

    /**
     * [songs] with the albums found filled in. Only the first [limit] songs without an album
     * are searched (pass them most played first); the rest come back unchanged.
     */
    suspend fun fillMissingAlbums(songs: List<Song>, limit: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val missing = songs.filter { PlaybackStatsRepository.isPlaceholderAlbum(it.album) && it.title.isNotBlank() }
        if (missing.isEmpty()) return@withContext songs
        val entries = loadCache()
        val now = System.currentTimeMillis()

        val toSearch = missing
            .filter { song -> entries[key(song)]?.let { it.album == null && now - it.checkedAt > MISS_RETRY_MS } ?: true }
            .take(limit)
        if (toSearch.isNotEmpty()) {
            val gate = Semaphore(4)
            val found = coroutineScope {
                toSearch.map { song -> async { gate.withPermit { song to search(song) } } }.awaitAll()
            }
            mutex.withLock {
                found.forEach { (song, match) ->
                    entries[key(song)] = Entry(album = match?.name, albumId = match?.id.orEmpty(), checkedAt = now)
                }
                save(entries)
            }
            rememberInCatalog(found)
        }

        songs.map { song ->
            if (!PlaybackStatsRepository.isPlaceholderAlbum(song.album)) return@map song
            val album = entries[key(song)]?.album ?: return@map song
            song.copy(album = album)
        }
    }

    private suspend fun search(song: Song): YtRef? {
        val artist = song.displayArtist.takeUnless { it.isBlank() || it.equals("YouTube", ignoreCase = true) }
        val query = listOfNotNull(song.title, artist).joinToString(" ")
        val results = try {
            innerTube.searchSongs(query)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (e: Exception) {
            Timber.w(e, "AlbumLookup: search failed for %s", query)
            return null
        }
        val wantedTitle = normalize(song.title)
        val wantedArtists = song.artistNames().map(::normalize).filter { it.isNotEmpty() }
        return results.take(6).firstNotNullOfOrNull { result ->
            val album = result.album?.takeIf { it.name.isNotBlank() } ?: return@firstNotNullOfOrNull null
            val title = normalize(result.title)
            val titleMatches = title == wantedTitle ||
                (title.length >= 4 && wantedTitle.length >= 4 && (title.startsWith(wantedTitle) || wantedTitle.startsWith(title)))
            val resultArtists = result.artists.map { normalize(it.name) }
            val artistMatches = wantedArtists.isEmpty() ||
                resultArtists.any { r -> wantedArtists.any { w -> r == w || r.contains(w) || w.contains(r) } }
            album.takeIf { titleMatches && artistMatches }
        }
    }

    /** YouTube songs keep the album they were found with, so other screens show it too. */
    private fun rememberInCatalog(found: List<Pair<Song, YtRef?>>) {
        val updates = found.mapNotNull { (song, album) ->
            album ?: return@mapNotNull null
            catalog.ytSongForId(song.id)?.takeIf { it.album == null }?.copy(album = album)
        }
        if (updates.isNotEmpty()) catalog.remember(updates)
    }

    private fun Song.artistNames(): List<String> =
        artists.map { it.name }.ifEmpty { displayArtist.split(',', '&').map(String::trim) }
            .filterNot { it.isBlank() || it.equals("YouTube", ignoreCase = true) }

    private fun key(song: Song): String = normalize(song.title) + "|" + normalize(song.displayArtist)

    private suspend fun loadCache(): MutableMap<String, Entry> = mutex.withLock {
        cache ?: runCatching {
            if (file.exists()) json.decodeFromString<Map<String, Entry>>(file.readText()).toMutableMap() else null
        }.getOrNull().let { it ?: mutableMapOf() }.also { cache = it }
    }

    private fun save(entries: Map<String, Entry>) {
        runCatching { file.writeText(json.encodeToString(entries)) }
            .onFailure { Timber.w(it, "AlbumLookup: write failed") }
    }

    private companion object {
        const val MISS_RETRY_MS = 7L * 24 * 60 * 60 * 1000
        val BRACKETS = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
        val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
        val MARKS = Regex("\\p{M}+")

        /** Lower case, no accents, brackets ("(Remastered)") or punctuation. */
        fun normalize(text: String): String =
            Normalizer.normalize(text.replace(BRACKETS, ""), Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .replace(NON_WORD, " ")
                .trim()
    }
}
