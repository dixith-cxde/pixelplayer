package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Second way to get a stream: asks YouTube's player endpoint directly as a client whose stream
 * URLs need no signature deciphering. Clients are tried in order; the first playable audio wins.
 * Used when NewPipeExtractor fails, is slow, or its URL stops working mid-session.
 */
@Singleton
class YouTubeBackupResolver @Inject constructor(private val okHttpClient: OkHttpClient) {

    private data class Client(
        val name: String,
        val id: String,
        val version: String,
        val userAgent: String,
        val extra: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolveAudioUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        for (client in CLIENTS) {
            val url = runCatching { requestAudioUrl(client, videoId) }
                .onFailure { android.util.Log.e(TAG, "${client.name} failed for $videoId: ${it.message}") }
                .getOrNull()
            if (url != null && isPlayable(url, client.userAgent)) return@withContext url
            if (url != null) android.util.Log.e(TAG, "${client.name} URL refused for $videoId")
        }
        null
    }

    /** A 2-byte range request: YouTube refuses some clients' URLs (403) even though it issued them. */
    private fun isPlayable(url: String, userAgent: String): Boolean = runCatching {
        okHttpClient.newCall(
            Request.Builder().url(url).header("User-Agent", userAgent).header("Range", "bytes=0-1").build()
        ).execute().use { it.code == 200 || it.code == 206 }
    }.getOrDefault(false)

    private fun requestAudioUrl(client: Client, videoId: String): String? {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.name)
                    put("clientVersion", client.version)
                    put("hl", "en")
                    put("gl", "US")
                    client.extra.forEach { (k, v) -> put(k, v) }
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .build()
        val body = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            json.parseToJsonElement(response.body.string()) as JsonObject
        }
        val status = body["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") return null
        // YouTube sometimes answers with a different video (a stand-in for distrusted clients).
        val returnedId = body["videoDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        if (returnedId != videoId) {
            android.util.Log.e(TAG, "${client.name} returned $returnedId instead of $videoId")
            return null
        }
        return body["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray
            ?.map { it.jsonObject }
            ?.filter { format ->
                format["mimeType"]?.jsonPrimitive?.contentOrNull?.startsWith("audio/") == true &&
                    format["url"] != null
            }
            ?.maxByOrNull { format ->
                (format["bitrate"]?.jsonPrimitive?.intOrNull ?: 0).toLong() +
                    (format["contentLength"]?.jsonPrimitive?.longOrNull?.let { 0L } ?: -1_000_000L)
            }
            ?.get("url")?.jsonPrimitive?.contentOrNull
    }

    companion object {
        private const val TAG = "YouTubeBackupResolver"
        private val JSON_TYPE = "application/json".toMediaType()

        const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        const val IOS_USER_AGENT =
            "com.google.ios.youtube/20.03.02 (iPhone16,2; U; CPU iOS 18_2_1 like Mac OS X;)"

        private val CLIENTS = listOf(
            Client(
                name = "ANDROID_VR", id = "28", version = "1.65.10", userAgent = ANDROID_VR_USER_AGENT,
                extra = mapOf(
                    "deviceMake" to "Oculus", "deviceModel" to "Quest 3",
                    "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to "32",
                ),
            ),
            Client(
                name = "IOS", id = "5", version = "20.03.02", userAgent = IOS_USER_AGENT,
                extra = mapOf(
                    "deviceMake" to "Apple", "deviceModel" to "iPhone16,2",
                    "osName" to "iPhone", "osVersion" to "18.2.1.22C161",
                ),
            ),
        )

        /** The User-Agent a stream URL from one of these clients must be fetched with, if any. */
        fun userAgentFor(streamUrl: String): String? {
            val c = android.net.Uri.parse(streamUrl).getQueryParameter("c") ?: return null
            return when (c) {
                "ANDROID_VR" -> ANDROID_VR_USER_AGENT
                "IOS" -> IOS_USER_AGENT
                else -> null
            }
        }
    }
}
