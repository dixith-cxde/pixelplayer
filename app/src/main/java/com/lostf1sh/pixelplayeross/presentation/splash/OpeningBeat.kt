package com.lostf1sh.pixelplayeross.presentation.splash

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.smooth

/** Stroke extensions of the animated vector mark during cold start. */
data class MarkReach(val left: Float, val right: Float, val stem: Float)

/**
 * 1.8 s beat loop keyframes matching Mornye's `OpeningBeat` (`left`, `right`, `stem` bars).
 */
object OpeningBeat {
    const val LENGTH_SECONDS = 1.8f

    private val leftKeys = arrayOf(
        0.0f to 0.0f,
        0.3f to 7.5f,
        0.6f to -3.0f,
        0.9f to 5.5f,
        1.2f to -1.5f,
        1.5f to 8.0f,
        1.8f to 0.0f,
    )
    private val rightKeys = arrayOf(
        0.0f to 0.0f,
        0.15f to -2.5f,
        0.45f to 6.5f,
        0.75f to -1.0f,
        1.05f to 8.0f,
        1.35f to -3.0f,
        1.65f to 5.0f,
        1.8f to 0.0f,
    )
    private val stemKeys = arrayOf(
        0.0f to 0.0f,
        0.3f to 3.0f,
        0.6f to -1.0f,
        0.9f to 2.4f,
        1.2f to -0.6f,
        1.5f to 3.2f,
        1.8f to 0.0f,
    )

    fun at(seconds: Float, strength: Float = 1f): MarkReach {
        val t = ((seconds % LENGTH_SECONDS) + LENGTH_SECONDS) % LENGTH_SECONDS
        return MarkReach(
            left = sample(leftKeys, t) * strength,
            right = sample(rightKeys, t) * strength,
            stem = sample(stemKeys, t) * strength,
        )
    }

    private fun sample(keys: Array<Pair<Float, Float>>, t: Float): Float {
        for (i in 1 until keys.size) {
            val (end, to) = keys[i]
            if (t > end) continue
            val (start, from) = keys[i - 1]
            return mix(from, to, smooth((t - start) / (end - start)))
        }
        return 0f
    }
}

/**
 * Vector brand mark (center stem + chevron + two vertical bars) painted straight to Canvas so
 * frame 0 is crisp with zero image decoding.
 */
object BrandMark {
    const val ASPECT_RATIO = 38f / 50f

    private const val STROKE = 7f
    private val staticPath: Path by lazy {
        Path().apply {
            moveTo(50f, 27f)
            lineTo(50f, 68f)
            moveTo(38f, 57f)
            lineTo(50f, 69f)
            lineTo(62f, 57f)
            moveTo(35f, 36f)
            lineTo(35f, 46f)
            moveTo(65f, 36f)
            lineTo(65f, 46f)
        }
    }

    fun DrawScope.draw(center: Offset, height: Float, color: Color) {
        if (height <= 0f || color.alpha <= 0f) return
        val scale = height / 50f
        withTransform({
            translate(center.x, center.y)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-50f, -48f)
        }) {
            drawPath(
                path = staticPath,
                color = color,
                style = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }

    fun DrawScope.drawPlaying(
        center: Offset,
        height: Float,
        color: Color,
        reach: MarkReach,
        scratch: Path = Path(),
    ) {
        if (height <= 0f || color.alpha <= 0f) return
        scratch.reset()
        scratch.apply {
            moveTo(50f, 27f - reach.stem)
            lineTo(50f, 68f)
            moveTo(38f, 57f)
            lineTo(50f, 69f)
            lineTo(62f, 57f)
            moveTo(35f, 36f - reach.left)
            lineTo(35f, 46f + reach.left)
            moveTo(65f, 36f - reach.right)
            lineTo(65f, 46f + reach.right)
        }
        val scale = height / 50f
        withTransform({
            translate(center.x, center.y)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-50f, -48f)
        }) {
            drawPath(
                path = scratch,
                color = color,
                style = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}
