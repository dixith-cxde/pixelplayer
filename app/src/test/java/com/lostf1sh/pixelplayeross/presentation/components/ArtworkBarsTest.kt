package com.lostf1sh.pixelplayeross.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkBarsTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** A picture that never repeats a plain colour across a row or a column. */
    private fun picture(x: Int, y: Int): Int = 0xFF406080.toInt() + ((x * 7 + y * 13) % 90 shl 16)

    @Test
    fun barsAboveAndBelow_areCut() {
        val inside = insideBars(480, 360) { x, y -> if (y in 45 until 315) picture(x, y) else black }

        assertThat(inside.left).isEqualTo(0)
        assertThat(inside.width).isEqualTo(480)
        assertThat(inside.top).isIn(45..50)
        assertThat(inside.top + inside.height).isIn(310..315)
    }

    @Test
    fun barsOnBothSides_areCut() {
        val inside = insideBars(640, 360) { x, y -> if (x in 140 until 500) picture(x, y) else black }

        assertThat(inside.height).isEqualTo(360)
        assertThat(inside.left).isIn(140..147)
        assertThat(inside.left + inside.width).isIn(493..500)
    }

    @Test
    fun pictureWithoutBars_staysWhole() {
        assertThat(insideBars(300, 300, ::picture)).isEqualTo(PictureArea(0, 0, 300, 300))
    }

    @Test
    fun plainPicture_staysWhole() {
        assertThat(insideBars(300, 300) { _, _ -> black }).isEqualTo(PictureArea(0, 0, 300, 300))
    }

    @Test
    fun motifOnPlainGround_staysWhole() {
        val round = insideBars(300, 300) { x, y ->
            val dx = x - 150
            val dy = y - 150
            if (dx * dx + dy * dy < 90 * 90) picture(x, y) else black
        }
        assertThat(round).isEqualTo(PictureArea(0, 0, 300, 300))
    }

    @Test
    fun whiteFrameAroundCover_staysWhole() {
        val framed = insideBars(300, 300) { x, y -> if (x in 40 until 260 && y in 40 until 260) picture(x, y) else white }
        assertThat(framed).isEqualTo(PictureArea(0, 0, 300, 300))
    }

    @Test
    fun barOnOneEndOnly_staysWhole() {
        val inside = insideBars(300, 300) { x, y -> if (y >= 60) picture(x, y) else black }
        assertThat(inside).isEqualTo(PictureArea(0, 0, 300, 300))
    }
}
