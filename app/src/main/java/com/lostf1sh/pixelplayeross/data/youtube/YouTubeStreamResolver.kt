package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a video id into a direct audio URL with NewPipeExtractor, which handles YouTube's player
 * clients and signature deciphering. Only progressive audio-only streams are used, so ExoPlayer can
 * play them through the regular cloud proxy.
 */
@Singleton
class YouTubeStreamResolver @Inject constructor(private val okHttpClient: OkHttpClient) {

    @Volatile
    private var initialized = false

    /** Sets up NewPipe (downloader, locale) if nothing has yet. */
    fun ensureReady() = ensureInitialized()

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val locale = Locale.getDefault()
            NewPipe.init(
                OkHttpNewPipeDownloader(okHttpClient),
                Localization(locale.language.ifBlank { "en" }, locale.country.ifBlank { "US" })
            )
            initialized = true
        }
    }

    /**
     * Fast path first: one visionOS player request (what NewPipe uses for streams anyway) plus the
     * cached throttling-parameter fix. Falls back to NewPipe's full extraction.
     */
    suspend fun resolveAudioUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        ensureInitialized()
        runCatching { resolveDirect(videoId) }
            .onFailure { android.util.Log.e("YouTubeStreamResolver", "Direct visionOS failed for $videoId: ${it.message}") }
            .getOrNull()
            ?.let { return@withContext it }
        resolveViaStreamInfo(videoId)
    }

    private fun resolveDirect(videoId: String): String? {
        val cpn = org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.generateContentPlaybackNonce()
        val response = org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper.getVisionOsPlayerResponse(
            org.schabi.newpipe.extractor.localization.ContentCountry.DEFAULT,
            Localization.DEFAULT,
            videoId,
            cpn,
        )
        val status = response.getObject("playabilityStatus").getString("status")
        if (status != "OK") return null
        // YouTube sometimes answers with a different video (a stand-in for distrusted clients).
        val returnedId = response.getObject("videoDetails").getString("videoId")
        if (returnedId != videoId) {
            android.util.Log.e("YouTubeStreamResolver", "visionOS returned $returnedId instead of $videoId")
            return null
        }
        val formats = response.getObject("streamingData").getArray("adaptiveFormats")
        val best = (0 until formats.size)
            .map { formats.getObject(it) }
            .filter { it.getString("mimeType", "").startsWith("audio/") && it.has("url") }
            .maxWithOrNull(
                compareBy<com.grack.nanojson.JsonObject> { it.getInt("bitrate", 0) }
                    .thenBy { if (it.getString("mimeType", "").contains("opus")) 1 else 0 }
            ) ?: return null
        val url = org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
            .getUrlWithThrottlingParameterDeobfuscated(videoId, best.getString("url"))
        return "$url&cpn=$cpn"
    }

    private fun resolveViaStreamInfo(videoId: String): String? {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        if (info.id != videoId) {
            android.util.Log.e("YouTubeStreamResolver", "NewPipe returned ${info.id} instead of $videoId")
            return null
        }
        return info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.AudioStream> { it.averageBitrate }
                    .thenBy { if (it.format == MediaFormat.WEBMA_OPUS) 1 else 0 }
            )
            ?.content
    }
}

/** NewPipeExtractor's network layer on the app's OkHttp client. */
private class OkHttpNewPipeDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString()
            )
        }
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}
