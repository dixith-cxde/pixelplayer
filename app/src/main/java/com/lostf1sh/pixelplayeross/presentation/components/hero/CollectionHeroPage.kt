package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.components.ExpressiveScrollBar
import com.lostf1sh.pixelplayeross.presentation.motion.SoftShape
import com.lostf1sh.pixelplayeross.presentation.motion.elasticScrollBounce
import com.lostf1sh.pixelplayeross.presentation.motion.heroOutline
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.rememberElasticOverscrollState
import com.lostf1sh.pixelplayeross.presentation.motion.rememberGlideBounceFlingBehavior
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import com.lostf1sh.pixelplayeross.ui.theme.LocalShowScrollbar
import com.lostf1sh.pixelplayeross.ui.theme.PixelPlayerStatusBarStyle
import com.lostf1sh.pixelplayeross.ui.theme.RoundedSans
import kotlin.math.min

/** The bar left at the top of a hero page once it has scrolled, below the status bar. */
val HeroBarHeight = 60.dp
private val BarHeight = HeroBarHeight
private val BarEdge = 12.dp
private val DockedCover = 44.dp
private val DockedButtonRadius = 22.dp
private val PageMargin = 20.dp

/** One entry of a hero page's "…" menu. */
@Immutable
class HeroMenuItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** Where the cover and the play button are, for a scroll offset and a pull. All in px. */
private class HeroGeometry(
    val width: Float,
    val side: Float,
    val barCenter: Float,
    val barBottom: Float,
    val rtl: Boolean,
    dp: Float,
) {
    private val dock = DockedCover.value * dp
    private val dockX = (BarEdge.value + 48f + 10f) * dp + dock / 2f
    private val dockFoot = barCenter + dock / 2f
    private val restRadius = min(52f * dp, side * 52f / 364f)
    private val dockRadius = DockedButtonRadius.value * dp
    private val rest = Offset((width + side) / 2f - restRadius - 14f * dp, side - restRadius + 24f * dp)
    private val biteGap = 9f * dp

    val bottomCorner = min(44f * dp, side * 0.27f)
    val buttonSide = restRadius * 2f
    val barFrom = side - barBottom - 20f * dp
    val barTo = side - barBottom + 6f * dp

    fun along(offset: Float) = (offset / (side - dockFoot).coerceAtLeast(1f)).coerceIn(0f, 1f)

    /** The cover keeps its foot on the list while it shrinks into its place in the bar. */
    fun cover(offset: Float, pull: Float): Rect {
        val along = along(offset)
        val size = mix(side, dock, along) + pull
        val foot = mix(side, dockFoot, along) + pull
        val x = mix(width / 2f, dockX, smooth(along)).mirrored()
        return Rect(x - size / 2f, foot - size, x + size / 2f, foot)
    }

    fun button(offset: Float, pull: Float, actionsWidth: Int, dp: Float): Rect {
        val dockAt = width - actionsWidth - (BarEdge.value + 8f) * dp - dockRadius
        val ride = (offset / (rest.y - barCenter).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val x = (mix(rest.x, dockAt, smooth(ride)) + pull * 0.05f).mirrored()
        val y = mix(rest.y, barCenter, ride) + pull
        val radius = mix(restRadius, dockRadius, segment(ride, 0.3f, 1f)) + pull * 0.03f
        return Rect(Offset(x, y), radius)
    }

    fun biteRadius(button: Rect) = button.width / 2f + biteGap

    private fun Float.mirrored() = if (rtl) width - this else this
}

/**
 * A page for one collection: its picture edge to edge at the top, bitten at the corner around a
 * round play button, the title and its actions under it, then the [content] rows.
 *
 * Scrolling up shrinks the picture into a small cookie in the bar, with the play button rolling in
 * beside it; pulling down past the top stretches the picture and lets it spring back.
 */
@Composable
fun CollectionHeroPage(
    title: String,
    supporting: String?,
    meta: String?,
    art: @Composable () -> Unit,
    playing: Boolean,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSupportingClick: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    bottomPadding: PaddingValues = PaddingValues(),
    /** Matches the [HeroCoverOrigin] the tapped cover left, so it can fly from there. */
    flightKey: String? = null,
    /** For gestures over the whole list, such as selecting by dragging. */
    listModifier: Modifier = Modifier,
    /** Names the place in the list while the scrollbar is dragged; index 0 is the hero. */
    scrollLabel: ((Int) -> String?)? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    pills: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val overscroll = rememberElasticOverscrollState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val reduced = rememberReducedMotion()

    val origin = remember(flightKey) {
        HeroCoverFlightBus.state.activeOrigin?.takeIf { it.key == flightKey && !reduced }
    }
    val flight = remember(flightKey) { Animatable(if (origin == null) 1f else 0f) }
    LaunchedEffect(flightKey) {
        flight.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 190f))
        HeroCoverFlightBus.state.clear(flightKey)
    }

    BoxWithConstraints(modifier.fillMaxSize().background(scheme.surface)) {
        val dp = density.density
        val sideDp = minOf(maxWidth, maxHeight * 0.56f)
        val widthPx = constraints.maxWidth.toFloat()
        val geometry = remember(widthPx, sideDp, statusBar, density, rtl) {
            with(density) {
                HeroGeometry(
                    width = widthPx,
                    side = sideDp.toPx(),
                    barCenter = (statusBar + BarHeight / 2).toPx(),
                    barBottom = (statusBar + BarHeight).toPx(),
                    rtl = rtl,
                    dp = dp,
                )
            }
        }
        var titleHeight by remember { mutableIntStateOf(0) }
        var actionsWidth by remember { mutableIntStateOf(0) }
        // Read only while placing or drawing, so scrolling never recomposes the page.
        val offset: () -> Float = remember(listState, geometry) {
            {
                if (listState.firstVisibleItemIndex > 0) geometry.side * 4f
                else listState.firstVisibleItemScrollOffset.toFloat()
            }
        }
        val pull: () -> Float = remember(overscroll) { { overscroll.offsetPx.coerceAtLeast(0f) } }
        val coverRect: () -> Rect = {
            val rest = geometry.cover(offset(), pull())
            if (origin == null || flight.value == 1f) rest
            else {
                val from = origin.sourceRect
                val size = mix(from.width, rest.width, flight.value)
                val center = Offset(mix(from.center.x, rest.center.x, flight.value), mix(from.center.y, rest.center.y, flight.value))
                Rect(center.x - size / 2f, center.y - size / 2f, center.x + size / 2f, center.y + size / 2f)
            }
        }
        val barSolid by remember(geometry, offset) { derivedStateOf { offset() > geometry.barTo } }
        PixelPlayerStatusBarStyle(color = if (barSolid) scheme.surface else Color.Black)

        LazyColumn(
            state = listState,
            flingBehavior = rememberGlideBounceFlingBehavior(),
            contentPadding = bottomPadding,
            modifier = Modifier.fillMaxSize().elasticScrollBounce(overscroll).then(listModifier),
        ) {
            item(key = "collection_hero", contentType = "collection_hero") {
                HeroWords(
                    title = title,
                    supporting = supporting,
                    onSupportingClick = onSupportingClick,
                    meta = meta,
                    pills = pills,
                    onTitleHeight = { titleHeight = it },
                    modifier = Modifier
                        .padding(top = sideDp)
                        .graphicsLayer { alpha = smooth(segment(flight.value, 0.35f, 0.9f)) },
                )
            }
            content()
        }

        if (LocalShowScrollbar.current && barSolid) {
            ExpressiveScrollBar(
                listState = listState,
                dragLabelProvider = scrollLabel,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = statusBar + BarHeight + 8.dp, bottom = bottomPadding.calculateBottomPadding()),
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(statusBar + BarHeight)
                .graphicsLayer { alpha = segment(offset(), geometry.barFrom, geometry.barTo) }
                .background(scheme.surface),
        )

        val outline = remember { Path() }
        Box(
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .size(sideDp)
                .graphicsLayer {
                    val rect = coverRect()
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = rect.left
                    translationY = rect.top
                    scaleX = rect.width / geometry.side
                    scaleY = scaleX
                }
                .drawWithContent {
                    val rect = coverRect()
                    val scale = rect.width / geometry.side
                    val along = geometry.along(offset())
                    val landed = flight.value.coerceIn(0f, 1f)
                    val originCorner = (origin?.sourceCornerPx ?: 0f) / scale
                    val button = geometry.button(offset(), pull(), actionsWidth, dp)
                    heroOutline(
                        center = Offset(size.width / 2f, size.width / 2f),
                        half = size.width / 2f,
                        topCorner = mix(originCorner, geometry.bottomCorner * segment(along, 0f, 0.12f), landed),
                        bottomCorner = mix(originCorner, geometry.bottomCorner, landed),
                        melt = segment(along, 0.55f, 1f),
                        shape = SoftShape.Cookie9.radii,
                        turnRad = along * 1.4f,
                        biteCenter = (button.center - rect.topLeft) / scale,
                        biteRadius = geometry.biteRadius(button) / scale * smooth(segment(landed, 0.5f, 1f)),
                        target = outline,
                    )
                    clipPath(outline) {
                        this@drawWithContent.drawContent()
                        // Keeps the clock and the round buttons readable on a pale cover.
                        val shade = 0.34f * (1f - along)
                        if (shade > 0.01f) {
                            val end = geometry.barBottom + 16.dp.toPx()
                            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = shade), Color.Transparent), endY = end))
                        }
                    }
                },
        ) { art() }

        // The docked title, once the big one has gone under the bar.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = statusBar)
                .height(BarHeight)
                .fillMaxWidth()
                .padding(
                    start = BarEdge + 48.dp + 10.dp + DockedCover + 12.dp,
                    end = BarEdge + 8.dp + DockedButtonRadius * 2 + 10.dp + with(density) { actionsWidth.toDp() },
                )
                .graphicsLayer {
                    val gone = geometry.barTo + titleHeight
                    alpha = segment(offset(), gone - 20.dp.toPx(), gone + 6.dp.toPx())
                    translationY = (1f - alpha) * 10.dp.toPx()
                }
                .clearAndSetSemantics {},
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans, fontWeight = FontWeight.Bold),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val buttonSide = with(density) { geometry.buttonSide.toDp() }
        HeroMainButton(
            icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
            onClick = { if (canPlay) onPlay() },
            size = buttonSide,
            playing = playing,
            scrollRollRad = { offset().coerceAtMost(geometry.side) * 0.004f },
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .graphicsLayer {
                    val rect = geometry.button(offset(), pull(), actionsWidth, dp)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = rect.left
                    translationY = rect.top
                    scaleX = rect.width / geometry.buttonSide
                    scaleY = scaleX
                    alpha = (if (canPlay) 1f else 0.6f) * smooth(segment(flight.value, 0.5f, 0.9f))
                },
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBar)
                .height(BarHeight)
                .padding(horizontal = BarEdge),
        ) {
            HeroGlassButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.auth_cd_back),
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.onSizeChanged { actionsWidth = it.width },
                content = topActions,
            )
        }
    }
}

/** The title, who it is by, and the action pills: the block under a hero picture. */
@Composable
fun HeroWords(
    title: String,
    supporting: String?,
    meta: String?,
    modifier: Modifier = Modifier,
    onSupportingClick: (() -> Unit)? = null,
    onTitleHeight: (Int) -> Unit = {},
    titleMaxLines: Int = 3,
    pills: @Composable RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(start = PageMargin, end = PageMargin, top = 30.dp, bottom = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = RoundedSans, fontWeight = FontWeight.Black),
            color = scheme.onSurface,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.onSizeChanged { onTitleHeight(it.height) },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans, fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (onSupportingClick == null) Modifier else {
                            Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onSupportingClick)
                        },
                    )
                }
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = RoundedSans),
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = pills)
        }
    }
}

/** A wide pill beside the title. */
@Composable
fun HeroPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) scheme.primary else scheme.secondaryContainer,
        contentColor = if (selected) scheme.onPrimary else scheme.onSecondaryContainer,
        modifier = modifier.width(64.dp).height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription, Modifier.size(24.dp)) }
    }
}

/** A round button that reads over a picture as well as over the bar. */
@Composable
fun HeroGlassButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
        contentColor = scheme.onSurface,
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription, Modifier.size(24.dp)) }
    }
}

/** The "…" button and its menu. */
@Composable
fun HeroMenuButton(items: List<HeroMenuItem>) {
    var open by remember { mutableStateOf(false) }
    Box {
        HeroGlassButton(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = stringResource(R.string.presentation_batch_b_more_options),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label) },
                    leadingIcon = { Icon(item.icon, contentDescription = null) },
                    onClick = {
                        open = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
