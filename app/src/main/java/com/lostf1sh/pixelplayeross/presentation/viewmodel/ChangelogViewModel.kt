package com.lostf1sh.pixelplayeross.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lostf1sh.pixelplayeross.data.update.AppReleaseSource
import com.lostf1sh.pixelplayeross.data.update.ReleaseChangelogEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import timber.log.Timber
import java.io.File
import javax.inject.Inject

data class ChangelogUiState(
    val entries: List<ReleaseChangelogEntry> = emptyList(),
    val isLoading: Boolean = false,
    val failedToRefresh: Boolean = false,
)

@HiltViewModel
class ChangelogViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val releaseSource: AppReleaseSource,
) : ViewModel() {

    private val cacheFile = File(context.filesDir, "changelog_releases.json")
    private val _uiState = MutableStateFlow(ChangelogUiState(isLoading = true))
    val uiState: StateFlow<ChangelogUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val cached = readCachedEntries()
            if (cached.isNotEmpty()) {
                _uiState.update { it.copy(entries = cached) }
            }
            refreshInternal()
        }
    }

    fun refresh() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, failedToRefresh = false) }
            refreshInternal()
        }
    }

    private suspend fun refreshInternal() {
        try {
            val raw = releaseSource.fetchChangelogRaw()
            val parsed = withContext(Dispatchers.Default) {
                AppReleaseSource.parseChangelog(JSONArray(raw))
            }
            withContext(Dispatchers.IO) {
                runCatching { cacheFile.writeText(raw) }
            }
            _uiState.update {
                it.copy(
                    entries = parsed.ifEmpty { it.entries },
                    isLoading = false,
                    failedToRefresh = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Could not fetch GitHub releases changelog")
            _uiState.update { it.copy(isLoading = false, failedToRefresh = true) }
        }
    }

    private suspend fun readCachedEntries(): List<ReleaseChangelogEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!cacheFile.isFile) return@withContext emptyList()
                AppReleaseSource.parseChangelog(JSONArray(cacheFile.readText()))
            }.getOrDefault(emptyList())
        }
}
