package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Last fallback when YouTube refuses a song: the same song from JioSaavn (free, no account).
 * Only a match on title, artist and length is used, so covers and remixes are not played.
 * JioSaavn's own server signs the stream link (generateAuthToken); the app holds no key.
 */
@Singleton
class JioSaavnResolver @Inject constructor(private val okHttpClient: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolveAudioUrl(song: YtSong): String? = withContext(Dispatchers.IO) {
        val match = runCatching { findMatch(song) }
            .onFailure { android.util.Log.e(TAG, "Search failed for ${song.title}: ${it.message}") }
            .getOrNull() ?: return@withContext null
        runCatching { streamUrl(match) }
            .onFailure { android.util.Log.e(TAG, "Stream failed for ${song.title}: ${it.message}") }
            .getOrNull()
    }

    private fun findMatch(song: YtSong): String? {
        val results = call(
            "search.getResults",
            "q" to "${song.title} ${song.artists.firstOrNull()?.name.orEmpty()}".trim(),
            "p" to "1",
            "n" to "10",
        )["results"]?.jsonArray ?: return null
        val wantedArtists = song.artists.map { norm(it.name) }.filter(String::isNotEmpty)
        return results.map { it.jsonObject }.firstOrNull { result ->
            val info = result["more_info"]?.jsonObject ?: return@firstOrNull false
            val title = decode(result.str("title"))
            val seconds = info.str("duration")?.toLongOrNull() ?: 0L
            val artists = info["artistMap"]?.jsonObject?.get("primary_artists")?.jsonArray
                ?.mapNotNull { norm(decode(it.jsonObject.str("name"))).takeIf(String::isNotEmpty) }
                .orEmpty()
            sameTitle(title, song.title) &&
                (song.durationMs <= 0 || seconds <= 0 || kotlin.math.abs(seconds * 1000 - song.durationMs) < MAX_LENGTH_DIFF_MS) &&
                artists.any { a -> wantedArtists.any { w -> a.contains(w) || w.contains(a) } } &&
                !info.str("encrypted_media_url").isNullOrEmpty()
        }?.get("more_info")?.jsonObject?.str("encrypted_media_url")
    }

    /** Asks JioSaavn for a playable link, then follows its redirect to the CDN file. */
    private fun streamUrl(encryptedMediaUrl: String): String? {
        val authUrl = call(
            "song.generateAuthToken",
            "url" to encryptedMediaUrl,
            "bitrate" to "320",
        ).str("auth_url") ?: return null
        val request = Request.Builder().url(authUrl).header("Range", "bytes=0-1").build()
        return okHttpClient.newCall(request).execute().use { response ->
            response.request.url.toString().takeIf { response.code == 200 || response.code == 206 }
        }
    }

    private fun call(method: String, vararg params: Pair<String, String>): JsonObject {
        val url = API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("__call", method)
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("api_version", "4")
            .addQueryParameter("ctx", "android")
            .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()
        val body = okHttpClient.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }
        return json.parseToJsonElement(body).jsonObject
    }

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    private fun decode(text: String?): String = text.orEmpty()
        .replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")

    private fun norm(text: String) = text.lowercase().filter(Char::isLetterOrDigit)

    private fun sameTitle(a: String, b: String): Boolean {
        fun clean(t: String) = norm(t.substringBefore(" (").substringBefore(" [").substringBefore(" - "))
        val x = clean(a); val y = clean(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x)) &&
            versionTags(a) == versionTags(b)
    }

    /** Words that mark a different recording (remix, live, instrumental...); both titles must agree. */
    private fun versionTags(title: String): Set<String> {
        val words = title.lowercase().split(Regex("[^a-z0-9]+")).toSet()
        return VERSION_WORDS.filterTo(mutableSetOf()) { it in words }
    }

    private companion object {
        const val TAG = "JioSaavnResolver"
        const val API_URL = "https://www.jiosaavn.com/api.php"
        const val MAX_LENGTH_DIFF_MS = 10_000L
        val VERSION_WORDS = setOf(
            "remix", "live", "instrumental", "karaoke", "cover", "acoustic", "unplugged", "slowed",
            "reverb", "sped", "lofi", "edit", "version", "mix", "reprise", "demo",
        )
    }
}
