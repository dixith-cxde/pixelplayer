package com.lostf1sh.pixelplayeross.data.youtube

import androidx.compose.runtime.Immutable
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.stream.CloudStreamSecurity
import kotlinx.serialization.Serializable

/** Canonical `youtube://<videoId>` song URIs and the matching `youtube_<videoId>` media ids. */
object YouTubeSongUri {
    const val SCHEME = "youtube"
    private const val PREFIX = "youtube://"
    private const val MEDIA_ID_PREFIX = "youtube_"

    fun build(videoId: String): String = PREFIX + videoId
    fun mediaId(videoId: String): String = MEDIA_ID_PREFIX + videoId

    fun parseId(uri: String?): String? = uri
        ?.takeIf { it.startsWith(PREFIX) }
        ?.removePrefix(PREFIX)
        ?.substringBefore('?')
        ?.takeIf(CloudStreamSecurity::validateYouTubeVideoId)

    fun parseMediaId(mediaId: String?): String? = mediaId
        ?.takeIf { it.startsWith(MEDIA_ID_PREFIX) }
        ?.removePrefix(MEDIA_ID_PREFIX)
        ?.takeIf(CloudStreamSecurity::validateYouTubeVideoId)
}

@Immutable
@Serializable
data class YtRef(val id: String, val name: String)

@Immutable
@Serializable
data class YtSong(
    val videoId: String,
    val title: String,
    val artists: List<YtRef> = emptyList(),
    val album: YtRef? = null,
    val durationMs: Long = 0L,
    val thumbnail: String? = null,
    /** YouTube Music's kind of upload: MUSIC_VIDEO_TYPE_ATV (song), _OMV (official video), _UGC (fan upload). */
    val videoType: String? = null,
) {
    val artistText: String get() = artists.joinToString(", ") { it.name }

    /** Uploaded by a fan channel rather than the artist or label: the channel is not the artist. */
    val isUserUpload: Boolean get() = videoType == VIDEO_TYPE_USER_UPLOAD

    /**
     * Same song with video noise taken off the title ("(Official Video)", "[Lyrics]"). For a fan
     * upload titled "Artist - Song", the artist comes from the title instead of the channel name,
     * so lyrics lookups and the player show the real artist.
     */
    fun withCleanVideoTitle(): YtSong {
        if (videoType != VIDEO_TYPE_USER_UPLOAD && videoType != VIDEO_TYPE_OFFICIAL_VIDEO) return this
        var cleanTitle = title.replace(VIDEO_NOISE_REGEX, "").trim().ifBlank { title }
        var cleanArtists = artists
        if (videoType == VIDEO_TYPE_USER_UPLOAD) {
            val match = ARTIST_TITLE_REGEX.matchEntire(cleanTitle)
            val artistPart = match?.groupValues?.get(1)?.trim().orEmpty()
            val titlePart = match?.groupValues?.get(2)?.trim().orEmpty()
            if (artistPart.isNotEmpty() && titlePart.isNotEmpty()) {
                cleanTitle = titlePart
                cleanArtists = artistPart.split(ARTIST_SPLIT_REGEX).map(String::trim).filter(String::isNotEmpty)
                    .map { YtRef("", it) }
            } else {
                cleanArtists = artists.map { it.copy(name = it.name.removeSuffix(" - Topic").replace(VEVO_REGEX, "").trim()) }
            }
        }
        return copy(title = cleanTitle, artists = cleanArtists)
    }

    companion object {
        const val VIDEO_TYPE_USER_UPLOAD = "MUSIC_VIDEO_TYPE_UGC"
        const val VIDEO_TYPE_OFFICIAL_VIDEO = "MUSIC_VIDEO_TYPE_OMV"
        private val VIDEO_NOISE_REGEX = Regex(
            "\\s*[(\\[][^)\\]]*\\b(official|video|audio|lyrics?|visuali[sz]er|mv|hd|hq|4k)\\b[^)\\]]*[)\\]]",
            RegexOption.IGNORE_CASE,
        )
        private val ARTIST_TITLE_REGEX = Regex("^(.+?)\\s+[-–—]\\s+(.+)$")
        private val ARTIST_SPLIT_REGEX = Regex("\\s*(?:,|&|\\s+x\\s+|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+)\\s*", RegexOption.IGNORE_CASE)
        private val VEVO_REGEX = Regex("VEVO$")
    }

    fun toSong(): Song = Song(
        id = YouTubeSongUri.mediaId(videoId),
        title = title,
        artist = artistText.ifBlank { "YouTube" },
        artistId = -1L,
        album = album?.name.orEmpty(),
        albumId = -1L,
        path = "",
        contentUriString = YouTubeSongUri.build(videoId),
        albumArtUriString = thumbnail,
        duration = durationMs,
        mimeType = null,
        bitrate = null,
        sampleRate = null,
    )
}

@Immutable
data class YtAlbum(val browseId: String, val title: String, val subtitle: String, val thumbnail: String?)

@Immutable
data class YtArtist(val browseId: String, val name: String, val thumbnail: String?)

@Immutable
data class YtSearchResult(
    val songs: List<YtSong> = emptyList(),
    val albums: List<YtAlbum> = emptyList(),
    val artists: List<YtArtist> = emptyList(),
    /** False when songs, albums or artists could not be loaded. */
    val isComplete: Boolean = true,
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

/**
 * Search results in the order they are shown: artists, then either [focusArtist]'s top songs first
 * (the search was for the artist) or the matching songs first, then albums, then [moreSongs],
 * which YouTube returned but which don't match the words searched for.
 */
@Immutable
data class YtSearchPage(
    val artists: List<YtArtist> = emptyList(),
    val songs: List<YtSong> = emptyList(),
    val focusArtist: YtArtist? = null,
    val focusArtistFirst: Boolean = false,
    val focusSongs: List<YtSong> = emptyList(),
    val albums: List<YtAlbum> = emptyList(),
    val moreSongs: List<YtSong> = emptyList(),
) {
    val isEmpty: Boolean
        get() = artists.isEmpty() && songs.isEmpty() && focusSongs.isEmpty() && albums.isEmpty() && moreSongs.isEmpty()

    /** The same page without songs whose [songKey] is in [keys]: those already listed from the library. */
    internal fun without(keys: Set<String>): YtSearchPage {
        if (keys.isEmpty()) return this
        fun List<YtSong>.rest() = filter { songKey(it.title, it.artists.firstOrNull()?.name.orEmpty()) !in keys }
        return copy(songs = songs.rest(), focusSongs = focusSongs.rest(), moreSongs = moreSongs.rest())
    }
}

@Immutable
data class YtAlbumPage(val album: YtAlbum, val songs: List<YtSong>)

@Immutable
data class YtArtistPage(
    val artist: YtArtist,
    val topSongs: List<YtSong>,
    val albums: List<YtAlbum>,
    val similarArtists: List<YtArtist>,
    /** The playlist behind the songs shelf's "See all": every song of the artist. */
    val songsPlaylistId: String? = null,
)

/** A YouTube Music playlist; [browseId] starts with "VL". */
@Immutable
data class YtPlaylist(val browseId: String, val title: String, val subtitle: String, val thumbnail: String?)

@Immutable
data class YtPlaylistPage(val playlist: YtPlaylist, val songs: List<YtSong>)

/** One page of a song radio, and the token for the page after it (null when the radio has ended). */
@Immutable
data class YtRadioPage(val songs: List<YtSong>, val continuation: String?)

@Immutable
data class YtShelf(val title: String, val songs: List<YtSong>)

@Immutable
data class YtHomeFeed(
    val quickPicks: List<YtSong> = emptyList(),
    val shelves: List<YtShelf> = emptyList(),
    val recent: List<YtSong> = emptyList(),
    val isColdStart: Boolean = true,
)
