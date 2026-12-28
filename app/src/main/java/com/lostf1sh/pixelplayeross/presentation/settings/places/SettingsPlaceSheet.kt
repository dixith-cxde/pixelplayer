package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.motion.MotionPresets
import com.lostf1sh.pixelplayeross.presentation.motion.pullDownToReturn
import com.lostf1sh.pixelplayeross.presentation.motion.rememberPullToReturnState
import com.lostf1sh.pixelplayeross.presentation.motion.scrollEdgeFade
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * Open Settings category sheet grown from a bento tile:
 * - Collapsing `PlaceHead` (`226 dp -> 128 dp` on scroll)
 * - Horizontal swipe across the header picture between sub-parts (`60 dp` / `500 dp/s` threshold,
 *   `0.3×` edge rubber-band, spring settle `stiffness = 190, dampingRatio = 0.8`)
 * - Pull-down-to-return gesture when scrolled to the top (`100 dp` / `550 dp/s`)
 * - Seamless jump into PixelPlayer's real full settings screen for that place.
 */
@Composable
fun SettingsPlaceSheet(
    place: SettingsPlace,
    motion: PlaceMotion,
    pictureState: PictureState,
    originRect: Rect? = null,
    onDismiss: () -> Unit,
    onOpenFullSettings: (route: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var activePartIdx by remember(place) { mutableIntStateOf(0) }
    var previousPartIdx by remember(place) { mutableIntStateOf(0) }
    var switchDirection by remember(place) { mutableIntStateOf(1) }
    val partCrossfade = remember(place) { Animatable(1f) }
    val partCount = place.parts.size
    val dragOffset = remember { Animatable(0f) }
    var totalDrag by remember { mutableFloatStateOf(0f) }

    fun selectPart(next: Int) {
        if (next == activePartIdx || next !in 0 until partCount) return
        previousPartIdx = activePartIdx
        switchDirection = if (next > activePartIdx) 1 else -1
        activePartIdx = next
        motion.wake()
        scope.launch {
            partCrossfade.snapTo(0f)
            partCrossfade.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
    }

    val pullState = rememberPullToReturnState(onDismiss = onDismiss)
    val openAnim = remember { Animatable(0f) }
    LaunchedEffect(place) {
        motion.wake()
        openAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = MotionPresets.ROUTE_OPEN_DAMPING,
                stiffness = MotionPresets.ROUTE_OPEN_STIFFNESS,
            ),
        )
    }

    val swipeThresholdPx = with(density) { 60.dp.toPx() }
    val colors = placeTileColors(scheme, place, open = openAnim.value)
    val headTallPx = with(density) { 226.dp.toPx() }
    val headShortPx = with(density) { 128.dp.toPx() }
    val shrunkPx = scrollState.value.toFloat().coerceIn(0f, headTallPx - headShortPx)
    val headHeightDp = with(density) { (headTallPx - shrunkPx).toDp() }
    val cornerPx = with(density) { PlaceGridMetrics.OpenCorner.toPx() }
    val originCornerPx = with(density) { PlaceGridMetrics.Corner.toPx() }

    val effectiveOpen = (openAnim.value * pullState.openProgress).coerceIn(0f, 1f)
    val originClipShape = remember(originRect, effectiveOpen, originCornerPx) {
        if (originRect == null || effectiveOpen >= 0.999f) null
        else object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val r = Rect(
                    left = mix(originRect.left, 0f, effectiveOpen),
                    top = mix(originRect.top, 0f, effectiveOpen),
                    right = mix(originRect.right, size.width, effectiveOpen),
                    bottom = mix(originRect.bottom, size.height, effectiveOpen),
                )
                val cr = originCornerPx * (1f - effectiveOpen)
                return Outline.Generic(Path().apply {
                    addRoundRect(RoundRect(r, CornerRadius(cr, cr)))
                })
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                if (originClipShape != null) {
                    clip = true
                    shape = originClipShape
                } else {
                    scaleX = 0.94f + 0.06f * effectiveOpen.coerceAtLeast(0.4f)
                    scaleY = 0.94f + 0.06f * effectiveOpen.coerceAtLeast(0.4f)
                }
                translationY = pullState.pulledPx * 0.36f
                alpha = (effectiveOpen / 0.25f).coerceIn(0f, 1f)
            },
        color = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .pullDownToReturn(
                    state = pullState,
                    isAtTop = { scrollState.value == 0 },
                ),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = place.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
            }

            // Collapsing & swipeable illustrated header picture
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlaceGridMetrics.Margin)
                    .height(headHeightDp)
                    .clip(RoundedCornerShape(PlaceGridMetrics.OpenCorner))
                    .pointerInput(place, partCount) {
                        if (partCount <= 1) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                totalDrag += amount
                                val atEdge = (activePartIdx == 0 && totalDrag > 0f) ||
                                    (activePartIdx == partCount - 1 && totalDrag < 0f)
                                val resisted = if (atEdge) totalDrag * 0.3f else totalDrag
                                scope.launch { dragOffset.snapTo(resisted) }
                            },
                            onDragEnd = {
                                val next = when {
                                    totalDrag < -swipeThresholdPx && activePartIdx < partCount - 1 -> activePartIdx + 1
                                    totalDrag > swipeThresholdPx && activePartIdx > 0 -> activePartIdx - 1
                                    else -> activePartIdx
                                }
                                selectPart(next)
                                scope.launch {
                                    dragOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 190f),
                                    )
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 190f))
                                }
                            },
                        )
                    },
            ) {
                // Read frameTick inside DrawScope only so animation ticks never recompose the sheet.
                val part = place.parts[activePartIdx]
                val prevPart = place.parts[previousPartIdx.coerceIn(0, place.parts.lastIndex)]
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val frame = motion.frameTick
                    val r = min(cornerPx, size.minDimension * 0.5f)
                    val path = Path().apply {
                        addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r, r)))
                    }
                    drawPath(path, colors.ground)
                    clipPath(path) {
                        val kit = PictureCanvas(motion, scheme, pictureState, colors.onGround, isRtl)
                        val t = partCrossfade.value
                        val distance = switchDirection * 40.dp.toPx()
                        if (t < 0.999f && prevPart != part) {
                            val outShift = dragOffset.value - distance * t
                            val outRoom = Rect(outShift, 0f, size.width + outShift, size.height)
                            kit.faded(this, (1f - t * 1.8f).coerceIn(0f, 1f)) {
                                PlaceIllustrationsB.paintPart(this, prevPart, kit, outRoom, open = 1f)
                            }
                            val inv = 1f - t
                            val inShift = dragOffset.value + distance * (inv * inv * inv)
                            val inRoom = Rect(inShift, 0f, size.width + inShift, size.height)
                            kit.faded(this, t) {
                                PlaceIllustrationsB.paintPart(this, part, kit, inRoom, open = 1f)
                            }
                        } else {
                            val room = Rect(dragOffset.value, 0f, size.width + dragOffset.value, size.height)
                            PlaceIllustrationsB.paintPart(this, part, kit, room, open = 1f)
                        }
                    }
                    motion.notePainted()
                }
            }

            // Sub-part pill tabs when a place has multiple illustrations
            if (partCount > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PlaceGridMetrics.Margin, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    place.parts.forEachIndexed { idx, part ->
                        val selected = idx == activePartIdx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh)
                                .clickable {
                                    selectPart(idx)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = part.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Body content + jump into full settings screen
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .scrollEdgeFade(scrollState, fadeColor = scheme.surface, fadeHeight = 64.dp)
                    .verticalScroll(scrollState)
                    .padding(horizontal = PlaceGridMetrics.Margin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = place.parts[activePartIdx].label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = place.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onOpenFullSettings(place.destinationRoute()) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open ${place.title} settings")
                            Spacer(Modifier.size(8.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
