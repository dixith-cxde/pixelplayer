package com.lostf1sh.pixelplayeross.data

import android.content.Context
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSongCatalog
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import com.lostf1sh.pixelplayeross.data.youtube.normalizeName
import com.lostf1sh.pixelplayeross.data.youtube.songKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** [key] is the same for a song on the device and its YouTube copy, so hiding one hides both. */
@Serializable
data class HiddenSong(val key: String, val title: String, val artist: String)

/** Songs and artists the user does not want recommended. */
@Serializable
data class HiddenMusic(val songs: List<HiddenSong> = emptyList(), val artists: List<String> = emptyList()) {
    private val songKeys by lazy { songs.mapTo(HashSet()) { it.key } }
    private val artistKeys by lazy { artists.mapTo(HashSet(), ::normalizeName) }

    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty()

    /** [artistNames] are normalized; a hidden artist also hides the songs they feature on. */
    fun hidesKey(songKey: String, artistNames: List<String>): Boolean =
        songKey in songKeys || artistNames.any { it in artistKeys }

    fun hides(title: String, artists: List<String>): Boolean =
        !isEmpty && hidesKey(songKey(title, artists.firstOrNull().orEmpty()), artists.map(::normalizeName))
}

/**
 * What the user marked as "Not interested". It keeps radios, mixes and Quick picks free of it;
 * search, albums, playlists and the library still show everything.
 */
@Singleton
class NotInterestedStore @Inject constructor(
    @ApplicationContext context: Context,
    private val songCatalog: YouTubeSongCatalog,
) {
    private val file = File(context.filesDir, "not_interested.json")
    private val json = Json { ignoreUnknownKeys = true }

    // Read at once: mixes made right after launch must already leave these out.
    private val _hidden = MutableStateFlow(
        runCatching { if (file.exists()) json.decodeFromString<HiddenMusic>(file.readText()) else HiddenMusic() }
            .getOrElse { Timber.e(it, "Not interested: read failed"); HiddenMusic() }
    )
    val hidden: StateFlow<HiddenMusic> = _hidden.asStateFlow()

    init {
        _hidden.drop(1).onEach { value ->
            runCatching { file.writeText(json.encodeToString(value)) }
                .onFailure { Timber.e(it, "Not interested: write failed") }
        }.launchIn(CoroutineScope(SupervisorJob() + Dispatchers.IO))
    }

    fun hides(song: Song): Boolean = _hidden.value.let { !it.isEmpty && it.hides(song.title, artistsOf(song)) }

    fun hides(song: YtSong): Boolean = _hidden.value.hides(song.title, song.artists.map { it.name })

    /** The artist "hide this artist" means for [song]; null when the song has no known artist. */
    fun mainArtist(song: Song): String? =
        artistsOf(song).firstOrNull()?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }

    fun hideSong(song: Song) {
        val artist = artistsOf(song).firstOrNull().orEmpty()
        val entry = HiddenSong(songKey(song.title, artist), song.title, artist)
        _hidden.update { it.copy(songs = listOf(entry) + it.songs.filter { old -> old.key != entry.key }) }
    }

    fun hideArtist(name: String) {
        val key = normalizeName(name)
        if (key.isEmpty()) return
        _hidden.update { it.copy(artists = listOf(name) + it.artists.filter { old -> normalizeName(old) != key }) }
    }

    fun showSong(key: String) = _hidden.update { it.copy(songs = it.songs.filter { song -> song.key != key }) }

    fun showArtist(name: String) {
        val key = normalizeName(name)
        _hidden.update { it.copy(artists = it.artists.filter { old -> normalizeName(old) != key }) }
    }

    /** Lets [song] be recommended again, whether it was hidden itself or through an artist. */
    fun show(song: Song) {
        val artists = artistsOf(song)
        showSong(songKey(song.title, artists.firstOrNull().orEmpty()))
        artists.forEach(::showArtist)
    }

    /** Main artist first. A streamed song's text is one line, "Tyler, The Creator, Kali Uchis", so its catalog entry is used. */
    private fun artistsOf(song: Song): List<String> =
        songCatalog.ytSongForId(song.id)?.artists?.map { it.name }?.ifEmpty { null }
            ?: song.artists.sortedByDescending { it.isPrimary }.map { it.name }.ifEmpty { listOf(song.artist) }
}
