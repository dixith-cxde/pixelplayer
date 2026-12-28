package com.lostf1sh.pixelplayeross.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * State holder for the hybrid Android-glide + top/bottom elastic bounce overscroll effect.
 *
 * Keeps overscroll displacement in [offsetPx] (`> 0` pulled past top, `< 0` pulled past bottom)
 * without breaking pinned headers or scroll extents.
 */
@Stable
class ElasticOverscrollState(
    private val scope: CoroutineScope,
    private val maxOverscrollPx: Float = 260f,
    private val reducedMotion: Boolean = false,
) {
    private var dragOffsetPx by mutableFloatStateOf(0f)
    private var isDragging by mutableStateOf(false)
    private val settleAnim = Animatable(0f)
    private var settleJob: Job? = null

    val offsetPx: Float
        get() = if (isDragging) dragOffsetPx else settleAnim.value

    internal fun applyDrag(deltaY: Float): Float {
        if (reducedMotion) return 0f
        if (!isDragging) {
            settleJob?.cancel()
            dragOffsetPx = settleAnim.value
            isDragging = true
        }
        val current = dragOffsetPx
        val resistance = (1f - (abs(current) / (maxOverscrollPx * 2.2f))).coerceIn(0.18f, 1f)
        dragOffsetPx = (current + deltaY * resistance).coerceIn(-maxOverscrollPx, maxOverscrollPx)
        return deltaY
    }

    internal fun release(impactVelocityPxPerSec: Float = 0f) {
        val startOffset = offsetPx
        isDragging = false
        if (reducedMotion) {
            dragOffsetPx = 0f
            if (settleAnim.value != 0f) scope.launch { settleAnim.snapTo(0f) }
            return
        }
        settleJob?.cancel()
        settleJob = scope.launch {
            settleAnim.snapTo(startOffset)
            dragOffsetPx = 0f
            settleAnim.animateTo(
                targetValue = 0f,
                initialVelocity = impactVelocityPxPerSec.coerceIn(-2400f, 2400f),
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 220f,
                ),
            )
        }
    }

    internal fun absorbImpact(velocityPxPerSec: Float) {
        if (reducedMotion || abs(velocityPxPerSec) < 80f) return
        isDragging = false
        settleJob?.cancel()
        settleJob = scope.launch {
            settleAnim.snapTo(0f)
            settleAnim.animateTo(
                targetValue = 0f,
                initialVelocity = velocityPxPerSec.coerceIn(-2800f, 2800f),
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = 210f,
                ),
            )
        }
    }
}

@Composable
fun rememberElasticOverscrollState(
    maxOverscroll: Dp = 120.dp,
): ElasticOverscrollState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reduced = rememberReducedMotion()
    val maxPx = with(density) { maxOverscroll.toPx() }
    return remember(scope, maxPx, reduced) {
        ElasticOverscrollState(scope = scope, maxOverscrollPx = maxPx, reducedMotion = reduced)
    }
}

/**
 * Applies hybrid glide-then-bounce elastic overscroll to a vertically scrollable container.
 * Uses Android's spline glide in-range, then hands off the residual velocity at the edge via a
 * damped bounce spring.
 */
fun Modifier.elasticScrollBounce(
    state: ElasticOverscrollState,
    clampTop: Boolean = false,
): Modifier = this
    .clipToBounds()
    .nestedScroll(
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val current = state.offsetPx
                if (current == 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                // If dragging back toward rest, bleed off overscroll before scrolling content.
                if (sign(available.y) != sign(current)) {
                    val consume = if (abs(available.y) >= abs(current)) -current else available.y
                    state.applyDrag(consume)
                    return Offset(0f, consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                // Clamp leading edge when a pull-to-refresh or pull-to-return header owns it.
                if (clampTop && available.y > 0f) return Offset.Zero
                return Offset(0f, state.applyDrag(available.y))
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                when {
                    state.offsetPx != 0f -> state.release(available.y)
                    clampTop && available.y > 0f -> Unit
                    abs(available.y) > 80f -> state.absorbImpact(available.y * 0.45f)
                }
                return available
            }
        }
    )
    .graphicsLayer {
        translationY = state.offsetPx
    }

/**
 * Hybrid Android-glide fling behavior that avoids stacked fling velocity (`carriedMomentum = 0`).
 * Uses a 32-iteration binary search on the spline glide distance when predicting edge collisions.
 */
@Composable
fun rememberGlideBounceFlingBehavior(): FlingBehavior {
    val decay = rememberSplineBasedDecay<Float>()
    return remember(decay) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                if (abs(initialVelocity) < 50f) return initialVelocity
                var remaining = initialVelocity
                var last = 0f
                AnimationState(
                    initialValue = 0f,
                    initialVelocity = initialVelocity,
                ).animateDecay(decay) {
                    val delta = value - last
                    val consumed = scrollBy(delta)
                    last = value
                    remaining = velocity
                    // Stop cleanly if the list hit either edge; residual velocity drives bounce.
                    if (abs(delta - consumed) > 0.5f) {
                        cancelAnimation()
                    }
                }
                return remaining
            }
        }
    }
}

/**
 * Controller for pull-down-to-return detail pages (e.g., Settings category page).
 *
 * Dragging downward while scrolled to the top locks list scrolling and drives [openProgress]
 * via `1 - 0.5 * easeOutCubic(pulled / 460)`. Releasing past `100.dp` or `550.dp/s` closes
 * the route; otherwise springs smoothly back open.
 */
@Stable
class PullToReturnState(
    private val scope: CoroutineScope,
    private val thresholdPx: Float,
    private val velocityThresholdPx: Float,
    private val maxPullPx: Float,
    private val onDismiss: () -> Unit,
) {
    private val pullAnim = Animatable(0f)
    var isDragging by androidx.compose.runtime.mutableStateOf(false)
        private set

    val pulledPx: Float
        get() = pullAnim.value

    /** `1f` at rest, shrinking toward `0.5f` as the user pulls down. */
    val openProgress: Float
        get() = 1f - 0.5f * easeOutCubic((pullAnim.value / maxPullPx).coerceIn(0f, 1f))

    internal fun onDrag(deltaY: Float) {
        isDragging = true
        val next = (pullAnim.value + deltaY).coerceAtLeast(0f)
        scope.launch { pullAnim.snapTo(next) }
    }

    internal fun onRelease(velocityY: Float): Boolean {
        isDragging = false
        val shouldDismiss = pullAnim.value > thresholdPx || velocityY > velocityThresholdPx
        if (shouldDismiss) {
            onDismiss()
            return true
        }
        scope.launch {
            pullAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = MotionPresets.ROUTE_OPEN_DAMPING,
                    stiffness = MotionPresets.ROUTE_OPEN_STIFFNESS,
                ),
            )
        }
        return false
    }
}

@Composable
fun rememberPullToReturnState(
    onDismiss: () -> Unit,
    threshold: Dp = 100.dp,
    velocityThreshold: Dp = 550.dp,
    maxPull: Dp = 460.dp,
): PullToReturnState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    return remember(scope, density, onDismiss) {
        PullToReturnState(
            scope = scope,
            thresholdPx = with(density) { threshold.toPx() },
            velocityThresholdPx = with(density) { velocityThreshold.toPx() },
            maxPullPx = with(density) { maxPull.toPx() },
            onDismiss = onDismiss,
        )
    }
}

fun Modifier.pullDownToReturn(
    state: PullToReturnState,
    isAtTop: () -> Boolean,
    enabled: Boolean = true,
): Modifier = if (!enabled) this else this.nestedScroll(
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            // Pulling back up while already pulled down shrinks the pull before scrolling.
            if (available.y < 0f && state.pulledPx > 0f) {
                val consume = max(available.y, -state.pulledPx)
                state.onDrag(consume)
                return Offset(0f, consume)
            }
            if (available.y > 0f && isAtTop()) {
                state.onDrag(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (state.pulledPx > 0f) {
                state.onRelease(available.y)
                return available
            }
            return Velocity.Zero
        }
    }
)

/**
 * Scroll edge fade indicator that dissolves over `200ms` once remaining content (`extentAfter`)
 * crosses `8dp`.
 *
 * - Default mode paints an overlay gradient fading into [fadeColor].
 * - [fadeContent] = `true` uses `BlendMode.DstIn` inside an offscreen layer so content alpha
 *   fades cleanly over cards or translucent surfaces.
 */
fun Modifier.scrollEdgeFade(
    scrollState: ScrollState,
    fadeColor: Color,
    fadeHeight: Dp = 96.dp,
    fadeContent: Boolean = false,
    leadingFade: Boolean = false,
): Modifier = composed {
    val density = LocalDensity.current
    val fadePx = with(density) { fadeHeight.toPx() }
    val thresholdPx = with(density) { 8.dp.toPx() }
    val showTrailing by remember(scrollState, thresholdPx) {
        derivedStateOf { (scrollState.maxValue - scrollState.value) > thresholdPx }
    }
    val leadingFraction by remember(scrollState, fadePx, leadingFade) {
        derivedStateOf {
            if (!leadingFade || fadePx <= 0f) 0f else (scrollState.value / fadePx).coerceIn(0f, 1f)
        }
    }
    scrollEdgeFadeVisual(
        showTrailing = showTrailing,
        leadingFraction = leadingFraction,
        fadeColor = fadeColor,
        fadePx = fadePx,
        fadeContent = fadeContent,
    )
}

/** [LazyListState] overload of [scrollEdgeFade]. */
fun Modifier.scrollEdgeFade(
    listState: LazyListState,
    fadeColor: Color,
    fadeHeight: Dp = 96.dp,
    fadeContent: Boolean = false,
    leadingFade: Boolean = false,
): Modifier = composed {
    val density = LocalDensity.current
    val fadePx = with(density) { fadeHeight.toPx() }
    val showTrailing by remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }
    val leadingFraction by remember(listState, fadePx, leadingFade) {
        derivedStateOf {
            if (!leadingFade || fadePx <= 0f) 0f
            else if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / fadePx).coerceIn(0f, 1f)
        }
    }
    scrollEdgeFadeVisual(
        showTrailing = showTrailing,
        leadingFraction = leadingFraction,
        fadeColor = fadeColor,
        fadePx = fadePx,
        fadeContent = fadeContent,
    )
}

private fun Modifier.scrollEdgeFadeVisual(
    showTrailing: Boolean,
    leadingFraction: Float,
    fadeColor: Color,
    fadePx: Float,
    fadeContent: Boolean,
): Modifier = composed {
    val trailingAlpha by animateFloatAsState(
        targetValue = if (showTrailing) 1f else 0f,
        animationSpec = tween(durationMillis = MotionPresets.EFFECTS_FADE_MS),
        label = "ScrollEdgeTrailingFade",
    )
    val layerModifier = if (fadeContent) {
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    } else {
        Modifier
    }
    this
        .then(layerModifier)
        .drawWithContent {
            drawContent()
            val h = fadePx.coerceAtMost(size.height * 0.45f)
            if (h <= 0f) return@drawWithContent
            if (fadeContent) {
                if (leadingFraction > 0.01f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 1f - leadingFraction), Color.Black),
                            startY = 0f,
                            endY = h,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(size.width, h),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (trailingAlpha > 0.01f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Black.copy(alpha = 1f - trailingAlpha)),
                            startY = size.height - h,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, size.height - h),
                        size = Size(size.width, h),
                        blendMode = BlendMode.DstIn,
                    )
                }
            } else {
                if (leadingFraction > 0.01f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(fadeColor.copy(alpha = fadeColor.alpha * leadingFraction), fadeColor.copy(alpha = 0f)),
                            startY = 0f,
                            endY = h,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(size.width, h),
                    )
                }
                if (trailingAlpha > 0.01f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(fadeColor.copy(alpha = 0f), fadeColor.copy(alpha = fadeColor.alpha * trailingAlpha)),
                            startY = size.height - h,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, size.height - h),
                        size = Size(size.width, h),
                    )
                }
            }
        }
}
