package com.lostf1sh.pixelplayeross.presentation.recap

import androidx.compose.runtime.Immutable
import com.lostf1sh.pixelplayeross.data.stats.ListeningPersonality
import com.lostf1sh.pixelplayeross.data.stats.ListeningRecap
import com.lostf1sh.pixelplayeross.data.stats.PlaybackStatsRepository
import com.lostf1sh.pixelplayeross.data.stats.PlaybackStatsRepository.SongPlaybackSummary
import com.lostf1sh.pixelplayeross.data.stats.peakIndex
import com.lostf1sh.pixelplayeross.utils.GenreParser
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** How many entries the ranked slides show, the leader included. */
internal const val RECAP_RANKING_SIZE = 5

@Immutable
sealed interface RecapUiState {
    data object Loading : RecapUiState

    /** The year has too little listening (or none) for a story. */
    data class NotEnoughData(val year: Int) : RecapUiState

    data class Ready(val model: RecapUiModel) : RecapUiState
}

@Immutable
data class RecapUiModel(
    val year: Int,
    val isSoFar: Boolean,
    val slides: ImmutableList<RecapSlide>
)

@Immutable
data class RecapArtistItem(
    val name: String,
    val durationMs: Long,
    val songCount: Int,
    /** The artist's picture, else the cover of their most played track. */
    val imageUri: String?
)

@Immutable
data class RecapAlbumItem(
    val title: String,
    val artUri: String?,
    val durationMs: Long,
    val playCount: Int
)

@Immutable
data class RecapSongItem(
    val songId: String,
    val title: String,
    /** Null when the song has no artist tag. */
    val artist: String?,
    val artUri: String?,
    val durationMs: Long,
    val playCount: Int
)

@Immutable
data class RecapGenreItem(
    val name: String,
    val durationMs: Long,
    /** Share of all listening, from 0 to 1. */
    val share: Float
)

/** One page of the recap story. Each kind appears at most once, so [key] is stable. */
@Immutable
sealed interface RecapSlide {
    val key: String

    data class Intro(val year: Int, val isSoFar: Boolean) : RecapSlide {
        override val key: String get() = "intro"
    }

    data class Minutes(
        val year: Int,
        val totalMs: Long,
        val activeDays: Int,
        val averageDailyMs: Long,
        /** Share of listening streamed from YouTube Music, from 0 to 1. */
        val youtubeShare: Float = 0f
    ) : RecapSlide {
        override val key: String get() = "minutes"
    }

    data class Months(
        /** Twelve entries, January first. */
        val monthlyMs: ImmutableList<Long>,
        val peakMonthIndex: Int
    ) : RecapSlide {
        override val key: String get() = "months"
    }

    data class Clock(
        /** Twenty-four entries, midnight first. */
        val hourlyMs: ImmutableList<Long>,
        val personality: ListeningPersonality,
        val favoriteDay: DayOfWeek?,
        /** The hour of the day (0 to 23) with the most listening. */
        val peakHour: Int?
    ) : RecapSlide {
        override val key: String get() = "clock"
    }

    /**
     * A "guess before you see it" page. Answering is optional: tapping past it skips it, but the
     * story waits on it rather than moving on by itself.
     */
    data class Quiz(
        val kind: RecapQuizKind,
        val year: Int,
        val options: ImmutableList<RecapQuizOption>,
        val answerIndex: Int
    ) : RecapSlide {
        override val key: String get() = "quiz_${kind.name.lowercase()}"
    }

    /** How varied the year's taste was, and the label that sums it up. */
    data class Taste(val taste: RecapTaste) : RecapSlide {
        override val key: String get() = "taste"
    }

    data class Dedication(
        val longestStreakDays: Int,
        val longestSessionMs: Long,
        val biggestDay: LocalDate,
        val biggestDayMs: Long,
        val firstSong: RecapSongItem?
    ) : RecapSlide {
        override val key: String get() = "dedication"
    }

    data class Genres(val genres: ImmutableList<RecapGenreItem>) : RecapSlide {
        override val key: String get() = "genres"
    }

    data class Decade(val decade: Int, val share: Float) : RecapSlide {
        override val key: String get() = "decade"
    }

    data class TopAlbums(
        val albums: ImmutableList<RecapAlbumItem>,
        val uniqueAlbums: Int
    ) : RecapSlide {
        override val key: String get() = "albums"
    }

    data class TopArtists(
        val artists: ImmutableList<RecapArtistItem>,
        val uniqueArtists: Int
    ) : RecapSlide {
        override val key: String get() = "artists"
    }

    data class TopSongs(
        val songs: ImmutableList<RecapSongItem>,
        val uniqueSongs: Int
    ) : RecapSlide {
        override val key: String get() = "songs"
    }

    /** The year's listener type, built from when, what, how much and where they listen. */
    data class Persona(val persona: RecapPersona, val year: Int) : RecapSlide {
        override val key: String get() = "persona"
    }

    data class Summary(
        val year: Int,
        val isSoFar: Boolean,
        val totalMs: Long,
        val topArtist: RecapArtistItem?,
        val topSong: RecapSongItem?,
        val topGenre: String?,
        val topAlbum: RecapAlbumItem?,
        val personality: ListeningPersonality,
        val canPlayTopSongs: Boolean,
        val taste: RecapTaste? = null,
        val persona: RecapPersona? = null
    ) : RecapSlide {
        override val key: String get() = "summary"
    }
}

enum class RecapQuizKind { ARTIST, SONG, MINUTES }

@Immutable
data class RecapQuizOption(
    val title: String,
    val subtitle: String? = null,
    val artUri: String? = null,
    /** Set for the minutes quiz, whose options are numbers formatted on screen. */
    val minutes: Long? = null
)

/** What the year's spread of genres (or artists, without genre tags) says about the listener. */
enum class RecapTasteIdentity { DEVOTEE, EXPLORER, SHAPESHIFTER, COMFORT }

@Immutable
data class RecapTaste(
    val identity: RecapTasteIdentity,
    /** True when measured over genres, false when over artists (too few genre tags). */
    val byGenre: Boolean,
    /** The leading genre or artist. */
    val leader: String,
    /** The leader's share of listening, from 0 to 1. */
    val leaderShare: Float,
    /** 0 (one thing on repeat) to 100 (all over the map). */
    val varietyScore: Int,
    val artistCount: Int
)

/** How much someone listens on the days they listen at all. */
enum class RecapRhythm { EASYGOING, STEADY, RELENTLESS }

/** Where the listening came from: own files, YouTube Music, or both. */
enum class RecapSource { COLLECTOR, HYBRID, STREAMER }

/**
 * One of [RecapPersona.TYPE_COUNT] listener types: time of day names it and colours it, taste
 * picks its main shape, rhythm and source decide what orbits it. Every combination draws a
 * different emblem, so it reads as "yours" without shipping any artwork.
 */
@Immutable
data class RecapPersona(
    val time: ListeningPersonality,
    val identity: RecapTasteIdentity,
    val rhythm: RecapRhythm,
    val source: RecapSource
) {
    /** 1-based position among all types, shown as "No. 42". */
    val number: Int
        get() = ((time.ordinal * RecapTasteIdentity.entries.size + identity.ordinal) *
            RecapRhythm.entries.size + rhythm.ordinal) * RecapSource.entries.size + source.ordinal + 1

    companion object {
        val TYPE_COUNT = ListeningPersonality.entries.size * RecapTasteIdentity.entries.size *
            RecapRhythm.entries.size * RecapSource.entries.size
    }
}

private fun recapPersona(
    recap: ListeningRecap,
    taste: RecapTaste?,
    youtubeShare: Float
): RecapPersona? {
    taste ?: return null
    val summary = recap.summary
    val perActiveDayMinutes = if (summary.activeDays > 0) {
        summary.totalDurationMs / summary.activeDays / 60_000L
    } else 0L
    return RecapPersona(
        time = recap.personality,
        identity = taste.identity,
        rhythm = when {
            perActiveDayMinutes < 30 -> RecapRhythm.EASYGOING
            perActiveDayMinutes < 120 -> RecapRhythm.STEADY
            else -> RecapRhythm.RELENTLESS
        },
        source = when {
            youtubeShare < 0.25f -> RecapSource.COLLECTOR
            youtubeShare < 0.75f -> RecapSource.HYBRID
            else -> RecapSource.STREAMER
        }
    )
}

/**
 * The story for [recap]: intro, minutes and summary always, every other slide only when it has
 * something to show. The repository's "unknown" buckets are grouping keys, never shown, and
 * neither are the cloud source placeholders ([GenreParser.isSourcePlaceholder]) among genres.
 *
 * @param artistImages picture per artist name, see [RecapArtistItem.imageUri].
 * @param canPlayTopSongs whether any top song is still in the library to play.
 */
internal fun buildRecapSlides(
    recap: ListeningRecap,
    isSoFar: Boolean,
    artistImages: Map<String, String>,
    canPlayTopSongs: Boolean,
    youtubeShare: Float = 0f
): List<RecapSlide> {
    val summary = recap.summary
    val totalMs = summary.totalDurationMs

    val artists = summary.topArtists
        .filter { it.artist != PlaybackStatsRepository.UNKNOWN_ARTIST && it.totalDurationMs > 0L }
        .take(RECAP_RANKING_SIZE)
        .map {
            RecapArtistItem(
                name = it.artist,
                durationMs = it.totalDurationMs,
                songCount = it.uniqueSongs,
                imageUri = artistImages[it.artist]
            )
        }
    val albums = summary.topAlbums
        .filter { it.album != PlaybackStatsRepository.UNKNOWN_ALBUM && it.totalDurationMs > 0L }
        .take(RECAP_RANKING_SIZE)
        .map {
            RecapAlbumItem(
                title = it.album,
                artUri = it.albumArtUri,
                durationMs = it.totalDurationMs,
                playCount = it.playCount
            )
        }
    // Jellyfin and Navidrome songs without a genre are stored under the source's name.
    val genres = summary.topGenres
        .filter {
            it.genre != PlaybackStatsRepository.UNKNOWN_GENRE &&
                !GenreParser.isSourcePlaceholder(it.genre) &&
                it.totalDurationMs > 0L
        }
        .take(RECAP_RANKING_SIZE)
        .map {
            RecapGenreItem(
                name = it.genre,
                durationMs = it.totalDurationMs,
                share = if (totalMs > 0L) (it.totalDurationMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f
            )
        }
    val songs = summary.topSongs
        .filter { it.totalDurationMs > 0L }
        .take(RECAP_RANKING_SIZE)
        .map { it.toRecapItem() }

    val taste = recapTaste(recap, genres)
    val persona = recapPersona(recap, taste, youtubeShare)
    // Seeded by the year, so the options keep their order when the story is rebuilt.
    val random = Random(recap.year)

    return buildList {
        add(RecapSlide.Intro(year = recap.year, isSoFar = isSoFar))
        minutesQuiz(recap.year, totalMs, random)?.let(::add)
        add(
            RecapSlide.Minutes(
                year = recap.year,
                totalMs = totalMs,
                activeDays = summary.activeDays,
                // The Stats year view's own per-day figure, so the two screens agree.
                averageDailyMs = summary.averageDailyDurationMs,
                youtubeShare = youtubeShare
            )
        )
        peakIndex(recap.monthlyDurationsMs)?.let { peak ->
            add(RecapSlide.Months(monthlyMs = recap.monthlyDurationsMs.toImmutableList(), peakMonthIndex = peak))
        }
        if (recap.hourlyDurationsMs.any { it > 0L }) {
            add(
                RecapSlide.Clock(
                    hourlyMs = recap.hourlyDurationsMs.toImmutableList(),
                    personality = recap.personality,
                    favoriteDay = recap.favoriteDayOfWeek,
                    peakHour = peakIndex(recap.hourlyDurationsMs)
                )
            )
        }
        recap.biggestDay?.let { biggestDay ->
            add(
                RecapSlide.Dedication(
                    longestStreakDays = summary.longestStreakDays,
                    longestSessionMs = summary.longestSessionDurationMs,
                    biggestDay = biggestDay,
                    biggestDayMs = recap.biggestDayDurationMs,
                    firstSong = recap.firstSong?.let { first ->
                        RecapSongItem(
                            songId = first.songId,
                            title = first.title,
                            artist = first.artist.displayableArtist(),
                            artUri = first.albumArtUri,
                            durationMs = 0L,
                            playCount = 0
                        )
                    }
                )
            )
        }
        if (genres.isNotEmpty()) add(RecapSlide.Genres(genres.toImmutableList()))
        taste?.let { add(RecapSlide.Taste(it)) }
        recap.topDecade?.let { decade -> add(RecapSlide.Decade(decade = decade, share = recap.topDecadeShare)) }
        if (albums.isNotEmpty()) {
            add(RecapSlide.TopAlbums(albums = albums.toImmutableList(), uniqueAlbums = recap.uniqueAlbums))
        }
        if (artists.size >= QUIZ_MIN_OPTIONS) {
            add(
                quiz(RecapQuizKind.ARTIST, recap.year, random, artists.take(QUIZ_MAX_OPTIONS).map {
                    RecapQuizOption(title = it.name, artUri = it.imageUri)
                })
            )
        }
        if (artists.isNotEmpty()) {
            add(RecapSlide.TopArtists(artists = artists.toImmutableList(), uniqueArtists = recap.uniqueArtists))
        }
        if (songs.size >= QUIZ_MIN_OPTIONS) {
            add(
                quiz(RecapQuizKind.SONG, recap.year, random, songs.take(QUIZ_MAX_OPTIONS).map {
                    RecapQuizOption(title = it.title, subtitle = it.artist, artUri = it.artUri)
                })
            )
        }
        if (songs.isNotEmpty()) {
            add(RecapSlide.TopSongs(songs = songs.toImmutableList(), uniqueSongs = summary.uniqueSongs))
        }
        persona?.let { add(RecapSlide.Persona(persona = it, year = recap.year)) }
        add(
            RecapSlide.Summary(
                year = recap.year,
                isSoFar = isSoFar,
                totalMs = totalMs,
                topArtist = artists.firstOrNull(),
                topSong = songs.firstOrNull(),
                topGenre = genres.firstOrNull()?.name,
                topAlbum = albums.firstOrNull(),
                personality = recap.personality,
                canPlayTopSongs = canPlayTopSongs,
                taste = taste,
                persona = persona
            )
        )
    }
}

private fun SongPlaybackSummary.toRecapItem() = RecapSongItem(
    songId = songId,
    title = title,
    artist = artist.displayableArtist(),
    artUri = albumArtUri,
    durationMs = totalDurationMs,
    playCount = playCount
)

/** Null for a blank tag or the repository's own fallback name. */
private fun String.displayableArtist(): String? =
    takeIf { it.isNotBlank() && it != PlaybackStatsRepository.UNKNOWN_ARTIST }

private const val QUIZ_MIN_OPTIONS = 3
private const val QUIZ_MAX_OPTIONS = 4

/** A quiz whose right answer is the first of [ranked], shown among the others in random order. */
private fun quiz(kind: RecapQuizKind, year: Int, random: Random, ranked: List<RecapQuizOption>): RecapSlide.Quiz {
    val shuffled = ranked.shuffled(random)
    return RecapSlide.Quiz(
        kind = kind,
        year = year,
        options = shuffled.toImmutableList(),
        answerIndex = shuffled.indexOf(ranked.first())
    )
}

/** "How many minutes?" with the real total (rounded like the others) among two decoys. */
private fun minutesQuiz(year: Int, totalMs: Long, random: Random): RecapSlide.Quiz? {
    val minutes = recapListenedMinutes(totalMs)
    if (minutes < 60) return null
    val real = roundForQuiz(minutes)
    val decoys = listOf(0.45, 0.7, 1.5, 2.2)
        .map { roundForQuiz((minutes * it).roundToLong()) }
        .filter { it != real && abs(it - real) > real / 10 }
        .distinct()
        .shuffled(random)
        .take(2)
    if (decoys.size < 2) return null
    val options = (decoys + real).sorted().map { RecapQuizOption(title = "", minutes = it) }
    return RecapSlide.Quiz(
        kind = RecapQuizKind.MINUTES,
        year = year,
        options = options.toImmutableList(),
        answerIndex = options.indexOfFirst { it.minutes == real }
    )
}

/** Two significant figures, so the right answer does not stand out by being the only exact one. */
private fun roundForQuiz(value: Long): Long {
    if (value < 100) return value
    var step = 1L
    while (value / step >= 100) step *= 10
    return ((value + step / 2) / step) * step
}

/**
 * The year's taste, from genre shares when genre tags cover enough of the listening (YouTube
 * songs have none), else from artist shares. Variety is the inverse Simpson index (how many
 * equally loved genres or artists the spread is worth) scaled to 0..100.
 */
private fun recapTaste(recap: ListeningRecap, genres: List<RecapGenreItem>): RecapTaste? {
    val summary = recap.summary
    val totalMs = summary.totalDurationMs.takeIf { it > 0L } ?: return null
    val untaggedMs = summary.topGenres
        .filter { it.genre == PlaybackStatsRepository.UNKNOWN_GENRE || GenreParser.isSourcePlaceholder(it.genre) }
        .sumOf { it.totalDurationMs }
    val taggedMs = (totalMs - untaggedMs).coerceAtLeast(0L)
    val byGenre = genres.isNotEmpty() && taggedMs >= totalMs * 0.4

    val leader: String
    val durations: List<Long>
    val restMs: Long
    val restSpread: Int
    val cap: Float
    if (byGenre) {
        val genreDurations = genres.map { it.durationMs }
        leader = genres.first().name
        durations = genreDurations
        restMs = (taggedMs - genreDurations.sum()).coerceAtLeast(0L)
        restSpread = 4
        cap = 8f
    } else {
        val artists = summary.topArtists
            .filter { it.artist != PlaybackStatsRepository.UNKNOWN_ARTIST && it.totalDurationMs > 0L }
        if (artists.isEmpty()) return null
        leader = artists.first().artist
        durations = artists.map { it.totalDurationMs }
        restMs = (totalMs - durations.sum()).coerceAtLeast(0L)
        restSpread = (recap.uniqueArtists - artists.size).coerceIn(1, 25)
        cap = 15f
    }
    val whole = (durations.sum() + restMs).toDouble().takeIf { it > 0.0 } ?: return null
    val shares = durations.map { it / whole } + List(if (restMs > 0L) restSpread else 0) { restMs / whole / restSpread }
    val effective = 1.0 / shares.sumOf { it * it }
    val variety = ((effective - 1.0) / (cap - 1.0)).coerceIn(0.0, 1.0)
    val leaderShare = (durations.first() / whole).toFloat()
    val identity = when {
        leaderShare >= 0.45f -> RecapTasteIdentity.DEVOTEE
        variety >= 0.6 -> RecapTasteIdentity.EXPLORER
        variety >= 0.3 -> RecapTasteIdentity.SHAPESHIFTER
        else -> RecapTasteIdentity.COMFORT
    }
    return RecapTaste(
        identity = identity,
        byGenre = byGenre,
        leader = leader,
        leaderShare = leaderShare,
        varietyScore = (variety * 100).roundToLong().toInt(),
        artistCount = recap.uniqueArtists
    )
}
