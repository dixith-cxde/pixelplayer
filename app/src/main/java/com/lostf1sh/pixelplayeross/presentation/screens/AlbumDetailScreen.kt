@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.lostf1sh.pixelplayeross.presentation.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import androidx.window.core.layout.WindowSizeClass
import coil.compose.AsyncImagePainter
import coil.size.Size
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.offline.CloudOfflineRepository
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.SmartImage
import com.lostf1sh.pixelplayeross.presentation.components.SongInfoBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionHeroPage
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionSummaryRow
import com.lostf1sh.pixelplayeross.presentation.components.hero.FavoriteAllPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroGlassButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroMenuButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroMenuItem
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.collectionQueueItems
import com.lostf1sh.pixelplayeross.presentation.components.hero.shareText
import com.lostf1sh.pixelplayeross.presentation.components.rememberSwipeToQueue
import com.lostf1sh.pixelplayeross.presentation.components.resolveNavBarOccupiedHeight
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafelyReplacing
import com.lostf1sh.pixelplayeross.presentation.utils.getSegmentedItemShape
import com.lostf1sh.pixelplayeross.presentation.viewmodel.AlbumDetailViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel
import com.lostf1sh.pixelplayeross.ui.theme.LocalPixelPlayerDarkTheme
import com.lostf1sh.pixelplayeross.utils.GenreParser
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val isMiniPlayerVisible by remember {
        derivedStateOf { stablePlayerState.currentSong != null }
    }
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val completedOfflineUris by viewModel.completedOfflineUris.collectAsStateWithLifecycle()
    val allArtists by playerViewModel.artistsFlow.collectAsStateWithLifecycle()
    var showAlbumPlaylistSheet by remember { mutableStateOf(false) }

    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useNavigationRail = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    val isDarkTheme = LocalPixelPlayerDarkTheme.current
    val baseColorScheme = MaterialTheme.colorScheme
    val albumArtUri = uiState.album?.albumArtUriString?.takeIf { it.isNotBlank() }
    val albumColorSchemeFlow = remember(albumArtUri) {
        albumArtUri?.let { playerViewModel.themeStateHolder.getAlbumColorSchemeFlow(it, eager = false) }
    }
    val albumColorSchemePair = albumColorSchemeFlow?.collectAsStateWithLifecycle()?.value
    val albumColorScheme = remember(albumColorSchemePair, isDarkTheme, baseColorScheme) {
        albumColorSchemePair?.let { pair -> if (isDarkTheme) pair.dark else pair.light }
            ?: baseColorScheme
    }
    var headerArtworkLoaded by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    var themeRequestIssued by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    LaunchedEffect(albumArtUri, headerArtworkLoaded, themeRequestIssued) {
        if (!themeRequestIssued && headerArtworkLoaded && albumArtUri != null) {
            themeRequestIssued = true
            playerViewModel.themeStateHolder.ensureAlbumColorScheme(albumArtUri)
        }
    }
    val context = LocalContext.current
    val screenWidthPx = LocalWindowInfo.current.containerSize.width
    val coverSize = remember(screenWidthPx) { Size(screenWidthPx, screenWidthPx) }

    MaterialTheme(
        colorScheme = albumColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {

        val fabBottomPadding by animateDpAsState(
            targetValue = if (isMiniPlayerVisible) MiniPlayerHeight + 16.dp else 16.dp,
            label = "fabPadding"
        )

        when {
            uiState.isLoading && uiState.album == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }

            uiState.error != null && uiState.album == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = uiState.error!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        FilledTonalButton(onClick = { viewModel.retry() }) {
                            Text(stringResource(R.string.library_retry))
                        }
                    }
                }
            }

            uiState.album != null -> {
                val album = uiState.album!!
                val songs = uiState.songs
                val immutableSongs = remember(songs) { songs.toImmutableList() }
                val cloudSongs = remember(songs) {
                    CloudOfflineRepository.downloadCandidates(songs)
                }
                val allCloudSongsDownloaded = remember(cloudSongs, completedOfflineUris) {
                    cloudSongs.isNotEmpty() && cloudSongs.all { it.contentUriString in completedOfflineUris }
                }
                val songsByDisc = remember(songs) {
                    songs.groupBy { it.discNumber ?: 1 }
                }
                val albumArtist = remember(songs, allArtists) {
                    val artistId = songs.firstOrNull()?.artistId
                    allArtists.firstOrNull { it.id == artistId }
                }
                // The genre most tracks share, split so "House; Electronic" counts as both.
                val albumGenre = remember(songs) {
                    GenreParser.dominantGenre(songs.map { it.genre })
                }
                val albumDurationMs = remember(songs) { songs.sumOf { it.duration } }
                val songIdsInScope = remember(songs) { songs.mapTo(HashSet()) { it.id } }
                val isCurrentAlbum = stablePlayerState.currentSong?.id in songIdsInScope
                val artistName = album.albumArtist?.takeIf { it.isNotBlank() } ?: album.artist
                val shareableSongs = remember(songs, cloudSongs) {
                    (songs - cloudSongs.toSet()).filterNot { it.contentUriString.startsWith("youtube://") }
                }

                CollectionHeroPage(
                    title = album.title,
                    supporting = artistName,
                    onSupportingClick = albumArtist?.let { artist ->
                        {
                            navController.navigateSafelyReplacing(
                                route = Screen.ArtistDetail.createRoute(artist.id),
                                patternToPop = Screen.ArtistDetail.route
                            )
                        }
                    },
                    meta = listOfNotNull(album.year.takeIf { it > 0 }?.toString(), albumGenre).joinToString(" · "),
                    art = {
                        SmartImage(
                            model = album.albumArtUriString,
                            contentDescription = stringResource(R.string.album_cover_for, album.title),
                            contentScale = ContentScale.Crop,
                            targetSize = coverSize,
                            allowHardware = true,
                            crossfadeDurationMillis = 0,
                            trimBars = true,
                            onState = { if (it is AsyncImagePainter.State.Success) headerArtworkLoaded = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    },
                    playing = isCurrentAlbum && stablePlayerState.isPlaying,
                    canPlay = songs.isNotEmpty(),
                    onPlay = {
                        if (isCurrentAlbum) playerViewModel.playPause()
                        else songs.firstOrNull()?.let { playerViewModel.showAndPlaySong(it, songs) }
                    },
                    onBack = { navController.popBackStack() },
                    flightKey = album.id.toString(),
                    bottomPadding = PaddingValues(bottom = fabBottomPadding + 80.dp),
                    topActions = {
                        HeroGlassButton(
                            icon = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_all),
                            onClick = {
                                if (shareableSongs.isNotEmpty()) playerViewModel.shareSelectedAsZip(shareableSongs)
                                else shareText(context, "${album.title} – $artistName")
                            },
                        )
                        HeroMenuButton(
                            buildList {
                                addAll(collectionQueueItems(songs, playerViewModel))
                                if (cloudSongs.isNotEmpty()) {
                                    add(
                                        HeroMenuItem(
                                            label = stringResource(
                                                if (allCloudSongsDownloaded) R.string.cloud_album_remove_downloads
                                                else R.string.cloud_album_download
                                            ),
                                            icon = if (allCloudSongsDownloaded) Icons.Rounded.CloudDone else Icons.Rounded.CloudDownload,
                                        ) {
                                            if (allCloudSongsDownloaded) viewModel.removeAlbumDownloads(cloudSongs)
                                            else viewModel.downloadAlbum(cloudSongs)
                                        }
                                    )
                                }
                            }
                        )
                    },
                    pills = {
                        HeroPill(
                            icon = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.detail_hero_add_to_playlist),
                            enabled = songs.isNotEmpty(),
                            onClick = { showAlbumPlaylistSheet = true },
                        )
                        FavoriteAllPill(songs, favoriteIds, playerViewModel)
                    },
                ) {
                    if (songs.isNotEmpty()) {
                        item(key = "album_songs_summary", contentType = "detail_songs_summary") {
                            CollectionSummaryRow(
                                songCount = songs.size,
                                durationMs = albumDurationMs,
                                onShuffle = { playerViewModel.playSongsShuffled(songs, album.title, startAtZero = true) },
                            )
                        }
                    }
                    songsByDisc.forEach { (discNumber, discSongs) ->
                        if (songsByDisc.size > 1) {
                            item(key = "disc_header_$discNumber") {
                                Text(
                                    text = stringResource(R.string.disc_number_header, discNumber),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 24.dp)
                                )
                            }
                        }
                        itemsIndexed(
                            items = discSongs,
                            key = { _, song -> "album_song_${song.id}" },
                            contentType = { _, _ -> "album_song" }
                        ) { index, song ->
                            LibraryPlaybackAwareSongItem(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                                song = song,
                                playerViewModel = playerViewModel,
                                customShape = getSegmentedItemShape(index, discSongs.size),
                                showAlbumArt = false,
                                onSwipeToQueue = swipeToQueue?.let { { it(song) } },
                                onMoreOptionsClick = {
                                    playerViewModel.selectSongForInfo(song)
                                    showSongInfoBottomSheet = true
                                },
                                onClick = { playerViewModel.showAndPlaySong(song, songs) }
                            )
                        }
                    }
                }

                if (showAlbumPlaylistSheet && immutableSongs.isNotEmpty()) {
                    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
                    PlaylistBottomSheet(
                        playlistUiState = playlistUiState,
                        songs = immutableSongs,
                        onDismiss = { showAlbumPlaylistSheet = false },
                        bottomBarHeight = bottomBarHeightDp,
                        playerViewModel = playerViewModel
                    )
                }
            }
        }
        if (showSongInfoBottomSheet && selectedSongForInfo != null) {
            val currentSong = selectedSongForInfo
            val isFavorite = remember(currentSong?.id, favoriteIds) {
                derivedStateOf { currentSong?.let { favoriteIds.contains(it.id) } }
            }.value ?: false

            if (currentSong != null) {
                val removeFromListTrigger = remember(uiState.songs) {
                    {
                        viewModel.update(uiState.songs.filterNot { it.id == currentSong.id })
                    }
                }
                SongInfoBottomSheet(
                    song = currentSong,
                    isFavorite = isFavorite,
                    onToggleFavorite = {
                        playerViewModel.toggleFavoriteSpecificSong(currentSong)
                    },
                    onDismiss = { showSongInfoBottomSheet = false },
                    onPlaySong = {
                        playerViewModel.showAndPlaySong(currentSong)
                        showSongInfoBottomSheet = false
                    },
                    onAddToQueue = {
                        playerViewModel.addSongToQueue(currentSong)
                        showSongInfoBottomSheet = false
                    },
                    onAddNextToQueue = {
                        playerViewModel.addSongNextToQueue(currentSong)
                        showSongInfoBottomSheet = false
                    },
                    onAddToPlayList = {
                        showPlaylistBottomSheet = true;
                    },
                    onDeleteFromDevice = playerViewModel::deleteFromDevice,
                    onNavigateToAlbum = {
                        navController.navigateSafelyReplacing(
                            route = Screen.AlbumDetail.createRoute(currentSong.albumId),
                            patternToPop = Screen.AlbumDetail.route
                        )
                        showSongInfoBottomSheet = false
                    },
                    onNavigateToArtist = {
                        navController.navigateSafelyReplacing(
                            route = Screen.ArtistDetail.createRoute(currentSong.artistId),
                            patternToPop = Screen.ArtistDetail.route
                        )
                        showSongInfoBottomSheet = false
                    },
                    onNavigateToArtistById = { artistId ->
                        navController.navigateSafelyReplacing(
                            route = Screen.ArtistDetail.createRoute(artistId),
                            patternToPop = Screen.ArtistDetail.route
                        )
                        showSongInfoBottomSheet = false
                    },
                    onNavigateToGenre = {
                        currentSong.genre?.let {
                            navController.navigateSafelyReplacing(
                                route = Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")),
                                patternToPop = Screen.GenreDetail.route
                            )
                        }
                        showSongInfoBottomSheet = false
                    },
                    onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate, customMetadataChanges ->
                        playerViewModel.editSongMetadata(
                            currentSong,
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
                        songs = persistentListOf(currentSong),
                        onDismiss = { showPlaylistBottomSheet = false },
                        bottomBarHeight = bottomBarHeightDp,
                        playerViewModel = playerViewModel
                    )
                }
            }
        }
    }
}
