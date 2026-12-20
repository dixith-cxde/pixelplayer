package com.lostf1sh.pixelplayeross.data.youtube

import android.content.Context
import androidx.media3.common.MediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class YtListen(val song: YtSong, val playedAt: Long)

/**
 * The user's YouTube listening history, the only input for recommendations (local files are never
 * used). Kept as a small JSON file in app-private storage, newest first, capped at [MAX_ENTRIES].
 */
@Singleton
class YouTubeListenStore @Inject constructor(
    @ApplicationContext context: Context,
    private val songCatalog: YouTubeSongCatalog,
) {

    private val file = File(context.filesDir, "youtube_listens.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val _listens = MutableStateFlow<List<YtListen>>(emptyList())
    val listens: StateFlow<List<YtListen>> = _listens.asStateFlow()

    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Suspends until the saved listens have been read from disk. */
    suspend fun awaitLoaded() = loaded.await()

    init {
        scope.launch {
            mutex.withLock {
                _listens.value = runCatching { json.decodeFromString<List<YtListen>>(file.readText()) }
                    .getOrDefault(emptyList())
            }
            loaded.complete(Unit)
        }
    }

    /** Called on every media item transition; ignores anything that isn't a YouTube song. */
    fun recordIfYouTube(mediaItem: MediaItem) {
        val videoId = YouTubeSongUri.parseMediaId(mediaItem.mediaId)
            ?: YouTubeSongUri.parseId(mediaItem.localConfiguration?.uri?.toString())
            ?: return
        val metadata = mediaItem.mediaMetadata
        val song = songCatalog.get(videoId) ?: YtSong(
            videoId = videoId,
            title = metadata.title?.toString().orEmpty(),
            artists = metadata.artist?.toString()?.split(", ")?.filter { it.isNotBlank() }?.map { YtRef("", it) }.orEmpty(),
            album = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }?.let { YtRef("", it) },
            durationMs = metadata.durationMs ?: 0L,
            thumbnail = metadata.artworkUri?.takeIf { it.scheme == "https" }?.toString(),
        )
        songCatalog.remember(listOf(song))
        scope.launch {
            mutex.withLock {
                val updated = (listOf(YtListen(song, System.currentTimeMillis())) + _listens.value).take(MAX_ENTRIES)
                _listens.value = updated
                runCatching { file.writeText(json.encodeToString(updated)) }
                    .onFailure { Timber.w(it, "YouTubeListenStore: write failed") }
            }
        }
    }

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
