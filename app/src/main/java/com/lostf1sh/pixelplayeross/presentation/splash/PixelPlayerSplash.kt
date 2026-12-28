package com.lostf1sh.pixelplayeross.presentation.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.heroOutline
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.placePath
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import com.lostf1sh.pixelplayeross.presentation.motion.springAt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
private const val HaloToContainer = 1.24f

private const val SystemSplashWaitTimeoutMs = 500L
private const val NoteBeatDelayMs = 170L
private const val EmblemBeatDelayMs = 500L
private const val RevealDelayBareMs = 700L
private const val RevealDurationBareMs = 480
private const val RingDurationSec = 1.5f
private const val MinHoldSec = 0.12f
private const val QuietFadeMs = 220

/** Alternating organic shapes for the orbiting cold-start cover ring. */
private val RingCoverShapes = arrayOf(
    SoftShape.Cookie9,
    SoftShape.Clover,
    SoftShape.Cookie4,
    SoftShape.Flower,
    SoftShape.Cookie6,
    SoftShape.Puff,
    SoftShape.Sun,
    SoftShape.Cookie12,
)

// M3 emphasized-accelerate: the reveal starts gently under the emblem, then rushes out.
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * Material Expressive cold-start opening animation handing off from the Android SplashScreen API.
 *
 * - **Frame 0**: exact match of `splash_background` and `splash_icon` from the system splash.
 * - **Quiet path** (reduced motion): crisp `220 ms` smooth fade straight into the live app.
 * - **Bare path** (no cached covers): `SoftShape.Cookie9` hole pops around the mark, beats,
 *   then opens across the viewport while the emblem swells and fades.
 * - **Cover-ring path** (`>= 3` cached 192×192 covers in [OpeningKeep]): covers spring out into
 *   a rotating ring (`122 dp` phone radius, `stiffness = 260, damping = 0.6`, staggered `0.014 s`)
 *   clipped to alternating [SoftShape]s; a two-layer `evenOdd` `Cookie9` portal punches open
 *   (`0.34 -> 0.90 s` primary field, `0.40 -> 0.98 s` lighter accent ring); covers fly along
 *   parabolic Y arcs straight into their registered Home card rects (`LocalOpeningLandingRegistry`)
 *   and fade early if overlapping the bottom bar (`0.84 -> 1.0`).
 *
 * Touch hit-testing unlocks past halfway so the user is never trapped waiting for tail easing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelPlayerSplash(
    systemSplashGone: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val glyph = rememberSplashGlyph()
    val scheme = MaterialTheme.colorScheme
    val startBackground = colorResource(R.color.splash_background)
    val startGlyph = colorResource(R.color.splash_glyph)
    val reducedMotion = rememberReducedMotion()
    val registry = LocalOpeningLandingRegistry.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentSystemSplashGone by rememberUpdatedState(systemSplashGone)

    var cachedCovers by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var cacheLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(context, reducedMotion) {
        if (!reducedMotion) {
            cachedCovers = OpeningKeep.load(context)
        }
        cacheLoaded = true
    }

    val containerMorphs = remember {
        morphChain(
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Cookie12Sided,
            MaterialShapes.Circle,
        )
    }
    val haloMorphs = remember {
        morphChain(
            MaterialShapes.Cookie12Sided,
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Circle,
        )
    }
    val scratch = remember { android.graphics.Path() }
    val portalPath = remember { Path() }
    val coverClipPath = remember { Path() }

    val blend = remember { Animatable(0f) }
    val enter = remember { Animatable(0f) }
    val settle = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val morph = remember { Animatable(0f) }
    val noteBeat = remember { Animatable(0f) }
    val emblemBeat = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    val quietAlpha = remember { Animatable(1f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var holdsBackTouches by remember { mutableStateOf(true) }

    val hasCovers = cachedCovers.size >= 3

    LaunchedEffect(cacheLoaded) {
        if (!cacheLoaded) return@LaunchedEffect
        withTimeoutOrNull(SystemSplashWaitTimeoutMs) {
            snapshotFlow { currentSystemSplashGone }.first { it }
        }

        if (reducedMotion) {
            quietAlpha.animateTo(0f, tween(QuietFadeMs, easing = FastOutSlowInEasing))
            currentOnFinished()
            return@LaunchedEffect
        }

        if (hasCovers) {
            // Cover-ring + dual-layer Cookie9 portal opening (ends 1.5 s).
            val startNanos = androidx.compose.runtime.withFrameNanos { it }
            var lastNanos = startNanos
            var clock = 0f
            while (clock < RingDurationSec) {
                val frameNanos = androidx.compose.runtime.withFrameNanos { it }
                // Cap tick step to 32 ms so cold-start hitches slow playback instead of skipping.
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.032f)
                lastNanos = frameNanos
                clock += dt
                elapsedSec = clock
                if (clock >= MinHoldSec && holdsBackTouches && clock >= RingDurationSec * 0.55f) {
                    holdsBackTouches = false
                }
            }
            currentOnFinished()
            return@LaunchedEffect
        }

        // Bare path: beating mark + morphing container + Cookie9 clear-reveal hole.
        coroutineScope {
            launch { blend.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { enter.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
            launch { settle.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 320f)) }
            launch {
                spin.animateTo(
                    1f,
                    tween(RevealDelayBareMs.toInt() + RevealDurationBareMs, easing = LinearOutSlowInEasing),
                )
            }
            launch {
                morph.animateTo(2f, tween(RevealDelayBareMs.toInt(), easing = FastOutSlowInEasing))
                morph.animateTo(3f, tween(RevealDurationBareMs, easing = FastOutSlowInEasing))
            }
            launch {
                delay(NoteBeatDelayMs)
                noteBeat.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
                noteBeat.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 380f))
            }
            launch {
                delay(EmblemBeatDelayMs)
                emblemBeat.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
                emblemBeat.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 420f))
            }
            launch {
                delay(RevealDelayBareMs)
                reveal.animateTo(1f, tween(RevealDurationBareMs, easing = EmphasizedAccelerate)) {
                    if (value >= 0.5f) holdsBackTouches = false
                }
            }
        }
        currentOnFinished()
    }

    val touchModifier = if (holdsBackTouches) {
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
            .then(touchModifier)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = quietAlpha.value
            },
    ) {
        if (reducedMotion) {
            drawRect(startBackground)
            drawGlyph(glyph, startGlyph, 1f, 0f, 1f)
            return@Canvas
        }

        if (hasCovers) {
            drawCoverRingOpening(
                clock = elapsedSec,
                covers = cachedCovers,
                targets = registry?.sortedCoverRects().orEmpty(),
                bottomBarTop = registry?.bottomBarTopPx ?: Float.POSITIVE_INFINITY,
                field = startBackground,
                accentField = lerp(startBackground, startGlyph, 0.36f),
                markColor = startGlyph,
                pageInk = scheme.onSurface,
                glyph = glyph,
                brandLanding = registry?.brandLanding,
                portalPath = portalPath,
                coverClipPath = coverClipPath,
            )
            return@Canvas
        }

        // Bare expressive morph reveal
        val t = blend.value
        val r = reveal.value
        val background = lerp(startBackground, scheme.surface, t)
        val glyphColor = lerp(startGlyph, scheme.onPrimaryContainer, t)
        val emblemAlpha = (1f - r / 0.6f).coerceIn(0f, 1f)
        val emblemScale = (1f + 0.07f * emblemBeat.value) * (1f + 0.6f * r)

        val unit = SystemSplashIconSize.toPx() / glyph.viewport
        val glyphScale = 1f + (GlyphSettledScale - 1f) * settle.value
        val containerDiameter = glyph.extent * unit * GlyphSettledScale * ContainerToGlyph
        val containerRotation = -70f + 160f * spin.value
        val morphProgress = morph.value

        drawRect(background)

        if (r > 0f) {
            val start = containerDiameter * 0.45f
            val end = hypot(size.width, size.height) * 1.05f
            drawMorph(
                chain = containerMorphs,
                progress = morphProgress,
                scratch = scratch,
                diameter = start + (end - start) * r,
                rotation = containerRotation,
                color = Color.Black,
                blendMode = BlendMode.Clear,
            )
        }

        if (emblemAlpha <= 0f) return@Canvas

        drawMorph(
            chain = haloMorphs,
            progress = morphProgress,
            scratch = scratch,
            diameter = containerDiameter * HaloToContainer * enter.value * emblemScale,
            rotation = 40f - 130f * spin.value,
            color = scheme.tertiary.copy(alpha = 0.22f * emblemAlpha * t),
        )
        drawMorph(
            chain = containerMorphs,
            progress = morphProgress,
            scratch = scratch,
            diameter = containerDiameter * enter.value * emblemScale,
            rotation = containerRotation,
            color = scheme.primaryContainer.copy(alpha = emblemAlpha),
        )

        drawGlyph(
            glyph = glyph,
            color = glyphColor.copy(alpha = glyphColor.alpha * emblemAlpha),
            glyphScale = glyphScale * emblemScale,
            beat = noteBeat.value,
            alpha = 1f,
        )
    }
}

private fun DrawScope.drawCoverRingOpening(
    clock: Float,
    covers: List<ImageBitmap>,
    targets: List<Rect>,
    bottomBarTop: Float,
    field: Color,
    accentField: Color,
    markColor: Color,
    pageInk: Color,
    glyph: SplashGlyph,
    brandLanding: Rect?,
    portalPath: Path,
    coverClipPath: Path,
) {
    val diagonal = hypot(size.width, size.height) * 0.72f
    val primaryOpen = easeOutCubic(segment(clock, 0.34f, 0.90f))
    val accentOpen = easeOutCubic(segment(clock, 0.40f, 0.98f))

    // Layer 1: Accent Cookie9 halo punching open behind the primary field.
    if (accentOpen < 1f) {
        val accentRadius = diagonal * accentOpen
        portalPath.reset()
        portalPath.fillType = PathFillType.EvenOdd
        portalPath.addRect(Rect(Offset.Zero, size))
        if (accentRadius > 1f) {
            val hole = placePath(
                path = SoftShape.Cookie9.path,
                x = center.x,
                y = center.y,
                radius = accentRadius,
                turnRad = -0.35f + 0.8f * accentOpen,
            )
            portalPath.addPath(hole)
        }
        drawPath(portalPath, accentField)
    }

    // Layer 2: Primary Cookie9 portal field punching open.
    if (primaryOpen < 1f) {
        val fieldRadius = diagonal * primaryOpen
        portalPath.reset()
        portalPath.fillType = PathFillType.EvenOdd
        portalPath.addRect(Rect(Offset.Zero, size))
        if (fieldRadius > 1f) {
            val hole = placePath(
                path = SoftShape.Cookie9.path,
                x = center.x,
                y = center.y,
                radius = fieldRadius,
                turnRad = 0.6f * primaryOpen,
            )
            portalPath.addPath(hole)
        }
        drawPath(portalPath, field)
    }

    // Ring of organic SoftShape covers springing outward, then flying to Home rects.
    val ringRadius = 122.dp.toPx()
    val coverSide = 56.dp.toPx()
    val visibleCount = min(covers.size, 8)
    for (i in 0 until visibleCount) {
        val appear = springAt(clock - i * 0.014f, stiffness = 260f, damping = 0.6f).coerceIn(0f, 1.2f)
        if (appear <= 0.01f) continue

        val baseAngle = (i.toFloat() / visibleCount) * FULL_TURN + clock * 0.55f
        val ringCenter = Offset(
            x = center.x + cos(baseAngle) * ringRadius * appear,
            y = center.y + sin(baseAngle) * ringRadius * appear,
        )

        val flyStart = 0.42f + i * 0.02f
        val fly = springAt(clock - flyStart, stiffness = 165f, damping = 0.86f).coerceIn(0f, 1f)
        val target = targets.getOrNull(i)
        val drawCenter: Offset
        val drawHalf: Float
        val melt: Float
        val alpha: Float

        if (target != null && fly > 0f) {
            val arcLift = -sin(fly * PI.toFloat()) * 42.dp.toPx()
            drawCenter = Offset(
                x = mix(ringCenter.x, target.center.x, fly),
                y = mix(ringCenter.y, target.center.y, fly) + arcLift,
            )
            drawHalf = mix(coverSide * 0.5f, min(target.width, target.height) * 0.5f, fly)
            melt = 1f - smooth(fly)
            val hitsBar = drawCenter.y + drawHalf > bottomBarTop
            alpha = if (hitsBar) {
                1f - segment(fly, 0.84f, 1f)
            } else {
                1f - segment(clock, 1.22f, 1.5f)
            }
        } else {
            drawCenter = ringCenter
            drawHalf = coverSide * 0.5f * appear.coerceAtMost(1.08f)
            melt = 1f
            alpha = 1f - segment(clock, 0.92f, 1.35f)
        }

        if (alpha <= 0.02f || drawHalf <= 1f) continue

        heroOutline(
            center = drawCenter,
            half = drawHalf,
            topCorner = 14.dp.toPx(),
            bottomCorner = 14.dp.toPx(),
            melt = melt,
            shape = RingCoverShapes[i % RingCoverShapes.size].radii,
            turnRad = clock * 0.4f * (if (i % 2 == 0) 1f else -1f) * melt,
            target = coverClipPath,
        )
        val dstSize = (drawHalf * 2f).roundToInt().coerceAtLeast(1)
        clipPath(coverClipPath) {
            drawImage(
                image = covers[i],
                dstOffset = IntOffset((drawCenter.x - drawHalf).roundToInt(), (drawCenter.y - drawHalf).roundToInt()),
                dstSize = IntSize(dstSize, dstSize),
                alpha = alpha.coerceIn(0f, 1f),
            )
        }
    }

    // Center mark dips -9%, flies to landing target, and transitions ink as portal passes behind.
    val dip = if (clock < 0.34f) {
        1f - 0.09f * smooth(segment(clock, 0.08f, 0.30f))
    } else {
        mix(0.91f, 1f, smooth(segment(clock, 0.34f, 0.52f)))
    }
    val markFly = smooth(segment(clock, 0.46f, 0.96f))
    val inkT = smooth(segment(primaryOpen, 0.08f, 0.35f))
    val currentMarkColor = lerp(markColor, pageInk, inkT)
    val markAlpha = 1f - segment(clock, 1.15f, 1.48f)
    val unit = SystemSplashIconSize.toPx() / glyph.viewport
    val iconSize = glyph.viewport * unit
    val restScale = GlyphSettledScale * dip
    val markCenter = if (brandLanding != null) {
        Offset(mix(center.x, brandLanding.center.x, markFly), mix(center.y, brandLanding.center.y, markFly))
    } else {
        center
    }
    val markScale = if (brandLanding != null) {
        mix(restScale, (brandLanding.height / iconSize).coerceIn(0.25f, 1f), markFly)
    } else {
        restScale * (1f + 0.14f * markFly)
    }
    val beat = sin(clock * FULL_TURN / OpeningBeat.LENGTH_SECONDS).coerceAtLeast(0f) * (1f - markFly)
    withTransform({
        translate(markCenter.x, markCenter.y)
        scale(markScale * unit, markScale * unit, pivot = Offset.Zero)
        translate(-glyph.viewport * 0.5f, -glyph.viewport * 0.5f)
    }) {
        val c = currentMarkColor.copy(alpha = currentMarkColor.alpha * markAlpha)
        drawPath(glyph.body, c)
        withTransform({
            translate(0f, -glyph.noteLift * beat * 0.65f)
            rotate(-8f * beat, pivot = glyph.notePivot)
            scale(1f + 0.12f * beat, 1f + 0.12f * beat, pivot = glyph.notePivot)
        }) {
            drawPath(glyph.note, c)
        }
    }
}

private fun DrawScope.drawGlyph(
    glyph: SplashGlyph,
    color: Color,
    glyphScale: Float,
    beat: Float,
    alpha: Float,
) {
    val unit = SystemSplashIconSize.toPx() / glyph.viewport
    val iconSize = glyph.viewport * unit
    val viewportCenter = Offset(glyph.viewport * 0.5f, glyph.viewport * 0.5f)
    withTransform({
        translate(center.x - iconSize * 0.5f, center.y - iconSize * 0.5f)
        scale(unit, unit, pivot = Offset.Zero)
        scale(glyphScale, glyphScale, pivot = viewportCenter)
    }) {
        val c = color.copy(alpha = color.alpha * alpha)
        drawPath(glyph.body, c)
        withTransform({
            translate(0f, -glyph.noteLift * beat)
            rotate(-12f * beat, pivot = glyph.notePivot)
            scale(1f + 0.22f * beat, 1f + 0.22f * beat, pivot = glyph.notePivot)
        }) {
            drawPath(glyph.note, c)
        }
    }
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
    blendMode: BlendMode = BlendMode.SrcOver,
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
        drawPath(scratch.asComposePath(), color, blendMode = blendMode)
    }
}

private class SplashGlyph(
    val body: Path,
    val note: Path,
    val notePivot: Offset,
    val noteLift: Float,
    val viewport: Float,
    val extent: Float,
)

@Composable
private fun rememberSplashGlyph(): SplashGlyph {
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
