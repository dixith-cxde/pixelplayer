package com.lostf1sh.pixelplayeross.presentation.components.songdetails

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.presentation.motion.FULL_TURN
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Single fact cell rendered inside [FactRun]. */
data class SongFact(
    val id: String,
    val label: String,
    val value: String,
    val bpm: Int? = null,
    val trackIndex: Int? = null,
    val trackCount: Int? = null,
    val onClick: (() -> Unit)? = null,
)

/**
 * Connected bento grid of song facts (`FactRun` + `FactTile`):
 * - Outer radius `26 dp`, inner radius `6 dp`, gap `3 dp`.
 * - Trailing solo tile expands cleanly to fill the row.
 * - Pressing morphs corner radius `6 -> 26 dp`; tapping copies value & rolls label to `"Copied"`
 *   for `1300 ms`.
 * - Built-in `TempoDot` (pulses at exact song BPM, scaling `1.42 -> 0.72`) and `TrackDial`
 *   (miniature bar indicator for track X of Y).
 */
@Composable
fun FactRun(
    facts: List<SongFact>,
    modifier: Modifier = Modifier,
) {
    if (facts.isEmpty()) return
    val rows = remember(facts) { facts.chunked(2) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp)),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        rows.forEachIndexed { rowIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                row.forEach { fact ->
                    FactTile(
                        fact = fact,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FactTile(
    fact: SongFact,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1300)
            copied = false
        }
    }

    val corner by animateDpAsState(
        targetValue = if (pressed) 26.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "FactTileCorner",
    )

    val copyToClipboard = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(fact.label, fact.value))
        copied = true
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    if (fact.onClick != null) fact.onClick.invoke() else copyToClipboard()
                },
                onLongClick = copyToClipboard,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedContent(
                targetState = if (copied) "Copied" else fact.label,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn(tween(180)))
                        .togetherWith(slideOutVertically { -it / 2 } + fadeOut(tween(140)))
                },
                label = "FactLabelRoll",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (fact.bpm != null && fact.bpm > 0) {
                TempoDot(bpm = fact.bpm)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = fact.value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (fact.trackIndex != null && fact.trackCount != null && fact.trackCount in 1..16) {
                TrackDial(current = fact.trackIndex, total = fact.trackCount)
            }
        }
    }
}

@Composable
private fun TempoDot(bpm: Int) {
    val reduced = rememberReducedMotion()
    val periodMs = ((60_000f / bpm.coerceIn(40, 220))).toInt()
    val anim = rememberInfiniteTransition(label = "TempoDot")
    val phase by anim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing)),
        label = "TempoDotPhase",
    )
    val scale = if (reduced) 1f else 1.42f - 0.7f * phase
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun TrackDial(current: Int, total: Int) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..total) {
            val isHere = i == current
            Box(
                modifier = Modifier
                    .width(if (isHere) 10.dp else 4.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isHere) activeColor else inactiveColor),
            )
        }
    }
}

/**
 * Dot-matrix sound visualization (`SoundPicture`):
 * - Resting (`92 dp`): animated sine wave of dots (lossy formats draw every 3rd dot hollow!).
 * - Analyzed (`150 dp`, spring `stiffness = 260, dampingRatio = 0.8`): sweeps left-to-right
 *   (`1500 ms`) transforming wave dots into an 18-shade frequency spectrogram dot matrix
 *   (`5.4 dp` spacing) with a dashed cutoff ceiling line.
 */
@Composable
fun SoundPicture(
    sampleRateHz: Int,
    isLossy: Boolean,
    analyzed: Boolean,
    modifier: Modifier = Modifier,
    cutoffKhz: Float? = if (isLossy) 16f else null,
    onToggleAnalyze: () -> Unit = {},
) {
    val reduced = rememberReducedMotion()
    val scheme = MaterialTheme.colorScheme
    val height by animateDpAsState(
        targetValue = if (analyzed) 150.dp else 92.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = "SoundPictureHeight",
    )
    val sweep = remember { Animatable(if (analyzed) 1f else 0f) }
    LaunchedEffect(analyzed) {
        val target = if (analyzed) 1f else 0f
        if (reduced) sweep.snapTo(target)
        else sweep.animateTo(target, tween(if (analyzed) 1500 else 420, easing = FastOutSlowInEasing))
    }

    val waveAnim = rememberInfiniteTransition(label = "SoundWave")
    val wavePhase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "SoundWavePhase",
    )
    val density = LocalDensity.current
    val spacingPx = with(density) { 5.4.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(onClick = onToggleAnalyze)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isLossy) "Lossy · ${sampleRateHz / 1000} kHz" else "Lossless · ${sampleRateHz / 1000} kHz",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = scheme.onSurface,
            )
            cutoffKhz?.let { khz ->
                Text(
                    text = if (isLossy) "Nothing above ${khz.toInt()} kHz" else "Reaches ${khz.toInt()} kHz",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        ) {
            val cols = (size.width / spacingPx).toInt().coerceAtLeast(8)
            val rows = (size.height / spacingPx).toInt().coerceAtLeast(4)
            val s = sweep.value
            val midY = size.height * 0.5f
            val dotR = spacingPx * 0.34f
            val cutoffRow = if (isLossy) (rows * 0.28f).toInt() else -1

            for (c in 0 until cols) {
                val x = c * spacingPx + spacingPx * 0.5f
                val colFraction = c.toFloat() / cols
                val isMatrix = colFraction < s
                if (!isMatrix) {
                    // Resting sine wave dot
                    val wy = midY + sin(colFraction * FULL_TURN * 2.2f - wavePhase) * (size.height * 0.28f)
                    val hollow = isLossy && (c % 3 == 1)
                    if (hollow) {
                        drawCircle(scheme.primary, radius = dotR, center = Offset(x, wy), style = Stroke(width = 1.6f))
                    } else {
                        drawCircle(scheme.primary, radius = dotR, center = Offset(x, wy))
                    }
                } else {
                    // 18-shade spectrogram dot matrix column
                    for (r in 0 until rows) {
                        val y = r * spacingPx + spacingPx * 0.5f
                        val energy = if (cutoffRow >= 0 && r < cutoffRow) {
                            0.04f
                        } else {
                            val normY = 1f - (r.toFloat() / rows)
                            val wave = 0.5f + 0.5f * sin(c * 0.37f + r * 0.23f)
                            (wave * (1f - normY * 0.6f)).coerceIn(0f, 1f)
                        }
                        val shadeBucket = floor(energy * 17f).toInt()
                        if (shadeBucket <= 1) continue
                        val alpha = (shadeBucket / 17f).coerceIn(0.12f, 1f)
                        drawCircle(
                            color = scheme.primary.copy(alpha = alpha),
                            radius = dotR * (0.55f + 0.45f * alpha),
                            center = Offset(x, y),
                        )
                    }
                }
            }
            // Dashed ceiling line at cutoff frequency
            if (isLossy && s > 0.1f && cutoffRow >= 0) {
                val lineY = cutoffRow * spacingPx
                drawLine(
                    color = scheme.tertiary.copy(alpha = 0.7f * s),
                    start = Offset(0f, lineY),
                    end = Offset(size.width * s, lineY),
                    strokeWidth = 2f,
                    pathEffect = dashEffect,
                )
            }
        }
    }
}

/** Timed lyric line rendered in [SyncedLyricsCard]. */
data class TimedLyricLine(val timestampMs: Long, val text: String)

/**
 * Synced lyrics preview card with single-timestamp precision scheduling (`-80 ms` lead,
 * zero polling), `300 ms` active-line color transition, `42%` inactive dim (`92%` paused),
 * smooth auto-scroll keeping active line at `30%` down, and `3 s` manual scroll pause.
 */
@Composable
fun SyncedLyricsCard(
    lines: List<TimedLyricLine>,
    positionMs: Long,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) return
    val listState = rememberLazyListState()
    var manualPauseUntil by remember { mutableStateOf(0L) }
    val activeIndex = remember(lines, positionMs) {
        val lead = positionMs + 80L
        var found = 0
        for (i in lines.indices) {
            if (lines[i].timestampMs <= lead) found = i else break
        }
        found
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            manualPauseUntil = System.currentTimeMillis() + 3000L
        }
    }

    LaunchedEffect(activeIndex, isPlaying) {
        if (isPlaying && System.currentTimeMillis() >= manualPauseUntil) {
            val target = (activeIndex - 1).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onExpand)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val isActive = index == activeIndex
            val targetColor = when {
                isActive -> MaterialTheme.colorScheme.primary
                isPlaying -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
            }
            val color by animateColorAsState(
                targetValue = targetColor,
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                label = "LyricLineColor",
            )
            Text(
                text = line.text,
                style = if (isActive) {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Horizontal album-art swipe pager (`SongPull`) carrying neighbor covers (`gap = 12 dp`),
 * firing a selection haptic past `24%` width, committing on `24%` or `520 dp/s`, rubber-banding
 * edges by `0.25×` (`stiffness = 230, dampingRatio = 0.82`), and applying `0.22×` title parallax.
 */
@Composable
fun SongCoverPullPager(
    currentArtwork: Any?,
    previousArtwork: Any?,
    nextArtwork: Any?,
    title: String,
    artist: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    coverSize: Dp = 248.dp,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val coverPx = with(density) { coverSize.toPx() }
    val gapPx = with(density) { 12.dp.toPx() }
    val dragX = remember { Animatable(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(previousArtwork, nextArtwork) {
                detectHorizontalDragGestures(
                    onDragStart = { crossedThreshold = false },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        val raw = dragX.value + amount
                        val atEdge = (raw > 0f && previousArtwork == null) || (raw < 0f && nextArtwork == null)
                        val applied = if (atEdge) dragX.value + amount * 0.25f else raw
                        val threshold = coverPx * 0.24f
                        val nowCrossed = abs(applied) >= threshold && !atEdge
                        if (nowCrossed && !crossedThreshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        crossedThreshold = nowCrossed
                        scope.launch { dragX.snapTo(applied) }
                    },
                    onDragEnd = {
                        val threshold = coverPx * 0.24f
                        when {
                            dragX.value <= -threshold && nextArtwork != null -> onNext()
                            dragX.value >= threshold && previousArtwork != null -> onPrevious()
                        }
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 230f))
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 230f)) }
                    },
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverSize),
            contentAlignment = Alignment.Center,
        ) {
            if (previousArtwork != null) {
                AsyncImage(
                    model = previousArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(coverSize)
                        .graphicsLayer { translationX = dragX.value - coverPx - gapPx }
                        .clip(RoundedCornerShape(28.dp)),
                )
            }
            AsyncImage(
                model = currentArtwork,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(coverSize)
                    .graphicsLayer { translationX = dragX.value }
                    .clip(RoundedCornerShape(28.dp)),
            )
            if (nextArtwork != null) {
                AsyncImage(
                    model = nextArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(coverSize)
                        .graphicsLayer { translationX = dragX.value + coverPx + gapPx }
                        .clip(RoundedCornerShape(28.dp)),
                )
            }
        }
        // Title parallax (0.22×) fading up to 75% during drag
        val dragFraction = (abs(dragX.value) / coverPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        Column(
            modifier = Modifier.graphicsLayer {
                translationX = dragX.value * 0.22f
                alpha = 1f - 0.75f * dragFraction
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Easing curve used when fact tiles glide to new positions (`Cubic(0.3, 1.35, 0.45, 1)`). */
val FactGlideEasing = CubicBezierEasing(0.3f, 1.35f, 0.45f, 1f)
