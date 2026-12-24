package com.lostf1sh.pixelplayeross.data.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class YouTubeSearchCacheTest {
    private fun song(title: String, artist: String) = YtSong("video_$title", title, listOf(YtRef("", artist)))

    @Test
    fun `a page is kept for half an hour, whatever the case of the query`() {
        val cache = YouTubeSearchCache()
        val page = YtSearchPage(songs = listOf(song("Ivy", "Frank Ocean")))
        cache.put("Frank Ocean", page, now = 0)

        assertEquals(page, cache.get(" frank ocean ", now = 29 * 60_000L))
        assertNull(cache.get("frank ocean", now = 31 * 60_000L))
    }

    @Test
    fun `songs already in the library are left out`() {
        val page = YtSearchPage(songs = listOf(song("Ivy", "Frank Ocean"), song("Nights", "Frank Ocean")))

        assertEquals(listOf("Nights"), page.without(setOf(songKey("Ivy", "Frank Ocean"))).songs.map { it.title })
    }
}
