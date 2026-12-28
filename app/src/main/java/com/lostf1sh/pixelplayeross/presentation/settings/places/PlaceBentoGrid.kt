package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lostf1sh.pixelplayeross.presentation.motion.clamped
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.mix
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.motion.stageOutline
import kotlin.math.hypot
import kotlin.math.min

/** Exact phone bento geometry from Mornye's `PlaceGrid` & `PlaceTilePainter`. */
object PlaceGridMetrics {
    val Gap: Dp = 8.dp
    val Margin: Dp = 16.dp
    val Corner: Dp = 28.dp
    val OpenCorner: Dp = 30.dp
    val AppearanceHeight: Dp = 182.dp
    val LeadHeight: Dp = 126.dp
    val RegularHeight: Dp = 166.dp
    val DayNightButtonRadius: Dp = 29.dp
    val DayNightBiteRadius: Dp = 37.dp
    const val WORDS_SHARE = 0.46f
    const val MAX_TEXT_SCALE = 1.35f
    const val RADIAL_PUSH_DP = 46f

    fun buttonScale(open: Float): Float = (1f - open * 2.2f).coerceIn(0f, 1f)
}

/**
 * Shared live [PlaceMotion] ticker running the 3-state power-conscious clock:
 * Settling (display rate) -> Drifting (12 s window) -> Resting (stopped).
 */
@Composable
fun rememberPlaceMotion(): PlaceMotion {
    val reduced = rememberReducedMotion()
    val motion = remember(reduced) { PlaceMotion(still = reduced) }
    LaunchedEffect(motion, reduced) {
        if (reduced) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = nowNanos
            if (motion.isSettling || motion.isDrifting) {
                motion.step(dt)
            }
        }
    }
    return motion
}

/**
 * Phone-only illustrated bento grid for Settings. Each logical group begins with a wide
 * full-row tile (`leads = true`), followed by regular tiles in pairs.
 */
@Composable
fun PlaceBentoGrid(
    motion: PlaceMotion,
    pictureState: PictureState,
    openProgress: Float,
    openingPlace: SettingsPlace?,
    onOpenPlace: (SettingsPlace, Rect?) -> Unit,
    onToggleDayNight: () -> Unit,
    modifier: Modifier = Modifier,
    places: List<SettingsPlace> = SettingsPlace.entries,
) {
    val density = LocalDensity.current
    val textScale = density.fontScale.coerceAtMost(PlaceGridMetrics.MAX_TEXT_SCALE)
    val labelRoom = (18f + 42f * textScale).dp
    val reduced = rememberReducedMotion()
    val tileBounds = remember { mutableStateMapOf<SettingsPlace, Rect>() }

    // Staggered cold entrance (1000 ms, rising 34 dp).
    val entrance = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (!reduced) {
            entrance.animateTo(1f, tween(durationMillis = 1000, easing = FastOutSlowInEasing))
        }
    }

    // Group into phone rows: lead takes a full row, regular tiles pair 2-up.
    val rows = remember(places) {
        val grouped = ArrayList<List<SettingsPlace>>()
        for (place in places) {
            val current = grouped.lastOrNull()
            if (current == null || place.leads || current.first().leads || current.size >= 2) {
                grouped.add(listOf(place))
            } else {
                grouped[grouped.lastIndex] = current + place
            }
        }
        grouped
    }

    val openingCenter = openingPlace?.let { tileBounds[it]?.center }
    val pushPx = with(density) { PlaceGridMetrics.RADIAL_PUSH_DP.dp.toPx() }
    val risePx = with(density) { 34.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PlaceGridMetrics.Margin),
        verticalArrangement = Arrangement.spacedBy(PlaceGridMetrics.Gap),
    ) {
        var flatIndex = 0
        rows.forEach { row ->
            val first = row.first()
            val baseHeight = when {
                first == SettingsPlace.Appearance -> PlaceGridMetrics.AppearanceHeight
                first.leads -> PlaceGridMetrics.LeadHeight
                else -> PlaceGridMetrics.RegularHeight
            }
            val rowHeight = baseHeight + labelRoom
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PlaceGridMetrics.Gap),
            ) {
                row.forEach { place ->
                    val idx = flatIndex++
                    val startT = (minOf(idx, 10) * 0.045f)
                    val enterT = easeOutCubic(segment(entrance.value, startT, startT + 0.5f))
                    val myCenter = tileBounds[place]?.center
                    val pushVec = if (openingPlace != null && openingPlace != place && openingCenter != null && myCenter != null) {
                        val delta = myCenter - openingCenter
                        val len = hypot(delta.x, delta.y).coerceAtLeast(1f)
                        Offset(delta.x / len, delta.y / len) * (pushPx * openProgress)
                    } else {
                        Offset.Zero
                    }
                    val tileAlpha = when {
                        openingPlace == null -> enterT
                        openingPlace == place -> 1f
                        else -> enterT * (1f - openProgress * 1.7f).coerceIn(0f, 1f)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(rowHeight)
                            .onGloballyPositioned { coords ->
                                tileBounds[place] = coords.boundsInWindow()
                            }
                            .graphicsLayer {
                                translationX = pushVec.x
                                translationY = (1f - enterT) * risePx + pushVec.y
                                alpha = tileAlpha
                            },
                    ) {
                        PlaceBentoTile(
                            motion = motion,
                            pictureState = pictureState,
                            place = place,
                            broad = place.leads,
                            labelRoom = labelRoom,
                            open = if (openingPlace == place) openProgress else 0f,
                            onClick = { onOpenPlace(place, tileBounds[place]) },
                            onToggleDayNight = if (place == SettingsPlace.Appearance) onToggleDayNight else null,
                        )
                    }
                }
                if (!first.leads && row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun PlaceBentoTile(
    motion: PlaceMotion,
    pictureState: PictureState,
    place: SettingsPlace,
    broad: Boolean,
    labelRoom: Dp,
    open: Float,
    onClick: () -> Unit,
    onToggleDayNight: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = placeTileColors(scheme, place, open)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val cornerPx = with(density) { mix(PlaceGridMetrics.Corner.toPx(), PlaceGridMetrics.OpenCorner.toPx(), open) }
    val labelRoomPx = with(density) { labelRoom.toPx() }
    val btnRadiusPx = with(density) { PlaceGridMetrics.DayNightButtonRadius.toPx() }
    val biteRadiusPx = with(density) { PlaceGridMetrics.DayNightBiteRadius.toPx() }
    val notchScale = if (place == SettingsPlace.Appearance) PlaceGridMetrics.buttonScale(open) else 0f
    val part = place.parts.first()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onClick),
    ) {
        // Read frameTick inside DrawScope only, so animation ticks invalidate Draw instead of recomposing tiles.
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frame = motion.frameTick
            val rect = Rect(Offset.Zero, size)
            val outlinePath = Path()
            if (notchScale > 0.02f) {
                val inset = btnRadiusPx * notchScale
                val biteCenter = if (isRtl) Offset(inset, size.height - inset) else Offset(size.width - inset, size.height - inset)
                stageOutline(rect, cornerPx, biteCenter, biteRadiusPx * notchScale, outlinePath)
            } else {
                val r = min(cornerPx, size.minDimension * 0.5f)
                outlinePath.addRoundRect(RoundRect(rect, CornerRadius(r, r)))
            }
            drawPath(outlinePath, colors.ground)

            clipPath(outlinePath) {
                val free = place == SettingsPlace.Appearance
                val wordsW = if (broad && !free) size.width * PlaceGridMetrics.WORDS_SHARE * (1f - open) else 0f
                val room = Rect(
                    left = if (isRtl) 0f else wordsW,
                    top = 0f,
                    right = size.width - if (isRtl) wordsW else 0f,
                    bottom = size.height - if (broad) 0f else labelRoomPx * (1f - open),
                )
                val kit = PictureCanvas(motion, scheme, pictureState, colors.onGround, isRtl)
                clipRect(room.left, room.top, room.right, room.bottom) {
                    PlaceIllustrationsB.paintPart(this, part, kit, room, open)
                }

                // Soft edge dissolution toward the label zone for oversized illustrations
                if (open < 0.98f && part in EdgeDissolveParts) {
                    val solid = colors.ground.copy(alpha = 1f - open)
                    if (!broad) {
                        val edgeY = room.bottom + 2f
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(colors.ground.copy(alpha = 0f), solid),
                                startY = edgeY - 26.dp.toPx(),
                                endY = edgeY,
                            ),
                            topLeft = Offset(0f, edgeY - 26.dp.toPx()),
                            size = Size(size.width, 26.dp.toPx()),
                        )
                    } else if (isRtl) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(colors.ground.copy(alpha = 0f), solid),
                                startX = room.right - 60.dp.toPx(),
                                endX = room.right + 2f,
                            ),
                            topLeft = Offset(room.right - 60.dp.toPx(), 0f),
                            size = Size(60.dp.toPx(), size.height),
                        )
                    } else {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(solid, colors.ground.copy(alpha = 0f)),
                                startX = room.left - 2f,
                                endX = room.left + 60.dp.toPx(),
                            ),
                            topLeft = Offset(room.left - 2f, 0f),
                            size = Size(60.dp.toPx(), size.height),
                        )
                    }
                }
            }
            motion.notePainted()
        }

        // Tile title + subtitle
        val labelAlpha = (1f - open * 4.5f).coerceIn(0f, 1f)
        if (labelAlpha > 0.01f) {
            val maxTextW = when {
                place == SettingsPlace.Appearance -> {
                    val wPx = with(density) { maxWidth.toPx() }
                    val hPx = with(density) { maxHeight.toPx() }
                    with(density) { (SmallApp.beforeWidth(wPx, hPx) - 28.dp.toPx()).coerceAtLeast(48f).toDp() }
                }
                broad -> maxWidth * 0.53f - 18.dp
                else -> maxWidth - 32.dp
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, end = 14.dp, bottom = 13.dp)
                    .width(maxTextW)
                    .graphicsLayer { alpha = labelAlpha },
            ) {
                Text(
                    text = place.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = if (broad) 22.sp else 18.5.sp,
                        lineHeight = if (broad) 26.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.onGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = place.subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.quiet,
                    maxLines = if (broad) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Concave corner Day/Night toggle nested inside the Appearance tile notch
        if (place == SettingsPlace.Appearance && onToggleDayNight != null && notchScale > 0.02f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(54.dp)
                    .padding(end = 2.dp, bottom = 2.dp)
                    .graphicsLayer {
                        scaleX = notchScale
                        scaleY = notchScale
                        alpha = notchScale
                    }
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleDayNight,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (pictureState.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Toggle theme",
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
