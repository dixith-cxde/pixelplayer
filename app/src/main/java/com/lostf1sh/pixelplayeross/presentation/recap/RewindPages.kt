package com.lostf1sh.pixelplayeross.presentation.recap

/** One page of the story: a slide, or one of the scenes it is told in. */
internal data class RewindPageSpec(
    val slide: RecapSlide,
    val kind: RewindSlideKind,
    val key: String = slide.key,
)

/**
 * The pages [slides] are told on. With [staged] scenes the top artists and songs come up in
 * their order first and the leader then grows out of its place, and the first song of the year
 * has a page of its own; otherwise every slide is one page.
 */
internal fun rewindPagesOf(slides: List<RecapSlide>, staged: Boolean): List<RewindPageSpec> = buildList {
    val firstSong = slides.firstNotNullOfOrNull { it as? RecapSlide.Dedication }?.takeIf { it.firstSong != null }
    for (slide in slides) {
        when {
            staged && slide is RecapSlide.TopArtists && slide.artists.size > 1 ->
                add(RewindPageSpec(slide, RewindSlideKind.Artists, "${slide.key}_ranking"))
            staged && slide is RecapSlide.TopSongs && slide.songs.size > 1 ->
                add(RewindPageSpec(slide, RewindSlideKind.Songs, "${slide.key}_ranking"))
        }
        add(RewindPageSpec(slide, slide.toRewindKind()))
        if (staged && slide is RecapSlide.Intro && firstSong != null) {
            add(RewindPageSpec(firstSong, RewindSlideKind.FirstSong, "${firstSong.key}_first"))
        }
    }
}

private fun RecapSlide.toRewindKind(): RewindSlideKind = when (this) {
    is RecapSlide.Intro -> RewindSlideKind.Intro
    is RecapSlide.Minutes -> RewindSlideKind.Minutes
    is RecapSlide.Months -> RewindSlideKind.Months
    is RecapSlide.Clock -> RewindSlideKind.Clock
    is RecapSlide.Quiz -> RewindSlideKind.Quiz
    is RecapSlide.Taste -> RewindSlideKind.Taste
    is RecapSlide.Dedication -> RewindSlideKind.Streak
    is RecapSlide.Genres -> RewindSlideKind.Discoveries
    is RecapSlide.Decade -> RewindSlideKind.Replay
    is RecapSlide.TopAlbums -> RewindSlideKind.Album
    is RecapSlide.TopArtists -> RewindSlideKind.TopArtist
    is RecapSlide.TopSongs -> RewindSlideKind.TopSong
    is RecapSlide.Persona -> RewindSlideKind.Persona
    is RecapSlide.Summary -> RewindSlideKind.Closing
}

/** Every cover the story shows, in the order it shows them. */
internal fun coversOf(slides: List<RecapSlide>): List<String> = buildList {
    slides.firstNotNullOfOrNull { (it as? RecapSlide.Dedication)?.firstSong?.artUri }?.let(::add)
    for (slide in slides) {
        when (slide) {
            is RecapSlide.TopAlbums -> slide.albums.mapNotNullTo(this) { it.artUri }
            is RecapSlide.TopArtists -> slide.artists.mapNotNullTo(this) { it.imageUri }
            is RecapSlide.TopSongs -> slide.songs.mapNotNullTo(this) { it.artUri }
            else -> Unit
        }
    }
}.filter { it.isNotBlank() }.distinct()

/** Album art for the number, not the artists' portraits. */
internal fun digitCoversOf(slides: List<RecapSlide>): List<String> = buildList {
    for (slide in slides) {
        if (slide is RecapSlide.TopSongs) slide.songs.mapNotNullTo(this) { it.artUri }
        if (slide is RecapSlide.TopAlbums) slide.albums.mapNotNullTo(this) { it.artUri }
    }
}.filter { it.isNotBlank() }.distinct()

/** The drawn scenes of [pages], null for a page that is laid out instead. */
internal fun rewindScenesOf(
    pages: List<RewindPageSpec>,
    palettes: List<RecapPalette>,
    stage: RewindStage,
    tale: RewindTale,
    number: RewindNumber,
    digitsFrom: List<DigitPlace>,
    opened: () -> Float,
    closing: () -> Boolean,
    ready: () -> Boolean,
): List<RewindScene?> {
    val scenes = ArrayList<RewindScene?>(pages.size)
    pages.forEachIndexed { i, page ->
        val palette = palettes[i]
        val next = palettes.getOrNull(i + 1)
        val before = scenes.lastOrNull()
        scenes += when (val slide = page.slide) {
            is RecapSlide.Intro ->
                IntroScene(stage, palette, tale, slide, number, digitsFrom, opened, closing, ready)
            is RecapSlide.Minutes -> MinutesScene(stage, palette, tale, slide, next)
            is RecapSlide.Months -> MonthsScene(stage, palette, tale, slide)
            is RecapSlide.Clock -> ClockScene(stage, palette, tale, slide)
            is RecapSlide.Dedication -> {
                val first = slide.firstSong
                if (page.kind == RewindSlideKind.FirstSong && first != null) {
                    FirstSongScene(stage, palette, tale, first)
                } else {
                    StreakScene(stage, palette, tale, slide)
                }
            }
            is RecapSlide.Genres -> GenresScene(stage, palette, tale, slide)
            is RecapSlide.Taste -> TasteScene(stage, palette, tale, slide)
            is RecapSlide.Decade -> DecadeScene(stage, palette, tale, slide)
            is RecapSlide.TopAlbums -> AlbumScene(stage, palette, tale, slide)
            is RecapSlide.TopArtists -> if (page.kind == RewindSlideKind.Artists && next != null) {
                ArtistsScene(stage, palette, tale, slide, next)
            } else {
                TopArtistScene(stage, palette, tale, slide, before as? ArtistsScene)
            }
            is RecapSlide.TopSongs -> if (page.kind == RewindSlideKind.Songs) {
                SongsScene(stage, palette, tale, slide)
            } else {
                TopSongScene(stage, palette, tale, slide, before as? SongsScene)
            }
            is RecapSlide.Quiz, is RecapSlide.Persona, is RecapSlide.Summary -> null
        }
    }
    return scenes
}
