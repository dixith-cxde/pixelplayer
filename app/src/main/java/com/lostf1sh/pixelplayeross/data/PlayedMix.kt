package com.lostf1sh.pixelplayeross.data

import java.util.Random
import java.util.concurrent.TimeUnit
import kotlin.math.exp
import kotlin.math.ln

/**
 * Picks songs the user already knows, for the Daily Mix and Quick picks: the ones played most
 * lately ("rotation"), and the ones played several times before that have not come up for a while
 * ("buried"), which a most-played list alone would never bring back.
 */
internal object PlayedMix {

    data class Entry<T>(
        val item: T,
        val artist: String,
        val plays: Int,
        val lastPlayedAt: Long,
        val isFavorite: Boolean = false,
    )

    data class Picks<T>(val rotation: List<T>, val buried: List<T>)

    /** How a song counts as buried, strictest first; looser tiers only fill what is still missing. */
    private val BURIED_TIERS = listOf(4 to 21L, 3 to 14L, 2 to 7L, 1 to 3L)

    fun <T> pick(
        entries: List<Entry<T>>,
        rotationSize: Int,
        buriedSize: Int,
        maxPerArtist: Int,
        now: Long,
        random: Random,
    ): Picks<T> {
        val perArtist = HashMap<String, Int>()
        fun List<Entry<T>>.takeSpread(limit: Int): List<Entry<T>> {
            val out = ArrayList<Entry<T>>(limit)
            for (entry in this) {
                if (out.size >= limit) break
                val count = perArtist[entry.artist] ?: 0
                if (count >= maxPerArtist) continue
                perArtist[entry.artist] = count + 1
                out += entry
            }
            return out
        }

        fun daysSince(entry: Entry<T>) =
            (now - entry.lastPlayedAt).coerceAtLeast(0L).toDouble() / TimeUnit.DAYS.toMillis(1)

        fun ranked(from: List<Entry<T>>, score: (Entry<T>) -> Double) =
            from.map { it to score(it) }.sortedByDescending { it.second }.map { it.first }

        val rotation = ranked(entries) {
            ln(1.0 + it.plays) * (0.4 + 0.6 * exp(-daysSince(it) / 45.0)) +
                (if (it.isFavorite) 0.4 else 0.0) + random.nextDouble() * 0.4
        }.takeSpread(rotationSize)

        // The larger random share here brings up different old songs each day.
        val rest = ranked(entries - rotation.toSet()) {
            ln(1.0 + it.plays) + (if (it.isFavorite) 0.5 else 0.0) + random.nextDouble() * 1.5
        }
        val buried = LinkedHashSet<Entry<T>>()
        for ((minPlays, minDays) in BURIED_TIERS) {
            if (buried.size >= buriedSize) break
            buried += rest
                .filter { it !in buried && it.plays >= minPlays && daysSince(it) >= minDays }
                .takeSpread(buriedSize - buried.size)
        }
        return Picks(rotation.map { it.item }, buried.map { it.item })
    }

    /** Takes from each list in turn, so no part of the mix is one long block. */
    fun <T> alternate(vararg lists: List<T>): List<T> {
        val out = ArrayList<T>(lists.sumOf { it.size })
        for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
            lists.forEach { list -> list.getOrNull(i)?.let(out::add) }
        }
        return out
    }
}
