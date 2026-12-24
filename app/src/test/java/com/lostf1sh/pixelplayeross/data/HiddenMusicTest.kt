package com.lostf1sh.pixelplayeross.data

import com.lostf1sh.pixelplayeross.data.youtube.songKey
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HiddenMusicTest {
    @Test
    fun `a hidden song also hides its other copies, but not the artist`() {
        val hidden = HiddenMusic(songs = listOf(HiddenSong(songKey("Ivy", "Frank Ocean"), "Ivy", "Frank Ocean")))

        assertTrue(hidden.hides("Ivy (2016 Remastered)", listOf("Frank Ocean")))
        assertFalse(hidden.hides("Nights", listOf("Frank Ocean")))
        assertFalse(hidden.hides("Ivy", listOf("Someone Else")))
    }

    @Test
    fun `a hidden artist also hides songs they feature on`() {
        val hidden = HiddenMusic(artists = listOf("Drake"))

        assertTrue(hidden.hides("Hotline Bling", listOf("DRAKE")))
        assertTrue(hidden.hides("Sicko Mode", listOf("Travis Scott", "Drake")))
        assertFalse(hidden.hides("Goosebumps", listOf("Travis Scott")))
    }
}
