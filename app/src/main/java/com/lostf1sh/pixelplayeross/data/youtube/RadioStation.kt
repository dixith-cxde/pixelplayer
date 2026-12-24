package com.lostf1sh.pixelplayeross.data.youtube

import com.lostf1sh.pixelplayeross.data.PlayedSong
import com.lostf1sh.pixelplayeross.data.model.Song
import java.util.Locale
import java.util.Random
import kotlin.math.ln

/** A song a radio may play. [artists] lists the main artist first. */
internal class RadioCandidate(val song: Song, artists: List<String>, val youTube: YtSong? = null) {
    val artistKeys: List<String> = artists.map(::normalizeName).filter(String::isNotEmpty)
    val mainArtist: String = artistKeys.firstOrNull().orEmpty()

    /** The same for a song on the device and its YouTube copy, so a radio plays only one of them. */
    val key: String = songKey(song.title, mainArtist)

    companion object {
        fun of(song: YtSong) = RadioCandidate(song.toSong(), song.artists.map { it.name }, song)

        fun of(played: PlayedSong): RadioCandidate = played.youTube?.let(::of) ?: RadioCandidate(
            played.song,
            played.song.artists.sortedByDescending { it.isPrimary }.map { it.name }.ifEmpty { listOf(played.song.artist) },
        )
    }
}

internal fun normalizeName(text: String): String =
    text.lowercase(Locale.ROOT).replace(NAME_NON_WORD, " ").trim()

internal fun songKey(title: String, mainArtist: String): String {
    val base = title.replace(TITLE_EXTRAS, " ")
    return normalizeName(base).ifEmpty { normalizeName(title) } + "|" + normalizeName(mainArtist)
}

private val NAME_NON_WORD = Regex("[^\\p{L}\\p{M}\\p{N}]+")

/** Credits and re-release notes only; "(Live)" or "(Remix)" stay, they are different recordings. */
private val TITLE_EXTRAS = Regex(
    "[(\\[](?:feat\\.?|ft\\.?|with)\\s[^)\\]]*[)\\]]|\\s-\\s(?:\\d{4}\\s)?remaster(?:ed)?.*$|[(\\[][^)\\]]*remaster(?:ed)?[^)\\]]*[)\\]]",
    RegexOption.IGNORE_CASE,
)

/** How much of a radio is songs the user already plays, and how much is new to them. */
enum class RadioStyle { FAMILIAR, BALANCED, DISCOVER }

/**
 * One radio, tied for its whole life to the song it was started from.
 *
 * Only two kinds of songs can play: those by the seed's artist, and those by artists in
 * [similarArtists]. The user's listening decides the order within that circle but can never widen
 * it, so a favourite from another genre does not slip in however often it is played.
 */
internal class RadioStation(
    seed: RadioCandidate,
    similarArtists: Set<String>,
    played: List<PlayedSong>,
    album: List<YtSong>,
    artistTopSongs: List<YtSong>,
    random: Random = Random(),
    /** Songs the user does not want recommended; asked for every pick, as that can change meanwhile. */
    private val isHidden: (RadioCandidate) -> Boolean = { false },
) {
    private enum class Bucket { ARTIST_PLAYED, ALBUM, ARTIST_TOP, SIMILAR_PLAYED, SIMILAR }

    private val seedArtist = seed.mainArtist
    private val seedKey = seed.key
    // Artists featured on the seed are close to it, but are not whose radio this is.
    private val circle = (similarArtists.map(::normalizeName) + seed.artistKeys.drop(1)).toSet() - seedArtist

    private val buckets: Map<Bucket, MutableList<RadioCandidate>>
    private val usedKeys = hashSetOf(seedKey)
    private val playedKeys: Set<String>
    private var slot = 0
    private var lastArtist = seedArtist

    init {
        // Most played first, with enough chance that the same radio doesn't open the same way each time.
        val known = played
            .map { it to ln(1.0 + it.plays) + random.nextDouble() * 0.7 }
            .sortedByDescending { it.second }
            .map { RadioCandidate.of(it.first) }
        val playedRank = known.withIndex().associate { (index, candidate) -> candidate.key to index }
        playedKeys = playedRank.keys
        buckets = mapOf(
            Bucket.ARTIST_PLAYED to known.filterTo(mutableListOf(), ::isBySeedArtist),
            // Interludes and skits only when the user has played them.
            Bucket.ALBUM to album.map(RadioCandidate::of)
                .filter { it.key in playedRank || it.song.duration == 0L || it.song.duration >= MIN_ALBUM_TRACK_MS }
                .sortedBy { playedRank[it.key] ?: Int.MAX_VALUE }.toMutableList(),
            Bucket.ARTIST_TOP to artistTopSongs.map(RadioCandidate::of).filterTo(mutableListOf(), ::isBySeedArtist),
            Bucket.SIMILAR_PLAYED to known.filterTo(mutableListOf(), ::isSimilar),
            Bucket.SIMILAR to mutableListOf(),
        )
    }

    private fun isBySeedArtist(candidate: RadioCandidate) = seedArtist.isNotEmpty() && seedArtist in candidate.artistKeys

    private fun isSimilar(candidate: RadioCandidate) = !isBySeedArtist(candidate) && candidate.mainArtist in circle

    /** Offers songs from YouTube, best first; those outside the circle and sped-up edits are dropped. */
    fun offer(songs: List<YtSong>) {
        val similar = buckets.getValue(Bucket.SIMILAR)
        val top = buckets.getValue(Bucket.ARTIST_TOP)
        val known = (similar + top).mapTo(HashSet()) { it.key }
        songs.filterNot { ALTERED_EDIT.containsMatchIn(it.title) }.map(RadioCandidate::of).forEach { candidate ->
            val bucket = if (isBySeedArtist(candidate)) top else if (isSimilar(candidate)) similar else return@forEach
            if (known.add(candidate.key)) bucket += candidate
        }
    }

    /** Similar songs that could still play. */
    fun similarLeft(skip: Set<String>): Int =
        (buckets.getValue(Bucket.SIMILAR) + buckets.getValue(Bucket.SIMILAR_PLAYED))
            .filter { it.key !in usedKeys && it.song.id !in skip && !isHidden(it) }.distinctBy { it.key }.size

    /** Lets every song play again, for a radio that has used up its circle. */
    fun startOver() {
        usedKeys.clear()
        usedKeys += seedKey
    }

    /** Lets the songs with these [ids] play again: they were queued but taken out before playing. */
    fun putBack(ids: Set<String>) {
        buckets.values.forEach { songs -> songs.forEach { if (it.song.id in ids) usedKeys -= it.key } }
        usedKeys += seedKey
    }

    /**
     * Up to [count] songs in playing order. [skip] (song ids) never play; [heardLately] only holds
     * back suggestions, not songs the user has chosen to listen to before.
     */
    fun next(
        count: Int,
        skip: Set<String>,
        heardLately: Set<String> = emptySet(),
        style: RadioStyle = RadioStyle.BALANCED,
    ): List<RadioCandidate> {
        val out = ArrayList<RadioCandidate>(count)
        val perArtist = HashMap<String, Int>()

        fun find(bucket: Bucket, strict: Boolean): RadioCandidate? = buckets.getValue(bucket).let {
            // Discover starts from the far end: less expected artists, and their less known songs.
            if (style == RadioStyle.DISCOVER && bucket == Bucket.SIMILAR) it.asReversed() else it
        }.firstOrNull {
            it.key !in usedKeys && it.song.id !in skip && !isHidden(it) &&
                (!strict || (it.mainArtist != lastArtist &&
                    (isBySeedArtist(it) || (perArtist[it.mainArtist] ?: 0) < MAX_PER_SIMILAR_ARTIST) &&
                    (bucket == Bucket.ARTIST_PLAYED || bucket == Bucket.SIMILAR_PLAYED || it.song.id !in heardLately) &&
                    // Discover keeps known songs to the slots meant for them.
                    (style != RadioStyle.DISCOVER || bucket == Bucket.SIMILAR_PLAYED || it.key !in playedKeys)))
        }
        val pattern = PATTERNS.getValue(style)

        while (out.size < count) {
            val wanted = pattern[slot % pattern.size]
            val order = if (style == RadioStyle.FAMILIAR && wanted == Bucket.SIMILAR_PLAYED) FAMILIAR_FALLBACK else FALLBACKS.getValue(wanted)
            val pick = order.firstNotNullOfOrNull { find(it, strict = true) }
                ?: order.firstNotNullOfOrNull { find(it, strict = false) }
                ?: break
            slot++
            usedKeys += pick.key
            lastArtist = pick.mainArtist
            perArtist.merge(pick.mainArtist, 1, Int::plus)
            out += pick
        }
        return out
    }

    private companion object {
        const val MAX_PER_SIMILAR_ARTIST = 3
        const val MIN_ALBUM_TRACK_MS = 90_000L
        val ALTERED_EDIT = Regex("\\b(sped[ -]?up|slowed|nightcore)\\b", RegexOption.IGNORE_CASE)

        /**
         * The order songs are taken in, ten at a time. Balanced: four by the seed's artist and six by
         * similar artists, two of those known. Familiar: mostly songs the user plays. Discover:
         * mostly similar artists' songs the user has not played.
         */
        val PATTERNS = mapOf(
            RadioStyle.FAMILIAR to listOf(
                Bucket.SIMILAR_PLAYED, Bucket.ARTIST_PLAYED, Bucket.SIMILAR_PLAYED, Bucket.ALBUM, Bucket.SIMILAR_PLAYED,
                Bucket.ARTIST_PLAYED, Bucket.SIMILAR, Bucket.ARTIST_TOP, Bucket.SIMILAR_PLAYED, Bucket.ARTIST_PLAYED,
            ),
            RadioStyle.BALANCED to listOf(
                Bucket.SIMILAR, Bucket.ARTIST_PLAYED, Bucket.SIMILAR_PLAYED, Bucket.ALBUM, Bucket.SIMILAR,
                Bucket.SIMILAR, Bucket.ARTIST_PLAYED, Bucket.SIMILAR_PLAYED, Bucket.ARTIST_TOP, Bucket.SIMILAR,
            ),
            RadioStyle.DISCOVER to listOf(
                Bucket.SIMILAR, Bucket.SIMILAR, Bucket.ALBUM, Bucket.SIMILAR, Bucket.SIMILAR,
                Bucket.SIMILAR_PLAYED, Bucket.SIMILAR, Bucket.ARTIST_TOP, Bucket.SIMILAR, Bucket.SIMILAR,
            ),
        )

        /** With nothing known by similar artists, the seed's own artist is the most familiar. */
        val FAMILIAR_FALLBACK =
            listOf(Bucket.SIMILAR_PLAYED, Bucket.ARTIST_PLAYED, Bucket.ARTIST_TOP, Bucket.ALBUM, Bucket.SIMILAR)

        /** What plays when a slot's own bucket has nothing left. */
        val FALLBACKS = mapOf(
            Bucket.ARTIST_PLAYED to listOf(Bucket.ARTIST_PLAYED, Bucket.ALBUM, Bucket.ARTIST_TOP, Bucket.SIMILAR_PLAYED, Bucket.SIMILAR),
            Bucket.ALBUM to listOf(Bucket.ALBUM, Bucket.ARTIST_PLAYED, Bucket.ARTIST_TOP, Bucket.SIMILAR, Bucket.SIMILAR_PLAYED),
            Bucket.ARTIST_TOP to listOf(Bucket.ARTIST_TOP, Bucket.ARTIST_PLAYED, Bucket.ALBUM, Bucket.SIMILAR, Bucket.SIMILAR_PLAYED),
            Bucket.SIMILAR_PLAYED to listOf(Bucket.SIMILAR_PLAYED, Bucket.SIMILAR, Bucket.ARTIST_PLAYED, Bucket.ALBUM, Bucket.ARTIST_TOP),
            Bucket.SIMILAR to listOf(Bucket.SIMILAR, Bucket.SIMILAR_PLAYED, Bucket.ARTIST_TOP, Bucket.ARTIST_PLAYED, Bucket.ALBUM),
        )
    }
}
