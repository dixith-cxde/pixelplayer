package com.lostf1sh.pixelplayeross.data.youtube

/** The user's interest in a result; higher is more. */
interface SearchInterest {
    fun song(song: YtSong): Double
    fun album(album: YtAlbum): Double
    fun artist(artist: YtArtist): Double
}

/**
 * Orders search results by how well they match the words searched for. The user's interests only
 * order results that match equally well, so a favourite artist never pushes unrelated songs up.
 */
internal class YouTubeSearchArranger(
    query: String,
    private val result: YtSearchResult,
    private val interest: SearchInterest,
) {
    private val query = normalizeName(query)
    private val words = this.query.split(' ').filter(String::isNotEmpty)

    private val songMatches = result.songs.associateWith { song -> match(song.title, "${song.artistText} ${song.album?.name.orEmpty()}") }
    // When nothing matches the text, YouTube has corrected a typo: its results are the match then.
    private val matchNeeded = if (songMatches.values.any { it >= ALL_WORDS }) ALL_WORDS else minOf(songMatches.values.maxOrNull() ?: 0, SOME_WORDS)
    private val songs = result.songs.ranked({ songMatches.getValue(it) }, interest::song)
    private val matchingSongs = songs.filter { songMatches.getValue(it) >= matchNeeded }

    /** The searched artist, when the search reads as an artist's name rather than a song's title. */
    private val searchedArtist: YtArtist? = result.artists
        .filter { artist -> nameMatches(artist.name) }
        .maxByOrNull { if (normalizeName(it.name) == this.query) 1 else 0 }
        ?.takeIf { artist ->
            val name = normalizeName(artist.name)
            val top = result.songs.take(TOP_SONGS)
            val byArtist = top.count { song -> song.artists.any { normalizeName(it.name) == name } }
            byArtist > 0 && byArtist >= top.count { song -> normalizeName(song.title) == this.query }
        }

    /** The artist whose top songs and albums go with these results; load its page for [arrange]. */
    val focusArtist: YtArtist? = searchedArtist
        ?: matchingSongs.firstOrNull()?.artists?.firstOrNull { it.id.isNotBlank() }?.let { YtArtist(it.id, it.name, null) }

    fun arrange(page: YtArtistPage?): YtSearchPage {
        val focus = page?.artist ?: focusArtist?.takeIf { it.thumbnail != null }
        val artists = result.artists.ranked({ match(it.name, "") }, interest::artist)
        val seen = HashSet<String>()
        fun List<YtSong>.unseen() = filter { seen.add(songKey(it.title, it.artists.firstOrNull()?.name.orEmpty())) }
        val topSongs = page?.topSongs.orEmpty().filterNot { it.isUserUpload }.take(FOCUS_SONGS)

        val shownMatches: List<YtSong>
        val shownTop: List<YtSong>
        if (searchedArtist != null) {
            shownTop = topSongs.unseen()
            shownMatches = matchingSongs.unseen()
        } else {
            shownMatches = matchingSongs.unseen()
            shownTop = topSongs.unseen()
        }
        val searchAlbums = result.albums.ranked({ match(it.title, it.subtitle) }, interest::album)
        val (matchingAlbums, otherAlbums) = searchAlbums.partition { match(it.title, it.subtitle) >= ALL_WORDS }
        val artistAlbums = page?.albums.orEmpty()
        return YtSearchPage(
            artists = (listOfNotNull(focus) + artists).distinctBy { it.browseId },
            songs = shownMatches,
            focusArtist = focus,
            focusArtistFirst = searchedArtist != null,
            focusSongs = shownTop,
            albums = (if (searchedArtist != null) artistAlbums + searchAlbums else matchingAlbums + artistAlbums + otherAlbums)
                .distinctBy { it.browseId },
            moreSongs = (songs - matchingSongs.toSet()).unseen(),
        )
    }

    /** 4: the title itself; 3: title starts with the search; 2: every word found; 1: at least half; 0: less. */
    private fun match(title: String, other: String): Int {
        val name = normalizeName(title)
        val found = "$name ${normalizeName(other)}".split(' ')
        val hits = words.count { word -> found.any { it.startsWith(word) } }
        return when {
            words.isEmpty() -> 0
            name == query -> 4
            name.startsWith("$query ") -> 3
            hits == words.size -> ALL_WORDS
            hits * 2 >= words.size -> SOME_WORDS
            else -> 0
        }
    }

    /** "frank oc", "frank ocean" and "frank ocean songs" all name Frank Ocean. */
    private fun nameMatches(artist: String): Boolean {
        val name = normalizeName(artist)
        return name.isNotEmpty() && query.length >= 3 && (name.startsWith(query) || query.startsWith("$name "))
    }

    private fun <T> List<T>.ranked(match: (T) -> Int, interest: (T) -> Double): List<T> = withIndex()
        .map { (index, item) -> Triple(item, match(item), interest(item) - index * POSITION_PENALTY) }
        .sortedWith(compareByDescending<Triple<T, Int, Double>> { it.second }.thenByDescending { it.third })
        .map { it.first }

    private companion object {
        const val ALL_WORDS = 2
        const val SOME_WORDS = 1
        const val TOP_SONGS = 10
        const val FOCUS_SONGS = 8
        /** Roughly: one unit of interest lifts a result about 12 places among equal matches. */
        const val POSITION_PENALTY = 0.08
    }
}
