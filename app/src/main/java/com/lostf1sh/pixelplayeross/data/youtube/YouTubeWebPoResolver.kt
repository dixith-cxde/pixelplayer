package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import com.lostf1sh.pixelplayeross.data.youtube.potoken.BadWebViewException
import com.lostf1sh.pixelplayeross.data.youtube.potoken.PoTokenWebView
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Third way to get a stream: the YouTube Music web player (then the YouTube web player) with a
 * poToken made on the phone by BotGuard. This is what a real browser sends, so it still works on
 * networks where YouTube answers the app clients with "Sign in to confirm you're not a bot".
 * Web stream URLs are signed, so NewPipe deciphers them with YouTube's player script.
 */
@Singleton
class YouTubeWebPoResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val newPipe: YouTubeStreamResolver,
) {
    private data class Session(val generator: PoTokenWebView, val visitorData: String, val streamingPot: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val sessionLock = Mutex()
    @Volatile private var session: Session? = null
    @Volatile private var webViewBroken = false

    suspend fun resolveAudioUrl(videoId: String): String? {
        if (webViewBroken) return null
        val current = runCatching { withTimeout(SESSION_TIMEOUT_MS) { session(forceNew = false) } }
            .onFailure { onSessionError(it) }
            .getOrNull() ?: return null
        val playerPot = runCatching { withTimeout(TOKEN_TIMEOUT_MS) { current.generator.generate(videoId) } }
            .recoverCatching {
                // The WebView may have lost its state (app in the background); start over once.
                android.util.Log.e(TAG, "poToken failed for $videoId, recreating: ${it.message}")
                val fresh = withTimeout(SESSION_TIMEOUT_MS) { session(forceNew = true) }
                withTimeout(TOKEN_TIMEOUT_MS) { fresh.generator.generate(videoId) }
            }
            .onFailure { onSessionError(it) }
            .getOrNull() ?: return null
        val active = session ?: return null
        return withContext(Dispatchers.IO) {
            for (client in CLIENTS) {
                val url = runCatching { requestAudioUrl(client, videoId, active, playerPot) }
                    .onFailure { android.util.Log.e(TAG, "${client.name} failed for $videoId: ${it.message}") }
                    .getOrNull() ?: continue
                if (isPlayable(url, client)) return@withContext url
                android.util.Log.e(TAG, "${client.name} URL refused for $videoId")
            }
            null
        }
    }

    private fun onSessionError(error: Throwable) {
        android.util.Log.e(TAG, "poToken session failed: ${error.message}")
        if (error is BadWebViewException || error.cause is BadWebViewException) webViewBroken = true
    }

    private suspend fun session(forceNew: Boolean): Session = sessionLock.withLock {
        session?.takeIf { !forceNew && !it.generator.isExpired() }?.let { return it }
        session?.generator?.let { old -> withContext(Dispatchers.Main) { old.close() } }
        session = null
        newPipe.ensureReady()
        val visitorData = withContext(Dispatchers.IO) {
            val info = InnertubeClientRequestInfo.ofWebClient()
            info.clientInfo.clientVersion = YoutubeParsingHelper.getClientVersion()
            YoutubeParsingHelper.getVisitorDataFromInnertube(
                info,
                NewPipe.getPreferredLocalization(),
                NewPipe.getPreferredContentCountry(),
                YoutubeParsingHelper.getYouTubeHeaders(),
                YoutubeParsingHelper.YOUTUBEI_V1_URL,
                null,
                false,
            )
        }
        val generator = PoTokenWebView.create(context, okHttpClient)
        // The streaming token must be made exactly once, before any player token.
        val streamingPot = generator.generate(visitorData)
        Session(generator, visitorData, streamingPot).also { session = it }
    }

    private data class Client(val name: String, val id: String, val host: String, val version: () -> String)

    private fun requestAudioUrl(client: Client, videoId: String, s: Session, playerPot: String): String? {
        val version = client.version()
        val signatureTimestamp = YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.name)
                    put("clientVersion", version)
                    put("hl", "en")
                    put("gl", "US")
                    put("visitorData", s.visitorData)
                    put("platform", "DESKTOP")
                    put("userAgent", PoTokenWebView.USER_AGENT)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            putJsonObject("playbackContext") {
                putJsonObject("contentPlaybackContext") {
                    put("signatureTimestamp", signatureTimestamp)
                    put("html5Preference", "HTML5_PREF_WANTS")
                }
            }
            putJsonObject("serviceIntegrityDimensions") { put("poToken", playerPot) }
        }
        val request = Request.Builder()
            .url("https://${client.host}/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", PoTokenWebView.USER_AGENT)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", version)
            .header("X-Goog-Visitor-Id", s.visitorData)
            .header("Origin", "https://${client.host}")
            .header("Referer", "https://${client.host}/")
            .build()
        val body = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            json.parseToJsonElement(response.body.string()) as JsonObject
        }
        val playability = body["playabilityStatus"]?.jsonObject
        val status = playability?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") {
            android.util.Log.e(TAG, "${client.name} $videoId: $status ${playability?.get("reason")?.jsonPrimitive?.contentOrNull}")
            return null
        }
        val returnedId = body["videoDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        if (returnedId != videoId) return null
        val best = body["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray
            ?.map { it.jsonObject }
            ?.filter { it["mimeType"]?.jsonPrimitive?.contentOrNull?.startsWith("audio/") == true }
            ?.maxByOrNull { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?: return null
        val rawUrl = best["url"]?.jsonPrimitive?.contentOrNull ?: decipher(videoId, best) ?: return null
        val url = YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, rawUrl)
        val cpn = YoutubeParsingHelper.generateContentPlaybackNonce()
        return "$url&pot=${s.streamingPot}&cpn=$cpn"
    }

    /** Builds the URL from a `signatureCipher` (url, s = scrambled signature, sp = parameter name). */
    private fun decipher(videoId: String, format: JsonObject): String? {
        val cipher = format["signatureCipher"]?.jsonPrimitive?.contentOrNull ?: return null
        val params = cipher.split('&').associate {
            val (k, v) = it.split('=', limit = 2).let { p -> p[0] to p.getOrElse(1) { "" } }
            k to java.net.URLDecoder.decode(v, "UTF-8")
        }
        val base = params["url"] ?: return null
        val scrambled = params["s"] ?: return null
        val signature = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, scrambled)
        return "$base&${params["sp"] ?: "signature"}=${java.net.URLEncoder.encode(signature, "UTF-8")}"
    }

    private fun isPlayable(url: String, client: Client): Boolean = runCatching {
        okHttpClient.newCall(
            Request.Builder().url(url).apply { headersFor(url).orEmpty().forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=0-1").build()
        ).execute().use { it.code == 200 || it.code == 206 }
    }.getOrDefault(false)

    companion object {
        private const val TAG = "YouTubeWebPoResolver"
        private val JSON_TYPE = "application/json".toMediaType()
        private const val SESSION_TIMEOUT_MS = 20_000L
        private const val TOKEN_TIMEOUT_MS = 8_000L

        private val CLIENTS = listOf(
            Client("WEB_REMIX", "67", "music.youtube.com") { YoutubeParsingHelper.getYoutubeMusicClientVersion() },
            Client("WEB", "1", "www.youtube.com") { YoutubeParsingHelper.getClientVersion() },
        )

        /** Headers a stream URL from these clients must be fetched with, or null if it isn't one. */
        fun headersFor(streamUrl: String): Map<String, String>? {
            val origin = when (android.net.Uri.parse(streamUrl).getQueryParameter("c")) {
                "WEB_REMIX" -> "https://music.youtube.com"
                "WEB" -> "https://www.youtube.com"
                else -> return null
            }
            return mapOf("User-Agent" to PoTokenWebView.USER_AGENT, "Origin" to origin, "Referer" to "$origin/")
        }
    }
}
