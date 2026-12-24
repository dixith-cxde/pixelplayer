package com.lostf1sh.pixelplayeross.data.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class YouTubeSearchArrangerTest {
    private var nextId = 0
    private fun song(title: String, artist: String) =
        YtSong("video%06d".format(nextId++), title, listOf(YtRef("UC$artist", artist)))

    private fun artist(name: String) = YtArtist("UC$name", name, "thumb")

    /** A listener who mostly plays Eminem. */
    private val interest = object : SearchInterest {
        override fun song(song: YtSong) = if (song.artistText == "Eminem") 8.0 else 0.0
        override fun album(album: YtAlbum) = 0.0
        override fun artist(artist: YtArtist) = if (artist.name == "Eminem") 8.0 else 0.0
    }

    private fun page(name: String) = YtArtistPage(
        artist(name),
        topSongs = listOf(song("$name hit", name)),
        albums = listOf(YtAlbum("MPREb_$name", "$name album", "", null)),
        similarArtists = emptyList(),
    )

    @Test
    fun `an artist search shows the artist, their top songs and albums before other songs`() {
        val result = YtSearchResult(
            songs = listOf(song("Nights", "Frank Ocean"), song("Ivy", "Frank Ocean"), song("Stan", "Eminem")),
            artists = listOf(artist("Eminem"), artist("Frank Ocean")),
        )
        val arranger = YouTubeSearchArranger("frank ocean", result, interest)
        assertEquals("Frank Ocean", arranger.focusArtist?.name)

        val shown = arranger.arrange(page("Frank Ocean"))

        assertTrue(shown.focusArtistFirst)
        assertEquals("Frank Ocean", shown.artists.first().name)
        assertEquals(listOf("Frank Ocean hit"), shown.focusSongs.map { it.title })
        assertEquals("Frank Ocean album", shown.albums.first().title)
        assertEquals(listOf("Nights", "Ivy"), shown.songs.map { it.title })
        assertEquals(listOf("Stan"), shown.moreSongs.map { it.title })
    }

    @Test
    fun `a song search keeps the song first and unrelated favourites last`() {
        val result = YtSearchResult(
            songs = listOf(song("Fever", "Peggy Lee"), song("Without Me", "Eminem"), song("Fever Dream", "Someone")),
            artists = listOf(artist("Fever Ray")),
        )
        val arranger = YouTubeSearchArranger("fever", result, interest)

        val shown = arranger.arrange(page("Peggy Lee"))

        assertFalse(shown.focusArtistFirst)
        assertEquals(listOf("Fever", "Fever Dream"), shown.songs.map { it.title })
        assertEquals(listOf("Peggy Lee hit"), shown.focusSongs.map { it.title })
        assertEquals(listOf("Without Me"), shown.moreSongs.map { it.title })
    }

    @Test
    fun `results YouTube found for a misspelt search count as matches`() {
        val result = YtSearchResult(songs = listOf(song("Kesariya", "Arijit Singh")), artists = listOf(artist("Arijit Singh")))

        val shown = YouTubeSearchArranger("arjeet", result, interest).arrange(null)

        assertEquals(listOf("Kesariya"), shown.songs.map { it.title })
        assertTrue(shown.moreSongs.isEmpty())
    }
}
