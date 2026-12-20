package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp

/**
 * On-device cache of fully streamed YouTube songs, capped at [MAX_BYTES].
 *
 * A song is saved while it streams (the proxy tees the bytes here) and kept only if the whole file
 * arrived. When the cache is full, the songs evicted first are the ones with the lowest listening
 * score: plays weighted by recency (30-day half-life), so frequently played songs stay even when
 * they weren't the last ones played. Ties fall back to least recently used.
 */
@Singleton
class YouTubeAudioCache @Inject constructor(
    @ApplicationContext context: Context,
    private val listenStore: YouTubeListenStore,
) {
    private val dir = File(context.noBackupFilesDir, "youtube_audio").apply { mkdirs() }

    init {
        // Older builds could save a stand-in video's audio under the requested id; drop those once.
        val marker = File(context.noBackupFilesDir, "youtube_audio.version")
        if (marker.takeIf { it.exists() }?.readText()?.trim() != CACHE_VERSION) {
            dir.listFiles()?.forEach { it.delete() }
            runCatching { marker.writeText(CACHE_VERSION) }
        }
    }

    fun cachedFile(videoId: String): File? = dir.listFiles()
        ?.firstOrNull { it.name.startsWith("$videoId.") && !it.name.endsWith(PART_SUFFIX) && it.length() > 0 }
        ?.also { it.setLastModified(System.currentTimeMillis()) }

    /** A `file://` URI for a cached `youtube://` song, or null when it isn't cached. */
    fun localUri(uriString: String): Uri? =
        YouTubeSongUri.parseId(uriString)?.let(::cachedFile)?.let(Uri::fromFile)

    fun totalBytes(): Long = dir.listFiles()?.filterNot { it.name.endsWith(PART_SUFFIX) }?.sumOf { it.length() } ?: 0L

    /** Starts saving a full-file stream; returns null if the song is already cached. */
    fun newWriter(videoId: String, contentType: String?, expectedBytes: Long): Writer? {
        if (cachedFile(videoId) != null || expectedBytes <= 0 || expectedBytes > MAX_BYTES / 4) return null
        // One writer per song: the player and the background download never write the same file.
        if (!inFlight.add(videoId)) return null
        val ext = if (contentType?.contains("webm") == true) "webm" else "m4a"
        return runCatching { Writer(videoId, File(dir, "$videoId.$ext"), expectedBytes) }
            .onFailure { inFlight.remove(videoId) }
            .getOrNull()
    }

    private val inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    inner class Writer(private val videoId: String, private val target: File, private val expectedBytes: Long) {
        private val temp = File(target.path + PART_SUFFIX)
        private val out = FileOutputStream(temp)
        private var written = 0L
        private var failed = false

        fun write(buffer: ByteArray, length: Int) {
            if (failed) return
            try {
                out.write(buffer, 0, length)
                written += length
            } catch (e: Exception) {
                failed = true
                Timber.w(e, "YouTubeAudioCache: write failed")
            }
        }

        fun finish() {
            runCatching { out.close() }
            if (!failed && written == expectedBytes && temp.renameTo(target)) {
                trim()
            } else {
                temp.delete()
            }
            inFlight.remove(videoId)
        }

        fun abort() {
            runCatching { out.close() }
            temp.delete()
            inFlight.remove(videoId)
        }
    }

    private fun trim() {
        val files = dir.listFiles()?.toMutableList() ?: return
        files.filter { it.name.endsWith(PART_SUFFIX) && System.currentTimeMillis() - it.lastModified() > DAY_MS }
            .forEach { it.delete() }
        var total = files.filterNot { it.name.endsWith(PART_SUFFIX) }.sumOf { it.length() }
        if (total <= MAX_BYTES) return

        val now = System.currentTimeMillis()
        val scores = HashMap<String, Double>()
        listenStore.listens.value.forEach { listen ->
            scores.merge(listen.song.videoId, exp(-(now - listen.playedAt) / DAY_MS * LN2 / HALF_LIFE_DAYS), Double::plus)
        }
        val evictionOrder = files.filterNot { it.name.endsWith(PART_SUFFIX) }
            .sortedWith(compareBy<File>({ scores[it.name.substringBefore('.')] ?: 0.0 }, { it.lastModified() }))
        for (file in evictionOrder) {
            if (total <= MAX_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    private companion object {
        const val CACHE_VERSION = "2"
        const val MAX_BYTES = 2L * 1024 * 1024 * 1024
        const val PART_SUFFIX = ".part"
        const val DAY_MS = 24.0 * 60 * 60 * 1000
        const val HALF_LIFE_DAYS = 30.0
        const val LN2 = 0.6931471805599453
    }
}
