package com.lostf1sh.pixelplayeross.data.youtube

import kotlinx.coroutines.ensureActive
import com.lostf1sh.pixelplayeross.BuildConfig
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import android.net.Uri
import com.lostf1sh.pixelplayeross.data.stream.CloudStreamProxy
import com.lostf1sh.pixelplayeross.data.stream.CloudStreamSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Local proxy for `youtube://<videoId>` URIs: resolves a googlevideo.com audio URL and streams it. */
@Singleton
class YouTubeStreamProxy @Inject constructor(
    private val resolver: YouTubeStreamResolver,
    private val audioCache: YouTubeAudioCache,
    private val backupResolver: YouTubeBackupResolver,
    private val webPoResolver: YouTubeWebPoResolver,
    private val jioSaavn: JioSaavnResolver,
    private val innerTube: InnerTubeClient,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val songCatalog: YouTubeSongCatalog,
    okHttpClient: OkHttpClient,
) : CloudStreamProxy<String>(okHttpClient) {

    override val allowedHostSuffixes: Set<String> = setOf("googlevideo.com", "saavncdn.com")

    // Signed URLs live about 6 hours; refresh well before that. A 403 also forces a refresh.
    override val cacheExpirationMs = 2L * 60 * 60 * 1000

    override val proxyTag = "YouTubeStreamProxy"
    override val alwaysRequestRange = true
    override val logUpstreamDiagnostics = true
    override val routePath = "/youtube/{videoId}"
    override val routeParamName = "videoId"
    override val uriScheme = YouTubeSongUri.SCHEME
    override val routePrefix = "/youtube"

    override fun parseRouteParam(value: String): String? = value.takeIf { it.isNotBlank() }

    override fun validateId(id: String): Boolean = CloudStreamSecurity.validateYouTubeVideoId(id)

    override fun formatIdForUrl(id: String): String = id

    override suspend fun resolveStreamUrl(id: String): String? = try {
        val startedAt = System.currentTimeMillis()
        resolveForPlayback(id).also { url ->
            val parsed = url?.let(Uri::parse)
            android.util.Log.e(
                proxyTag,
                "Resolved $id in ${System.currentTimeMillis() - startedAt}ms client=${parsed?.getQueryParameter("c")} " +
                    "itag=${parsed?.getQueryParameter("itag")} mime=${parsed?.getQueryParameter("mime")}"
            )
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        android.util.Log.e(proxyTag, "Failed to resolve stream for $id", e)
        null
    }

    /** How often YouTube refused this song's URLs recently (HTTP 403), with the time of the last refusal. */
    private val rejections = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Long>>()

    /** Songs no source could play; they fail at once for a while instead of retrying for seconds. */
    private val unplayableUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun recentRejections(id: String): Int =
        rejections[id]?.takeIf { System.currentTimeMillis() - it.second < REJECTION_WINDOW_MS }?.first ?: 0

    /**
     * First try: NewPipe, then the backup. After one refusal: the backup first. After two: another
     * upload of the same song (same title and artist, similar length). Then the same song from
     * JioSaavn. If nothing works, the song is marked unplayable for a few minutes so the player
     * skips it without waiting.
     */
    private suspend fun resolveForPlayback(id: String): String? {
        unplayableUntil[id]?.let { if (System.currentTimeMillis() < it) return null else unplayableUntil.remove(id) }
        val refused = recentRejections(id)
        val url = (if (refused >= 2) resolveAlternativeUpload(id) else resolveWithFallback(id, backupFirst = refused == 1))
            ?: resolveFromJioSaavn(id)
        if (url == null) {
            unplayableUntil[id] = System.currentTimeMillis() + UNPLAYABLE_MS
            diag("No playable stream for $id; skipping it for a while")
        }
        return url
    }

    /** The same song from JioSaavn, matched on title, artist and length. */
    private suspend fun resolveFromJioSaavn(id: String): String? {
        val song = songCatalog.get(id) ?: return null
        return jioSaavn.resolveAudioUrl(song)?.also { diag("Using JioSaavn for $id (${song.title})") }
    }

    private suspend fun resolveAlternativeUpload(id: String): String? {
        val song = songCatalog.get(id) ?: return null
        val candidates = runCatching { innerTube.search("${song.title} ${song.artistText}").songs }.getOrDefault(emptyList())
        val alternative = candidates
            .filter { it.videoId != id && recentRejections(it.videoId) == 0 }
            .firstOrNull {
                sameTitle(it.title, song.title) && song.durationMs > 0 && it.durationMs > 0 &&
                    kotlin.math.abs(it.durationMs - song.durationMs) < 8_000
            }
            ?: return null
        diag("Using another upload ${alternative.videoId} for $id (${song.title})")
        return resolveWithFallback(alternative.videoId, backupFirst = false)
    }

    private fun sameTitle(a: String, b: String): Boolean {
        fun norm(t: String) = t.lowercase().substringBefore(" (").substringBefore(" [").filter(Char::isLetterOrDigit)
        val x = norm(a); val y = norm(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x.contains(y) || y.contains(x))
    }

    /**
     * Set when only the web player with a poToken could play a song: YouTube is then refusing the
     * app clients on this network ("confirm you're not a bot"), so the web player goes first.
     */
    @Volatile private var preferWebPoUntil = 0L

    private suspend fun resolveWithFallback(id: String, backupFirst: Boolean): String? {
        if (System.currentTimeMillis() < preferWebPoUntil) {
            webPoResolver.resolveAudioUrl(id)?.let { return it }
            diag("Web player gave no stream for $id, trying the app clients")
            preferWebPoUntil = 0L
            return resolveWithAppClients(id, backupFirst)
        }
        resolveWithAppClients(id, backupFirst)?.let { return it }
        diag("App clients gave no stream for $id, trying the web player with a poToken")
        return webPoResolver.resolveAudioUrl(id)?.also {
            preferWebPoUntil = System.currentTimeMillis() + PREFER_WEB_PO_MS
        }
    }

    private suspend fun resolveWithAppClients(id: String, backupFirst: Boolean): String? = coroutineScope {
        // NewPipe is never cancelled: its first run on a slow phone loads YouTube's player script,
        // which later requests reuse. If it's slow, the backup runs alongside and the first
        // working URL wins.
        val primary = async {
            runCatching { resolver.resolveAudioUrl(id) }
                .onFailure { if (it !is CancellationException) diag("NewPipe failed for $id: ${it.message}") }
                .getOrNull()
        }
        if (!backupFirst) {
            withTimeoutOrNull(PRIMARY_HEAD_START_MS) { primary.await() }?.let { return@coroutineScope it }
            if (primary.isCompleted) diag("NewPipe gave no stream for $id, trying backup")
        }
        val backup = async { backupResolver.resolveAudioUrl(id) }
        select<String?> {
            primary.onAwait { it ?: backup.await() }
            backup.onAwait { it ?: primary.await() }
        }.also { backup.cancel() }
    }

    private fun diag(message: String) {
        if (BuildConfig.DEBUG) android.util.Log.e(proxyTag, message)
    }

    override fun onStreamUrlRejected(id: String) {
        rejections[id] = (recentRejections(id) + 1) to System.currentTimeMillis()
    }

    override fun streamUrlHeaders(streamUrl: String): Map<String, String> = when {
        YouTubeWebPoResolver.headersFor(streamUrl) != null -> YouTubeWebPoResolver.headersFor(streamUrl)!!
        YouTubeBackupResolver.userAgentFor(streamUrl) != null ->
            mapOf("User-Agent" to YouTubeBackupResolver.userAgentFor(streamUrl)!!)
        YoutubeParsingHelper.isVisionOsStreamingUrl(streamUrl) ->
            mapOf("User-Agent" to YoutubeParsingHelper.getVisionOsUserAgent(Localization.DEFAULT))
        YoutubeParsingHelper.isWebStreamingUrl(streamUrl) -> mapOf(
            "User-Agent" to WEB_USER_AGENT,
            "Origin" to "https://www.youtube.com",
            "Referer" to "https://www.youtube.com/",
        )
        else -> emptyMap()
    }

    /** Saves the song while it streams, but only for a request covering the whole file. */
    override fun openTee(
        id: String,
        upstreamCode: Int,
        contentType: String?,
        contentRange: String?,
        contentLength: String?,
    ): StreamTee? {
        val total = when (upstreamCode) {
            200 -> contentLength?.toLongOrNull()
            206 -> FULL_RANGE_REGEX.matchEntire(contentRange.orEmpty())
                ?.takeIf { it.groupValues[2].toLong() + 1 == it.groupValues[3].toLong() }
                ?.groupValues?.get(3)?.toLongOrNull()
            else -> null
        } ?: return null
        val writer = audioCache.newWriter(id, contentType, total) ?: return null
        return object : StreamTee {
            override fun write(buffer: ByteArray, length: Int) = writer.write(buffer, length)
            override fun finish() = writer.finish()
            override fun abort() = writer.abort()
        }
    }

    /** Resolves stream URLs in the background so a tap on one of these songs starts quickly. */
    fun prefetch(videoIds: List<String>) {
        videoIds.filter(CloudStreamSecurity::validateYouTubeVideoId)
            .filter { audioCache.cachedFile(it) == null }
            .forEach { videoId ->
                prefetchScope.launch {
                    prefetchPermits.withPermit {
                        runCatching { getOrFetchStreamUrl(videoId) }
                    }
                }
            }
    }

    private var audioPrefetchJob: kotlinx.coroutines.Job? = null

    /**
     * Downloads the songs around the current one into the audio cache so skipping to them starts
     * at once from local storage. Kept light: it waits until the current song has had time to
     * buffer, downloads one song at a time on a background-priority thread, skips cached songs,
     * pauses while Data Saver is on, and restarts (cancelling the old run) whenever the queue
     * position changes.
     */
    fun prefetchAudio(videoIds: List<String>) {
        audioPrefetchJob?.cancel()
        val ids = videoIds.distinct().filter(CloudStreamSecurity::validateYouTubeVideoId)
        if (ids.isEmpty()) return
        audioPrefetchJob = prefetchScope.launch {
            kotlinx.coroutines.delay(AUDIO_PREFETCH_DELAY_MS)
            for (id in ids) {
                if (dataSaverOn()) return@launch
                if (audioCache.cachedFile(id) != null) continue
                try {
                    downloadToCache(id)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    diag("Background download failed for $id: ${e.message}")
                }
            }
        }
    }

    private fun dataSaverOn(): Boolean {
        val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered &&
            cm.restrictBackgroundStatus == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    private suspend fun downloadToCache(id: String) {
        val url = getOrFetchStreamUrl(id) ?: return
        val request = okhttp3.Request.Builder().url(url).apply {
            (upstreamHeaders() + streamUrlHeaders(url)).forEach { (k, v) -> header(k, v) }
            header("Range", "bytes=0-")
        }.build()
        val call = streamingClient.newCall(request)
        val previousPriority = android.os.Process.getThreadPriority(android.os.Process.myTid())
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        try {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.invokeOnCompletion { if (it != null) call.cancel() }
            call.execute().use { response ->
                if (response.code == 403) onStreamUrlRejected(id)
                val tee = openTee(id, response.code, response.header("Content-Type"), response.header("Content-Range"), response.header("Content-Length"))
                    ?: return
                val body = response.body ?: return tee.abort()
                val buffer = ByteArray(64 * 1024)
                var ok = false
                try {
                    body.byteStream().use { input ->
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            tee.write(buffer, read)
                        }
                    }
                    ok = true
                } finally {
                    if (ok) tee.finish() else tee.abort()
                }
                diag("Cached $id in the background")
            }
        } finally {
            android.os.Process.setThreadPriority(previousPriority)
        }
    }

    override fun extractIdFromUri(uri: Uri): String? = YouTubeSongUri.parseId(uri.toString())

    suspend fun warmUpStreamUrl(uriString: String) {
        val videoId = YouTubeSongUri.parseId(uriString) ?: return
        try {
            getOrFetchStreamUrl(videoId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "YouTubeStreamProxy: warm-up failed for $videoId")
        }
    }

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchPermits = Semaphore(2)

    private companion object {
        const val PRIMARY_HEAD_START_MS = 6_000L
        const val PREFER_WEB_PO_MS = 30 * 60_000L
        const val REJECTION_WINDOW_MS = 10 * 60_000L
        const val UNPLAYABLE_MS = 5 * 60_000L
        /** Lets the current song buffer before background downloads compete for bandwidth. */
        const val AUDIO_PREFETCH_DELAY_MS = 8_000L
        val FULL_RANGE_REGEX = Regex("^bytes (0)-(\\d+)/(\\d+)$")
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
