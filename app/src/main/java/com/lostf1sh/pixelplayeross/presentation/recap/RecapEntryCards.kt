package com.lostf1sh.pixelplayeross.presentation.recap

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay

/** How long the covers in the number rest between two turns. */
private const val REST_BETWEEN_TURNS_MS = 4200L

@StringRes
private fun RecapEntry.titleRes(): Int =
    if (isSoFar) R.string.recap_card_title_so_far else R.string.recap_card_title

@StringRes
private fun RecapEntry.subtitleRes(): Int =
    if (isSoFar) R.string.recap_card_subtitle_so_far else R.string.recap_card_subtitle

/**
 * Stats screen entry to the recaps in [entries] (most relevant first): the first one as the
 * card itself, a second one as a slim card underneath.
 */
@Composable
fun RecapStatsCard(
    entries: ImmutableList<RecapEntry>,
    onOpen: (year: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = entries.firstOrNull() ?: return
    val secondary = entries.getOrNull(1)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RewindCard(
            year = primary.year,
            title = stringResource(primary.titleRes(), primary.year),
            spoken = stringResource(primary.subtitleRes()),
            slim = false,
            onOpen = { onOpen(primary.year) }
        )
        if (secondary != null) {
            RewindCard(
                year = secondary.year,
                title = stringResource(secondary.titleRes(), secondary.year),
                spoken = stringResource(secondary.subtitleRes()),
                slim = true,
                onOpen = { onOpen(secondary.year) }
            )
        }
    }
}

/** Seasonal Home card announcing the recap of [entry]'s year, until it is dismissed. */
@Composable
fun RecapHomeCard(
    entry: RecapEntry,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        RewindCard(
            year = entry.year,
            title = stringResource(R.string.recap_home_card_title, entry.year),
            spoken = stringResource(R.string.recap_home_card_subtitle),
            slim = false,
            // Clear of the button in the corner.
            titleInset = 36f,
            onOpen = onOpen
        )
        IconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.iconButtonColors(contentColor = RewindLook.Ink),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_home_card_dismiss))
        }
    }
}

/**
 * The entry card: the year as large digits cut out of album covers, which roll on every few
 * seconds and swell under a finger. Opening it hands the card's place and its number to the
 * story, which grows out of the one and goes on with the other.
 */
@Composable
private fun RewindCard(
    year: Int,
    title: String,
    spoken: String,
    slim: Boolean,
    onOpen: () -> Unit,
    titleInset: Float = 0f,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val locale = LocalConfiguration.current.locales[0]
    val still = rememberReducedMotion()
    val fonts = rememberRewindFonts()
    val fontResolver = LocalFontFamilyResolver.current

    val number = remember(year, locale) { RewindNumber(String.format(locale, "%d", year)) }
    val coversViewModel: RewindCardCoversViewModel = hiltViewModel()
    val covers by coversViewModel.covers.collectAsStateWithLifecycle()
    LaunchedEffect(year) { coversViewModel.load(year) }
    LaunchedEffect(number, covers[year]) {
        val found = covers[year].orEmpty()
        number.deal(found)
        number.covers.load(context, found)
    }

    // Counts frames while the number moves, so only the drawing follows them.
    var frame by remember { mutableIntStateOf(0) }
    var isMoving by remember { mutableStateOf(false) }
    LaunchedEffect(isMoving, number) {
        if (!isMoving) return@LaunchedEffect
        var last = 0L
        while (!number.isResting) {
            withFrameNanos { nanos ->
                number.step(if (last == 0L) 1f / 60f else ((nanos - last) / 1e9f).coerceAtMost(0.05f))
                last = nanos
                frame++
            }
        }
        isMoving = false
    }
    if (!still) {
        LaunchedEffect(number, slim) {
            if (slim) delay(600L)
            while (true) {
                delay(REST_BETWEEN_TURNS_MS)
                // One digit after the other.
                for (digit in number.digits) {
                    digit.roll()
                    isMoving = true
                    delay(120L)
                }
            }
        }
    }

    val cardHeight = if (slim) 76.dp else 164.dp
    val corner = if (slim) 24.dp else 28.dp
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isOpening by remember { mutableStateOf(false) }
    val currentOnOpen by rememberUpdatedState(onOpen)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .onGloballyPositioned { place = it }
    ) {
        val width = maxWidth.value
        val step = if (slim) min(37.5f, (width - 180f) / 4f) else min(69.5f, (width - 102f) / 4f)
        val digitSize = step * (if (slim) 1.6f else 1.61f)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val lead = if (slim) 17f else 16f
        val row = if (slim) 38f else 109f
        // The number reads left to right in every language, but starts where reading starts.
        val firstX = (if (rtl) width - lead - step * number.digits.size else lead) + step / 2f
        fun digitAt(i: Int) = Offset(firstX + i * step, row)

        val stage = remember(density, layoutDirection, fonts, fontResolver, number, still) {
            RewindStage(
                widthPx = 1f, heightPx = 1f, topPx = 0f, bottomPx = 0f, rtl = rtl, still = still,
                measurer = TextMeasurer(fontResolver, Density(1f), layoutDirection, cacheSize = 0),
                fonts = fonts, covers = number.covers, scale = density.density
            )
        }

        fun open() {
            if (isOpening) return
            val card = place?.takeIf { it.isAttached }
            if (card == null || still) {
                currentOnOpen()
                return
            }
            isOpening = true
            captureWindow(view) { backdrop ->
                isOpening = false
                if (card.isAttached) {
                    val at = card.positionInWindow()
                    val px = density.density
                    RewindOriginBus.offer(
                        RewindOrigin(
                            year = year,
                            card = Rect(at, Size(card.size.width.toFloat(), card.size.height.toFloat())),
                            cornerPx = with(density) { corner.toPx() },
                            digits = number.digits.indices.map { DigitPlace(at + digitAt(it) * px, digitSize * px) },
                            number = number,
                            backdrop = backdrop
                        )
                    )
                }
                currentOnOpen()
            }
        }

        val description = "$title. $spoken"
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(corner))
                .background(RewindLook.Ground)
                .pointerInput(number, width, still) {
                    if (still) return@pointerInput
                    // Only watches: taps and scrolling still belong to the card and its list.
                    awaitPointerEventScope {
                        var under = -1
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()
                            val x = change?.takeIf { it.pressed }?.position?.x?.div(density.density)
                            number.digits.forEachIndexed { i, digit ->
                                digit.growth = if (x == null) 1f else {
                                    val away = (x - digitAt(i).x) / (step * 0.9f)
                                    1f + 0.2f * exp(-away * away)
                                }
                            }
                            // The digit a finger comes to turns to its next cover.
                            val touched = if (x == null) -1 else {
                                number.digits.indices.firstOrNull { abs(x - digitAt(it).x) < step / 2f } ?: -1
                            }
                            if (touched != under && touched >= 0) number.digits[touched].roll()
                            under = touched
                            isMoving = true
                        }
                    }
                }
                .clickable(
                    onClickLabel = stringResource(R.string.recap_home_card_open),
                    role = Role.Button,
                    onClick = { open() }
                )
                .semantics { contentDescription = description }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                frame // Drawn again with every frame of the number.
                scale(density.density, density.density, Offset.Zero) {
                    number.digits.forEachIndexed { i, digit ->
                        var at = digitAt(i)
                        // A digit that swells pushes the others aside.
                        number.digits.forEachIndexed { j, other ->
                            at += Offset((other.growth - 1f) * step * 0.5f * (i - j).sign, 0f)
                        }
                        with(digit) {
                            paint(stage, at, digitSize * growth, 0f, RewindLook.Ground, RewindLook.Empty)
                        }
                    }
                }
            }
            val titleSize = if (slim) 16.sp else 17.5.sp
            val titleStart = if (slim) lead + step * 4f + 14f else 20f
            val titleWidth = (width - titleStart - (if (slim) 72f else 20f + titleInset)).coerceAtLeast(40f)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .offset(x = titleStart.dp)
                    .width(titleWidth.dp)
                    .height(if (slim) cardHeight else 56.dp)
            ) {
                BasicText(
                    text = title,
                    style = TextStyle(
                        fontFamily = fonts.getValue(700),
                        fontSize = titleSize,
                        color = RewindLook.Ink
                    ),
                    maxLines = if (slim) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = titleSize, stepSize = 0.5.sp)
                )
            }
            val play = if (slim) 44.dp else 56.dp
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(if (slim) Alignment.CenterEnd else Alignment.BottomEnd)
                    .padding(end = if (slim) 16.dp else 18.dp, bottom = if (slim) 0.dp else 18.dp)
                    .size(play)
                    .clip(CircleShape)
                    .background(RewindLook.Ink)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = RewindLook.Ground,
                    modifier = Modifier.size(play * 0.58f)
                )
            }
        }
    }
}
