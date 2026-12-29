package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val SleeveEdge = 16.dp

/** Visual model for one overlapping album sleeve in [SleeveStack]. */
data class SleeveItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkModel: Any?,
)

/**
 * Search album carousel styled as physical overlapping record sleeves tucked behind one another:
 * - Corner radius `32 dp`, tucked overlap tail `36 dp` (temporarily `240 dp` while animating in
 *   so zero gaps flash between sleeves).
 * - Tapping a closed sleeve springs it open (`stiffness = 170, dampingRatio = 0.82`) and
 *   auto-scrolls (`460 ms EaseOutCubic`) to reveal the full sleeve plus a peek (`0.8 * closed`)
 *   of the next sleeve. Tapping the already-open sleeve launches the album page with
 *   [HeroCoverOrigin] captured for the shared-element flight!
 * - When so few albums are found that the stack would not scroll, nothing could bring the tucked
 *   ones out, so they stand open side by side instead and one tap opens the album page.
 * - **Phone-only, tap-to-open only** (multi-select drag gestures explicitly excluded).
 */
@Composable
fun SleeveStack(
    items: List<SleeveItem>,
    onOpenAlbum: (item: SleeveItem, origin: HeroCoverOrigin?) -> Unit,
    modifier: Modifier = Modifier,
    closedWidth: Dp = 84.dp,
    openWidth: Dp = 186.dp,
    sleeveHeight: Dp = 186.dp,
    cornerRadius: Dp = 32.dp,
    tailOverlap: Dp = 36.dp,
) {
    if (items.isEmpty()) return
    val reduced = rememberReducedMotion()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var openIndex by remember(items.map { it.id }) { mutableIntStateOf(0) }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }

    // Staggered arrival entrance (0.028 s per sleeve).
    val arrival = remember(items.size) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(items.size, reduced) {
        if (!reduced) {
            arrival.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
        }
    }

    val closedPx = with(density) { closedWidth.toPx() }
    val openPx = with(density) { openWidth.toPx() }
    val overlapPx = with(density) { tailOverlap.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val strideClosedPx = (closedPx - overlapPx).coerceAtLeast(24f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(sleeveHeight + 12.dp),
    ) {
        val stride = closedWidth - tailOverlap
        // Less than one more sleeve of scrolling is as good as none.
        val allOpen = SleeveEdge * 2 + openWidth + stride * (items.size - 1) <= maxWidth + stride
        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
                .padding(horizontal = SleeveEdge),
            horizontalArrangement = Arrangement.spacedBy(if (allOpen) 12.dp else -tailOverlap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val isOpen = allOpen || index == openIndex
                val width by animateDpAsState(
                    targetValue = if (isOpen) openWidth else closedWidth,
                    animationSpec = spring(
                        dampingRatio = if (isOpen) 0.82f else 0.9f,
                        stiffness = 170f,
                    ),
                    label = "SleeveWidth",
                )
                val startT = (index * 0.028f).coerceAtMost(0.55f)
                val enterT = easeOutCubic(segment(arrival.value, startT, startT + 0.45f))
                val riseY = ((1f - enterT) * with(density) { 28.dp.toPx() }).roundToInt()

                // First sleeve pins cleanly at leading edge; later sleeves tuck behind previous.
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = 0, y = riseY) }
                        .width(width)
                        .height(sleeveHeight)
                        .zIndex((items.size - index).toFloat())
                        .onGloballyPositioned { coords ->
                            itemBounds[item.id] = coords.boundsInWindow()
                        }
                        .shadow(
                            elevation = if (isOpen) 10.dp else 4.dp,
                            shape = RoundedCornerShape(cornerRadius),
                            clip = false,
                        )
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable {
                            if (isOpen) {
                                val origin = itemBounds[item.id]?.let { rect ->
                                    HeroCoverOrigin(
                                        key = item.id,
                                        artworkModel = item.artworkModel,
                                        sourceRect = rect,
                                        sourceCornerPx = cornerPx,
                                    )
                                }
                                onOpenAlbum(item, origin)
                            } else {
                                openIndex = index
                                val targetScroll = (index * strideClosedPx - closedPx * 0.25f)
                                    .coerceAtLeast(0f)
                                    .roundToInt()
                                scope.launch {
                                    scrollState.animateScrollTo(
                                        value = targetScroll,
                                        animationSpec = tween(460, easing = FastOutSlowInEasing),
                                    )
                                }
                            }
                        },
                ) {
                    AsyncImage(
                        model = item.artworkModel,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Subtle dark scrim + label on the open sleeve
                    if (isOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                        startY = with(density) { sleeveHeight.toPx() * 0.45f },
                                    )
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (!allOpen) Spacer(Modifier.width(closedWidth * 0.8f))
        }
    }
}
