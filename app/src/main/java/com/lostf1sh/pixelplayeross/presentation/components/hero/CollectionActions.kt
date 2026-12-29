package com.lostf1sh.pixelplayeross.presentation.components.hero

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.ui.theme.RoundedSans
import com.lostf1sh.pixelplayeross.utils.formatSongCount

/** Likes every song of the collection, or takes them all back once all of them are liked. */
@Composable
fun FavoriteAllPill(songs: List<Song>, favoriteIds: Set<String>, playerViewModel: PlayerViewModel) {
    val allLiked = songs.isNotEmpty() && songs.all { it.id in favoriteIds }
    HeroPill(
        icon = if (allLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        contentDescription = stringResource(if (allLiked) R.string.cd_remove_from_favorites else R.string.cd_add_to_favorites),
        selected = allLiked,
        enabled = songs.isNotEmpty(),
        onClick = {
            val changing = if (allLiked) songs else songs.filterNot { it.id in favoriteIds }
            changing.distinctBy { it.id }.forEach { playerViewModel.toggleFavoriteSpecificSong(it) }
        },
    )
}

/** The queue actions every collection offers from its "…" menu. */
@Composable
fun collectionQueueItems(songs: List<Song>, playerViewModel: PlayerViewModel): List<HeroMenuItem> = listOf(
    HeroMenuItem(stringResource(R.string.detail_hero_play_next), Icons.Rounded.SkipNext) {
        if (songs.isNotEmpty()) playerViewModel.addSelectedAsNext(songs)
    },
    HeroMenuItem(stringResource(R.string.detail_hero_add_to_queue), Icons.AutoMirrored.Rounded.QueueMusic) {
        if (songs.isNotEmpty()) playerViewModel.addSelectedToQueue(songs)
    },
)

/** The song count and length above the songs, with Shuffle at the end. */
@Composable
fun CollectionSummaryRow(
    songCount: Int,
    durationMs: Long,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = songCount > 0,
    extra: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 10.dp),
    ) {
        DetailSongsSummary(songCount = songCount, durationMs = durationMs, modifier = Modifier.weight(1f))
        extra()
        FilledTonalButton(onClick = onShuffle, enabled = enabled) {
            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.detail_hero_shuffle), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * "12 songs · 48 min" line introducing the track list. It sits above the first song so the
 * size of the collection is visible without scrolling to the end.
 */
@Composable
private fun DetailSongsSummary(
    songCount: Int,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val totalMinutes = (durationMs / 60_000L).toInt()
    val duration = when {
        durationMs <= 0L -> null
        totalMinutes >= 60 -> stringResource(R.string.detail_hero_duration_hours, totalMinutes / 60, totalMinutes % 60)
        else -> stringResource(R.string.detail_hero_duration_minutes, totalMinutes.coerceAtLeast(1))
    }
    Text(
        text = listOfNotNull(formatSongCount(songCount), duration).joinToString(" · "),
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = RoundedSans),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.song_info_share_chooser_title)))
}
