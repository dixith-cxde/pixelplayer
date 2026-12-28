package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A rounded tile whose bottom end corner is bitten away around a round button of radius
 * [buttonRadius] sitting flush in that corner, with an even [gap] of page showing between them.
 *
 * Every curve is a true arc tangent to its neighbours ([lip] rounds the two points where the bite
 * meets the edges), so the outline has no corners at any size.
 */
class NotchedTileShape(
    private val corner: Dp,
    private val buttonRadius: Dp,
    private val gap: Dp,
    private val lip: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r: Float
        val button: Float
        val bite: Float
        val f: Float
        with(density) {
            r = min(corner.toPx(), size.minDimension / 2f)
            button = buttonRadius.toPx()
            bite = button + gap.toPx()
            f = lip.toPx()
        }
        val w = size.width
        val h = size.height
        val center = Offset(w - button, h - button)
        // Distance along each edge from the bite's centre to the centre of the lip's arc.
        val reach = sqrt((bite + f) * (bite + f) - (button - f) * (button - f))
        val lipTurn = degrees(atan2(reach, f - button))

        val path = Path().apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            arcTo(circle(Offset(w - r, r), r), -90f, 90f, false)
            lineTo(w, center.y - reach)
            arcTo(circle(Offset(w - f, center.y - reach), f), 0f, lipTurn, false)
            val from = lipTurn - 180f
            val to = degrees(atan2(button - f, -reach)) - 360f
            arcTo(circle(center, bite), from, to - from, false)
            arcTo(circle(Offset(center.x - reach, h - f), f), 90f - lipTurn, lipTurn, false)
            lineTo(r, h)
            arcTo(circle(Offset(r, h - r), r), 90f, 90f, false)
            lineTo(0f, r)
            arcTo(circle(Offset(r, r), r), 180f, 90f, false)
            close()
        }
        if (layoutDirection == LayoutDirection.Rtl) {
            path.transform(
                Matrix().apply {
                    translate(x = w)
                    scale(x = -1f)
                },
            )
        }
        return Outline.Generic(path)
    }

    private fun circle(center: Offset, radius: Float) = Rect(center, radius)

    private fun degrees(radians: Float) = radians * 180f / PI.toFloat()
}
