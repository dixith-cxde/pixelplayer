package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.motion.easeOutCubic
import com.lostf1sh.pixelplayeross.presentation.motion.rememberReducedMotion
import com.lostf1sh.pixelplayeross.presentation.motion.segment
import com.lostf1sh.pixelplayeross.presentation.splash.SplashGlyph
import com.lostf1sh.pixelplayeross.presentation.splash.rememberSplashGlyph
import kotlinx.coroutines.delay

private object PlaceGridMetrics {
    val Gap = 8.dp
    val Margin = 16.dp
    val Corner = 28.dp
    val AppearanceHeight = 182.dp
    val LeadHeight = 126.dp
    val RegularHeight = 158.dp
    val DayNightRadius = 29.dp
    const val WORDS_SHARE = 0.46f
    const val MAX_TEXT_SCALE = 1.35f
}

private val TileShape = RoundedCornerShape(PlaceGridMetrics.Corner)
private val AppearanceTileShape = NotchedTileShape(
    corner = PlaceGridMetrics.Corner,
    buttonRadius = PlaceGridMetrics.DayNightRadius,
    gap = 8.dp,
    lip = 18.dp,
)

/**
 * The shared clock of the tile pictures. It runs while something is settling, drifts on for a few
 * seconds after the page was last touched ([PlaceMotion.wake]), then stops asking for frames.
 */
@Composable
fun rememberPlaceMotion(): PlaceMotion {
    val reduced = rememberReducedMotion()
    val motion = remember(reduced) { PlaceMotion(still = reduced) }
    LaunchedEffect(motion, reduced) {
        if (reduced) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            if (motion.isSettling || motion.isDrifting) {
                val now = withFrameNanos { it }
                motion.step(((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f))
                last = now
            } else {
                delay(200)
                last = withFrameNanos { it }
            }
        }
    }
    return motion
}

/** The illustrated Settings page: one tile per settings page, each opening it directly. */
@Composable
fun PlaceBentoGrid(
    motion: PlaceMotion,
    pictureState: PictureState,
    onOpenPlace: (SettingsPlace) -> Unit,
    onToggleDayNight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textScale = LocalDensity.current.fontScale.coerceAtMost(PlaceGridMetrics.MAX_TEXT_SCALE)
    val labelRoom = (18f + 42f * textScale).dp
    val reduced = rememberReducedMotion()
    val glyph = rememberSplashGlyph()

    val entrance = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (!reduced) entrance.animateTo(1f, tween(durationMillis = 1000, easing = FastOutSlowInEasing))
    }

    // A leading tile takes the whole row; the others pair up.
    val rows = remember {
        buildList<List<SettingsPlace>> {
            for (place in SettingsPlace.entries) {
                val current = lastOrNull()
                if (current == null || place.leads || current.first().leads || current.size == 2) {
                    add(listOf(place))
                } else {
                    set(lastIndex, current + place)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PlaceGridMetrics.Margin),
        verticalArrangement = Arrangement.spacedBy(PlaceGridMetrics.Gap),
    ) {
        rows.forEach { row ->
            val height = labelRoom + when {
                row.first() == SettingsPlace.Appearance -> PlaceGridMetrics.AppearanceHeight
                row.first().leads -> PlaceGridMetrics.LeadHeight
                else -> PlaceGridMetrics.RegularHeight
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PlaceGridMetrics.Gap),
            ) {
                row.forEach { place ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .graphicsLayer {
                                val start = minOf(place.ordinal, 10) * 0.045f
                                val shown = easeOutCubic(segment(entrance.value, start, start + 0.5f))
                                translationY = (1f - shown) * 34.dp.toPx()
                                alpha = shown
                            },
                    ) {
                        PlaceTile(
                            motion = motion,
                            pictureState = pictureState,
                            glyph = glyph,
                            place = place,
                            labelRoom = labelRoom,
                            onClick = { onOpenPlace(place) },
                        )
                        if (place == SettingsPlace.Appearance) {
                            DayNightButton(
                                isDark = pictureState.isDark,
                                onClick = onToggleDayNight,
                                modifier = Modifier.align(Alignment.BottomEnd),
                            )
                        }
                    }
                }
                if (row.size == 1 && !row.first().leads) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PlaceTile(
    motion: PlaceMotion,
    pictureState: PictureState,
    glyph: SplashGlyph,
    place: SettingsPlace,
    labelRoom: Dp,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = placeTileColors(scheme, place.tone)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val broad = place.leads
    val free = place == SettingsPlace.Appearance
    val shape: Shape = if (free) AppearanceTileShape else TileShape

    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "settingsTilePress",
    )
    val ground by animateColorAsState(colors.ground, label = "settingsTileGround")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // The Appearance tile holds still so it never drifts off the button in its corner.
                if (!free) {
                    scaleX = press
                    scaleY = press
                }
            }
            .clip(shape)
            .background(ground)
            .clickable(
                interactionSource = interactions,
                indication = ripple(color = colors.onGround),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read here only, so a tick redraws the picture without recomposing the tile.
            motion.frameTick
            // The pictures are drawn in dp: one unit is one dp on every screen.
            scale(density, density, pivot = Offset.Zero) {
                val width = size.width / density
                val height = size.height / density
                val words = if (broad && !free) width * PlaceGridMetrics.WORDS_SHARE else 0f
                val room = Rect(
                    left = if (isRtl) 0f else words,
                    top = 0f,
                    right = width - if (isRtl) words else 0f,
                    bottom = height - if (broad) 0f else labelRoom.value,
                )
                val kit = PictureCanvas(motion, scheme, pictureState, colors.onGround, isRtl)
                clipRect(room.left, room.top, room.right, room.bottom) {
                    PlaceIllustrationsB.paint(this, place, kit, room, glyph)
                    if (place == SettingsPlace.Library || place == SettingsPlace.Lyrics) {
                        fadeFoot(room, colors)
                    }
                }
            }
            motion.notePainted()
        }

        val wordsWidth = when {
            free -> (SmallApp.beforeWidth(maxWidth.value, maxHeight.value) - 28f).coerceAtLeast(48f).dp
            broad -> maxWidth * 0.5f - 18.dp
            else -> maxWidth - 32.dp
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, bottom = 14.dp)
                .width(wordsWidth),
        ) {
            val title = if (broad) 22.sp else 18.sp
            Text(
                text = stringResource(place.title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = title, stepSize = 0.5.sp),
                color = colors.onGround,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(place.subtitle),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.quiet,
                maxLines = if (broad) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Lets a picture that runs past its room melt into the tile above the words. */
private fun DrawScope.fadeFoot(room: Rect, colors: PlaceTileColors) {
    val fade = 28f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(colors.ground.copy(alpha = 0f), colors.ground),
            startY = room.bottom - fade,
            endY = room.bottom,
        ),
        topLeft = Offset(room.left, room.bottom - fade),
        size = Size(room.width, fade),
    )
}

/** Sits exactly in the bite of [AppearanceTileShape]: same radius, flush with the tile's corner. */
@Composable
private fun DayNightButton(isDark: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val turn by animateFloatAsState(
        targetValue = if (isDark) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 260f),
        label = "dayNightTurn",
    )
    Box(
        modifier = modifier
            .size(PlaceGridMetrics.DayNightRadius * 2)
            .clip(CircleShape)
            .background(scheme.primary)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides scheme.onPrimary) {
            Icon(
                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(R.string.settings_toggle_day_night),
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { rotationZ = if (isDark) turn - 180f else turn },
            )
        }
    }
}
