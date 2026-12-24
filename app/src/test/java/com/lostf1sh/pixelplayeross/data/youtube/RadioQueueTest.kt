package com.lostf1sh.pixelplayeross.data.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RadioQueueTest {
    private val queued = (1..20).map { "radio$it" }.toSet()

    @Test
    fun `a list that shares some songs with an old radio is not its queue`() {
        val mix = (1..50).map { if (it % 5 == 0) "radio${it / 5}" else "mix$it" }

        assertFalse(isRadioQueue("seed", queued, "radio10", mix))
    }

    @Test
    fun `a radio added after a list is still recognised`() {
        val queue = (1..50).map { "mix$it" } + "seed" + queued

        assertTrue(isRadioQueue("seed", queued, "radio17", queue))
    }

    @Test
    fun `a lone song from an old radio starts its own`() {
        assertFalse(isRadioQueue("seed", queued, "radio3", listOf("radio3")))
        assertTrue(isRadioQueue("seed", queued, "seed", listOf("seed")))
    }

    @Test
    fun `new songs are spread over the whole mix`() {
        assertEquals(listOf(0, 10, 20), (0 until 30).toList().spread(3))
        assertEquals(listOf(1, 2), listOf(1, 2).spread(6))
    }
}
