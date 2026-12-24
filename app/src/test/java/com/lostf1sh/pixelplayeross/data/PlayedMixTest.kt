package com.lostf1sh.pixelplayeross.data

import java.util.Random
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayedMixTest {
    private val now = 1_800_000_000_000L

    private fun entry(id: String, artist: String, plays: Int, daysAgo: Long) =
        PlayedMix.Entry(id, artist, plays, now - TimeUnit.DAYS.toMillis(daysAgo))

    @Test
    fun `songs that dropped out of rotation come back`() {
        val current = (1..30).map { entry("now$it", "a$it", plays = 40, daysAgo = 1) }
        val old = (1..10).map { entry("old$it", "b$it", plays = 5, daysAgo = 120) }
        val skipped = (1..10).map { entry("once$it", "c$it", plays = 1, daysAgo = 120) }

        val picks = PlayedMix.pick(current + old + skipped, 20, 8, maxPerArtist = 5, now = now, random = Random(1))

        assertEquals(20, picks.rotation.size)
        assertTrue(picks.rotation.all { it.startsWith("now") })
        assertEquals(8, picks.buried.size)
        assertTrue(picks.buried.all { it.startsWith("old") })
    }

    @Test
    fun `one artist does not take over the mix`() {
        val entries = (1..30).map { entry("x$it", "same", plays = 50, daysAgo = 1) }

        val picks = PlayedMix.pick(entries, 20, 10, maxPerArtist = 5, now = now, random = Random(1))

        assertEquals(5, picks.rotation.size + picks.buried.size)
    }
}
