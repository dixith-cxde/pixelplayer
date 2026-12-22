package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import com.lostf1sh.pixelplayeross.data.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CatalogEntry(val song: YtSong, val seenAt: Long)

/**
 * Every YouTube song the user has queued, played or saved, kept on the device so that ids like
 * `youtube_<videoId>` in play history, mixes and playlists turn back into full songs (title,
 * artists with their YouTube pages, album, artwork). YouTube songs are not in the songs table,
 * so the local library stays local-only.
 */
@OptIn(FlowPreview::class)
@Singleton
class YouTubeSongCatalog @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.filesDir, "youtube_songs.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _entries = MutableStateFlow<Map<String, CatalogEntry>>(emptyMap())

    /** Video id to song. */
    val songs: StateFlow<Map<String, YtSong>> get() = _songs.asStateFlow()
    private val _songs = MutableStateFlow<Map<String, YtSong>>(emptyMap())

    private val favoritesFile = File(context.filesDir, "youtube_favorites.json")
    private val _favorites = MutableStateFlow<Set<String>>(emptySet())

    /** Liked YouTube songs, as `youtube_<videoId>` song ids. */
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun setFavorite(songId: String, isFavorite: Boolean) {
        _favorites.update { if (isFavorite) it + songId else it - songId }
    }

    init {
        _favorites.value = runCatching {
            if (favoritesFile.exists()) json.decodeFromString<List<String>>(favoritesFile.readText()).toSet() else emptySet()
        }.getOrDefault(emptySet())
        _favorites.drop(1).debounce(300).onEach { ids ->
            runCatching { favoritesFile.writeText(json.encodeToString(ids.toList())) }
                .onFailure { Timber.w(it, "YouTubeSongCatalog: favorites write failed") }
        }.launchIn(scope)
        // Small file read once at start-up: lookups right after launch (history, playlists) need it.
        val loaded = runCatching {
            if (file.exists()) json.decodeFromString<List<CatalogEntry>>(file.readText()) else emptyList()
        }.getOrElse { Timber.w(it, "YouTubeSongCatalog: read failed"); emptyList() }
        _entries.value = loaded.associateBy { it.song.videoId }
        _songs.value = _entries.value.mapValues { it.value.song }
        _entries.drop(1).debounce(1_000).onEach { entries ->
            runCatching { file.writeText(json.encodeToString(entries.values.sortedByDescending { it.seenAt }.toList())) }
                .onFailure { Timber.w(it, "YouTubeSongCatalog: write failed") }
        }.launchIn(scope)
    }

    /** Adds or refreshes songs. Details already known (artist and album pages) are kept. */
    fun remember(songs: Collection<YtSong>) {
        if (songs.isEmpty()) return
        val now = System.currentTimeMillis()
        _entries.update { current ->
            val merged = current.toMutableMap()
            songs.forEach { song ->
                val known = current[song.videoId]?.song
                merged[song.videoId] = CatalogEntry(known?.mergedWith(song) ?: song, now)
            }
            if (merged.size > MAX_SONGS) {
                merged.values.sortedBy { it.seenAt }.take(merged.size - MAX_SONGS)
                    .forEach { merged.remove(it.song.videoId) }
            }
            merged
        }
        _songs.value = _entries.value.mapValues { it.value.song }
    }

    fun get(videoId: String): YtSong? = _songs.value[videoId]

    /** Full YouTube song for a `youtube_<id>` song id, or null for any other id. */
    fun songForId(songId: String): Song? =
        YouTubeSongUri.parseMediaId(songId)?.let { get(it) }?.toSong()

    fun ytSongForId(songId: String): YtSong? = YouTubeSongUri.parseMediaId(songId)?.let(::get)

    private fun YtSong.mergedWith(newer: YtSong): YtSong = newer.copy(
        title = newer.title.ifBlank { title },
        // A fan upload's artist comes from its title (no page), and should replace the channel name.
        artists = if (newer.isUserUpload || newer.artists.any { it.id.isNotBlank() } || artists.isEmpty()) newer.artists else artists,
        album = newer.album?.takeIf { it.id.isNotBlank() } ?: album ?: newer.album,
        durationMs = newer.durationMs.takeIf { it > 0 } ?: durationMs,
        thumbnail = newer.thumbnail ?: thumbnail,
        videoType = newer.videoType ?: videoType,
    )

    private companion object {
        const val MAX_SONGS = 20_000
    }
}
