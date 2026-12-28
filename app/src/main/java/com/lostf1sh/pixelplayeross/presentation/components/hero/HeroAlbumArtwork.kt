package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.heroOutline
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import kotlin.math.max
import kotlin.math.min

/**
 * Shared-element flight handoff token captured when tapping an album cover in Search or Home
 * so [HeroCoverFlightOverlay] can fly the sleeve directly above the album page with `evenOdd`
 * circular button cutouts.
 */
data class HeroCoverOrigin(
    val key: String,
    val artworkModel: Any?,
    val sourceRect: Rect,
    val sourceCornerPx: Float,
)

@Stable
class HeroCoverFlightState {
    var activeOrigin by mutableStateOf<HeroCoverOrigin?>(null)
        private set

    fun start(origin: HeroCoverOrigin) {
        activeOrigin = origin
    }

    fun clear(key: String? = null) {
        if (key == null || activeOrigin?.key == key) {
            activeOrigin = null
        }
    }
}

val LocalHeroCoverFlight = compositionLocalOf<HeroCoverFlightState?> { null }

/** Process-local fallback handoff bus between Search sleeves and AlbumDetailScreen. */
object HeroCoverFlightBus {
    val state = HeroCoverFlightState()
}

/**
 * Dynamic clip shape for album hero artwork:
 * - Pull-down elastic extension rotates subtly (`+pull * 0.004 rad`)
 * - Scroll-up retraction melts the rounded square into `SoftShape.Cookie9` (`along: 0.55 -> 1.0`,
 *   rotating `along * 1.4 rad`)
 * - Carves a Gaussian-feathered concave bite around the floating corner [HeroMainButton]
 */
class HeroArtworkOutlineShape(
    private val topCornerPx: Float,
    private val bottomCornerPx: Float,
    private val along: Float,
    private val pullPx: Float,
    private val biteCenter: Offset,
    private val biteRadiusPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val half = size.minDimension * 0.5f
        val melt = segment(along, 0.55f, 1f)
        val turnRad = along * 1.4f + pullPx * 0.004f
        val path = heroOutline(
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            half = half,
            topCorner = topCornerPx * segment(along, 0f, 0.12f),
            bottomCorner = bottomCornerPx,
            melt = melt,
            shape = SoftShape.Cookie9.radii,
            turnRad = turnRad,
            biteCenter = biteCenter,
            biteRadius = biteRadiusPx,
        )
        return Outline.Generic(path)
    }
}

/**
 * Shared-element cover flight overlay that travels from [origin] to [targetRect] while cutting
 * `evenOdd` circular holes for the toolbar back/action buttons once `along > 0.2`, fading the top
 * status-bar readability shade in over the last `7%` (`0.93 -> 1.0`).
 */
@Composable
fun HeroCoverFlightOverlay(
    origin: HeroCoverOrigin,
    targetRect: Rect,
    targetCorner: Dp = 28.dp,
    backButtonCenter: Offset? = null,
    onArrived: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember(origin.key) { Animatable(0f) }
    val density = LocalDensity.current
    val targetCornerPx = with(density) { targetCorner.toPx() }
    val holeRadiusPx = with(density) { 26.dp.toPx() }
    val shadeHeightPx = with(density) { 96.dp.toPx() }

    LaunchedEffect(origin.key) {
        progress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 170f))
        onArrived()
    }

    val along = progress.value.coerceIn(0f, 1f)
    val rect = Rect(
        left = mix(origin.sourceRect.left, targetRect.left, along),
        top = mix(origin.sourceRect.top, targetRect.top, along),
        right = mix(origin.sourceRect.right, targetRect.right, along),
        bottom = mix(origin.sourceRect.bottom, targetRect.bottom, along),
    )
    val corner = mix(origin.sourceCornerPx, targetCornerPx, along)

    Box(modifier = modifier.fillMaxSize()) {
        val clipShape = remember(rect, corner, along, backButtonCenter) {
            object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                    val p = Path().apply {
                        fillType = PathFillType.EvenOdd
                        val r = min(corner, rect.minDimension * 0.5f)
                        addRoundRect(RoundRect(rect, CornerRadius(r, r)))
                        // Cut out translucent toolbar button circle once past 20% of flight.
                        if (along > 0.2f && backButtonCenter != null) {
                            val holeScale = segment(along, 0.2f, 0.55f)
                            val rad = holeRadiusPx * holeScale
                            addOval(Rect(backButtonCenter.x - rad, backButtonCenter.y - rad, backButtonCenter.x + rad, backButtonCenter.y + rad))
                        }
                    }
                    return Outline.Generic(p)
                }
            }
        }
        AsyncImage(
            model = origin.artworkModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = true
                    shape = clipShape
                },
        )
        // Top status-bar readability shade fades in over the last 7% (0.93 -> 1.0).
        val shadeAlpha = segment(along, 0.93f, 1f)
        if (shadeAlpha > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val clipPath = Path().apply {
                    val r = min(corner, rect.minDimension * 0.5f)
                    addRoundRect(RoundRect(rect, CornerRadius(r, r)))
                }
                clipPath(clipPath) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.36f * shadeAlpha), Color.Transparent),
                            startY = rect.top,
                            endY = rect.top + shadeHeightPx,
                        ),
                        topLeft = rect.topLeft,
                        size = Size(rect.width, shadeHeightPx),
                    )
                }
            }
        }
    }
}

/** Computes scroll-driven hero artwork metrics for pull-down extension & toolbar retraction. */
object HeroArtworkMetrics {
    val DockedSize: Dp = 44.dp
    const val SCROLL_ROLL_FACTOR = 0.004f
    const val TITLE_RUN_DP = 92f
    const val DOCKED_TITLE_SP = 18f

    /** Expanded square side length when pulling down past top (`pullPx >= 0`). */
    fun extendedSide(baseSidePx: Float, pullPx: Float): Float =
        baseSidePx + max(0f, pullPx)

    /** Corner button Y shift while pulling down past top. */
    fun extendedButtonShift(pullPx: Float): Float =
        max(0f, pullPx) * 0.3f
}
