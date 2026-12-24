package com.lostf1sh.pixelplayeross.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel

/** Everything marked "Not interested", each with a button to recommend it again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenMusicSheet(playerViewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val hidden by playerViewModel.hiddenMusic.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Text(stringResource(R.string.not_interested), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(if (hidden.isEmpty) R.string.not_interested_empty else R.string.not_interested_sheet_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
            }
            items(hidden.artists, key = { "artist_$it" }) { artist ->
                HiddenRow(artist, stringResource(R.string.not_interested_artist)) { playerViewModel.recommendArtistAgain(artist) }
            }
            items(hidden.songs, key = { "song_${it.key}" }) { song ->
                HiddenRow(song.title, song.artist) { playerViewModel.recommendSongAgain(song.key) }
            }
        }
    }
}

@Composable
private fun HiddenRow(title: String, subtitle: String, onShow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onShow) { Text(stringResource(R.string.not_interested_remove)) }
    }
}
