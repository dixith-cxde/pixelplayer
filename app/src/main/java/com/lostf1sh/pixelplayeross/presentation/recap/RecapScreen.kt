@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.lostf1sh.pixelplayeross.presentation.recap

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.motion.smooth
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.RecapViewModel
import com.lostf1sh.pixelplayeross.ui.theme.ShapeCache
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

/** Seconds after which everything on a laid-out page has come. */
private const val LAID_OUT_TOLD = 5f

/** Taps on this share of the width, on the reading-start side, go back a slide. */
private const val PREVIOUS_TAP_ZONE = 0.33f

/** Space the progress bar and buttons take above the slides, below the status bar. */
private val ChromeHeight = 72.dp

/** Keeps each slide's scroll position across configuration changes, as rememberScrollState does. */
private val SlideScrollStatesSaver = listSaver<List<ScrollState>, Int>(
    save = { states -> states.map { it.value } },
    restore = { positions -> positions.map { ScrollState(initial = it) } }
)

/**
 * The year's listening as a full-screen story: tap the end side (or swipe) for the next page,
 * the start side for the previous one, hold to pause and pull down to close. Pages move on by
 * themselves unless animations are off or touch exploration is on, where only explicit
 * navigation does.
 *
 * The first page shows at once and the others follow when the year has been added up, so the
 * card that was tapped grows into the story and not into a loading screen.
 */
@Composable
fun RecapScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    recapViewModel: RecapViewModel = hiltViewModel()
) {
    val uiState by recapViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onClose: () -> Unit = { navController.popBackStack() }

    val year = recapViewModel.year
    val opening = remember(year) {
        val isSoFar = RecapSchedule.isSoFar(year, LocalDate.now())
        RecapUiModel(year, isSoFar, persistentListOf(RecapSlide.Intro(year, isSoFar)))
    }
    val state = uiState
    val queueName = stringResource(R.string.recap_top_songs_queue_name, year)
    val shareFailed = stringResource(R.string.recap_share_failed)

    fun share(layer: GraphicsLayer, key: String, stamp: RecapCardStamp?) {
        scope.launch {
            try {
                if (!layer.hasContent) error("Card $key has not been drawn yet")
                shareRecapImage(context, layer, year, cardKey = key, stamp = stamp)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Exception) {
                Timber.e(throwable, "Failed to share recap card %s", key)
                Toast.makeText(context, shareFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    RecapStory(
        model = (state as? RecapUiState.Ready)?.model ?: opening,
        isReady = state is RecapUiState.Ready,
        notEnoughData = state is RecapUiState.NotEnoughData,
        onClose = onClose,
        onShare = { layer -> share(layer, "summary", null) },
        onShareCard = { layer, key, stamp -> share(layer, key, stamp) },
        onPlayTopSongs = {
            val queue = recapViewModel.topSongsQueue
            if (queue.isNotEmpty()) {
                playerViewModel.playSongs(queue, queue.first(), queueName = queueName)
                // The mini player is hidden while the story is open; closing it shows what just
                // started.
                onClose()
            }
        }
    )
}

@Composable
private fun RecapStory(
    model: RecapUiModel,
    isReady: Boolean,
    notEnoughData: Boolean,
    onClose: () -> Unit,
    onShare: (GraphicsLayer) -> Unit,
    onShareCard: (GraphicsLayer, String, RecapCardStamp) -> Unit,
    onPlayTopSongs: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val motionEnabled = rememberRecapMotionEnabled()
    val origin = remember { RewindOriginBus.take(model.year) }
    val opened = remember { Animatable(if (origin != null && motionEnabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        opened.animateTo(1f, spring(dampingRatio = 0.95f, stiffness = 96f, visibilityThreshold = 0.0005f))
    }
    var isClosing by remember { mutableStateOf(false) }
    var pulled by remember { mutableFloatStateOf(0f) }
    val pullSettle = remember { mutableStateOf<Job?>(null) }

    val currentOnClose by rememberUpdatedState(onClose)
    val dismiss: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            pullSettle.value?.cancel()
            if (origin != null && motionEnabled) {
                scope.launch {
                    launch { animate(pulled, 0f, animationSpec = spring(1f, 130f)) { value, _ -> pulled = value } }
                    opened.animateTo(0f, spring(dampingRatio = 0.95f, stiffness = 130f, visibilityThreshold = 0.002f))
                    currentOnClose()
                }
            } else {
                currentOnClose()
            }
        }
    }
    BackHandler(enabled = origin != null, onBack = dismiss)

    val density = LocalDensity.current
    fun pullBy(delta: Float): Float {
        if (isClosing) return 0f
        pullSettle.value?.cancel()
        val before = pulled
        pulled = (before + delta).coerceAtLeast(0f)
        return pulled - before
    }
    fun letGo(velocity: Float) {
        if (isClosing || pulled <= 0f) return
        val (far, fast) = with(density) { 120.dp.toPx() to 900.dp.toPx() }
        if (pulled > far && velocity > -fast || velocity > fast) {
            dismiss()
        } else {
            pullSettle.value = scope.launch {
                animate(pulled, 0f, velocity, spring(dampingRatio = 0.9f, stiffness = 260f)) { value, _ ->
                    pulled = value.coerceAtLeast(0f)
                }
            }
        }
    }
    // Pages that scroll hand over what they have no use for: pulling down at their top.
    val pullConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (pulled > 0f && available.y < 0f) Offset(0f, pullBy(available.y)) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    Offset(0f, pullBy(available.y))
                } else {
                    Offset.Zero
                }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled <= 0f) return Velocity.Zero
                letGo(available.y)
                return available
            }
        }
    }

    RewindRouteClipContainer(
        origin = origin,
        opened = { opened.value },
        closing = { isClosing },
        pulled = { pulled }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(pullConnection)
                .draggable(
                    state = rememberDraggableState { delta -> pullBy(delta) },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> letGo(velocity) }
                )
        ) {
            if (notEnoughData) {
                RecapStatusPage(onClose = dismiss) {
                    RecapNotEnoughData(year = model.year, onClose = dismiss)
                }
            } else {
                RewindPager(
                    model = model,
                    isReady = isReady,
                    origin = origin,
                    widthPx = constraints.maxWidth.toFloat(),
                    heightPx = constraints.maxHeight.toFloat(),
                    motionEnabled = motionEnabled,
                    opened = { opened.value },
                    isClosing = { isClosing },
                    isPulled = { pulled > 0f },
                    onDismiss = dismiss,
                    onShare = onShare,
                    onShareCard = onShareCard,
                    onPlayTopSongs = onPlayTopSongs
                )
            }
        }
    }
}

/** The pages themselves: their clock, their turning, and the row over them. */
@Composable
private fun RewindPager(
    model: RecapUiModel,
    isReady: Boolean,
    origin: RewindOrigin?,
    widthPx: Float,
    heightPx: Float,
    motionEnabled: Boolean,
    opened: () -> Float,
    isClosing: () -> Boolean,
    isPulled: () -> Boolean,
    onDismiss: () -> Unit,
    onShare: (GraphicsLayer) -> Unit,
    onShareCard: (GraphicsLayer, String, RecapCardStamp) -> Unit,
    onPlayTopSongs: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val touchExploration = rememberTouchExplorationEnabled()
    val autoAdvance = motionEnabled && !touchExploration
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    // region Pages and scenes

    // The scenes are drawn for an upright window and set their words themselves; anywhere else
    // the scrollable pages read better.
    val staged = heightPx > widthPx * 1.25f && density.fontScale <= 1.3f
    val pages = remember(model.slides, staged) { rewindPagesOf(model.slides, staged) }
    val lastIndex = pages.lastIndex
    val palettes = remember(pages) {
        recapPalettesFor(pages.map { it.slide }).mapIndexed { i, palette ->
            // The card grows into the first page, so that one has the card's colours.
            if (pages[i].kind == RewindSlideKind.Intro) {
                RecapPalette(RewindLook.Ground, RewindLook.Ink, RewindLook.Ink, RewindLook.Ground)
            } else {
                palette
            }
        }
    }
    val number = remember {
        origin?.number ?: RewindNumber(String.format(locale, "%d", model.year))
    }
    LaunchedEffect(model.slides) {
        if (!isReady) return@LaunchedEffect
        if (!number.hasFaces) number.deal(digitCoversOf(model.slides))
        number.covers.load(context, coversOf(model.slides))
    }

    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()
    val topInset = safeDrawing.calculateTopPadding() + ChromeHeight
    val bottomInset = safeDrawing.calculateBottomPadding() + 24.dp
    val fonts = rememberRewindFonts()
    val fontResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current
    val stage = remember(widthPx, heightPx, topInset, bottomInset, layoutDirection, motionEnabled, fonts, fontResolver) {
        RewindStage(
            widthPx = widthPx,
            heightPx = heightPx,
            topPx = with(density) { topInset.toPx() },
            bottomPx = with(density) { bottomInset.toPx() },
            rtl = isRtl,
            still = !motionEnabled,
            // The stage scales its own drawing, so text is measured in stage units too.
            measurer = TextMeasurer(fontResolver, Density(1f), layoutDirection, cacheSize = 0),
            fonts = fonts,
            covers = number.covers
        )
    }
    val clock = remember { mutableFloatStateOf(0f) }
    val currentOpened by rememberUpdatedState(opened)
    val currentIsClosing by rememberUpdatedState(isClosing)
    val currentIsReady by rememberUpdatedState(isReady)
    val scenes = remember(pages, palettes, stage, resources, locale) {
        stage.clock = { clock.floatValue }
        if (!staged) {
            pages.map { null }
        } else {
            rewindScenesOf(
                pages = pages,
                palettes = palettes,
                stage = stage,
                tale = RewindTale(resources, locale, RewindTale.is24Hour(context)),
                number = number,
                digitsFrom = origin?.digits.orEmpty().map { DigitPlace(it.at / stage.scale, it.size / stage.scale) },
                opened = { currentOpened() },
                closing = { currentIsClosing() },
                ready = { currentIsReady }
            )
        }
    }

    // endregion
    // region Where the story is

    // By key: the pages change when the year has been added up and when the window is turned.
    var shownKey by rememberSaveable { mutableStateOf(pages.first().key) }
    val index = remember(pages, shownKey) {
        pages.indexOfFirst { it.key == shownKey }
            .takeIf { it >= 0 }
            ?: pages.indexOfFirst { shownKey.startsWith(it.slide.key) }.coerceAtLeast(0)
    }
    val position = remember(pages.size) { Animatable(index.toFloat()) }
    var goesForward by remember { mutableStateOf(true) }
    var isDragging by remember { mutableStateOf(false) }
    val dragPosition = remember { mutableFloatStateOf(0f) }

    // How long each page has been telling, by key. Read while drawing only.
    val times = remember { HashMap<String, MutableFloatState>() }
    fun timeOf(page: Int): MutableFloatState = times.getOrPut(pages[page].key) { mutableFloatStateOf(0f) }
    val shownFor = remember { mutableFloatStateOf(0f) }

    var isHeld by remember { mutableStateOf(false) }
    // Picked option per quiz slide key. An open quiz holds the timer until it is answered.
    var quizAnswers by rememberSaveable { mutableStateOf(HashMap<String, Int>()) }
    var isPausedByUser by rememberSaveable { mutableStateOf(false) }
    val slideScrollStates = rememberSaveable(pages.size, saver = SlideScrollStatesSaver) {
        List(pages.size) { ScrollState(initial = 0) }
    }
    // What each composed page last drew, for sharing it as an image. Not state: only read on tap.
    val pageLayers = remember { HashMap<String, GraphicsLayer>() }

    /** Where between two pages the story shows; a spring that overshoots does not show it. */
    fun shownPosition(): Float {
        val at = when {
            isDragging -> dragPosition.floatValue
            goesForward -> min(position.value, index.toFloat())
            else -> max(position.value, index.toFloat())
        }
        return at.coerceIn(0f, lastIndex.toFloat())
    }

    /** A page still in sight ([shown]) goes on where it was. */
    fun enter(target: Int, shown: Boolean) {
        goesForward = target > index
        // Going back finds a page as it was left.
        if (!shown) timeOf(target).floatValue = if (goesForward) 0f else scenes[target]?.told ?: LAID_OUT_TOLD
        shownFor.floatValue = 0f
        shownKey = pages[target].key
    }

    fun turnTo(target: Int, velocity: Float = 0f) {
        scope.launch {
            if (motionEnabled) {
                position.animateTo(
                    target.toFloat(),
                    spring(dampingRatio = 0.9f, stiffness = 150f, visibilityThreshold = 0.0005f),
                    initialVelocity = velocity
                )
            } else {
                position.snapTo(target.toFloat())
            }
        }
    }

    fun goTo(target: Int, haptic: Boolean = true) {
        if (target !in pages.indices || target == index || isClosing()) return
        if (haptic) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        enter(target, shown = abs(shownPosition() - target) < 1f)
        turnTo(target)
    }

    // endregion
    // region Clock

    val advance by rememberUpdatedState { step: Float ->
        val story = if (isHeld) 0f else step
        clock.floatValue += story
        val now = timeOf(index)
        now.floatValue += story
        val under = floor(shownPosition()).toInt()
        if (under != index) timeOf(under).floatValue += story
        if (under == 0 || isClosing()) {
            number.step(step)
            val told = timeOf(0).floatValue
            number.digits.forEachIndexed { i, digit ->
                digit.growth = 1f
                // One digit after the other, every second and a half.
                val turn = floor((told - 0.9f - i * 0.12f) / 1.5f)
                val turnBefore = floor((told - story - 0.9f - i * 0.12f) / 1.5f)
                if (turn >= 0f && turn > turnBefore && opened() > 0.98f && !isClosing()) digit.roll()
            }
        }
        val slide = pages[index].slide
        val waits = !autoAdvance || isHeld || isPausedByUser || isDragging || isPulled() || isClosing() ||
            opened() < 0.98f ||
            !lifecycleState.isAtLeast(Lifecycle.State.RESUMED) ||
            slideScrollStates[index].isScrollInProgress ||
            (slide is RecapSlide.Quiz && slide.key !in quizAnswers)
        if (!waits && pages.size > 1) {
            shownFor.floatValue += step
            if (shownFor.floatValue >= pages[index].kind.seconds && index < lastIndex) goTo(index + 1, haptic = false)
        }
    }
    val isStopped by rememberUpdatedState(!lifecycleState.isAtLeast(Lifecycle.State.STARTED))
    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) return@LaunchedEffect
        // Held still there is nothing to draw, once a page that was turning has landed.
        fun isFrozen() = isStopped || (isHeld && !position.isRunning)
        var last = 0L
        while (true) {
            if (isFrozen()) {
                snapshotFlow { isFrozen() }.first { !it }
                last = 0L
            }
            withFrameNanos { nanos ->
                // After a pause the story goes on where it was.
                val step = if (last == 0L) 1f / 60f else ((nanos - last) / 1e9f).coerceAtMost(0.05f)
                last = nanos
                advance(step)
            }
        }
    }

    // endregion

    val summaryActions = RecapSummaryActions(
        onShare = onShare,
        onPlayTopSongs = onPlayTopSongs,
        onReplay = {
            times.clear()
            clock.floatValue = 0f
            goesForward = false
            shownFor.floatValue = 0f
            shownKey = pages.first().key
            scope.launch { position.snapTo(0f) }
        }
    )
    val nextLabel = stringResource(R.string.recap_action_next_slide)
    val previousLabel = stringResource(R.string.recap_action_previous_slide)
    val brandText = stringResource(R.string.recap_share_brand, model.year)
    val slidePadding = PaddingValues(top = topInset, bottom = bottomInset)
    val chromeAlpha by animateFloatAsState(
        targetValue = if (isHeld || isClosing()) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 260f),
        label = "RecapChromeHoldFade"
    )
    val currentGoTo by rememberUpdatedState { target: Int -> goTo(target) }
    val currentIndex by rememberUpdatedState(index)

    /** The page underneath, and whether the one after it is on its way over it. */
    val under by remember(pages, index) { derivedStateOf { floor(shownPosition()).toInt() } }
    val isTurning by remember(pages, index) { derivedStateOf { shownPosition() - floor(shownPosition()) > 0.0004f } }
    val seen by remember(pages, index) { derivedStateOf { shownPosition().roundToInt() } }

    var dragFrom by remember { mutableFloatStateOf(0f) }
    var dragPage by remember { mutableIntStateOf(0) }
    var dragged by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(nextLabel) {
                        currentGoTo(currentIndex + 1)
                        true
                    },
                    CustomAccessibilityAction(previousLabel) {
                        currentGoTo(currentIndex - 1)
                        true
                    }
                )
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    if (!isDragging) return@rememberDraggableState
                    dragged += delta * (if (isRtl) 1f else -1f)
                    val span = min(widthPx * 0.8f, with(density) { 520.dp.toPx() })
                    val to = (dragFrom + dragged / span)
                        .coerceIn(max(0f, dragPage - 1f), min(lastIndex.toFloat(), dragPage + 1f))
                    // The page that shows from under the finger starts its own telling.
                    val page = if (to > dragFrom) ceil(to).toInt() else floor(to).toInt()
                    dragPosition.floatValue = to
                    if (page != index && page in pages.indices && abs(to - index) > 0.02f) {
                        // One that was already in sight goes on where it was.
                        enter(page, shown = abs(dragFrom - page) < 1f)
                    }
                },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    isHeld = false
                    dragFrom = shownPosition()
                    dragPage = index
                    dragged = 0f
                    dragPosition.floatValue = dragFrom
                    isDragging = true
                },
                onDragStopped = { velocity ->
                    if (isDragging) {
                        val at = dragPosition.floatValue
                        val speed = velocity * (if (isRtl) 1f else -1f)
                        val (fast, unit) = with(density) { 300.dp.toPx() to 400.dp.toPx() }
                        val to = when {
                            speed > fast -> ceil(at).toInt()
                            speed < -fast -> floor(at).toInt()
                            else -> at.roundToInt()
                        }.coerceIn(0, lastIndex)
                        if (to != index) enter(to, shown = abs(at - to) < 1f)
                        goesForward = to >= at
                        position.snapTo(at)
                        isDragging = false
                        turnTo(to, (speed / unit).coerceIn(-8f, 8f))
                    }
                }
            )
            // Buttons inside pages take their own taps first, so these only see taps on the page.
            .pointerInput(isRtl) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        isHeld = false
                    },
                    // Holding pauses; letting go must not also turn the page.
                    onLongPress = { isHeld = true },
                    onTap = { offset ->
                        val x = if (isRtl) size.width - offset.x else offset.x
                        val back = x < size.width * PREVIOUS_TAP_ZONE
                        currentGoTo(if (back) currentIndex - 1 else currentIndex + 1)
                    }
                )
            }
    ) {
        val shown = if (isTurning && under < lastIndex) listOf(under, under + 1) else listOf(under)
        for (page in shown) {
            key(pages[page].key) {
                val palette = palettes[page]
                val scene = scenes[page]
                val time = timeOf(page)
                val pageKey = pages[page].key
                val slideKey = pages[page].slide.key
                val pageLayer = rememberGraphicsLayer()
                DisposableEffect(pageKey, pageLayer) {
                    pageLayers[pageKey] = pageLayer
                    onDispose { if (pageLayers[pageKey] === pageLayer) pageLayers.remove(pageKey) }
                }
                val revealPath = remember { Path() }
                val seconds = { if (motionEnabled) time.floatValue else LAID_OUT_TOLD }
                val pageModifier = Modifier
                    .fillMaxSize()
                    .zIndex(page.toFloat())
                    .drawWithContent {
                        val along = shownPosition() - (page - 1)
                        if (page == 0 || along >= 1f) {
                            // Underneath, or landed: all of it.
                            drawContent()
                        } else {
                            // Cut to its shape as it comes in, over the page before it; its two
                            // edge colours run a little ahead.
                            val size = Size(stage.width, stage.height)
                            val kind = pages[page].kind
                            val before = scenes[page - 1]
                            kind.edges.forEachIndexed { i, color ->
                                val ahead = (along + rewindEdgeLead(i, along)).coerceIn(0f, 1f)
                                buildRewindRevealPath(kind, size, ahead, before, stage.now, revealPath)
                                scale(stage.scale, stage.scale, Offset.Zero) { drawPath(revealPath, color) }
                            }
                            buildRewindRevealPath(kind, size, along, before, stage.now, revealPath)
                            revealPath.transform(Matrix().apply { scale(stage.scale, stage.scale) })
                            clipPath(revealPath) { this@drawWithContent.drawContent() }
                        }
                    }
                    .background(palette.background)
                    .drawWithContent {
                        pageLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(pageLayer)
                    }
                if (scene != null) {
                    RewindScenePage(
                        scene = scene,
                        stage = stage,
                        seconds = { if (motionEnabled) time.floatValue else max(time.floatValue, scene.told) },
                        modifier = pageModifier
                    )
                } else {
                    CompositionLocalProvider(LocalContentColor provides palette.content) {
                        RecapSlideContent(
                            slide = pages[page].slide,
                            palette = palette,
                            reveal = { (seconds() * 1000f / RECAP_REVEAL_DURATION_MS).coerceIn(0f, 1f) },
                            isActive = motionEnabled && !isTurning && page == index &&
                                lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                            contentPadding = slidePadding,
                            scrollState = slideScrollStates[page],
                            summaryActions = summaryActions,
                            quizAnswer = quizAnswers[slideKey],
                            onQuizAnswer = { choice ->
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                quizAnswers = HashMap(quizAnswers).apply { put(slideKey, choice) }
                            },
                            seconds = seconds,
                            modifier = pageModifier
                        )
                    }
                }
            }
        }

        // Closing leads back to the number: the first page comes over whichever one was showing.
        val intro = scenes.first()
        if (isClosing() && origin != null && index > 0 && intro != null) {
            RewindScenePage(
                scene = intro,
                stage = stage,
                seconds = { max(timeOf(0).floatValue, intro.told) },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(pages.size.toFloat())
                    .graphicsLayer { alpha = smooth((1f - opened()) / 0.3f) }
                    .background(palettes.first().background)
                    .clearAndSetSemantics { }
            )
        }

        RecapChrome(
            seen = seen.coerceIn(0, lastIndex),
            slideCount = pages.size,
            palettes = palettes,
            position = { currentIndex },
            progress = { if (autoAdvance) shownFor.floatValue / pages[index].kind.seconds else 1f },
            showPauseButton = autoAdvance,
            isPaused = isPausedByUser,
            onTogglePause = { isPausedByUser = !isPausedByUser },
            onClose = onDismiss,
            onShareCard = {
                val layer = pageLayers[pages[index].key]
                if (layer != null) {
                    val palette = palettes[index]
                    onShareCard(
                        layer,
                        pages[index].key,
                        RecapCardStamp(
                            background = palette.background.toArgb(),
                            ink = palette.content.toArgb(),
                            brand = brandText,
                            brandBaselinePx = with(density) { (safeDrawing.calculateTopPadding() + 40.dp).toPx() },
                            brandStartPx = with(density) { RecapGutter.toPx() },
                            brandSizePx = with(density) { 15.dp.toPx() }
                        )
                    )
                }
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(pages.size + 1f)
                .graphicsLayer { alpha = chromeAlpha * smooth((opened() - 0.6f) / 0.4f) }
        )
    }
}

/** A drawn page. It reads as one text to a screen reader. */
@Composable
private fun RewindScenePage(
    scene: RewindScene,
    stage: RewindStage,
    seconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val spoken = remember(scene) { scene.spoken }
    Canvas(modifier = modifier.semantics { contentDescription = spoken }) {
        clipRect {
            scale(stage.scale, stage.scale, Offset.Zero) {
                with(scene) { paint(seconds()) }
            }
        }
    }
}

/** Progress segments plus pause and close, tinted for whichever slide is showing. */
@Composable
private fun RecapChrome(
    /** The page that shows more than any other, which the row is coloured for. */
    seen: Int,
    slideCount: Int,
    palettes: List<RecapPalette>,
    position: () -> Int,
    progress: () -> Float,
    showPauseButton: Boolean,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onClose: () -> Unit,
    onShareCard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPalette = palettes[seen]
    val tint by animateColorAsState(currentPalette.content, label = "recapChromeTint")
    RecapSystemBarsAppearance(lightBackground = currentPalette.background.luminance() > 0.5f)

    val progressDescription = stringResource(
        R.string.recap_cd_slide_progress,
        seen + 1,
        slideCount
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 8.dp, top = 8.dp)
    ) {
        RewindProgressBars(
            count = slideCount,
            position = position,
            fraction = progress,
            color = { tint },
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp)
                .semantics { contentDescription = progressDescription }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val buttonColors = IconButtonDefaults.iconButtonColors(contentColor = tint)
            IconButton(onClick = onShareCard, colors = buttonColors) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.recap_cd_share_card)
                )
            }
            if (showPauseButton) {
                IconButton(onClick = onTogglePause, colors = buttonColors) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = stringResource(
                            if (isPaused) R.string.recap_cd_resume else R.string.recap_cd_pause
                        )
                    )
                }
            }
            IconButton(onClick = onClose, colors = buttonColors) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.recap_cd_close)
                )
            }
        }
    }
}

/** Plain page for loading and empty states, with a way out. */
@Composable
private fun RecapStatusPage(onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_cd_close))
        }
        Box(modifier = Modifier.align(Alignment.Center)) {
            content()
        }
    }
}

@Composable
private fun RecapNotEnoughData(year: Int, onClose: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = RecapGutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(ShapeCache.expressiveHero)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp)
            )
        }
        Text(
            text = stringResource(R.string.recap_not_enough_title),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = rememberRecapFlexFont(weight = 760, width = 112f),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.recap_not_enough_subtitle, year),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        FilledTonalButton(onClick = onClose) {
            Text(stringResource(R.string.recap_close))
        }
    }
}

/** Matches status and navigation bar icons to the slide colour, and restores them on exit. */
@Composable
private fun RecapSystemBarsAppearance(lightBackground: Boolean) {
    val view = LocalView.current
    val window = remember(view) { view.context.findActivity()?.window }
    if (window == null || view.isInEditMode) return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val lightStatusBars = controller.isAppearanceLightStatusBars
        val lightNavigationBars = controller.isAppearanceLightNavigationBars
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatusBars
            controller.isAppearanceLightNavigationBars = lightNavigationBars
        }
    }
    // Every composition, so it also wins over the theme re-applying its own appearance.
    SideEffect {
        controller.isAppearanceLightStatusBars = lightBackground
        controller.isAppearanceLightNavigationBars = lightBackground
    }
}

/** True while a screen reader explores by touch; stories must not move on under it. */
@Composable
private fun rememberTouchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var enabled by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
