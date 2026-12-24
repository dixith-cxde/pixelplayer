package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.PlayedSong
import java.util.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RadioStationTest {
    private var nextId = 0
    private fun song(title: String, artist: String) =
        YtSong("video%06d".format(nextId++), title, listOf(YtRef("UC$artist", artist)))

    private fun played(song: YtSong, plays: Int) = PlayedSong(song.toSong(), plays, 1L, song)

    private val seed = song("Pink + White", "Frank Ocean")

    private fun station(played: List<PlayedSong> = emptyList(), top: List<YtSong> = emptyList()) = RadioStation(
        seed = RadioCandidate.of(seed),
        similarArtists = setOf("Daniel Caesar", "SZA", "Steve Lacy", "Brent Faiyaz"),
        played = played,
        album = listOf(song("Ivy", "Frank Ocean"), song("Nights", "Frank Ocean")),
        artistTopSongs = top,
        random = Random(1),
    )

    @Test
    fun `most played songs of unrelated artists never play`() {
        val radio = station(played = (1..50).map { played(song("Hit $it", "Eminem"), plays = 500) })
        radio.offer((1..20).map { song("Rap $it", "Eminem") } + (1..20).map { song("Soul $it", "SZA") })

        val songs = List(5) { radio.next(20, emptySet()) }.flatten()

        assertTrue(songs.isNotEmpty())
        assertFalse(songs.any { it.mainArtist == "eminem" })
    }

    @Test
    fun `songs the user plays by the artist and by similar artists are mixed in`() {
        val radio = station(
            played = listOf(
                played(song("Self Control", "Frank Ocean"), 40),
                played(song("Best Part", "Daniel Caesar"), 25),
            ),
        )
        radio.offer(listOf("SZA", "Steve Lacy", "Brent Faiyaz").flatMap { artist -> (1..5).map { song("$artist $it", artist) } })

        val titles = radio.next(10, emptySet()).map { it.song.title }

        assertTrue("Self Control" in titles)
        assertTrue("Best Part" in titles)
        assertTrue("Ivy" in titles || "Nights" in titles)
        assertFalse("Pink + White" in titles)
    }

    @Test
    fun `a song plays once even when it is on several lists`() {
        val radio = station(
            played = listOf(played(song("Ivy", "Frank Ocean"), 40)),
            top = listOf(song("Ivy", "Frank Ocean"), song("Ivy (2016 Remastered)", "Frank Ocean")),
        )

        assertEquals(1, radio.next(20, emptySet()).count { it.song.title.startsWith("Ivy") })
    }

    @Test
    fun `starting over stays with the same artists`() {
        val radio = station()
        radio.offer((1..3).map { song("Soul $it", "SZA") })
        assertEquals(5, radio.next(20, emptySet()).size)
        assertTrue(radio.next(20, emptySet()).isEmpty())

        radio.startOver()

        assertEquals(5, radio.next(20, emptySet()).size)
    }

    private fun styledRadio() = station(
        played = (1..12).flatMap {
            listOf(played(song("Known Soul $it", "Daniel Caesar"), 20), played(song("Known Frank $it", "Frank Ocean"), 20))
        },
        top = (1..10).map { song("Frank $it", "Frank Ocean") },
    ).apply { offer(listOf("SZA", "Steve Lacy", "Brent Faiyaz").flatMap { artist -> (1..10).map { song("$artist $it", artist) } }) }

    @Test
    fun `familiar plays more known songs than balanced, and discover fewer`() {
        fun known(style: RadioStyle) = styledRadio().next(10, emptySet(), style = style).count { it.song.title.startsWith("Known") }

        assertTrue(known(RadioStyle.FAMILIAR) > known(RadioStyle.BALANCED))
        assertTrue(known(RadioStyle.DISCOVER) < known(RadioStyle.BALANCED))
    }

    @Test
    fun `hidden songs stop playing even when hidden after the radio started`() {
        var hidden = ""
        val radio = RadioStation(
            seed = RadioCandidate.of(seed), similarArtists = setOf("SZA", "Steve Lacy"), played = emptyList(),
            album = emptyList(), artistTopSongs = emptyList(), isHidden = { hidden in it.artistKeys },
        )
        radio.offer(listOf("SZA", "Steve Lacy").flatMap { artist -> (1..10).map { song("$artist $it", artist) } })
        assertTrue(radio.next(4, emptySet()).any { it.mainArtist == "sza" })

        hidden = "sza"

        assertFalse(radio.next(10, emptySet()).any { it.mainArtist == "sza" })
    }

    @Test
    fun `songs put back can play again`() {
        val radio = station()
        val first = radio.next(2, emptySet()).map { it.song.id }.toSet()
        assertTrue(radio.next(2, emptySet()).isEmpty())

        radio.putBack(first)

        assertEquals(first, radio.next(2, emptySet()).map { it.song.id }.toSet())
    }

    @Test
    fun `the styles differ even when nothing near the song was ever played`() {
        fun picks(style: RadioStyle) = station(top = (1..6).map { song("Frank $it", "Frank Ocean") })
            .apply { offer((1..10).flatMap { rank -> listOf("SZA", "Steve Lacy", "Brent Faiyaz", "Daniel Caesar").map { song("$it $rank", it) } }) }
            .next(10, emptySet(), style = style)
        fun byArtist(style: RadioStyle) = picks(style).count { it.mainArtist == "frank ocean" }

        assertTrue(byArtist(RadioStyle.FAMILIAR) > byArtist(RadioStyle.BALANCED))
        assertTrue(byArtist(RadioStyle.DISCOVER) < byArtist(RadioStyle.BALANCED))
        val balanced = picks(RadioStyle.BALANCED).map { it.song.title }.toSet()
        assertTrue(picks(RadioStyle.DISCOVER).filter { it.mainArtist != "frank ocean" }.none { it.song.title in balanced })
    }
}
