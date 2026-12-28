package com.lostf1sh.pixelplayeross.presentation.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val SOFT_POINTS = 96
private const val HERO_POINTS = 360
private const val TURN = PI * 2.0

private val UNIT_RING_SOFT: Array<Offset> by lazy {
    Array(SOFT_POINTS) { i ->
        val angle = i.toDouble() / SOFT_POINTS * TURN
        Offset(sin(angle).toFloat(), (-cos(angle)).toFloat())
    }
}

private val UNIT_RING_HERO: Array<Offset> by lazy {
    Array(HERO_POINTS) { i ->
        val angle = i.toDouble() / HERO_POINTS * TURN
        Offset(sin(angle).toFloat(), (-cos(angle)).toFloat())
    }
}

/** A closed polar outline centered at `(0, 0)` with approximate unit radius. */
interface SoftOutline {
    /** 96 clockwise radial distances from the center, starting at the top. */
    val radii: FloatArray

    /** Cached smooth closed path in unit space. */
    val path: Path
}

/**
 * 21 polar-radius soft shapes sampled into 96 clockwise radii. Because every shape shares the
 * same angular parameterization, any shape morphs cleanly into any other.
 */
enum class SoftShape : SoftOutline {
    Circle,
    Square,
    RoundSquare,
    Diamond,
    Triangle,
    Pentagon,
    Hexagon,
    Pill,
    Arch,
    Cookie4,
    Cookie6,
    Cookie7,
    Cookie9,
    Cookie12,
    Clover,
    Flower,
    Puff,
    Burst,
    Sun,
    Star,
    Heart;

    override val radii: FloatArray by lazy { measure() }
    override val path: Path by lazy { softPath(radii) }

    private fun measure(): FloatArray {
        val (fn, size) = when (this) {
            Circle -> ({ _: Double -> 1.0 }) to 0.94
            Square -> regular(4, 9.0, -TURN / 8.0) to 1.12
            RoundSquare -> regular(4, 16.0, -TURN / 8.0) to 1.0
            Diamond -> regular(4, 11.0) to 1.1
            Triangle -> regular(3, 9.0) to 1.16
            Pentagon -> regular(5, 13.0) to 1.02
            Hexagon -> regular(6, 16.0) to 1.0
            Pill -> cut(
                listOf(
                    0.0 to 0.5,
                    TURN / 2.0 to 0.5,
                    TURN / 4.0 to 1.0,
                    -TURN / 4.0 to 1.0,
                ),
                sharpness = 6.0,
            ) to 1.06
            Arch -> cut(
                listOf(
                    TURN / 2.0 to 0.8,
                    TURN / 4.0 to 0.72,
                    -TURN / 4.0 to 0.72,
                ),
                sharpness = 14.0,
                circle = 1.0,
            ) to 1.02
            Cookie4 -> cookie(4, 0.11) to 1.0
            Cookie6 -> cookie(6, 0.09) to 1.0
            Cookie7 -> cookie(7, 0.085) to 1.0
            Cookie9 -> cookie(9, 0.08) to 1.0
            Cookie12 -> cookie(12, 0.055) to 1.0
            Clover -> ring(4, 0.5, 0.5, start = TURN / 8.0) to 1.04
            Flower -> ring(8, 0.68, 0.33, middle = 0.72) to 1.0
            Puff -> ring(6, 0.56, 0.44, middle = 0.6) to 1.02
            Burst -> spikes(12, 0.17) to 1.06
            Sun -> spikes(8, 0.13) to 1.04
            Star -> spikes(5, 0.24) to 1.1
            Heart -> heart() to 1.02
        }
        val measured = DoubleArray(SOFT_POINTS) { i -> fn(i.toDouble() / SOFT_POINTS * TURN) }
        val widest = measured.maxOrNull() ?: 1.0
        return FloatArray(SOFT_POINTS) { i -> (measured[i] / widest * size).toFloat() }
    }

    companion object {
        private fun cut(
            sides: List<Pair<Double, Double>>,
            sharpness: Double,
            circle: Double? = null,
        ): (Double) -> Double = { angle ->
            var sum = circle?.pow(-sharpness) ?: 0.0
            for ((at, distance) in sides) {
                val toward = cos(angle - at)
                if (toward > 0.0) {
                    sum += (toward / distance).pow(sharpness)
                }
            }
            sum.pow(-1.0 / sharpness)
        }

        private fun regular(sides: Int, sharpness: Double, start: Double = 0.0): (Double) -> Double =
            cut(
                List(sides) { i -> (start + (i + 0.5) * TURN / sides) to 1.0 },
                sharpness = sharpness,
            )

        private fun ring(
            count: Int,
            distance: Double,
            radius: Double,
            middle: Double? = null,
            start: Double = 0.0,
        ): (Double) -> Double {
            val circles = buildList {
                for (i in 0 until count) {
                    add(Triple(start + i * TURN / count, distance, radius))
                }
                if (middle != null) add(Triple(0.0, 0.0, middle))
            }
            return { angle ->
                var sum = 0.0
                for ((at, away, size) in circles) {
                    val side = away * sin(angle - at)
                    val inside = size * size - side * side
                    if (inside <= 0.0) continue
                    val reach = away * cos(angle - at) + sqrt(inside)
                    if (reach > 0.0) sum += reach.pow(14.0)
                }
                sum.pow(1.0 / 14.0)
            }
        }

        private fun cookie(waves: Int, depth: Double): (Double) -> Double = { angle ->
            1.0 - depth + depth * cos(waves * angle)
        }

        private fun spikes(count: Int, depth: Double): (Double) -> Double = { angle ->
            1.0 - depth + depth * asin(sin(count * angle + TURN / 4.0) * 0.955) / 1.27
        }

        private fun heart(): (Double) -> Double {
            val samples = 720
            val angles = DoubleArray(samples)
            val dists = DoubleArray(samples)
            for (i in 0 until samples) {
                val t = i.toDouble() / samples * TURN
                val x = 16.0 * sin(t).pow(3.0)
                val y = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t)) - 1.0
                angles[i] = (atan2(x, -y) + TURN) % TURN
                dists[i] = sqrt(x * x + y * y)
            }
            return { angle ->
                var nearest = 9.0
                var radius = 0.0
                for (i in 0 until samples) {
                    val gap = abs((angles[i] - angle + TURN * 1.5) % TURN - TURN / 2.0)
                    if (gap < nearest - 1e-6) {
                        nearest = gap
                        radius = dists[i]
                    }
                }
                radius
            }
        }
    }
}

/**
 * Builds a smooth closed [Path] passing through the midpoints of consecutive radial samples
 * using quadratic Bézier segments so no corners appear.
 */
fun softPath(radii: FloatArray, target: Path = Path()): Path {
    target.reset()
    val count = radii.size
    if (count == 0) return target
    val ring = if (count == SOFT_POINTS) {
        UNIT_RING_SOFT
    } else {
        Array(count) { i ->
            val angle = i.toDouble() / count * TURN
            Offset(sin(angle).toFloat(), (-cos(angle)).toFloat())
        }
    }
    val last = count - 1
    val lastR = radii[last]
    val lastX = ring[last].x * lastR
    val lastY = ring[last].y * lastR
    var x = lastX
    var y = lastY
    var startX = 0f
    var startY = 0f
    for (i in 0 until count) {
        val r = if (i == last) lastR else radii[i]
        val nextX = ring[i].x * r
        val nextY = ring[i].y * r
        val midX = (x + nextX) * 0.5f
        val midY = (y + nextY) * 0.5f
        if (i == 0) {
            startX = midX
            startY = midY
            target.moveTo(startX, startY)
        } else {
            target.quadraticTo(x, y, midX, midY)
        }
        x = nextX
        y = nextY
    }
    target.quadraticTo(lastX, lastY, startX, startY)
    target.close()
    return target
}

/**
 * Places a unit-radius [path] centered at `(x, y)` scaled by [radius] and rotated by [turnRad].
 */
fun placePath(
    path: Path,
    x: Float,
    y: Float,
    radius: Float,
    turnRad: Float = 0f,
    into: Path = Path(),
): Path {
    into.reset()
    val matrix = Matrix().apply {
        translate(x, y)
        if (turnRad != 0f) rotateZ(turnRad * (180f / PI.toFloat()))
        scale(radius, radius)
    }
    into.addPath(path)
    into.transform(matrix)
    return into
}

/**
 * Spring-driven morph between any two [SoftShape]s via polar-radius interpolation.
 */
class ShapeMorph(
    initial: SoftShape,
    stiffness: Float = 210f,
    damping: Float = 0.6f,
) : SoftOutline {
    var shape: SoftShape = initial
        private set
    private var fromRadii: FloatArray = initial.radii.copyOf()
    private val spring = StageSpring(1f, stiffness = stiffness, damping = damping)
    private var cachedPath: Path? = null
    private var cachedRadii: FloatArray? = null

    val isResting: Boolean
        get() = spring.value == 1f && spring.velocity == 0f

    fun to(next: SoftShape) {
        if (next == shape) return
        fromRadii = radii.copyOf()
        shape = next
        cachedPath = null
        cachedRadii = null
        spring.value = 0f
        spring.target = 1f
        spring.velocity = 0f
    }

    fun step(seconds: Float) {
        if (isResting) return
        spring.step(seconds)
        cachedPath = null
        cachedRadii = null
    }

    override val radii: FloatArray
        get() {
            if (isResting) return shape.radii
            cachedRadii?.let { return it }
            val to = shape.radii
            val along = spring.value
            val blended = FloatArray(SOFT_POINTS) { i ->
                fromRadii[i] + (to[i] - fromRadii[i]) * along
            }
            cachedRadii = blended
            return blended
        }

    override val path: Path
        get() {
            if (isResting) return shape.path
            cachedPath?.let { return it }
            val built = softPath(radii)
            cachedPath = built
            return built
        }
}

/**
 * Rounded rectangle outline with a smooth concave circular bite cut from a corner (used by
 * the Settings Appearance Day/Night toggle button and miniature phone home covers).
 */
fun stageOutline(
    rect: Rect,
    corner: Float,
    biteCenter: Offset,
    biteRadius: Float,
    target: Path = Path(),
): Path {
    target.reset()
    val halfW = rect.width * 0.5f
    val halfH = rect.height * 0.5f
    val r = corner.coerceIn(0f, min(halfW, halfH))
    if (biteRadius <= 1f) {
        target.addRoundRect(RoundRect(rect, CornerRadius(r, r)))
        return target
    }
    val center = rect.center
    val radii = FloatArray(HERO_POINTS)
    for (i in 0 until HERO_POINTS) {
        radii[i] = roundedRectRadius(UNIT_RING_HERO[i], halfW, halfH, r)
    }
    applyBite(radii, biteCenter - center, biteRadius)
    for (i in 0 until HERO_POINTS) {
        val px = center.x + UNIT_RING_HERO[i].x * radii[i]
        val py = center.y + UNIT_RING_HERO[i].y * radii[i]
        if (i == 0) target.moveTo(px, py) else target.lineTo(px, py)
    }
    target.close()
    return target
}

/**
 * Square picture outline morphing smoothly into a [SoftShape] with optional rotation and a
 * Gaussian-feathered concave bite around a floating corner button (album hero artwork).
 */
fun heroOutline(
    center: Offset,
    half: Float,
    topCorner: Float = 0f,
    bottomCorner: Float = 0f,
    melt: Float = 0f,
    shape: FloatArray? = null,
    turnRad: Float = 0f,
    biteCenter: Offset = Offset.Zero,
    biteRadius: Float = 0f,
    tolerance: Float = 0.002f,
    target: Path = Path(),
): Path {
    target.reset()
    val topR = topCorner.coerceIn(0f, half)
    val botR = bottomCorner.coerceIn(0f, half)
    if (melt <= 0f && biteRadius <= 1f) {
        val rect = Rect(center.x - half, center.y - half, center.x + half, center.y + half)
        target.addRoundRect(
            RoundRect(
                rect = rect,
                topLeft = CornerRadius(topR, topR),
                topRight = CornerRadius(topR, topR),
                bottomLeft = CornerRadius(botR, botR),
                bottomRight = CornerRadius(botR, botR),
            )
        )
        return target
    }
    val radii = FloatArray(HERO_POINTS)
    val shapeLen = shape?.size ?: 0
    val shift = if (shapeLen == 0) 0f else (((-turnRad / FULL_TURN) * shapeLen) % shapeLen + shapeLen) % shapeLen
    for (i in 0 until HERO_POINTS) {
        var radius = 0f
        val dir = UNIT_RING_HERO[i]
        if (melt < 1f) {
            radius = roundedRectRadius(dir, half, half, if (dir.y < 0f) topR else botR)
        }
        if (melt > 0f && shape != null && shapeLen > 0) {
            var at = i.toFloat() / HERO_POINTS * shapeLen + shift
            if (at >= shapeLen) at -= shapeLen
            val from = floor(at).toInt().coerceIn(0, shapeLen - 1)
            val to = if (from + 1 == shapeLen) 0 else from + 1
            val soft = mix(shape[from], shape[to], at - from) * half
            radius = if (melt >= 1f) soft else mix(radius, soft, melt)
        }
        radii[i] = radius
    }
    if (biteRadius > 1f) {
        applyBite(radii, biteCenter - center, biteRadius)
    }
    if (melt > 0f || tolerance <= 0f) {
        for (i in 0 until HERO_POINTS) {
            val px = center.x + UNIT_RING_HERO[i].x * radii[i]
            val py = center.y + UNIT_RING_HERO[i].y * radii[i]
            if (i == 0) target.moveTo(px, py) else target.lineTo(px, py)
        }
    } else {
        val corners = pruneCollinearCorners(radii, tolerance)
        corners.forEachIndexed { idx, pt ->
            val px = center.x + pt.x
            val py = center.y + pt.y
            if (idx == 0) target.moveTo(px, py) else target.lineTo(px, py)
        }
    }
    target.close()
    return target
}

private fun roundedRectRadius(toward: Offset, halfW: Float, halfH: Float, corner: Float): Float {
    val ax = abs(toward.x)
    val ay = abs(toward.y)
    val edgeX = if (ax > 1e-6f) halfW / ax else Float.MAX_VALUE
    val edgeY = if (ay > 1e-6f) halfH / ay else Float.MAX_VALUE
    val edge = min(edgeX, edgeY)
    val flatX = halfW - corner
    val flatY = halfH - corner
    if (corner <= 0f || ax * edge <= flatX || ay * edge <= flatY) return edge
    val b = flatX * ax + flatY * ay
    val c = flatX * flatX + flatY * flatY - corner * corner
    return b + sqrt(max(0f, b * b - c))
}

/** Polar ray radius for a unit square with corner ratio [corner] (0..1). */
fun roundedBoxRadius(angleRad: Float, corner: Float): Float {
    val dir = Offset(sin(angleRad), -cos(angleRad))
    return roundedRectRadius(dir, 1f, 1f, corner.coerceIn(0f, 1f))
}

private fun applyBite(radii: FloatArray, at: Offset, size: Float) {
    val away = at.x * at.x + at.y * at.y
    val sizeSq = size * size
    val cut = FloatArray(HERO_POINTS)
    var first = HERO_POINTS
    var last = -1
    for (i in 0 until HERO_POINTS) {
        val dir = UNIT_RING_HERO[i]
        val along = at.x * dir.x + at.y * dir.y
        val side = away - along * along
        if (along <= 0f || side >= sizeSq) continue
        val reach = max(0f, along - sqrt(sizeSq - side))
        if (reach >= radii[i]) continue
        cut[i] = radii[i] - reach
        if (first == HERO_POINTS) first = i
        last = i
    }
    if (last < 0) return
    val span = 5
    val weight = ((span + 1) * (span + 1)).toFloat()
    val wraps = first < span || last + span >= HERO_POINTS
    val start = if (wraps) 0 else first - span
    val end = if (wraps) HERO_POINTS else last + span + 1
    for (i in start until end) {
        var sum = 0f
        for (j in -span..span) {
            val part = (span + 1 - abs(j)).toFloat()
            sum += cut[(i + j + HERO_POINTS) % HERO_POINTS] * part
        }
        radii[i] -= sum / weight
    }
}

private fun pruneCollinearCorners(radii: FloatArray, tolerance: Float): List<Offset> {
    var from = UNIT_RING_HERO[0] * radii[0]
    val corners = ArrayList<Offset>(64).apply { add(from) }
    var last = from
    var low = Offset.Zero
    var high = Offset.Zero
    var open = false
    for (i in 1 until HERO_POINTS) {
        val pt = UNIT_RING_HERO[i] * radii[i]
        var way = pt - from
        if (open && (cross(low, way) < 0f || cross(way, high) < 0f)) {
            from = last
            corners.add(from)
            way = pt - from
            open = false
        }
        last = pt
        val len = sqrt(way.x * way.x + way.y * way.y)
        if (len == 0f) continue
        val aside = Offset(-way.y, way.x) * (tolerance / len)
        val right = way - aside
        val left = way + aside
        if (!open || cross(low, right) > 0f) low = right
        if (!open || cross(left, high) > 0f) high = left
        open = true
    }
    corners.add(last)
    return corners
}

private fun cross(a: Offset, b: Offset): Float = a.x * b.y - a.y * b.x

/** Compose [Shape] wrapper for any [SoftShape]. */
class SoftShapeClipper(private val shape: SoftShape) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = placePath(
            path = shape.path,
            x = size.width * 0.5f,
            y = size.height * 0.5f,
            radius = size.minDimension * 0.5f,
        )
        return Outline.Generic(path)
    }
}
