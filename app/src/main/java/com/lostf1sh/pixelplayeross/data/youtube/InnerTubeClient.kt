package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.awaitAll
import timber.log.Timber
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Minimal YouTube Music InnerTube client (the WEB_REMIX client the music.youtube.com site uses).
 *
 * Responses are parsed by walking the JSON for the few renderer types that carry items, rather
 * than by fixed paths, so small layout changes on YouTube's side don't break every screen.
 */
@Singleton
class InnerTubeClient @Inject constructor(private val okHttpClient: OkHttpClient) {

    /**
     * Songs, albums and artists for [query]. A part that fails twice is left empty, so the others
     * still show; throws only when nothing could be loaded.
     */
    suspend fun search(query: String): YtSearchResult = coroutineScope {
        val parts = listOf(PARAMS_SONGS, PARAMS_ALBUMS, PARAMS_ARTISTS)
            .map { params -> async { searchPart(query, params) } }
            .awaitAll()
        parts.firstNotNullOfOrNull { it.exceptionOrNull() }
            ?.let { error -> if (parts.all { it.isFailure }) throw error }
        val (songs, albums, artists) = parts.map { it.getOrDefault(emptyList()) }
        YtSearchResult(
            songs = songs.filterIsInstance<YtSong>(),
            albums = albums.filterIsInstance<YtAlbum>(),
            artists = artists.filterIsInstance<YtArtist>(),
            isComplete = parts.all { it.isSuccess },
        )
    }

    /** What YouTube Music suggests while typing [input], best first. */
    suspend fun searchSuggestions(input: String): List<String> =
        post("music/get_search_suggestions") { put("input", input) }
            .findAll("searchSuggestionRenderer")
            .map { item -> item["suggestion"].runs().joinToString("") { it.text().orEmpty() }.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private suspend fun searchPart(query: String, params: String): Result<List<Any>> {
        suspend fun load() = parseItems(post("search") { put("query", query); put("params", params) })
        return try {
            Result.success(load())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.e(e, "YouTube search failed, trying once more")
            delay(SEARCH_RETRY_DELAY_MS)
            try {
                Result.success(load())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "YouTube search failed again")
                Result.failure(e)
            }
        }
    }

    /** Song results only: one request instead of the three [search] makes. */
    suspend fun searchSongs(query: String): List<YtSong> =
        parseItems(post("search") { put("query", query); put("params", PARAMS_SONGS) }).filterIsInstance<YtSong>()

    /** YouTube Music's radio for a song: the "similar songs" queue. The seed song comes first. */
    suspend fun radio(videoId: String): List<YtSong> = radioPage(videoId).songs

    /**
     * One page (about 50 songs) of the radio for [videoId], the same "RDAMVM" queue YouTube Music
     * plays after a song. Pass the previous page's [YtRadioPage.continuation] to get the next page
     * of that same radio, the way YouTube Music keeps extending it, instead of starting a new one.
     */
    suspend fun radioPage(videoId: String, continuation: String? = null): YtRadioPage {
        val response = post("next") {
            if (continuation != null) put("continuation", continuation) else put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
            put("enablePersistentPlaylistPanel", true)
        }
        val songs = response.findAll("playlistPanelVideoRenderer").mapNotNull(::parsePanelVideo).distinctBy { it.videoId }
        val next = response.findAll("nextRadioContinuationData").firstOrNull()?.string("continuation")
            ?: response.findAll("nextContinuationData").firstOrNull()?.string("continuation")
        return YtRadioPage(songs, next)
    }

    suspend fun album(browseId: String): YtAlbumPage {
        val response = post("browse") { put("browseId", browseId) }
        val header = response.firstObject("musicResponsiveHeaderRenderer") ?: response.firstObject("musicDetailHeaderRenderer")
        val title = header?.get("title").runs().firstOrNull()?.text().orEmpty()
        val artistRuns = (header?.get("straplineTextOne") ?: header?.get("subtitle")).runs()
        val artists = artistRuns.refs("UC").ifEmpty {
            artistRuns.firstOrNull()?.text()?.let { listOf(YtRef("", it)) }.orEmpty()
        }
        val thumbnail = header?.thumbnail()
        val subtitle = header?.get("subtitle").runs().joinToString("") { it.text().orEmpty() }
        val albumRef = YtRef(browseId, title)
        val songs = response.findAll("musicResponsiveListItemRenderer")
            .mapNotNull(::parseItem)
            .filterIsInstance<YtSong>()
            .map { it.copy(album = albumRef, artists = it.artists.ifEmpty { artists }, thumbnail = thumbnail) }
        return YtAlbumPage(YtAlbum(browseId, title, subtitle, thumbnail), songs)
    }

    suspend fun artist(browseId: String): YtArtistPage {
        val response = post("browse") { put("browseId", browseId) }
        val header = response.firstObject("musicImmersiveHeaderRenderer") ?: response.firstObject("musicVisualHeaderRenderer")
        val name = header?.get("title").runs().firstOrNull()?.text().orEmpty()
        val items = (response.findAll("musicResponsiveListItemRenderer") + response.findAll("musicTwoRowItemRenderer"))
            .mapNotNull(::parseItem)
        val artistRef = YtRef(browseId, name)
        // The songs shelf links its full list ("See all") as a playlist.
        val songsPlaylistId = response.findAll("musicShelfRenderer").firstNotNullOfOrNull { shelf ->
            (shelf.obj("bottomEndpoint") ?: shelf["title"].runs().firstOrNull())
                ?.firstObject("browseEndpoint")?.string("browseId")?.takeIf { it.startsWith("VL") }
        }
        return YtArtistPage(
            artist = YtArtist(browseId, name, header?.thumbnail()),
            topSongs = items.filterIsInstance<YtSong>().map { it.copy(artists = it.artists.ifEmpty { listOf(artistRef) }) }
                // A song can be on the page as its video too; the lists need each one once.
                .distinctBy { it.videoId },
            albums = items.filterIsInstance<YtAlbum>().distinctBy { it.browseId },
            similarArtists = items.filterIsInstance<YtArtist>().filter { it.browseId != browseId }.distinctBy { it.browseId },
            songsPlaylistId = songsPlaylistId,
        )
    }

    /** A playlist page ([browseId] starts with "VL"): its first page of songs, about 100. */
    suspend fun playlist(browseId: String): YtPlaylistPage {
        val response = post("browse") { put("browseId", browseId) }
        val header = response.firstObject("musicResponsiveHeaderRenderer")
            ?: response.firstObject("musicDetailHeaderRenderer")
            ?: response.firstObject("musicEditablePlaylistDetailHeaderRenderer")
        val title = header?.get("title").runs().firstOrNull()?.text().orEmpty()
        val subtitle = (header?.get("straplineTextOne") ?: header?.get("subtitle")).runs()
            .joinToString("") { it.text().orEmpty() }
        val songs = parseItems(response).filterIsInstance<YtSong>().distinctBy { it.videoId }
        return YtPlaylistPage(YtPlaylist(browseId, title, subtitle, header?.thumbnail() ?: songs.firstOrNull()?.thumbnail), songs)
    }

    /** Songs from YouTube Music's own (signed-out) home feed: used when there is no listening history. */
    suspend fun homeSongs(): List<YtSong> {
        val response = post("browse") { put("browseId", "FEmusic_home") }
        return (response.findAll("musicResponsiveListItemRenderer") + response.findAll("musicTwoRowItemRenderer"))
            .mapNotNull(::parseItem)
            .filterIsInstance<YtSong>()
            .distinctBy { it.videoId }
    }

    // region transport

    private suspend fun post(endpoint: String, body: JsonObjectBuilder.() -> Unit): JsonObject = withContext(Dispatchers.IO) {
        val locale = Locale.getDefault()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", CLIENT_NAME)
                    put("clientVersion", CLIENT_VERSION)
                    put("hl", locale.language.ifBlank { "en" })
                    put("gl", locale.country.ifBlank { "US" })
                }
            }
            body()
        }
        val request = Request.Builder()
            .url("$BASE_URL$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("X-YouTube-Client-Name", CLIENT_ID)
            .header("X-YouTube-Client-Version", CLIENT_VERSION)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("User-Agent", USER_AGENT)
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("InnerTube $endpoint failed: HTTP ${response.code}")
            json.parseToJsonElement(response.body.string()) as JsonObject
        }
    }

    // endregion

    // region parsing

    private fun parseItems(response: JsonObject): List<Any> =
        response.findAll("musicResponsiveListItemRenderer").mapNotNull(::parseItem)

    /** Parses a list item or a two-row (card) item into a [YtSong], [YtAlbum] or [YtArtist]. */
    private fun parseItem(item: JsonObject): Any? {
        val flexColumns = (item["flexColumns"] as? JsonArray)?.map {
            (it as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text").runs()
        }
        val titleRun: JsonObject
        val detailRuns: List<JsonObject>
        if (flexColumns != null) {
            titleRun = flexColumns.firstOrNull()?.firstOrNull() ?: return null
            val fixedRuns = (item["fixedColumns"] as? JsonArray).orEmpty().flatMap {
                (it as? JsonObject)?.obj("musicResponsiveListItemFixedColumnRenderer")?.get("text").runs()
            }
            // Columns hold different things (artist, play count, album), so they are kept apart the
            // way YouTube separates parts within one; run together, a play count became an artist.
            detailRuns = (flexColumns.drop(1) + listOf(fixedRuns)).filter { it.isNotEmpty() }
                .reduceOrNull { all, column -> all + PART_SEPARATOR + column }.orEmpty()
        } else {
            titleRun = item["title"].runs().firstOrNull() ?: return null
            detailRuns = item["subtitle"].runs()
        }
        val title = titleRun.text() ?: return null
        val thumbnail = item.thumbnail()
        val videoId = item.obj("playlistItemData")?.string("videoId")
            ?: titleRun.firstObject("watchEndpoint")?.string("videoId")
            ?: item.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: item.obj("overlay")?.firstObject("watchEndpoint")?.string("videoId")
        val browseId = item.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
            ?: titleRun.firstObject("browseEndpoint")?.string("browseId")
        return when {
            videoId != null -> YtSong(
                videoId = videoId,
                title = title,
                artists = parseArtists(detailRuns),
                album = detailRuns.refs("MPREb_").firstOrNull(),
                durationMs = detailRuns.firstNotNullOfOrNull { parseDuration(it.text()) } ?: 0L,
                thumbnail = thumbnail,
                videoType = item.videoType(),
            ).withCleanVideoTitle()
            browseId?.startsWith("MPREb_") == true -> YtAlbum(
                browseId = browseId,
                title = title,
                subtitle = detailRuns.joinToString("") { it.text().orEmpty() },
                thumbnail = thumbnail,
            )
            browseId?.startsWith("UC") == true -> YtArtist(browseId, title, thumbnail)
            browseId?.startsWith("VL") == true -> YtPlaylist(
                browseId = browseId,
                title = title,
                subtitle = detailRuns.joinToString("") { it.text().orEmpty() },
                thumbnail = thumbnail,
            )
            else -> null
        }
    }

    private fun parsePanelVideo(item: JsonObject): YtSong? {
        val videoId = item.string("videoId") ?: return null
        val byline = item["longBylineText"].runs()
        return YtSong(
            videoId = videoId,
            title = item["title"].runs().firstOrNull()?.text() ?: return null,
            artists = parseArtists(byline),
            album = byline.refs("MPREb_").firstOrNull(),
            durationMs = parseDuration(item["lengthText"].runs().firstOrNull()?.text()) ?: 0L,
            thumbnail = item.thumbnail(),
            videoType = item.videoType(),
        ).withCleanVideoTitle()
    }

    private fun JsonObject.videoType(): String? = (firstElement("musicVideoType") as? JsonPrimitive)?.contentOrNull

    /**
     * Artists of a song row. Subtitles read "Artist & Artist • Album • 2:25" (sometimes with a "Song"
     * label first): the artists are the part that links an artist page, or else the first plain part.
     * Every name in that part is kept, linked or not, so "A, B & C" stays three artists instead of
     * dropping the ones without a page.
     */
    private fun parseArtists(runs: List<JsonObject>): List<YtRef> {
        val parts = runs.fold(mutableListOf(mutableListOf<JsonObject>())) { acc, run ->
            if (run.text()?.trim() == "•") acc += mutableListOf<JsonObject>() else acc.last() += run
            acc
        }.filter { part -> part.any { !it.text().isNullOrBlank() } }
        val artistPart = parts.firstOrNull { part -> part.any { it.browseId()?.startsWith("UC") == true } }
            ?: parts.firstOrNull { part ->
                val text = part.joinToString("") { it.text().orEmpty() }.trim()
                part.none { it.browseId()?.startsWith("MPREb_") == true } &&
                    text !in TYPE_LABELS && parseDuration(text) == null && !COUNT_REGEX.matches(text)
            }
            ?: return emptyList()
        return artistPart.mapNotNull { run ->
            val name = run.text()?.trim().orEmpty()
            if (name.isEmpty() || name.lowercase() in ARTIST_JOINERS) return@mapNotNull null
            YtRef(run.browseId()?.takeIf { it.startsWith("UC") }.orEmpty(), name)
        }.distinctBy { it.name.lowercase() }
    }

    private fun JsonObject.browseId(): String? = firstObject("browseEndpoint")?.string("browseId")

    private fun List<JsonObject>.refs(prefix: String): List<YtRef> = mapNotNull { run ->
        val id = run.firstObject("browseEndpoint")?.string("browseId") ?: return@mapNotNull null
        val name = run.text() ?: return@mapNotNull null
        YtRef(id, name).takeIf { id.startsWith(prefix) }
    }

    private fun parseDuration(text: String?): Long? {
        val parts = text?.trim()?.takeIf { DURATION_REGEX.matches(it) }?.split(':') ?: return null
        return parts.fold(0L) { acc, part -> acc * 60 + part.toLong() } * 1000L
    }

    /** Largest thumbnail, upscaled for Google-hosted music art (which encodes the size in the URL). */
    private fun JsonObject.thumbnail(): String? {
        val url = (firstElement("thumbnails") as? JsonArray)?.lastOrNull()
            ?.let { (it as? JsonObject)?.string("url") } ?: return null
        return url.replace(GOOGLE_SIZE_REGEX, "=w544-h544")
    }

    // endregion

    private companion object {
        const val BASE_URL = "https://music.youtube.com/youtubei/v1/"
        const val ORIGIN = "https://music.youtube.com"
        const val CLIENT_NAME = "WEB_REMIX"
        const val CLIENT_ID = "67"
        const val CLIENT_VERSION = "1.20261115.14.00"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val SEARCH_RETRY_DELAY_MS = 500L
        const val PARAMS_SONGS = "EgWKAQIIAWoMEAMQBBAJEA4QChAF"
        const val PARAMS_ALBUMS = "EgWKAQIYAWoMEAMQBBAJEA4QChAF"
        const val PARAMS_ARTISTS = "EgWKAQIgAWoMEAMQBBAJEA4QChAF"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val DURATION_REGEX = Regex("^\\d{1,2}(:\\d{2}){1,2}$")
        val GOOGLE_SIZE_REGEX = Regex("=w\\d+-h\\d+.*$")
        val TYPE_LABELS = setOf("Song", "Video", "Album", "Single", "EP", "Artist", "Playlist")
        val PART_SEPARATOR = buildJsonObject { put("text", " • ") }
        val ARTIST_JOINERS = setOf(",", "&", "and", "x", "feat.", "ft.", "with")
        /** "97K views", "1.2M plays", "3K likes": counts, never an artist. */
        val COUNT_REGEX = Regex("^[\\d.,]+[KMB]? (views|plays|likes|subscribers)$", RegexOption.IGNORE_CASE)
        val json = Json { ignoreUnknownKeys = true }
    }
}

// region JSON helpers

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.text(): String? = string("text")
private fun JsonElement?.runs(): List<JsonObject> =
    ((this as? JsonObject)?.get("runs") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

/** Depth-first: the first value stored under [key] anywhere inside this element. */
private fun JsonElement.firstElement(key: String): JsonElement? = when (this) {
    is JsonObject -> this[key] ?: values.firstNotNullOfOrNull { it.firstElement(key) }
    is JsonArray -> firstNotNullOfOrNull { it.firstElement(key) }
    else -> null
}

private fun JsonElement.firstObject(key: String): JsonObject? = firstElement(key) as? JsonObject

/** Every object stored under [key] anywhere inside this element, in document order. */
private fun JsonElement.findAll(key: String, out: MutableList<JsonObject> = mutableListOf()): List<JsonObject> {
    when (this) {
        is JsonObject -> for ((k, v) in this) {
            if (k == key && v is JsonObject) out += v else v.findAll(key, out)
        }
        is JsonArray -> forEach { it.findAll(key, out) }
        else -> Unit
    }
    return out
}

// endregion
