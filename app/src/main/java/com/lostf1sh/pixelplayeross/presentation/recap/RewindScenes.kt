package com.lostf1sh.pixelplayeross.presentation.recap

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** What a scene needs to turn the year's figures into words. */
internal class RewindTale(val resources: Resources, val locale: Locale, val is24Hour: Boolean) {
    private val numbers = NumberFormat.getIntegerInstance(locale)
    private val percents = NumberFormat.getPercentInstance(locale)

    fun text(id: Int, vararg args: Any): String = resources.getString(id, *args)
    fun plural(id: Int, count: Int): String = resources.getQuantityString(id, count, count)
    fun number(value: Long): String = numbers.format(value)
    fun percent(share: Float): String = percents.format(share.toDouble())
    fun duration(ms: Long): String = formatRecapDuration(resources, ms)

    fun month(index: Int, style: TextStyle): String =
        Month.of(index + 1).getDisplayName(style, locale).replaceFirstChar { it.titlecase(locale) }

    fun day(day: DayOfWeek): String =
        day.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    /** One label for each hour of the day, midnight first. */
    val hours: List<String> by lazy {
        val formatter = android.icu.text.DateFormat.getInstanceForSkeleton(if (is24Hour) "H" else "ha", locale)
        val calendar = android.icu.util.Calendar.getInstance(locale)
        List(24) { hour ->
            calendar.clear()
            calendar.set(2000, android.icu.util.Calendar.JANUARY, 1, hour, 0)
            formatter.format(calendar.time)
        }
    }

    fun date(date: java.time.LocalDate): String {
        val format = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.MEDIUM, locale)
        format.timeZone = android.icu.util.TimeZone.GMT_ZONE
        return format.format(Date(date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()))
    }

    companion object {
        fun is24Hour(context: android.content.Context): Boolean = DateFormat.is24HourFormat(context)
    }
}

/** One full-screen page of the story, drawn in stage units. */
internal abstract class RewindScene(
    protected val stage: RewindStage,
    protected val palette: RecapPalette,
    protected val tale: RewindTale,
) {
    /** When everything on it has come, in seconds. */
    open val told: Float = 5f

    protected abstract fun lines(): List<RewindLine>
    protected val words: RewindWords by lazy { RewindWords(stage, lines(), stage.right - stage.left) }
    protected open val wordsTop: Float get() = stage.top + 14f * stage.k

    /** The first free line under the words. */
    protected val underWords: Float get() = wordsTop + words.height
    protected val ink: Color get() = palette.content
    protected val quiet: Color get() = palette.content.copy(alpha = 0.72f)
    protected val foot: Float get() = stage.height - stage.bottom

    /** What a screen reader says for the page. */
    open val spoken: String get() = lines().map { it.text }.filter { it.isNotBlank() }.joinToString(". ")

    abstract fun DrawScope.paint(t: Float)

    protected fun DrawScope.paintWords(t: Float) = with(words) { paint(stage.left, wordsTop, t, ink) }

    /** Small figures side by side at the foot of a page. */
    protected fun DrawScope.paintFacts(facts: List<Fact>, top: Float, t: Float, after: Float, color: Color = ink) {
        if (facts.isEmpty()) return
        val each = (stage.right - stage.left - 16f * (facts.size - 1)) / facts.size
        facts.forEachIndexed { i, fact ->
            val come = stage.rise(t, after + i * 0.1f, 150f, 0.78f)
            if (come <= 0f) return@forEachIndexed
            val x = stage.flip(stage.left + i * (each + 16f))
            val down = (1f - come) * 26f
            val seen = come.coerceIn(0f, 1f)
            label(stage, fact.value, x, top + 13f + down, 22f, color, 800, maxWidth = each, opacity = seen)
            label(
                stage, fact.label, x, top + 36f + down, 14f, color.copy(alpha = 0.78f), 500,
                maxWidth = each, least = 10f, opacity = seen,
            )
            if (fact.detail != null) {
                label(
                    stage, fact.detail, x, top + 54f + down, 14f, color.copy(alpha = 0.78f), 500,
                    maxWidth = each, least = 10f, opacity = seen,
                )
            }
        }
    }

    protected class Fact(val value: String, val label: String, val detail: String? = null) {
        val spoken: String get() = listOfNotNull("$label: $value", detail).joinToString(", ")
    }

    /** A cut-out per artist, album or song that stays the same through the whole story. */
    protected fun shapeOf(rank: Int): SoftShape = CutOuts[rank.mod(CutOuts.size)]

    protected fun monogram(name: String): String = name.trim().take(1).uppercase(tale.locale)

    protected companion object {
        val CutOuts = listOf(
            SoftShape.Flower, SoftShape.Hexagon, SoftShape.Cookie4, SoftShape.Sun, SoftShape.Cookie9,
            SoftShape.Puff, SoftShape.Cookie6, SoftShape.Clover, SoftShape.Cookie7, SoftShape.Burst,
        )

        /** Bands, doors and other things that need a few colours next to each other. */
        val Bands = listOf(
            Color(0xFFFFB45A) to Color(0xFF2B1A05),
            Color(0xFF38DCF8) to Color(0xFF05262B),
            Color(0xFFFBD54F) to Color(0xFF2B2205),
            Color(0xFFFFB4CB) to Color(0xFF4A0F2B),
            Color(0xFF8EA6FF) to Color(0xFF13214A),
        )
    }
}

/** The card's number travels to its place on the page while the card grows into the window. */
internal class IntroScene(
    stage: RewindStage,
    palette: RecapPalette,
    tale: RewindTale,
    private val slide: RecapSlide.Intro,
    private val number: RewindNumber,
    /** Where the digits stood on the card, in stage units. */
    private val from: List<DigitPlace>,
    private val opened: () -> Float,
    private val closing: () -> Boolean,
    private val ready: () -> Boolean,
) : RewindScene(stage, palette, tale) {
    override val told = 3f

    override fun lines(): List<RewindLine> {
        val hint = tale.text(R.string.recap_tap_hint)
        return listOf(
            RewindLine(tale.text(R.string.recap_intro_kicker), 17f, after = 0.3f),
            RewindLine.headline(
                tale.text(if (slide.isSoFar) R.string.recap_intro_title_so_far else R.string.recap_intro_title),
                size = 54f, gap = 8f, after = 0.38f, lines = 2,
            ),
            RewindLine(tale.text(R.string.recap_intro_subtitle), 16f, 500, gap = 10f, after = 0.6f, lines = 3),
            // Keeps its room while the year is still being added up, so nothing moves afterwards.
            RewindLine(hint, 15f, gap = 14f, after = 1.2f, live = { if (ready()) hint else " " }),
        )
    }

    override val spoken: String get() = "${number.text}. ${super.spoken}"

    override val wordsTop: Float get() = foot - 20f * stage.k - words.height

    private fun placeOf(i: Int): DigitPlace {
        val count = number.digits.size
        val top = stage.top + 12f
        val rows = (count + 1) / 2
        val room = wordsTop - 24f - top
        val size = min((stage.width - 36f) / 1.21f, room / (0.74f + 0.81f * (rows - 1)))
        val side = if (count == 1) 0f else if (i % 2 == 1) 0.295f else -0.295f
        return DigitPlace(
            Offset(stage.width / 2f + side * size, top + room / 2f + (i / 2 - (rows - 1) / 2f) * size * 0.81f),
            size,
        )
    }

    override fun DrawScope.paint(t: Float) {
        val open = opened()
        number.digits.forEachIndexed { i, digit ->
            val to = placeOf(i)
            var at = to.at
            var size = to.size
            var turn = 0f
            val start = from.getOrNull(i)
            if (open < 1f && start != null) {
                // Each digit sets off a moment after the one before it.
                val along = (open * 1.1f - i * 0.03f).coerceIn(0f, 1f)
                at = Offset(mix(start.at.x, to.at.x, along), mix(start.at.y, to.at.y, along))
                size = mix(start.size, to.size, along)
                turn = sin(along * PI.toFloat()) * (if (i % 2 == 1) 0.1f else -0.1f)
            }
            with(digit) {
                paint(stage, at, size * growth, turn, palette.background, lerp(palette.background, ink, 0.28f))
            }
        }
        // On the way back the words are gone before the digits reach the card.
        if (closing() && open * 2.6f - 1.6f <= 0.5f) return
        paintWords(t)
    }
}

/** The first song of the year. Its cover comes up like a morning. */
internal class FirstSongScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val song: RecapSongItem,
) : RewindScene(stage, palette, tale) {
    override val told = 4f

    override fun lines() = listOfNotNull(
        RewindLine.headline(tale.text(R.string.recap_dedication_first_song)),
        RewindLine(song.title, 25f, gap = 14f, after = 0.7f, least = 19f, lines = 2),
        song.artist?.let { RewindLine(it, 17f, 500, gap = 4f, after = 0.78f) },
    )

    override fun DrawScope.paint(t: Float) {
        val up = if (stage.still) 1f else 1f - exp(-t * 2.1f) * (1f + t * 2.1f)
        val radius = min(min(stage.width * 0.565f, 300f), (stage.height - underWords - 46f) / 1.74f)
        val at = Offset(stage.width / 2f, stage.height + 20f + radius - up * (radius * 1.74f + 20f))
        for (ring in 3 downTo 1) {
            val breath = sin(stage.now * 1.5f - ring * 0.8f) * 5f
            drawCircle(
                palette.accent.copy(alpha = floatArrayOf(0.22f, 0.13f, 0.07f)[ring - 1]),
                radius + ring * 38f * up + breath, at,
            )
        }
        shaped(stage, song.artUri, SoftShape.Circle, at, radius / 0.94f, palette.accent)
        paintWords(t)
    }
}

/** The minutes come up with the water, which is the page after this one. */
internal class MinutesScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale,
    private val slide: RecapSlide.Minutes, next: RecapPalette?,
) : RewindScene(stage, palette, tale) {
    private val water = next?.background ?: palette.content
    private val onWater = next?.content ?: palette.background
    private val minutes = recapListenedMinutes(slide.totalMs)
    private val whole = tale.number(minutes)
    private val unit = tale.resources.getQuantityString(
        R.plurals.recap_minutes_unit, minutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    )
    private val length: String? = run {
        val days = TimeUnit.MILLISECONDS.toDays(slide.totalMs).toInt()
        val hours = TimeUnit.MILLISECONDS.toHours(slide.totalMs).toInt()
        when {
            days >= 1 -> tale.plural(R.plurals.recap_minutes_days_equivalent, days)
            hours >= 1 -> tale.plural(R.plurals.recap_minutes_hours_equivalent, hours)
            else -> null
        }
    }
    private val facts = listOf(
        Fact(tale.duration(slide.averageDailyMs), tale.text(R.string.recap_minutes_daily_average)),
        Fact(tale.number(slide.activeDays.toLong()), tale.text(R.string.recap_minutes_active_days)),
    )
    private val sources = if (slide.youtubeShare > 0f) {
        tale.text(R.string.recap_minutes_youtube_share, tale.percent(slide.youtubeShare)) + " · " +
            tale.text(R.string.recap_minutes_library_share, tale.percent(1f - slide.youtubeShare))
    } else {
        null
    }

    /** Where the water comes to stand; the page after rises from here. */
    val waterLevel: Float = stage.height * 0.47f

    override fun lines() =
        listOf(RewindLine.headline(tale.text(R.string.recap_minutes_kicker, slide.year), 34f, lines = 2))

    override val spoken: String
        get() = listOfNotNull("${super.spoken} $whole $unit", length, facts[0].spoken, facts[1].spoken, sources)
            .joinToString(". ")

    private val surface = Path()

    override fun DrawScope.paint(t: Float) {
        val up = if (stage.still) 1f else smooth(t / 2.7f) * 0.985f + 0.015f * (t / 4f).coerceIn(0f, 1f)
        val level = mix(stage.height + 70f, waterLevel, up)
        val swell = if (stage.still) 7f else 7f + 13f * exp(-max(0f, t - 1.4f) * 0.9f)
        val value = if (stage.still) minutes else (minutes * easeOutCubic(t / 2.8f).toDouble()).roundToLong()
        val counted = if (value == minutes) whole else tale.number(value)
        val room = stage.width - 44f
        val size = stage.fit(whole, min(260f, stage.height * 0.36f), 48f, room, weight = 900, tracking = -0.05f)
        val baseline = level + size * 0.36f

        fun count(color: Color) = label(
            stage, counted, stage.width / 2f, baseline, size, color, 900, anchor = 0.5f, tracking = -0.05f,
            onBaseline = true, cached = value == minutes,
        )

        paintWords(t)
        count(ink)
        // The same number again in the water's own ink, only where the water has reached it.
        clipPath(waterPath(stage.width, stage.height, level, stage.now, swell, surface)) {
            drawRect(water, size = androidx.compose.ui.geometry.Size(stage.width, stage.height + 80f))
            count(onWater)
            var y = baseline + max(24f * stage.k, size * 0.22f) + 22f
            label(stage, unit, stage.width / 2f, y, 38f, onWater, 800, anchor = 0.5f, maxWidth = room)
            y += 46f * stage.k
            if (length != null) {
                label(stage, length, stage.width / 2f, y, 19f, onWater, anchor = 0.5f, maxWidth = room, least = 12f)
            }
            val low = if (sources == null) 0f else 26f
            paintFacts(facts, foot - 58f - low, t, 2.3f, onWater)
            if (sources != null) {
                label(
                    stage, sources, stage.flip(stage.left), foot - 10f, 14f, onWater, 500,
                    maxWidth = room, least = 10f, opacity = stage.ramp(t, 2.6f, 0.33f),
                )
            }
        }
    }
}

/** Twelve months around a wheel; the biggest one grows out of its row once all have come. */
internal class MonthsScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.Months,
) : RewindScene(stage, palette, tale) {
    override val told = 7f
    private val biggest = slide.peakMonthIndex
    private val most = slide.monthlyMs[biggest].coerceAtLeast(1L)
    private val names = List(12) { tale.month(it, TextStyle.FULL_STANDALONE) }
    private val initials = List(12) { tale.month(it, TextStyle.NARROW_STANDALONE) }

    override fun lines() = listOf(RewindLine.headline(tale.text(R.string.recap_months_kicker)))

    override val spoken: String
        get() = "${super.spoken}. ${names[biggest]}. " + tale.text(
            R.string.recap_cd_months_chart,
            recapChartEntries(tale.resources, names, slide.monthlyMs).joinToString(", "),
        )

    override fun DrawScope.paint(t: Float) {
        val top = underWords + 10f
        val wheel = min(min((stage.width - 28f) / 2f, (foot - top) / 2f) - 54f, 230f).coerceAtLeast(60f)
        val zoom = wheel / 156f
        val center = Offset(stage.width / 2f, (top + foot) / 2f)
        val at = if (stage.still) 99 else floor((t - START) / STEP).toInt()
        val ended = at >= 13
        val current = if (ended) biggest else at.coerceIn(0, 11)
        val pride = if (ended) stage.rise(t, START + 13 * STEP, 120f, 0.55f) else 0f

        fun month(i: Int) {
            val come = stage.rise(t, START + i * STEP, 190f, 0.5f)
            if (come <= 0f) return
            // The neighbours of the biggest month make way for it.
            val apart = ((i - biggest + 18) % 12) - 6
            val near = when (abs(apart)) {
                1 -> 0.11f
                2 -> 0.04f
                else -> 0f
            }
            val angle = i / 12f * FULL_TURN + (if (apart < 0) -near else near) * pride
            val out = Offset(sin(angle) * (if (stage.rtl) -1f else 1f), -cos(angle))
            val spot = center + out * wheel
            val time = slide.monthlyMs[i]
            val first = i == biggest
            val radius = if (time <= 0L) {
                5f * zoom * come
            } else {
                mix(16f, 46f, (time.toFloat() / most).pow(0.8f)) * zoom * come *
                    (if (first) 1f + 0.32f * pride else 1f - 0.1f * pride)
            }
            if (time <= 0L) {
                drawCircle(ink.copy(alpha = 0.35f), radius.coerceAtLeast(0f), spot)
            } else {
                val color = if (first) palette.accent else lerp(palette.background, ink, 0.34f + (i % 3) * 0.1f)
                fill(color, shapeOf(i), spot, radius, stage.now * 0.1f + i)
            }
            if (come > 0.3f) {
                label(
                    stage, initials[i],
                    center.x + out.x * (wheel - radius - 13f * min(zoom, 1.2f)),
                    center.y + out.y * (wheel - radius - 13f * min(zoom, 1.2f)),
                    14f * min(zoom, 1.3f), if (first) ink else quiet, anchor = 0.5f,
                )
            }
        }
        for (i in 0 until 12) if (i != biggest) month(i)
        month(biggest)

        if (stage.still || t > START - 0.1f) {
            val shown = if (ended) 1f else ((t - START + 0.1f) * 5f).coerceIn(0f, 1f)
            val inside = wheel * 1.12f
            label(
                stage, names[current], center.x, center.y - 9f * zoom, 34f * zoom, ink, 800,
                anchor = 0.5f, maxWidth = inside, least = 14f, opacity = shown,
            )
            label(
                stage, tale.duration(slide.monthlyMs[current]), center.x, center.y + 21f * zoom,
                17f * min(zoom, 1.35f), if (ended) ink else quiet, anchor = 0.5f, maxWidth = inside, opacity = shown,
            )
        }
        paintWords(t)
    }

    private companion object {
        const val START = 0.7f
        const val STEP = 0.27f
    }
}

/** The hours of the day as bars that keep time, the busiest one last. */
internal class ClockScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.Clock,
) : RewindScene(stage, palette, tale) {
    private val most = slide.hourlyMs.max().coerceAtLeast(1L)
    private val peak = slide.hourlyMs.indexOf(slide.hourlyMs.max())
    private val facts = listOfNotNull(
        slide.favoriteDay?.let { tale.text(R.string.recap_clock_favorite_day, tale.day(it)) },
        slide.peakHour?.let { tale.text(R.string.recap_clock_peak_hour, tale.hours[it]) },
    )

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_clock_kicker), 17f),
        RewindLine.headline(tale.text(slide.personality.titleRes), 46f, after = 0.38f, gap = 4f, lines = 2),
        RewindLine(tale.text(slide.personality.descriptionRes), 16f, 500, gap = 8f, after = 0.55f, lines = 3),
    )

    override val spoken: String
        get() = (listOf(super.spoken) + facts + tale.text(
            R.string.recap_cd_clock_chart,
            recapChartEntries(tale.resources, tale.hours, slide.hourlyMs).joinToString(", "),
        )).joinToString(". ")

    override fun DrawScope.paint(t: Float) {
        val floor = foot - 24f * facts.size - 46f
        val top = underWords + 34f * stage.k
        val step = (stage.right - stage.left) / 24f
        val across = step * 0.74f
        for (i in 0 until 24) {
            val first = i == peak
            val come = stage.rise(t, 0.28f + i * 0.035f + (if (first) 0.6f else 0f), 120f, 0.5f)
            if (come <= 0f) continue
            val beat = if (stage.still) 0f else {
                exp(-(((stage.now + i * 0.05f) % 0.62f) / 0.62f) * 5f) * (if (first) 0.07f else 0.045f) *
                    (t - 1.6f).coerceIn(0f, 1f)
            }
            val share = slide.hourlyMs[i].toFloat() / most
            val high = max(across, (floor - top) * share * come * (1f + beat))
            val x = stage.flip(stage.left + (i + 0.5f) * step)
            roundBox(
                Rect(x - across / 2f, floor - high, x + across / 2f, floor), across / 2f,
                if (first) palette.accent else ink.copy(alpha = 0.36f),
            )
            if (i % 6 == 0) {
                label(stage, tale.hours[i], x, floor + 16f, 13f, quiet, anchor = 0.5f, opacity = come)
            }
        }
        paintWords(t)
        facts.forEachIndexed { i, fact ->
            val come = stage.rise(t, 1.6f + i * 0.1f, 150f, 0.78f)
            label(
                stage, fact, stage.flip(stage.left), floor + 48f + i * 24f + (1f - come) * 20f, 17f, ink,
                maxWidth = stage.right - stage.left, opacity = come,
            )
        }
    }
}

/** The longest streak, one dot for each of its days. */
internal class StreakScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.Dedication,
) : RewindScene(stage, palette, tale) {
    private val days = slide.longestStreakDays.coerceAtLeast(1)
    private var count = days
    private val facts = listOf(
        Fact(tale.duration(slide.longestSessionMs), tale.text(R.string.recap_dedication_longest_session)),
        Fact(
            tale.date(slide.biggestDay), tale.text(R.string.recap_dedication_biggest_day),
            tale.duration(slide.biggestDayMs),
        ),
    )

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_dedication_kicker), 17f),
        RewindLine(
            tale.number(days.toLong()), 118f, 900, after = 0.38f, leading = 0.96f, tracking = -0.05f, least = 60f,
            live = { tale.number(count.toLong()) },
        ),
        RewindLine(
            tale.resources.getQuantityString(R.plurals.recap_streak_unit, days), 30f, 800, after = 0.5f, least = 18f,
        ),
    )

    override val spoken: String
        get() = (listOf(super.spoken) + facts.map { it.spoken }).joinToString(". ")

    override fun DrawScope.paint(t: Float) {
        val until = if (stage.still) days.toFloat() else smooth((t - 0.5f) / 2.6f) * days
        count = ceil(until).toInt().coerceIn(1, days)
        val top = underWords + 28f * stage.k
        val low = foot - 66f - 24f * stage.k
        val wide = stage.right - stage.left
        val high = (low - top).coerceAtLeast(20f)
        // The largest cell with which every day still fits.
        var cell = min(sqrt(wide * high / days), 72f)
        while (cell > 4f && floor(wide / cell) * floor(high / cell) < days) cell *= 0.97f
        val columns = floor(wide / cell).toInt().coerceAtLeast(1)
        for (i in 0 until days) {
            val lit = if (stage.still) 1f else stage.rise((until - i) * 2.6f / days, 0f, 160f, 0.45f)
            val seen = stage.ramp(t, 0.2f + (i / columns) * 0.02f, 0.2f)
            if (seen <= 0f) continue
            val at = Offset(
                stage.flip(stage.left + (i % columns + 0.5f) * cell),
                top + (i / columns + 0.5f) * cell,
            )
            val beat = sin(stage.now * 2.4f - (i % columns + i / columns) * 0.5f) * 0.03f
            drawCircle(
                if (lit <= 0.05f) ink.copy(alpha = 0.25f) else if (i % 7 == 6) ink else palette.accent,
                cell * (mix(0.14f, 0.38f, lit) + beat * lit.coerceIn(0f, 1f)) * seen, at,
            )
        }
        paintWords(t)
        paintFacts(facts, foot - 66f, t, 2.2f)
    }
}

/** A door for each genre, as tall as its share. */
internal class GenresScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.Genres,
) : RewindScene(stage, palette, tale) {
    private val inside = lerp(palette.background, Color.Black, 0.62f)
    private val light = lerp(palette.background, Color.Black, 0.42f)
    private val leader = slide.genres.first()

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_genres_kicker), 17f),
        RewindLine.headline(leader.name, 46f, after = 0.38f, gap = 4f, lines = 2),
        RewindLine(
            tale.text(R.string.recap_genres_share, tale.percent(leader.share)), 17f, 500, gap = 6f, after = 0.5f,
            lines = 2,
        ),
    )

    override val spoken: String
        get() = tale.text(R.string.recap_genres_kicker) + ". " +
            slide.genres.joinToString(", ") { "${it.name} ${tale.percent(it.share)}" }

    private val doors: List<Rect> by lazy {
        val count = slide.genres.size
        val low = foot - 62f * stage.k
        val top = underWords + 30f * stage.k
        val step = min((stage.right - stage.left + 4f) / max(count, 2), 150f)
        val wide = step * 0.92f
        val tallest = min(low - top, wide * 3.6f)
        List(count) { i ->
            val share = slide.genres[i].share / leader.share.coerceAtLeast(0.0001f)
            val high = max(wide * 1.1f, tallest * mix(0.5f, 1f, share.coerceIn(0f, 1f)))
            val x = stage.flip(stage.width / 2f + (i - (count - 1) / 2f) * step)
            Rect(x - wide / 2f, low - high, x + wide / 2f, low)
        }
    }

    /** The door the page after this one comes out of. */
    val middleDoor: Rect get() = doors[doors.size / 2]

    private val arch = Path()

    override fun DrawScope.paint(t: Float) {
        val floor = doors.first().bottom
        drawRect(
            ink.copy(alpha = 0.12f), topLeft = Offset(0f, floor),
            size = androidx.compose.ui.geometry.Size(stage.width, stage.height - floor + 1f),
        )
        doors.forEachIndexed { i, box ->
            val (color, onColor) = Bands[i % Bands.size]
            val at = 0.9f + i * 0.35f
            val open = stage.rise(t, at, 52f, 0.6f) * 1.3f
            arch.reset()
            arch.addArch(box)
            clipPath(arch) {
                drawRect(inside, topLeft = box.topLeft, size = box.size)
                // The light that falls in from the room.
                drawPath(
                    Path().apply {
                        moveTo(box.left, floor)
                        lineTo(box.left + 26f, floor - 34f)
                        lineTo(box.right + 30f, floor - 34f)
                        lineTo(box.right + 30f, floor)
                        close()
                    },
                    light,
                )
                val jump = stage.rise(t, at + 0.22f, 130f, 0.5f)
                val size = box.width * 0.4f
                val hop = if (stage.still) 0f else {
                    abs(sin((stage.now + i * 0.4f) * 2.6f)) * 9f * (t - at - 1f).coerceIn(0f, 1f)
                }
                val middle = Offset(box.center.x + 3f, floor - 14f - size * jump - hop)
                val radius = size * jump.coerceIn(0f, 1.3f)
                fill(color, shapeOf(i), middle, radius, sin(stage.now * 1.3f + i) * 0.12f)
                label(
                    stage, tale.percent(slide.genres[i].share), middle.x, middle.y, 19f, onColor, 800,
                    anchor = 0.5f, maxWidth = size * 1.5f, least = 9f, opacity = jump,
                )
                leaf(box, open, color)
            }
            val shown = stage.ramp(t, at + 0.3f, 0.34f)
            label(
                stage, slide.genres[i].name, box.center.x, floor + 20f + (1f - easeOutCubic(shown)) * 12f, 15f, ink,
                anchor = 0.5f, maxWidth = box.width + 4f, least = 9f, opacity = shown,
            )
        }
        paintWords(t)
    }

    /** The leaf of a door, turned [open] away around its left edge. */
    private fun DrawScope.leaf(box: Rect, open: Float, color: Color) {
        val turned = cos(open)
        val away = sin(open)
        val eye = box.top + box.height * 0.62f
        val radius = box.width / 2f
        fun map(x: Float, y: Float): Offset {
            val far = 1f - x / box.width * away * 0.2f
            return Offset(box.left + x * turned * far, eye + (y - eye) * far)
        }

        val leaf = Path()
        for (i in 0..24) {
            val angle = PI.toFloat() + i / 24f * PI.toFloat()
            val point = map(radius + cos(angle) * radius, box.top + radius + sin(angle) * radius)
            if (i == 0) leaf.moveTo(point.x, point.y) else leaf.lineTo(point.x, point.y)
        }
        val corner = map(box.width, box.bottom)
        val hinge = map(0f, box.bottom)
        leaf.lineTo(corner.x, corner.y)
        leaf.lineTo(hinge.x, hinge.y)
        leaf.close()
        drawPath(leaf, color)
        drawPath(leaf, Color.Black.copy(alpha = 0.42f * away.coerceIn(0f, 1f)))
        val knob = map(box.width * 0.82f, box.top + box.height * 0.6f)
        val across = max(0.2f, 10f * abs(turned))
        drawOval(
            inside, topLeft = Offset(knob.x - across / 2f, knob.y - 5f),
            size = androidx.compose.ui.geometry.Size(across, 10f),
        )
    }
}

/** How varied the year was: ten tokens, more kinds of them the higher the score. */
internal class TasteScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, slide: RecapSlide.Taste,
) : RewindScene(stage, palette, tale) {
    private val taste = slide.taste
    private val lit = (taste.varietyScore + 5) / 10
    private val kinds = 1 + taste.varietyScore * (CutOuts.size - 1) / 100
    private val facts = listOf(
        Fact(
            taste.leader,
            tale.text(if (taste.byGenre) R.string.recap_summary_top_genre else R.string.recap_summary_top_artist),
            tale.percent(taste.leaderShare),
        ),
        Fact(tale.number(taste.artistCount.toLong()), tale.text(R.string.recap_taste_artists)),
    )

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_taste_kicker), 17f),
        RewindLine.headline(recapTasteTitle(tale.resources, taste), 48f, after = 0.38f, gap = 4f),
        RewindLine(
            recapTasteDescription(tale.resources, taste, tale.percent(taste.leaderShare)), 16f, 500,
            gap = 8f, after = 0.6f, lines = 4,
        ),
    )

    override val spoken: String
        get() = (
            listOf(super.spoken, tale.text(R.string.recap_summary_variety, taste.varietyScore)) +
                facts.map { it.spoken }
            ).joinToString(". ")

    override fun DrawScope.paint(t: Float) {
        val low = foot - 66f - 20f * stage.k
        val scoreLine = low - 26f
        val top = underWords + 22f * stage.k
        val wide = stage.right - stage.left
        val cell = min(wide / 5f, (scoreLine - 26f - top) / 2f)
        val from = stage.width / 2f - cell * 2.5f
        val middle = (top + scoreLine - 26f) / 2f
        for (i in 0 until 10) {
            val come = stage.rise(t, 0.5f + i * 0.09f, 170f, 0.5f)
            if (come <= 0f) continue
            val on = i < lit
            val at = Offset(stage.flip(from + (i % 5 + 0.5f) * cell), middle + (i / 5 - 0.5f) * cell)
            val hop = if (on) sin(stage.now * 2.2f + i * 0.7f) * 0.03f else 0f
            fill(
                if (on) palette.accent else ink.copy(alpha = 0.16f), shapeOf(i % kinds), at,
                cell * 0.44f * come * (1f + hop), if (on) stage.now * 0.25f * (if (i % 2 == 0) 1f else -1f) else 0f,
            )
        }
        val counted = if (stage.still) 1f else easeOutCubic((t - 0.5f) / 1.6f)
        val shown = stage.ramp(t, 0.5f, 0.3f)
        label(
            stage, tale.text(R.string.recap_taste_variety), stage.flip(stage.left), scoreLine, 20f, ink, 800,
            maxWidth = wide * 0.6f, opacity = shown,
        )
        label(
            stage, "${tale.number((taste.varietyScore * counted).roundToLong())}/${tale.number(100)}",
            stage.flip(stage.right), scoreLine, 34f, ink, 900, anchor = 1f, opacity = shown,
        )
        paintWords(t)
        paintFacts(facts, foot - 66f, t, 1.5f)
    }
}

/** The decade at the end of a tunnel that never stops coming closer. */
internal class DecadeScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, slide: RecapSlide.Decade,
) : RewindScene(stage, palette, tale) {
    private val decade = tale.text(R.string.recap_decade_value, slide.decade)
    private val detail = tale.text(R.string.recap_decade_detail, tale.percent(slide.share))

    override fun lines() = listOf(
        RewindLine.headline(tale.text(R.string.recap_decade_kicker), after = 0.25f),
        RewindLine(detail, 17f, 500, gap = 10f, after = 0.6f, lines = 4),
    )

    override val spoken: String get() = "${tale.text(R.string.recap_decade_kicker)}: $decade. $detail"

    private val mouthTop: Float get() = max(stage.height * 0.345f, underWords + 26f * stage.k)

    /** The far end of the tunnel, which the page after this one comes out of. */
    val middle: Offset get() = Offset(stage.width / 2f, (mouthTop + stage.height) / 2f)

    private val mouth = Path()

    override fun DrawScope.paint(t: Float) {
        val up = stage.rise(t, 0.12f, 95f, 0.8f)
        val top = mouthTop + (1f - up) * (stage.height - mouthTop)
        val center = middle + Offset(0f, (1f - up) * 200f)
        val speed = if (stage.still) 0f else t * 1.05f
        val round = CornerRadius(stage.width / 2f, stage.width / 2f)
        mouth.reset()
        mouth.addRoundRect(
            RoundRect(
                Rect(0f, top, stage.width, stage.height + 60f), topLeft = round, topRight = round,
                bottomRight = CornerRadius.Zero, bottomLeft = CornerRadius.Zero,
            )
        )
        val largest = max(stage.width, stage.height - mouthTop) * 1.55f
        val passed = floor(speed).toInt()
        clipPath(mouth) {
            drawRect(palette.accent, size = androidx.compose.ui.geometry.Size(stage.width, stage.height + 60f))
            for (k in 0 until 16) {
                val deep = k - speed % 1f
                val side = largest * 0.77f.pow(deep)
                if (side < 10f) break
                val box = Rect(-side / 2f, -side / 2f, side / 2f, side / 2f)
                // A layer keeps its colour all the way in.
                val color = Bands[(k + passed) % Bands.size].first
                withTransform({
                    translate(center.x, center.y)
                    rotate((deep * 0.17f + speed * 0.06f) * 180f / PI.toFloat(), Offset.Zero)
                }) {
                    roundBox(box, side * 0.12f, color)
                    drawRoundRect(
                        palette.background, box.topLeft, box.size, CornerRadius(side * 0.12f, side * 0.12f),
                        style = Stroke(side * 0.012f),
                    )
                }
            }
        }
        val come = stage.rise(t, 0.7f, 190f, 0.5f)
        val beat = if (stage.still) 0f else 0.06f * exp(-(speed % 1f) * 5f)
        fill(ink, SoftShape.Cookie12, center, 84f * come * (1f + beat), stage.now * 0.3f)
        withTransform({
            translate(center.x, center.y)
            scale(come.coerceAtLeast(0f), come.coerceAtLeast(0f), Offset.Zero)
        }) {
            label(stage, decade, 0f, 0f, 46f, palette.background, 900, anchor = 0.5f, maxWidth = 134f, least = 18f)
        }
        paintWords(t)
    }
}

/** The album of the most time swings away and always comes back. */
internal class AlbumScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.TopAlbums,
) : RewindScene(stage, palette, tale) {
    override val told = 6f
    private val album = slide.albums.first()
    private val others = slide.albums.drop(1).take(4)

    private fun facts() = tale.duration(album.durationMs) + " · " +
        tale.plural(R.plurals.stats_plays_count, album.playCount)

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_albums_kicker), 17f, after = 0.5f),
        RewindLine.headline(album.title, 40f, after = 0.6f, gap = 4f, lines = 2),
        RewindLine(facts(), 17f, 700, gap = 6f, after = 0.75f),
        RewindLine(tale.plural(R.plurals.recap_unique_albums, slide.uniqueAlbums), 15f, 500, gap = 2f, after = 0.84f),
    )

    override val spoken: String
        get() = super.spoken + others.mapIndexed { i, it -> ". ${i + 2}. ${it.title}" }.joinToString("")

    private val rowHeight: Float get() = if (others.isEmpty()) 0f else 96f * stage.k + 8f

    override val wordsTop: Float get() = foot - 16f * stage.k - rowHeight - words.height

    override fun DrawScope.paint(t: Float) {
        val room = wordsTop - 26f * stage.k - stage.top
        val side = min(min(room, stage.width - 32f), 460f)
        val at = Offset(stage.width / 2f, stage.top + room / 2f)
        val far = (stage.width - at.x + side / 2f) * 1.12f
        fun away(t: Float): Float = when {
            stage.still -> 0f
            t < 0f -> far
            else -> far * exp(-0.62f * t) * (0.5f + 0.5f * cos(t * 3.9f))
        }

        val now = away(t - 0.1f)
        for (i in Late.indices) {
            val x = away(t - 0.1f - Late[i])
            // The trail goes as the sleeve slows down.
            val seen = if (Late[i] == 0f) 1f else ((abs(x - now) - 8f) / 40f).coerceIn(0f, 1f)
            if (seen <= 0f) continue
            val aside = if (stage.rtl) -x else x
            sleeve(album.artUri, at + Offset(aside, 0f), side, 34f, aside * 0.00028f, Seen[i] * seen)
        }
        paintWords(t)
        val each = (stage.right - stage.left) / 4f
        others.forEachIndexed { i, other ->
            val come = stage.rise(t, 1.3f + i * 0.12f, 170f, 0.6f)
            if (come <= 0f) return@forEachIndexed
            val x = stage.flip(stage.left + (i + 0.5f) * each)
            val small = min(each - 14f, 66f * stage.k)
            val top = foot - 8f - 96f * stage.k + (1f - come) * 70f
            sleeve(other.artUri, Offset(x, top + small / 2f), small * come.coerceAtLeast(0f), 14f, 0f, 1f)
            label(
                stage, "${tale.number(i + 2L)}  ${other.title}", x, top + small + 15f, 12.5f, ink,
                anchor = 0.5f, maxWidth = each - 8f, least = 11f, opacity = come,
            )
        }
    }

    private val outline = Path()

    private fun DrawScope.sleeve(url: String?, at: Offset, side: Float, corner: Float, lean: Float, opacity: Float) {
        if (side < 1f) return
        val box = Rect(-side / 2f, -side / 2f, side / 2f, side / 2f)
        outline.reset()
        outline.addRoundRect(RoundRect(box, CornerRadius(corner, corner)))
        withTransform({
            translate(at.x, at.y)
            rotate(lean * 180f / PI.toFloat(), Offset.Zero)
            clipPath(outline)
        }) {
            cover(stage, url, box, palette.accent, opacity)
        }
    }

    private companion object {
        val Late = floatArrayOf(0.34f, 0.22f, 0.11f, 0f)
        val Seen = floatArrayOf(0.22f, 0.4f, 0.65f, 1f)
    }
}

/** The artists from the fifth up to the first, who stays covered until the page after. */
internal class ArtistsScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale,
    private val slide: RecapSlide.TopArtists, private val next: RecapPalette,
) : RewindScene(stage, palette, tale) {
    private val artists = slide.artists.take(5)

    override fun lines() = listOf(
        RewindLine.headline(tale.plural(R.plurals.recap_unique_artists, slide.uniqueArtists), 38f),
    )

    override val spoken: String
        get() = super.spoken + artists.drop(1)
            .mapIndexed { i, it -> ". ${i + 2}. ${it.name}, ${tale.duration(it.durationMs)}" }.reversed()
            .joinToString("")

    /** The band of the artist at [rank], from the first at the foot. */
    fun band(rank: Int): Rect {
        val top = underWords + 26f * stage.k
        val room = stage.height - top
        val sum = artists.indices.sumOf { Shares[it].toDouble() }.toFloat()
        var y = top
        for (i in artists.lastIndex downTo rank + 1) y += room * Shares[i] / sum
        return Rect(0f, y, stage.width, y + room * Shares[rank] / sum)
    }

    fun faceOf(rank: Int): Offset {
        val box = band(rank)
        val inset = min(if (rank == 0) 102f else 52f, box.width * 0.28f)
        return Offset(
            stage.flip(stage.width - inset), box.center.y - (if (rank == 0) stage.bottom * 0.3f else 0f),
        )
    }

    val firstRadius: Float get() = min(band(0).height * 0.37f, 150f)

    override fun DrawScope.paint(t: Float) {
        for (rank in artists.lastIndex downTo 0) {
            val order = artists.lastIndex - rank
            val come = stage.rise(t, 0.36f + order * 0.4f + (if (rank == 0) 0.25f else 0f), 120f, 0.72f)
            if (come <= 0f) continue
            val box = band(rank)
            val away = (1f - come) * (box.width + 60f) * (if (order % 2 == 1) -1f else 1f) *
                (if (stage.rtl) -1f else 1f)
            // The first one's band is the page after this one.
            val color = if (rank == 0) next.background else Bands[rank - 1].first
            val onColor = if (rank == 0) next.content else Bands[rank - 1].second
            translate(away, 0f) {
                drawRect(
                    color, topLeft = Offset(-60f, box.top - 0.5f),
                    size = androidx.compose.ui.geometry.Size(
                        box.width + 120f, box.height + (if (rank == 0) 60f else 1f),
                    ),
                )
                val face = faceOf(rank)
                val start = stage.flip(stage.left)
                if (rank == 0) {
                    label(
                        stage, tale.number(1), start, face.y, min(box.height * 0.66f, 150f), onColor, 900,
                        tracking = 0f,
                    )
                    val beat = if (stage.still) 0f else exp(-((stage.now % 0.55f) / 0.55f) * 5f) * 0.06f
                    fill(next.accent, shapeOf(0), face, firstRadius * (1f + beat), stage.now * 0.35f)
                } else {
                    val artist = artists[rank]
                    val size = mix(28f, 22f, (rank - 1) / 3f)
                    val radius = min(box.height * 0.38f, 46f)
                    label(stage, tale.number(rank + 1L), start + away * 0.15f, box.center.y, size, onColor, 800)
                    val indent = stage.flip(stage.left + 38f) + away * 0.3f
                    val room = max(60f, abs(face.x - start) - 38f - radius - 12f)
                    label(stage, artist.name, indent, box.center.y - 9f, size, onColor, maxWidth = room, least = 15f)
                    label(
                        stage, tale.duration(artist.durationMs), indent, box.center.y + size * 0.5f + 6f, 14f,
                        onColor.copy(alpha = 0.78f), 500, maxWidth = room,
                    )
                    shaped(
                        stage, artist.imageUri, shapeOf(rank), face + Offset(away * 0.5f, 0f), radius,
                        empty = onColor, turn = (if (order % 2 == 1) -1f else 1f) * stage.now * 0.25f,
                        monogram = monogram(artist.name), monogramColor = color,
                    )
                }
            }
        }
        paintWords(t)
    }

    private companion object {
        val Shares = floatArrayOf(0.36f, 0.19f, 0.165f, 0.15f, 0.135f)
    }
}

/** The first artist, out from under the cover. */
internal class TopArtistScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale,
    slide: RecapSlide.TopArtists, private val before: ArtistsScene?,
) : RewindScene(stage, palette, tale) {
    override val told = 4f
    private val artist = slide.artists.first()

    override fun lines() = listOf(
        RewindLine(tale.text(R.string.recap_artists_kicker), 18f, after = 0.5f),
        RewindLine(
            artist.name, 80f, 800, gap = 4f, after = 0.58f, least = 30f, lines = 3, leading = 0.96f,
            tracking = -0.04f,
        ),
        RewindLine(tale.duration(artist.durationMs), 20f, gap = 12f, after = 1.2f),
        RewindLine(tale.plural(R.plurals.stats_tracks_count, artist.songCount), 18f, 500, gap = 2f, after = 1.29f),
    )

    override val wordsTop: Float get() = foot - 20f * stage.k - words.height

    override fun DrawScope.paint(t: Float) {
        val moved = stage.rise(t, 0f, 62f, 0.72f)
        val room = wordsTop - 20f - stage.top
        val radius = min(min(room / 2f, stage.width * 0.56f), 290f)
        val to = Offset(
            stage.flip(stage.width - min(stage.width * 0.5f, radius * 0.86f)), stage.top + room / 2f,
        )
        val start = before?.faceOf(0) ?: (to + Offset(0f, radius * 0.4f))
        val small = before?.firstRadius ?: (radius * 0.3f)
        val at = Offset(mix(start.x, to.x, moved), mix(start.y, to.y, moved))
        val size = mix(small, radius, moved)
        val turn = stage.now * 0.35f
        fill(palette.accent, shapeOf(0), at, size, turn)
        val shown = if (stage.still) 1f else smooth((t - 0.22f) / 0.7f)
        if (shown > 0f) {
            val hole = Path().apply { addOval(Rect(at, size * 1.2f * shown)) }
            clipPath(hole) {
                shaped(
                    stage, artist.imageUri, shapeOf(0), at, size, palette.accent, turn,
                    monogram(artist.name), palette.onAccent,
                )
            }
        }
        paintWords(t)
    }
}

/** The songs drop onto one another, and each that lands shakes the ones under it. */
internal class SongsScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale, private val slide: RecapSlide.TopSongs,
) : RewindScene(stage, palette, tale) {
    private val songs = slide.songs.take(5)

    override fun lines() = listOf(
        RewindLine.headline(tale.plural(R.plurals.recap_unique_songs, slide.uniqueSongs), 38f, after = 0.25f),
    )

    override val spoken: String
        get() = super.spoken + songs
            .mapIndexed { i, it -> ". ${i + 1}. " + listOfNotNull(it.title, it.artist).joinToString(", ") }
            .joinToString("")

    /** The cover of song [i] where it comes to lie. */
    fun cover(i: Int): Rect {
        val top = underWords + 24f * stage.k
        val low = foot - 20f * stage.k
        val sides = songs.indices.sumOf { Sides[it].toDouble() }.toFloat()
        val fit = ((low - top - GAP * (songs.size - 1)) / sides).coerceIn(0.4f, 1.12f)
        var y = low
        for (j in songs.lastIndex downTo i + 1) y -= Sides[j] * fit + GAP
        val side = Sides[i] * fit
        val x = if (stage.rtl) stage.right - side else stage.left
        return Rect(x, y - side, x + side, y)
    }

    private val outline = Path()

    override fun DrawScope.paint(t: Float) {
        val last = songs.lastIndex
        fun land(i: Int) = 0.62f + (last - i) * 0.28f
        for (i in last downTo 0) {
            val lands = land(i)
            if (!stage.still && t < lands - 0.42f) continue
            val box = cover(i)
            val side = box.width
            val fallen = if (stage.still || t >= lands) 1f else 1f - ((lands - t) / 0.42f).pow(2)
            var squash = 0f
            if (!stage.still) {
                for (k in 0..i) {
                    val since = t - land(k) - (i - k) * 0.012f
                    if (since <= 0f) continue
                    squash += exp(-since * 9f) * sin(since * 26f + (if (k == i) 0.9f else 0f)) *
                        (if (k == i) 0.16f else 0.05f)
                }
            }
            val shown = if (stage.still) 1f else easeOutCubic((t - lands + 0.42f) / 0.2f)
            val top = mix(min(box.top - 40f, underWords - 20f), box.top, fallen)
            val high = side * (1f - squash) * shown
            val across = side * (1f + squash * 0.7f) * shown
            val lying = Rect(
                box.center.x - across / 2f, top + side - high, box.center.x + across / 2f, top + side,
            )
            if (shown > 0.01f) {
                outline.reset()
                outline.addRoundRect(RoundRect(lying, CornerRadius(side * 0.17f * shown, side * 0.17f * shown)))
                clipPath(outline) { cover(stage, songs[i].artUri, lying, palette.accent) }
            }

            val come = stage.rise(t, lands + 0.02f, 170f, 0.72f)
            if (come <= 0f) continue
            val from = side + 18f + (1f - come) * 60f
            val x = if (stage.rtl) box.right - from else box.left + from
            val size = Sizes[i] * (side / Sides[i]).coerceIn(0.86f, 1.15f)
            val small = if (i == 0) 17f else 14.5f
            val room = stage.right - stage.left - side - 18f
            val seen = (come * 1.4f).coerceIn(0f, 1f)
            val artist = songs[i].artist
            label(
                stage, songs[i].title, x, box.center.y - (if (artist == null) 0f else small * 0.72f), size, ink,
                maxWidth = room, least = 15f, tracking = -0.03f, opacity = seen,
            )
            if (artist != null) {
                label(
                    stage, artist, x, box.center.y + size * 0.66f, small, quiet, 500, maxWidth = room, opacity = seen,
                )
            }
        }
        paintWords(t)
    }

    private companion object {
        const val GAP = 10f
        val Sides = floatArrayOf(132f, 96f, 84f, 74f, 66f)
        val Sizes = floatArrayOf(28f, 22f, 20f, 18.5f, 17.5f)
    }
}

/** The song played most, with a ring for every play. */
internal class TopSongScene(
    stage: RewindStage, palette: RecapPalette, tale: RewindTale,
    slide: RecapSlide.TopSongs, private val before: SongsScene?,
) : RewindScene(stage, palette, tale) {
    private val song = slide.songs.first()
    private val plays = song.playCount.coerceAtLeast(1)
    private val each = ceil(plays / 150f).toInt().coerceAtLeast(1)
    private val rings = ceil(plays.toFloat() / each).toInt()
    private var count = plays
    private val panel = if (palette.content.luminance() > 0.5f) {
        lerp(palette.background, Color.Black, 0.32f)
    } else {
        lerp(palette.background, Color.White, 0.5f)
    }

    override fun lines() = listOfNotNull(
        RewindLine(tale.text(R.string.recap_songs_kicker), 17f, after = 0.55f),
        RewindLine.headline(song.title, 46f, after = 0.62f, gap = 4f),
        song.artist?.let { RewindLine(it, 19f, 500, gap = 4f, after = 0.72f) },
        RewindLine(
            tale.plural(R.plurals.stats_plays_count, plays), 24f, 800, gap = 16f, after = 0.85f,
            live = { tale.plural(R.plurals.stats_plays_count, count) },
        ),
        RewindLine(tale.duration(song.durationMs), 16f, 500, gap = 1f, after = 0.93f),
    )

    override val wordsTop: Float get() = foot - 20f * stage.k - words.height

    override fun DrawScope.paint(t: Float) {
        val sheet = wordsTop - 28f * stage.k
        val to = Offset(stage.width / 2f, stage.top + (sheet - stage.top) * 0.5f)
        val radius = (92f * stage.k).coerceIn(66f, 110f)
        val moved = stage.rise(t, 0f, 88f, 0.74f)
        val start = before?.cover(0) ?: Rect(to, radius * 0.5f)
        val at = Offset(mix(start.center.x, to.x, moved), mix(start.center.y, to.y, moved))
        val size = mix(start.width / 2f, radius, moved)

        val counted = if (stage.still) 1f else easeOutCubic((t - 0.75f) / 2.9f)
        count = (plays * counted).roundToInt().coerceAtLeast(1)
        val drawn = rings * counted
        // Few plays spread out to the edge; many lie close together.
        val far = hypot(stage.width / 2f, max(to.y, stage.height - to.y))
        val step = ((far - radius) / rings).coerceIn(2.75f, 15f)
        val thick = mix(1.05f, 2.6f, ((step - 2.75f) / 12f).coerceIn(0f, 1f))
        for (j in 0 until ceil(drawn).toInt()) {
            val shown = (drawn - j).coerceIn(0f, 1f)
            val wobble = if (stage.still) 0f else sin(j * 0.3f - stage.now * 3.4f) * 1.5f
            val tenth = j % 10 == 9
            val r = radius + 9f + j * step + wobble - (1f - shown) * 10f
            drawCircle(
                (if (tenth) palette.accent else ink).copy(alpha = shown * (if (tenth) 0.95f else 0.3f)),
                r, at, style = Stroke(if (tenth) thick * 1.8f else thick),
            )
        }
        val corner = mix(start.width * 0.17f, size, moved.coerceIn(0f, 1f))
        val box = Rect(-size, -size, size, size)
        val outline = Path().apply { addRoundRect(RoundRect(box, CornerRadius(corner, corner))) }
        withTransform({
            translate(at.x, at.y)
            rotate(stage.now * 0.22f * moved * 180f / PI.toFloat(), Offset.Zero)
            clipPath(outline)
        }) {
            cover(stage, song.artUri, box, palette.accent)
        }

        // The words come with the sheet they are on.
        val risen = stage.rise(t, 0.3f, 120f, 0.82f)
        translate(0f, (stage.height - sheet) * (1f - risen)) {
            roundBox(Rect(0f, sheet, stage.width, stage.height + 80f), 34f, panel)
            paintWords(t)
        }
    }
}
