package com.lostf1sh.pixelplayeross.presentation.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import com.lostf1sh.pixelplayeross.presentation.motion.springAt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Size the system splash draws `windowSplashScreenAnimatedIcon` at when it has no icon
 * background (the 108dp adaptive canvas scaled to 288dp, masked to a 192dp circle).
 */
private val SystemSplashIconSize = 288.dp

/** How far the mark shrinks to sit inside its container. */
private const val GlyphSettledScale = 0.6f

/** Container diameter relative to the settled mark. */
private const val ContainerToGlyph = 1.85f
private const val HaloToContainer = 1.22f

private const val SystemSplashWaitTimeoutMs = 500L

private val RingRadius = 124.dp
private val RingCoverHalf = 33.dp

/** How long the covers circle at least, so the ring is seen before it lands. */
private const val LeastOrbit = 1.3f

/** From here on the covers land even if their full-size pictures are still loading. */
private const val PatientOrbit = 2.2f

/** When the opening gives up on Home's covers, with and without a ring to show meanwhile. */
private const val LongestWait = 3.4f
private const val LongestBareWait = 1.9f

/** Where the page behind has no covers at all. */
private const val BareHold = 1.2f

// Seconds after the covers leave the ring.
private const val FlightStagger = 0.035f
private const val CoversLanded = 0.95f
private const val LandingEnd = 1.12f
private const val BareEnd = 0.45f

private const val COVER_PX = 512

/** The shape each cover has in the ring, before it takes on the one it has in the mix. */
private val RingShapes = arrayOf(
    SoftShape.Cookie9,
    SoftShape.Clover,
    SoftShape.Cookie4,
    SoftShape.Flower,
    SoftShape.Cookie6,
    SoftShape.Sun,
)

/**
 * The opening after the system splash, whose last frame is this one's first.
 *
 * The covers of the Your Mix collage circle the app's mark over a closed curtain. Once Home stands
 * behind it with its covers loaded, they fly to their places in the collage, changing into the
 * shapes they have there, while the curtain fades. The page never shows before that. A start on
 * another page, or without covers, fades to the page from the mark alone.
 *
 * @param contentReady the page behind has been chosen, so the curtain may open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelPlayerSplash(
    systemSplashGone: Boolean,
    contentReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val glyph = rememberSplashGlyph()
    val scheme = MaterialTheme.colorScheme
    val startBackground = colorResource(R.color.splash_background)
    val startGlyph = colorResource(R.color.splash_glyph)
    val reducedMotion = rememberReducedMotion()
    val landing = LocalOpeningLanding.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentSystemSplashGone by rememberUpdatedState(systemSplashGone)
    val currentContentReady by rememberUpdatedState(contentReady)

    val ring = remember { CoverRing() }
    val containerMorphs = remember {
        morphChain(
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Cookie12Sided,
            MaterialShapes.Cookie7Sided,
        )
    }
    val haloMorphs = remember {
        morphChain(
            MaterialShapes.Cookie12Sided,
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Cookie6Sided,
        )
    }
    val scratch = remember { android.graphics.Path() }
    val coverPath = remember { Path() }

    var clock by remember { mutableFloatStateOf(0f) }
    var releasedAt by remember { mutableFloatStateOf(Float.NaN) }
    var lands by remember { mutableStateOf(false) }
    var holdsTouches by remember { mutableStateOf(true) }

    DisposableEffect(landing) {
        onDispose { landing?.holdsCovers = false }
    }

    if (!reducedMotion) {
        LaunchedEffect(context) { ring.kept = OpeningKeep.load(context) }

        val artworks by remember(landing) {
            derivedStateOf { landing?.slots?.mapValues { it.value.artwork }.orEmpty() }
        }
        LaunchedEffect(artworks) {
            artworks.forEach { (index, artwork) ->
                if (artwork == null || ring.liveArtwork[index] == artwork) return@forEach
                launch {
                    val cover = OpeningKeep.fetch(context, artwork, COVER_PX) ?: return@launch
                    ring.liveArtwork[index] = artwork
                    ring.live[index] = cover.asImageBitmap()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withTimeoutOrNull(SystemSplashWaitTimeoutMs) {
            snapshotFlow { currentSystemSplashGone }.first { it }
        }
        var last = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            // A slow frame while the app starts holds the motion back rather than skipping it.
            val step = ((frame - last) / 1e9f).coerceIn(0f, 0.032f)
            last = frame
            clock += step
            val slots = landing?.slots.orEmpty()
            ring.step(clock, step, slots.size)

            if (releasedAt.isNaN()) {
                val orbit = clock - ring.firstBorn
                val covered = slots.isNotEmpty() && slots.keys.all { ring.has(it) }
                val sharp = covered && slots.all { (index, slot) -> ring.liveArtwork[index] == slot.artwork }
                val settled = (sharp && orbit >= LeastOrbit) || (covered && orbit >= PatientOrbit)
                val nowhere = landing?.homeShown != true && clock >= BareHold
                val tooLong = clock >= if (ring.isEmpty) LongestBareWait else LongestWait
                if (currentContentReady && (settled || nowhere || tooLong || reducedMotion)) {
                    lands = slots.isNotEmpty() && !ring.isEmpty && !reducedMotion
                    releasedAt = clock
                }
                continue
            }
            val since = clock - releasedAt
            if (since >= if (lands) CoversLanded else BareEnd * 0.6f) {
                holdsTouches = false
                landing?.holdsCovers = false
            }
            if (since >= if (lands) LandingEnd else BareEnd) break
        }
        currentOnFinished()
    }

    val touches = if (holdsTouches) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .then(touches),
    ) {
        val now = clock
        val since = if (releasedAt.isNaN()) 0f else now - releasedAt
        val curtain = if (lands) {
            1f - smooth(segment(since, 0.3f, 0.85f))
        } else {
            1f - smooth(segment(since, 0f, BareEnd))
        }
        val blend = smooth(segment(now, 0f, 0.5f))
        if (curtain > 0f) drawRect(lerp(startBackground, scheme.background, blend), alpha = curtain)

        // The mark steps back as the covers leave it.
        val leaving = if (lands) smooth(segment(since, 0f, 0.4f)) else 1f - curtain
        if (leaving < 1f) {
            val alpha = 1f - leaving
            val still = reducedMotion
            val enter = if (still) 1f else springAt(now, stiffness = 300f, damping = 0.55f)
            val settle = if (still) 1f else springAt(now, stiffness = 320f, damping = 0.8f)
            val spin = if (still) 0f else now * 46f
            val beat = if (still) 0f else pulse(now, 0.92f)
            val size = (1f + 0.05f * beat) * mix(1f, 0.7f, leaving)
            val unit = SystemSplashIconSize.toPx() / glyph.viewport
            val container = glyph.extent * unit * GlyphSettledScale * ContainerToGlyph
            // There and back through the shapes for as long as Home takes.
            val turn = (now * 0.8f) % (2f * containerMorphs.size)
            val morph = containerMorphs.size - abs(turn - containerMorphs.size)
            drawMorph(
                haloMorphs, morph, scratch, container * HaloToContainer * enter * size, -spin * 0.7f,
                scheme.tertiary.copy(alpha = 0.22f * alpha * blend),
            )
            drawMorph(
                containerMorphs, morph, scratch, container * enter * size, spin,
                scheme.primaryContainer.copy(alpha = alpha),
            )
            drawGlyph(
                glyph = glyph,
                color = lerp(startGlyph, scheme.onPrimaryContainer, blend),
                glyphScale = mix(1f, GlyphSettledScale, settle) * size,
                beat = beat,
                alpha = alpha,
            )
        }

        val fade = if (lands) 1f - segment(since, CoversLanded, LandingEnd) else curtain
        for (index in 0 until OpeningKeep.MAX_COVERS) {
            drawRingCover(ring, index, now, since, landing?.slots?.get(index).takeIf { lands }, lands, fade, coverPath)
        }
    }
}

/** The covers circling the mark: last session's until this session's have loaded. */
private class CoverRing {
    var kept by mutableStateOf<List<ImageBitmap>>(emptyList())
    val live = mutableStateMapOf<Int, ImageBitmap>()
    val liveArtwork = HashMap<Int, String>()

    /** When each cover joined, and when its picture of this session came in. */
    val born = FloatArray(OpeningKeep.MAX_COVERS) { Float.NaN }
    val sharpened = FloatArray(OpeningKeep.MAX_COVERS) { Float.NaN }
    var firstBorn = Float.MAX_VALUE
        private set
    private var lastBorn = -1f

    /** The number of places in the ring, which eases when Home shows more or fewer covers. */
    var places = 0f
        private set

    val isEmpty: Boolean get() = firstBorn == Float.MAX_VALUE

    fun has(index: Int): Boolean = index in live || index < kept.size

    fun step(now: Float, seconds: Float, slots: Int) {
        for (index in born.indices) {
            if (live[index] != null && sharpened[index].isNaN()) sharpened[index] = now
            if (!born[index].isNaN() || !has(index) || now < lastBorn + 0.05f) continue
            born[index] = now
            lastBorn = now
            if (isEmpty) firstBorn = now
        }
        val wanted = (if (slots > 0) slots else kept.size).coerceIn(1, OpeningKeep.MAX_COVERS).toFloat()
        places = if (places == 0f) wanted else mix(places, wanted, 1f - exp(-seconds * 8f))
    }
}

private fun DrawScope.drawRingCover(
    ring: CoverRing,
    index: Int,
    now: Float,
    since: Float,
    slot: OpeningSlot?,
    lands: Boolean,
    fade: Float,
    path: Path,
) {
    val born = ring.born[index]
    if (born.isNaN() || fade <= 0f) return
    val appear = springAt(now - born, stiffness = 170f, damping = 0.62f)
    // A cover without a place in the collage goes back behind the mark.
    val stays = if (lands && slot == null) 1f - smooth(segment(since, 0f, 0.3f)) else 1f
    val ringHalf = RingCoverHalf.toPx() * appear.coerceAtLeast(0f) * stays
    if (ringHalf < 1f) return

    val angle = index / ring.places * FULL_TURN + now * 1.25f - FULL_TURN / 4f
    val away = RingRadius.toPx() * appear * stays
    var x = center.x + cos(angle) * away
    var y = center.y + sin(angle) * away
    var halfWidth = ringHalf
    var halfHeight = ringHalf
    var rotation = 0f
    var flight = 0f
    if (slot != null) {
        flight = springAt(since - index * FlightStagger, stiffness = 120f, damping = 0.84f)
        val lift = sin(flight.coerceIn(0f, 1f) * PI.toFloat()) * 34.dp.toPx()
        x = mix(x, slot.center.x, flight)
        y = mix(y, slot.center.y, flight) - lift
        halfWidth = mix(ringHalf, slot.size.width / 2f, flight)
        halfHeight = mix(ringHalf, slot.size.height / 2f, flight)
        rotation = slot.rotation * flight
    }

    val soft = RingShapes[index % RingShapes.size].radii
    val turned = now * 0.45f * (if (index % 2 == 0) 1f else -1f) / FULL_TURN
    path.rewind()
    for (i in 0 until OUTLINE_POINTS) {
        val share = i.toFloat() / OUTLINE_POINTS
        var at = (share - turned) % 1f
        if (at < 0f) at += 1f
        val place = at * soft.size
        val from = floor(place).toInt() % soft.size
        val reach = mix(soft[from], soft[(from + 1) % soft.size], place - floor(place)) * ringHalf
        val radius = if (slot == null) reach else mix(reach, slot.radii[i], flight)
        val direction = share * FULL_TURN
        val px = sin(direction) * radius
        val py = -cos(direction) * radius
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()

    withTransform({
        translate(x, y)
        rotate(rotation, pivot = Offset.Zero)
    }) {
        clipPath(path) {
            val live = ring.live[index]
            val sharpened = ring.sharpened[index]
            val sharp = if (live == null || sharpened.isNaN()) 0f else segment(now, sharpened, sharpened + 0.25f)
            val kept = ring.kept.getOrNull(index)
            if (kept != null && sharp < 1f) drawCropped(kept, halfWidth, halfHeight, fade)
            if (live != null) drawCropped(live, halfWidth, halfHeight, if (kept == null) fade else fade * sharp)
        }
    }
}

/** Fills the box around the origin with the middle of [image]. */
private fun DrawScope.drawCropped(image: ImageBitmap, halfWidth: Float, halfHeight: Float, alpha: Float) {
    if (alpha <= 0f) return
    val fill = maxOf(2f * halfWidth / image.width, 2f * halfHeight / image.height)
    withTransform({
        scale(fill, fill, pivot = Offset.Zero)
    }) {
        drawImage(
            image = image,
            dstOffset = IntOffset(-(image.width / 2f).roundToInt(), -(image.height / 2f).roundToInt()),
            dstSize = IntSize(image.width, image.height),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }
}

/** A short beat at the start of every [period]. */
private fun pulse(time: Float, period: Float): Float {
    val along = (time % period) / period
    return if (along < 0.45f) sin(along / 0.45f * PI.toFloat()) else 0f
}

private fun DrawScope.drawGlyph(
    glyph: SplashGlyph,
    color: Color,
    glyphScale: Float,
    beat: Float,
    alpha: Float,
) {
    glyph.draw(this, center, SystemSplashIconSize.toPx() * glyphScale, color.copy(alpha = color.alpha * alpha), beat)
}

private fun morphChain(vararg shapes: RoundedPolygon): List<Morph> =
    shapes.toList().zipWithNext { a, b -> Morph(a, b) }

private fun DrawScope.drawMorph(
    chain: List<Morph>,
    progress: Float,
    scratch: android.graphics.Path,
    diameter: Float,
    rotation: Float,
    color: Color,
) {
    if (diameter <= 0f) return
    val index = progress.toInt().coerceIn(0, chain.lastIndex)
    val fraction = (progress - index).coerceIn(0f, 1f)
    scratch.rewind()
    chain[index].toPath(fraction, scratch)
    withTransform({
        translate(center.x, center.y)
        rotate(rotation, pivot = Offset.Zero)
        scale(diameter, diameter, pivot = Offset.Zero)
        translate(-0.5f, -0.5f)
    }) {
        drawPath(scratch.asComposePath(), color)
    }
}

internal class SplashGlyph(
    val body: Path,
    val note: Path,
    val notePivot: Offset,
    val noteLift: Float,
    val viewport: Float,
    val extent: Float,
) {
    /** Draws the mark centred on [center] at [side] across; [beat] (0..1) lifts and tips the note. */
    fun draw(scope: DrawScope, center: Offset, side: Float, ink: Color, beat: Float) {
        val unit = side / viewport
        scope.withTransform({
            translate(center.x, center.y)
            scale(unit, unit, pivot = Offset.Zero)
            translate(-viewport / 2f, -viewport / 2f)
        }) {
            drawPath(body, ink)
            withTransform({
                translate(0f, -noteLift * beat)
                rotate(-10f * beat, pivot = notePivot)
            }) {
                drawPath(note, ink)
            }
        }
    }
}

@Composable
internal fun rememberSplashGlyph(): SplashGlyph {
    val vector = ImageVector.vectorResource(R.drawable.splash_icon)
    return remember(vector) {
        val paths = mutableListOf<android.graphics.Path>()
        collectPaths(vector.root, android.graphics.Matrix(), paths)
        val body = paths.first()
        val note = paths.last()

        val bodyBounds = android.graphics.RectF().also { body.computeBounds(it, true) }
        val noteBounds = android.graphics.RectF().also { note.computeBounds(it, true) }
        val all = android.graphics.RectF(bodyBounds).apply { union(noteBounds) }
        SplashGlyph(
            body = body.asComposePath(),
            note = note.asComposePath(),
            notePivot = Offset(noteBounds.centerX(), noteBounds.bottom),
            noteLift = noteBounds.height() * 0.12f,
            viewport = vector.viewportWidth,
            extent = maxOf(all.width(), all.height()),
        )
    }
}

private fun collectPaths(
    group: VectorGroup,
    parent: android.graphics.Matrix,
    out: MutableList<android.graphics.Path>,
) {
    val matrix = android.graphics.Matrix().apply {
        setTranslate(-group.pivotX, -group.pivotY)
        postScale(group.scaleX, group.scaleY)
        postRotate(group.rotation)
        postTranslate(group.translationX + group.pivotX, group.translationY + group.pivotY)
        postConcat(parent)
    }
    for (node in group) {
        when (node) {
            is VectorGroup -> collectPaths(node, matrix, out)
            is VectorPath -> out += node.pathData.toPath().asAndroidPath().apply { transform(matrix) }
        }
    }
}
