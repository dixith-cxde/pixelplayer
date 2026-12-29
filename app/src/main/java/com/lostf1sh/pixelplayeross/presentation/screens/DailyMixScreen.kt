package com.lostf1sh.pixelplayeross.presentation.screens


import com.lostf1sh.pixelplayeross.presentation.components.rememberSwipeToQueue
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafely

import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionHeroPage
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionSummaryRow
import com.lostf1sh.pixelplayeross.presentation.components.hero.FavoriteAllPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroGlassButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroMenuButton
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.collectionQueueItems
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import coil.size.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.lostf1sh.pixelplayeross.utils.traceSection
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.SmartImage
import com.lostf1sh.pixelplayeross.presentation.components.SongInfoBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.resolveNavBarOccupiedHeight
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowSizeClass
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.viewmodel.MainViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.SmartMixTarget
import com.lostf1sh.pixelplayeross.presentation.viewmodel.SmartMixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.lostf1sh.pixelplayeross.presentation.components.subcomps.EnhancedSongListItem
import com.lostf1sh.pixelplayeross.presentation.utils.getSegmentedItemShape
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.persistentListOf

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyMixScreen(
    mainViewModel: MainViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel,
    navController: NavController,
    smartMixViewModel: SmartMixViewModel = hiltViewModel(),
) = traceSection("DailyMixScreen.Composition") {
    val dailyMixTitle = stringResource(R.string.presentation_batch_b_daily_mix_title)
    val dailyMixSongs: ImmutableList<Song> by playerViewModel.dailyMixSongs.collectAsStateWithLifecycle()
    val currentSongId by remember { playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by remember { playerViewModel.stablePlayerState.map { it.isPlaying }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = false)
    val isShuffleEnabled by remember { playerViewModel.stablePlayerState.map { it.isShuffleEnabled }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = false)
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useNavigationRail = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()

    val lazyListState = rememberLazyListState()

    var showSongInfoSheet by remember { mutableStateOf(false) }

    if (showSongInfoSheet && selectedSongForInfo != null) {
        val song = selectedSongForInfo!!
        val removeFromListTrigger = remember(dailyMixSongs) {
            {
                playerViewModel.removeFromDailyMix(song.id)
            }
        }
        SongInfoBottomSheet(
            song = song,
            isFavorite = favoriteSongIds.contains(song.id),
            onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(song) },
            onDismiss = { showSongInfoSheet = false },
            onPlaySong = {
                playerViewModel.showAndPlaySong(song, dailyMixSongs, dailyMixTitle, isVoluntaryPlay = false)
                showSongInfoSheet = false
            },
            onAddToQueue = {
                playerViewModel.addSongToQueue(song)
                showSongInfoSheet = false
            },
            onAddNextToQueue = {
                playerViewModel.addSongNextToQueue(song)
                showSongInfoSheet = false
            },
            onAddToPlayList = {
                showPlaylistBottomSheet = true;
            },
            onDeleteFromDevice = playerViewModel::deleteFromDevice,
            onNavigateToAlbum = {
                navController.navigateSafely(Screen.AlbumDetail.createRoute(song.albumId))
                showSongInfoSheet = false
            },
            onNavigateToArtist = {
                navController.navigateSafely(Screen.ArtistDetail.createRoute(song.artistId))
                showSongInfoSheet = false
            },
            onNavigateToArtistById = { artistId ->
                navController.navigateSafely(Screen.ArtistDetail.createRoute(artistId))
                showSongInfoSheet = false
            },
            onNavigateToGenre = {
                song.genre?.let {
                    navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                }
                showSongInfoSheet = false
            },
            onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate, customMetadataChanges ->
                playerViewModel.editSongMetadata(
                    song,
                    newTitle,
                    newArtist,
                    newAlbum,
                    newAlbumArtist,
                    newComposer,
                    newGenre,
                    newLyrics,
                    newTrackNumber,
                    newDiscNumber,
                    replayGainTrackGainDb,
                    replayGainAlbumGainDb,
                    coverArtUpdate,
                    customMetadataChanges
                )
            },
            removeFromListTrigger = removeFromListTrigger
        )

        if (showPlaylistBottomSheet) {
            val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()

            PlaylistBottomSheet(
                playlistUiState = playlistUiState,
                songs = persistentListOf(song),
                onDismiss = { showPlaylistBottomSheet = false },
                bottomBarHeight = bottomBarHeightDp,
                playerViewModel = playerViewModel,
            )
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        if (dailyMixSongs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator()
                HeroGlassButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.auth_cd_back),
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 6.dp)
                )
            }
        } else {
            val songIds = remember(dailyMixSongs) { dailyMixSongs.mapTo(HashSet()) { it.id } }
            val isCurrentMix = currentSongId in songIds
            CollectionHeroPage(
                title = dailyMixTitle,
                supporting = null,
                meta = null,
                art = { DailyMixHeroArt(dailyMixSongs) },
                playing = isCurrentMix && isPlaying,
                canPlay = true,
                onPlay = {
                    if (isCurrentMix) {
                        playerViewModel.playPause()
                    } else {
                        playerViewModel.playSongs(dailyMixSongs, dailyMixSongs.first(), dailyMixTitle)
                        if (isShuffleEnabled) playerViewModel.toggleShuffle()
                    }
                },
                onBack = { navController.popBackStack() },
                listState = lazyListState,
                bottomPadding = PaddingValues(bottom = MiniPlayerHeight + systemNavBarInset + 16.dp),
                topActions = { HeroMenuButton(collectionQueueItems(dailyMixSongs, playerViewModel)) },
                pills = {
                    HeroPill(
                        icon = ImageVector.vectorResource(R.drawable.ic_smart_mix),
                        contentDescription = stringResource(R.string.mix_tune_today),
                        onClick = { smartMixViewModel.open(SmartMixTarget.DailyMix) }
                    )
                    FavoriteAllPill(dailyMixSongs, favoriteSongIds, playerViewModel)
                }
            ) {
                item(key = "daily_mix_summary") {
                    CollectionSummaryRow(
                        songCount = dailyMixSongs.size,
                        durationMs = remember(dailyMixSongs) { dailyMixSongs.sumOf { it.duration } },
                        onShuffle = {
                            playerViewModel.playSongsShuffled(
                                songsToPlay = dailyMixSongs,
                                queueName = dailyMixTitle,
                                startAtZero = true,
                            )
                        }
                    )
                }

                itemsIndexed(
                    items = dailyMixSongs,
                    key = { _, song -> song.id },
                    contentType = { _, _ -> "song" }
                ) { index, song ->
                    EnhancedSongListItem(
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                        song = song,
                        customShape = getSegmentedItemShape(index, dailyMixSongs.size),
                        isCurrentSong = currentSongId == song.id,
                        isPlaying = currentSongId == song.id && isPlaying,
                        onClick = { playerViewModel.showAndPlaySong(song, dailyMixSongs, dailyMixTitle, isVoluntaryPlay = false) },
                        onSwipeToQueue = swipeToQueue?.let { { it(song) } },
                        onMoreOptionsClick = {
                            playerViewModel.selectSongForInfo(song)
                            showSongInfoSheet = true
                        }
                    )
                }
            }
        }
    }
}

/** Four of the mix's covers side by side, or a single one when it has fewer. */
@Composable
private fun DailyMixHeroArt(songs: ImmutableList<Song>) {
    val covers = remember(songs) {
        val all = songs.mapNotNull { it.albumArtUriString }.distinct()
        if (all.size >= 4) all.take(4) else all.take(1)
    }
    val rows = covers.chunked(2).ifEmpty { listOf(listOf<String?>(null)) }
    Column(Modifier.fillMaxSize()) {
        rows.forEach { row ->
            Row(Modifier.weight(1f)) {
                row.forEach { cover ->
                    SmartImage(
                        model = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = Size(720, 720),
                        trimBars = true,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}
