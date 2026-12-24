package com.lostf1sh.pixelplayeross.data.youtube

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The latest searches with their results, so searching the same again shows them at once. */
@Singleton
class YouTubeSearchCache @Inject constructor() {
    private class Entry(val page: YtSearchPage, val savedAt: Long)

    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(query: String, now: Long = System.currentTimeMillis()): YtSearchPage? {
        val entry = entries[key(query)] ?: return null
        if (now - entry.savedAt > MAX_AGE_MS) {
            entries.remove(key(query))
            return null
        }
        return entry.page
    }

    @Synchronized
    fun put(query: String, page: YtSearchPage, now: Long = System.currentTimeMillis()) {
        entries[key(query)] = Entry(page, now)
    }

    private fun key(query: String) = query.trim().lowercase(Locale.ROOT)

    private companion object {
        const val MAX_ENTRIES = 40
        const val MAX_AGE_MS = 30 * 60 * 1000L
    }
}
