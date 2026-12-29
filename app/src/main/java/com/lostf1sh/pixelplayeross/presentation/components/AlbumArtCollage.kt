package com.lostf1sh.pixelplayeross.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.center
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import coil.request.ImageRequest
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.preferences.CollagePattern
import com.lostf1sh.pixelplayeross.presentation.splash.LocalOpeningLanding
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Stable
data class Config(val size: Dp, val width: Dp, val height: Dp, val align: Alignment, val rot: Float, val shape: Shape, val offsetX: Dp, val offsetY: Dp)

/**
 * Displays up to 6 covers in a collage layout with simplified, rounded shapes.
 * The shapes are split into two groups (top and bottom) to avoid overlap.
 * Includes a central pill, circle, squircle, and star, with adjusted arrangement.
 * Tweaks sizes, rotations, and positions to create a dynamic look.
 * Uses BoxWithConstraints to adapt the dimensions to the container.
 */
@Composable
fun AlbumArtCollage(
    songs: ImmutableList<Song>,
    modifier: Modifier = Modifier,
    height: Dp = 400.dp,
    padding: Dp = 0.dp,
    pattern: CollagePattern = CollagePattern.default,
    onSongLongClick: ((Song) -> Unit)? = null,
    onSongClick: (Song) -> Unit,
) {
    val context = LocalContext.current
    val moreOptionsLabel = stringResource(R.string.presentation_batch_b_more_options)
    val songsToShow = remember(songs) {
        (songs.take(6) + List(6 - songs.size.coerceAtMost(6)) { null }).toImmutableList()
    }

    val requests = remember(songsToShow) {
        songsToShow.map { song ->
            song?.albumArtUriString?.let {
                ImageRequest.Builder(context)
                    .data(it)
                    .dispatcher(Dispatchers.IO)
                    .crossfade(true)
                    .error(R.drawable.ic_music_placeholder)
                    .build()
            }
        }.toImmutableList()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .padding(padding)
    ) {
        val boxMaxHeight = maxHeight
        val shapeConfigs by produceState<List<Config>>(initialValue = emptyList(), songsToShow, boxMaxHeight, pattern) {
            value = withContext(Dispatchers.Default) {
                val min = minOf(300.dp, height)
                buildCollageConfigs(pattern, min, boxMaxHeight)
            }
        }

        if (shapeConfigs.isNotEmpty()) {
            val (topConfigs, bottomConfigs) = shapeConfigs.take(3) to shapeConfigs.drop(3)

            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(boxMaxHeight * 0.6f)) {
                    topConfigs.forEachIndexed { idx, cfg ->
                        songsToShow.getOrNull(idx)?.let { song ->
                            SmartImage(
                                model = requests[idx],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(cfg.width, cfg.height)
                                    .align(cfg.align)
                                    .offset(cfg.offsetX, cfg.offsetY)
                                    .openingSlot(idx, cfg, song.albumArtUriString)
                                    .graphicsLayer { rotationZ = cfg.rot }
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onLongClickLabel = moreOptionsLabel,
                                        onLongClick = onSongLongClick?.let { { it(song) } },
                                        onClick = { onSongClick(song) }
                                    )
                                    .background(shape = cfg.shape, color = MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clip(cfg.shape)
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(boxMaxHeight * 0.4f)) {
                    bottomConfigs.forEachIndexed { j, cfg ->
                        songsToShow.getOrNull(j + 3)?.let { song ->
                            SmartImage(
                                model = requests[j + 3],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(cfg.width, cfg.height)
                                    .align(cfg.align)
                                    .offset(cfg.offsetX, cfg.offsetY)
                                    .openingSlot(j + 3, cfg, song.albumArtUriString)
                                    .graphicsLayer { rotationZ = cfg.rot }
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onLongClickLabel = moreOptionsLabel,
                                        onLongClick = onSongLongClick?.let { { it(song) } },
                                        onClick = { onSongClick(song) }
                                    )
                                    .clip(cfg.shape)
                            )
                        }
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.rounded_music_note_24),
                    contentDescription = null,
                    modifier = Modifier.size(100.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}

/**
 * Tells the opening where this cover rests, and leaves its place empty until the opening has
 * landed it there. The landing itself is drawn from here, so the cover passes behind everything
 * that stands in front of the collage.
 */
@Composable
private fun Modifier.openingSlot(index: Int, config: Config, artwork: String?): Modifier {
    val landing = LocalOpeningLanding.current ?: return this
    val density = LocalDensity.current
    return this
        .onGloballyPositioned { coordinates ->
            val size = coordinates.size.toSize()
            landing.report(
                index = index,
                center = coordinates.localToRoot(size.center),
                size = size,
                rotation = config.rot,
                shape = config.shape,
                artwork = artwork,
                density = density,
            )
        }
        .drawWithContent {
            drawContent()
            val flight = landing.flight ?: return@drawWithContent
            val slot = landing.slots[index] ?: return@drawWithContent
            // From the opening's space to this cover's.
            translate(size.width / 2f - slot.center.x, size.height / 2f - slot.center.y) {
                with(flight) { drawCover(index, slot) }
            }
        }
        .graphicsLayer { alpha = if (landing.holdsCovers) 0f else 1f }
}
