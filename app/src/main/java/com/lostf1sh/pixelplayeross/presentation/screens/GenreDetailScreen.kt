package com.lostf1sh.pixelplayeross.presentation.screens

import com.lostf1sh.pixelplayeross.presentation.components.rememberSwipeToQueue
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionHeroPage
import com.lostf1sh.pixelplayeross.presentation.components.hero.CollectionSummaryRow
import com.lostf1sh.pixelplayeross.presentation.components.hero.FavoriteAllPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroBarHeight
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroMenuButton
import com.lostf1sh.pixelplayeross.presentation.components.hero.HeroPill
import com.lostf1sh.pixelplayeross.presentation.components.hero.collectionQueueItems
import com.lostf1sh.pixelplayeross.presentation.utils.GenreIconProvider
import com.lostf1sh.pixelplayeross.presentation.navigation.navigateSafelyReplacing
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.offline.CloudOfflineRepository
import com.lostf1sh.pixelplayeross.data.preferences.AlbumArtPaletteStyle
import com.lostf1sh.pixelplayeross.presentation.components.AutoScrollingTextOnDemand
import com.lostf1sh.pixelplayeross.presentation.components.EditMultipleSongsSheet
import com.lostf1sh.pixelplayeross.presentation.components.GenreSortBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.components.MultiSelectionBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.PlayerSheetAwareBackHandler
import com.lostf1sh.pixelplayeross.presentation.components.SmartImageCompactListTargetSize
import com.lostf1sh.pixelplayeross.presentation.components.SmartImage
import com.lostf1sh.pixelplayeross.presentation.components.SongInfoBottomSheet
import com.lostf1sh.pixelplayeross.presentation.components.extractFastScrollGlyph
import com.lostf1sh.pixelplayeross.presentation.components.subcomps.EnhancedSongListItem
import com.lostf1sh.pixelplayeross.presentation.components.subcomps.SelectionActionRow
import com.lostf1sh.pixelplayeross.presentation.components.subcomps.SelectionCountPill
import com.lostf1sh.pixelplayeross.presentation.screens.QuickFillDialog
import com.lostf1sh.pixelplayeross.presentation.selection.dragToSelect
import com.lostf1sh.pixelplayeross.presentation.selection.rememberDragToSelectState
import com.lostf1sh.pixelplayeross.presentation.viewmodel.CloudDownloadsViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.GenreDetailListItem
import com.lostf1sh.pixelplayeross.presentation.viewmodel.GenreDetailViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.SortOption
import com.lostf1sh.pixelplayeross.presentation.viewmodel.AlbumData
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import com.lostf1sh.pixelplayeross.presentation.viewmodel.StablePlayerState
import com.lostf1sh.pixelplayeross.presentation.viewmodel.UNKNOWN_GENRE_ID
import com.lostf1sh.pixelplayeross.ui.theme.LocalPixelPlayerDarkTheme
import com.lostf1sh.pixelplayeross.utils.GenreParser
import com.lostf1sh.pixelplayeross.utils.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GenreDetailScreen(
    navController: NavHostController,
    genreId: String,
    decodedGenreId: String = java.net.URLDecoder.decode(genreId, "UTF-8"),
    playerViewModel: PlayerViewModel,
    viewModel: GenreDetailViewModel = hiltViewModel(),
    playlistViewModel: com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel = hiltViewModel(),
    cloudDownloadsViewModel: CloudDownloadsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val libraryGenres by playerViewModel.genres.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Song selection is shared with Library and Search through the player view model.
    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by multiSelectionState.selectedSongIds.collectAsStateWithLifecycle()
    var showMultiSelectionSheet by remember { mutableStateOf(false) }
    var showBatchEditSheet by remember { mutableStateOf(false) }

    // Start and leave with an empty selection: the holder is shared, so a selection made here
    // must not show up in Search or Library, nor one made there show up here. Leaving through the
    // top-bar back button pops the screen without going through the back handler below.
    DisposableEffect(multiSelectionState) {
        multiSelectionState.clearSelection()
        onDispose { multiSelectionState.clearSelection() }
    }

    // Back clears the selection before leaving the genre; an expanded player sheet collapses first.
    PlayerSheetAwareBackHandler(
        coordinator = playerViewModel.playerSheetBackCoordinator,
        enabled = isSelectionMode
    ) {
        multiSelectionState.clearSelection()
    }

    // Saving a batch edit or deleting clears the selection in the view model without dismissing
    // the sheets. Drop them with the selection so the next long press only selects a song. A
    // denied write permission keeps the selection, and with it the batch-edit dialog.
    LaunchedEffect(isSelectionMode) {
        if (!isSelectionMode) {
            showMultiSelectionSheet = false
            showBatchEditSheet = false
        }
    }

    val onSongLongPress: (Song) -> Unit = remember(multiSelectionState, haptic) {
        { song ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            multiSelectionState.toggleSelection(song)
        }
    }
    val dragSelectState = rememberDragToSelectState<Song>()
    // Read the holder directly: the collected selectedSongIds lag a frame behind the long press.
    val currentSelectedSongIds: () -> Set<String> = remember(multiSelectionState) {
        { multiSelectionState.selectedSongIds.value }
    }
    val onSongDragSelectionChange: (List<Song>, List<Song>) -> Unit = remember(multiSelectionState) {
        { select, deselect -> multiSelectionState.applyDragSelection(select, deselect) }
    }
    // Height of the floating selection actions, measured from the bottom of the screen.
    var selectionActionsOverlayHeight by remember { mutableStateOf(0.dp) }

    var isTransitionFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        isTransitionFinished = true
    }

    val density = LocalDensity.current
    val darkMode = LocalPixelPlayerDarkTheme.current

    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The bar of the scrolled page always covers this much of the list's top.
    val barHeight = statusBarHeight + HeroBarHeight

    val defaultContainer = MaterialTheme.colorScheme.surfaceVariant
    val defaultOnContainer = MaterialTheme.colorScheme.onSurfaceVariant
    val themeGenre = uiState.genre
    val themeColor = remember(themeGenre, decodedGenreId, darkMode, defaultContainer, defaultOnContainer) {
        if (themeGenre != null) {
            com.lostf1sh.pixelplayeross.ui.theme.GenreThemeUtils.getGenreThemeColor(
                genre = themeGenre,
                isDark = darkMode,
                fallbackGenreId = decodedGenreId
            )
        } else {
            com.lostf1sh.pixelplayeross.ui.theme.GenreThemeColor(
                defaultContainer,
                defaultOnContainer
            )
        }
    }
    
    val startColor = themeColor.container
    val contentColor = themeColor.onContainer
    
    val initialDisplayName = remember(decodedGenreId) {
        // Song info passes the song's whole genre value; the view model opens its first genre, or
        // the Unknown bucket for a placeholder such as "<unknown>".
        (GenreParser.split(decodedGenreId).firstOrNull() ?: UNKNOWN_GENRE_ID)
            .replace("_", " ")
            .split(" ")
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
    val genreDisplayName = themeGenre?.name ?: uiState.genre?.name ?: initialDisplayName
    val genreShuffleLabel = stringResource(R.string.presentation_batch_b_genre_shuffle_label, genreDisplayName)
    val genreFastScrollLabelProvider = remember(uiState.flattenedItems, uiState.sortOption) {
        { index: Int ->
            if (index < GENRE_ITEMS_BEFORE_LIST) null else genreFastScrollLabel(
                items = uiState.flattenedItems,
                index = index - GENRE_ITEMS_BEFORE_LIST,
                sortOption = uiState.sortOption
            )
        }
    }
    
    val toastAddedToQueue = stringResource(R.string.toast_added_to_queue)
    val toastPlayingNext = stringResource(R.string.toast_playing_next)

    var showSortSheet by remember { mutableStateOf(false) }
    var showSongOptionsSheet by remember { mutableStateOf<Song?>(null) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<ImmutableList<Song>>(persistentListOf()) }
    var showQuickFillDialog by remember { mutableStateOf(false) }

    val isUnknownGenre = remember(decodedGenreId) {
        GenreParser.split(decodedGenreId).isEmpty()
    }
    
    val customGenres by playerViewModel.customGenres.collectAsStateWithLifecycle()
    val customGenreIcons by playerViewModel.customGenreIcons.collectAsStateWithLifecycle()
    val genrePaletteStyle by playerViewModel.albumArtPaletteStyle.collectAsStateWithLifecycle(
        initialValue = AlbumArtPaletteStyle.default
    )
    val isMiniPlayerVisible = stablePlayerState.currentSong != null
    val fabBottomPadding by animateDpAsState(
        targetValue = if (isMiniPlayerVisible) MiniPlayerHeight + systemNavBarInset + 16.dp else systemNavBarInset + 16.dp,
        label = "fabPadding"
    )

    val baseColorScheme = MaterialTheme.colorScheme

    val genreColorScheme = remember(themeGenre, decodedGenreId, darkMode, genrePaletteStyle) {
        com.lostf1sh.pixelplayeross.ui.theme.GenreThemeUtils.getGenreDetailColorScheme(
            genre = themeGenre,
            fallbackGenreId = decodedGenreId,
            isDark = darkMode,
            paletteStyle = genrePaletteStyle
        )
    }

    MaterialTheme(colorScheme = genreColorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val displayItems = if (isTransitionFinished || uiState.flattenedItems.size < 20) {
                uiState.flattenedItems
            } else {
                uiState.flattenedItems.take(20)
            }
            // Headers, spacers and dividers share the list with the songs but are not selectable.
            val dragSelectSongAt: (Int) -> Song? = remember(displayItems) {
                { index -> (displayItems.getOrNull(index - GENRE_ITEMS_BEFORE_LIST) as? GenreDetailListItem.SongItem)?.song }
            }

            val songIds = remember(uiState.sortedSongs) { uiState.sortedSongs.mapTo(HashSet()) { it.id } }
            val isCurrentGenre = stablePlayerState.currentSong?.id in songIds
            CollectionHeroPage(
                title = genreDisplayName,
                supporting = null,
                meta = null,
                art = {
                    GenreHeroArt(
                        icon = GenreIconProvider.getGenreImageResource(genreDisplayName, customGenreIcons),
                        containerColor = startColor,
                        contentColor = contentColor
                    )
                },
                playing = isCurrentGenre && stablePlayerState.isPlaying,
                canPlay = uiState.sortedSongs.isNotEmpty() && !isSelectionMode,
                onPlay = {
                    if (isCurrentGenre) playerViewModel.playPause()
                    else uiState.sortedSongs.firstOrNull()?.let {
                        playerViewModel.showAndPlaySong(it, uiState.sortedSongs, genreDisplayName)
                    }
                },
                onBack = {
                    if (isSelectionMode) multiSelectionState.clearSelection() else navController.popBackStack()
                },
                listState = lazyListState,
                bottomPadding = PaddingValues(bottom = fabBottomPadding + 148.dp),
                scrollLabel = genreFastScrollLabelProvider,
                topActions = { HeroMenuButton(collectionQueueItems(uiState.sortedSongs, playerViewModel)) },
                pills = {
                    HeroPill(
                        icon = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.detail_hero_add_to_playlist),
                        enabled = uiState.sortedSongs.isNotEmpty(),
                        onClick = {
                            playlistSheetSongs = uiState.sortedSongs.toImmutableList()
                            showPlaylistBottomSheet = true
                        }
                    )
                    FavoriteAllPill(uiState.sortedSongs, favoriteSongIds, playerViewModel)
                },
                listModifier = Modifier
                    .dragToSelect(
                        state = dragSelectState,
                        listState = lazyListState,
                        itemAt = dragSelectSongAt,
                        itemKey = Song::id,
                        selectedKeys = currentSelectedSongIds,
                        onSelectionChange = onSongDragSelectionChange,
                        topInset = barHeight,
                        bottomInset = when {
                            isSelectionMode -> selectionActionsOverlayHeight
                            isMiniPlayerVisible -> systemNavBarInset + MiniPlayerHeight
                            else -> systemNavBarInset
                        }
                    )
            ) {
                // Always there, see GENRE_ITEMS_BEFORE_LIST.
                item(key = "genre_summary", contentType = "genre_summary") {
                    CollectionSummaryRow(
                        songCount = uiState.sortedSongs.size,
                        durationMs = remember(uiState.sortedSongs) { uiState.sortedSongs.sumOf { it.duration } },
                        onShuffle = {
                            playerViewModel.playSongsShuffled(
                                songsToPlay = uiState.sortedSongs,
                                queueName = genreShuffleLabel,
                                startAtZero = true
                            )
                        }
                    )
                }
                items(
                    items = displayItems,
                    key = { it.key },
                    contentType = { it::class }
                ) { item ->
                    Box(Modifier.padding(horizontal = 8.dp)) {
                    when (item) {
                        is GenreDetailListItem.ArtistHeader -> {
                            GenreArtistHeader(item.artistName, item.artistImageUrl)
                        }
                        is GenreDetailListItem.AlbumHeader -> {
                            GenreAlbumHeader(
                                album = item.album,
                                useArtistStyle = item.useArtistStyle,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(song, uiState.sortedSongs, genreDisplayName)
                                }
                            )
                        }
                        is GenreDetailListItem.SongItem -> {
                            GenreSongItemWrapper(
                                item = item,
                                stablePlayerState = stablePlayerState,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(song, uiState.sortedSongs, genreDisplayName)
                                },
                                onMoreOptionsClick = { song -> showSongOptionsSheet = song },
                                onSwipeToQueue = swipeToQueue,
                                isSelectionMode = isSelectionMode,
                                isSelected = item.song.id in selectedSongIds,
                                selectionIndex = multiSelectionState.getSelectionIndex(item.song.id),
                                onLongPress = {
                                    onSongLongPress(item.song)
                                    dragSelectState.onItemLongPressed(item.song)
                                }
                            )
                        }
                        is GenreDetailListItem.Spacer -> {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(item.heightDp.dp)
                                    .run {
                                        if (item.useSurfaceBackground) background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                        else this
                                    }
                            )
                        }
                        is GenreDetailListItem.Divider -> {
                             Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                HorizontalDivider(modifier = Modifier.alpha(0.3f))
                            }
                        }
                    }
                    }
                }
            }

            SelectionCountPill(
                selectedCount = selectedSongs.size,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(6f)
                    .padding(top = barHeight + 24.dp)
            )

            if (isSelectionMode) {
                // SelectionActionRow has no background of its own, so give it a surface while it
                // floats over the list.
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            selectionActionsOverlayHeight = with(density) { size.height.toDp() }
                        }
                        .padding(start = 16.dp, end = 16.dp, bottom = fabBottomPadding + 16.dp)
                        .zIndex(10f)
                ) {
                    SelectionActionRow(
                        selectedCount = selectedSongs.size,
                        onSelectAll = { multiSelectionState.selectAll(uiState.sortedSongs) },
                        onDeselect = { multiSelectionState.clearSelection() },
                        onOptionsClick = { showMultiSelectionSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }
            } else {
                // Only reachable outside selection mode, so the sort sheet can't open mid-selection.
                Box(
                     modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = fabBottomPadding + 26.dp, end = 16.dp)
                        .zIndex(10f)
                ) {
                     MediumFloatingActionButton(
                        onClick = { showSortSheet = true },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = AbsoluteSmoothCornerShape(24.dp, 60)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_options),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            if (showSortSheet) {
                GenreSortBottomSheet(
                    onDismiss = { showSortSheet = false },
                    currentSort = uiState.sortOption,
                    onSortSelected = {
                        viewModel.updateSortOption(it)
                        showSortSheet = false
                    },
                    onShuffle = {
                        if (uiState.sortedSongs.isNotEmpty()) {
                            playerViewModel.playSongsShuffled(
                                songsToPlay = uiState.sortedSongs,
                                queueName = genreShuffleLabel,
                                startAtZero = true
                            )
                            showSortSheet = false
                        }
                    },
                    headerContent = if (isUnknownGenre) {
                        {
                            Button(
                                onClick = {
                                    showSortSheet = false
                                    showQuickFillDialog = true
                                },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                shape = racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape(16.dp, 60)
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.genre_quick_fill),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else null
                )
            }

            MaterialTheme(colorScheme = baseColorScheme) {
                QuickFillDialog(
                    visible = showQuickFillDialog,
                    songs = remember(uiState.songs) { uiState.songs.toImmutableList() },
                    customGenres = customGenres,
                    customGenreIcons = customGenreIcons,
                    onDismiss = { showQuickFillDialog = false },
                    onApply = { songs, genre ->
                        playerViewModel.batchEditGenre(songs, genre)
                        showQuickFillDialog = false
                    },
                    onAddCustomGenre = { genre, iconRes ->
                        playerViewModel.addCustomGenre(genre, iconRes)
                    }
                )
            }
        
            showSongOptionsSheet?.let { song ->
                val isFavorite = favoriteSongIds.contains(song.id)

                MaterialTheme(
                    colorScheme = genreColorScheme,
                    typography = MaterialTheme.typography,
                    shapes = MaterialTheme.shapes
                ) {
                    SongInfoBottomSheet(
                        song = song,
                        isFavorite = isFavorite,
                        onToggleFavorite = {
                            playerViewModel.toggleFavoriteSpecificSong(song)
                        },
                        onDismiss = { showSongOptionsSheet = null },
                        onPlaySong = {
                            playerViewModel.showAndPlaySong(song, uiState.sortedSongs, genreDisplayName)
                            showSongOptionsSheet = null
                        },
                        onAddToQueue = {
                            playerViewModel.addSongToQueue(song)
                            showSongOptionsSheet = null
                            playerViewModel.sendToast(toastAddedToQueue)
                        },
                        onAddNextToQueue = {
                            playerViewModel.addSongNextToQueue(song)
                            showSongOptionsSheet = null
                            playerViewModel.sendToast(toastPlayingNext)
                        },
                        onAddToPlayList = {
                            playlistSheetSongs = persistentListOf(song)
                            showPlaylistBottomSheet = true
                        },
                        onDeleteFromDevice = playerViewModel::deleteFromDevice,
                        onNavigateToAlbum = {
                            navController.navigateSafelyReplacing(
                                route = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.AlbumDetail.createRoute(song.albumId),
                                patternToPop = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.AlbumDetail.route
                            )
                            showSongOptionsSheet = null
                        },
                        onNavigateToArtist = {
                            navController.navigateSafelyReplacing(
                                route = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.ArtistDetail.createRoute(song.artistId),
                                patternToPop = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.ArtistDetail.route
                            )
                            showSongOptionsSheet = null
                        },
                        onNavigateToArtistById = { artistId ->
                            navController.navigateSafelyReplacing(
                                route = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.ArtistDetail.createRoute(artistId),
                                patternToPop = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.ArtistDetail.route
                            )
                            showSongOptionsSheet = null
                        },
                        onNavigateToGenre = {
                            song.genre?.let {
                                navController.navigateSafelyReplacing(
                                    route = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")),
                                    patternToPop = com.lostf1sh.pixelplayeross.presentation.navigation.Screen.GenreDetail.route
                                )
                            }
                            showSongOptionsSheet = null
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
                        removeFromListTrigger = {}
                    )
                }
            }

            // Shared by the single-song options sheet and the multi-selection sheet.
            if (showPlaylistBottomSheet && playlistSheetSongs.isNotEmpty()) {
                com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet(
                    playlistUiState = playlistUiState,
                    songs = playlistSheetSongs,
                    onDismiss = {
                        showPlaylistBottomSheet = false
                        playlistSheetSongs = persistentListOf()
                    },
                    bottomBarHeight = 0.dp,
                    playerViewModel = playerViewModel
                )
            }

            if (showMultiSelectionSheet && selectedSongs.isNotEmpty()) {
                MultiSelectionBottomSheet(
                    selectedSongs = selectedSongs,
                    favoriteSongIds = favoriteSongIds,
                    onDismiss = { showMultiSelectionSheet = false },
                    onPlayAll = {
                        playerViewModel.playSelectedSongs(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onAddToQueue = {
                        playerViewModel.addSelectedToQueue(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onPlayNext = {
                        playerViewModel.addSelectedAsNext(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onAddToPlaylist = {
                        playlistSheetSongs = selectedSongs
                        multiSelectionState.clearSelection()
                        showMultiSelectionSheet = false
                        showPlaylistBottomSheet = true
                    },
                    onToggleLikeAll = { shouldLike ->
                        if (shouldLike) {
                            playerViewModel.likeSelectedSongs(selectedSongs)
                        } else {
                            playerViewModel.unlikeSelectedSongs(selectedSongs)
                        }
                        showMultiSelectionSheet = false
                    },
                    onShareAll = {
                        playerViewModel.shareSelectedAsZip(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onDownloadAll = {
                        val cloudSongCount = CloudOfflineRepository.downloadCandidates(selectedSongs).size
                        cloudDownloadsViewModel.downloadSelected(selectedSongs)
                        multiSelectionState.clearSelection()
                        playerViewModel.sendToast(
                            context.resources.getQuantityString(
                                R.plurals.cloud_download_selected_started,
                                cloudSongCount,
                                cloudSongCount
                            )
                        )
                        showMultiSelectionSheet = false
                    },
                    onDeleteAll = { deleteActivity, onComplete ->
                        playerViewModel.deleteSelectedFromDevice(deleteActivity, selectedSongs) {
                            showMultiSelectionSheet = false
                            onComplete(true)
                        }
                    },
                    onBatchEdit = {
                        showMultiSelectionSheet = false
                        showBatchEditSheet = true
                    }
                )
            }

            if (showBatchEditSheet && selectedSongs.isNotEmpty()) {
                EditMultipleSongsSheet(
                    visible = showBatchEditSheet,
                    songs = selectedSongs,
                    onDismiss = { showBatchEditSheet = false },
                    onSave = { songs, title, artist, album, albumArtist, composer, genre, lyrics, trackNumber, discNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate ->
                        playerViewModel.saveBatchMetadata(
                            songs = songs,
                            title = title,
                            artist = artist,
                            album = album,
                            albumArtist = albumArtist,
                            composer = composer,
                            genre = genre,
                            lyrics = lyrics,
                            trackNumber = trackNumber,
                            discNumber = discNumber,
                            replayGainTrackGainDb = replayGainTrackGainDb,
                            replayGainAlbumGainDb = replayGainAlbumGainDb,
                            coverArtUpdate = coverArtUpdate
                        )
                    }
                )
            }

            if (uiState.isLoadingSongs) {
                ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

private fun genreFastScrollLabel(
    items: List<GenreDetailListItem>,
    index: Int,
    sortOption: SortOption
): String? {
    if (items.isEmpty()) return null

    val clampedIndex = index.coerceIn(0, items.lastIndex)
    for (candidateIndex in clampedIndex downTo 0) {
        val label = items[candidateIndex].fastScrollLabel(sortOption)
        if (!label.isNullOrBlank()) {
            return label
        }
    }

    return null
}

private fun GenreDetailListItem.fastScrollLabel(sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.ARTIST -> when (this) {
            is GenreDetailListItem.ArtistHeader -> extractFastScrollGlyph(artistName)
            is GenreDetailListItem.AlbumHeader -> extractFastScrollGlyph(album.songs.firstOrNull()?.artist)
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.artist)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }

        SortOption.ALBUM -> when (this) {
            is GenreDetailListItem.ArtistHeader -> null
            is GenreDetailListItem.AlbumHeader -> extractFastScrollGlyph(album.name)
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.album)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }

        SortOption.TITLE -> when (this) {
            is GenreDetailListItem.ArtistHeader -> null
            is GenreDetailListItem.AlbumHeader -> null
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.title)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }
    }

/** The hero and the summary row, which come before the songs in the list. */
private const val GENRE_ITEMS_BEFORE_LIST = 2

/** A genre has no picture of its own, so its icon stands large on its colour. */
@Composable
private fun GenreHeroArt(icon: Any, containerColor: Color, contentColor: Color) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(containerColor)
    ) {
        SmartImage(
            model = icon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            targetSize = coil.size.Size(720, 720),
            colorFilter = ColorFilter.tint(contentColor),
            modifier = Modifier.size(maxWidth * 0.5f)
        )
    }
}


@Composable
fun GenreArtistHeader(
    artistName: String,
    artistImageUrl: String?
) {
    val headerShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTR = 24.dp, smoothnessAsPercentTR = 60,
            cornerRadiusTL = 24.dp, smoothnessAsPercentTL = 60,
            cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0,
            cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0
        )
    }

    val context = LocalContext.current
    val imageRequest = remember(artistImageUrl) {
        if (!artistImageUrl.isNullOrEmpty()) {
            ImageRequest.Builder(context)
                .data(artistImageUrl)
                .crossfade(true)
                .build()
        } else null
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f),
        shape = headerShape,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageRequest != null) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = artistName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = stringResource(R.string.cd_generic_artist),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(10.dp)
                                .fillMaxSize()
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))
                Text(
                    text = artistName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun GenreAlbumHeader(
    album: AlbumData,
    useArtistStyle: Boolean,
    onSongClick: (Song) -> Unit
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
    val shape = remember(useArtistStyle) {
        if (useArtistStyle) {
            RectangleShape
        } else {
             AbsoluteSmoothCornerShape(
                cornerRadiusTR = 24.dp, smoothnessAsPercentTR = 60,
                cornerRadiusTL = 24.dp, smoothnessAsPercentTL = 60,
                cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0,
                cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0
            )
        }
    }
    
    Box(
         modifier = Modifier
            .fillMaxWidth()
            .background(containerColor, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmartImage(
                model = album.artUri,
                contentDescription = null,
                targetSize = SmartImageCompactListTargetSize,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                val shouldScroll = album.name.length > 20
                if (shouldScroll) {
                    AutoScrollingTextOnDemand(
                        text = album.name,
                        style = MaterialTheme.typography.titleMedium,
                        gradientEdgeColor = MaterialTheme.colorScheme.surface,
                        expansionFractionProvider = { 1f },
                    )
                } else {
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = formatSongCount(album.songs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    if(album.songs.isNotEmpty()) onSongClick(album.songs.first())
                },
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_album))
            }
        }
    }
}

@Composable
fun GenreSongItemWrapper(
    item: com.lostf1sh.pixelplayeross.presentation.viewmodel.GenreDetailListItem.SongItem,
    stablePlayerState: StablePlayerState,
    onSongClick: (Song) -> Unit,
    onMoreOptionsClick: (Song) -> Unit,
    onSwipeToQueue: ((Song) -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    onLongPress: () -> Unit = {}
) {
    val song = item.song
    val isFirstInAlbum = item.isFirstInAlbum
    val isLastInAlbum = item.isLastInAlbum
    val isLastAlbumInSection = item.isLastAlbumInSection
    val useArtistStyle = item.useArtistStyle

    val songItemShape = remember(isFirstInAlbum, isLastInAlbum) {
        when {
            isFirstInAlbum && isLastInAlbum -> RoundedCornerShape(16.dp)
            isFirstInAlbum -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
            isLastInAlbum -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
            else -> RoundedCornerShape(4.dp)
        }
    }
    
    val containerShape = remember(isLastInAlbum, isLastAlbumInSection) {
        if (isLastInAlbum && isLastAlbumInSection) {
            AbsoluteSmoothCornerShape(
                cornerRadiusTR = 0.dp, smoothnessAsPercentTR = 0,
                cornerRadiusTL = 0.dp, smoothnessAsPercentTL = 0,
                cornerRadiusBR = 24.dp, smoothnessAsPercentBR = 60,
                cornerRadiusBL = 24.dp, smoothnessAsPercentBL = 60
            ) 
        } else {
           RectangleShape
        }
    }
   
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f), containerShape)
            .padding(horizontal = 8.dp) 
            .padding(bottom = if (isLastInAlbum && !isLastAlbumInSection && useArtistStyle) 8.dp else 0.dp)
    ) {
        Column {
            if (!isFirstInAlbum) Spacer(Modifier.height(2.dp))
            
            val isCurrent = stablePlayerState.currentSong?.id == song.id
            val isPlaying = stablePlayerState.isPlaying

            EnhancedSongListItem(
                 song = song,
                 isPlaying = isPlaying,
                 isCurrentSong = isCurrent,
                 showAlbumArt = false,
                 customShape = songItemShape,
                 onClick = { onSongClick(song) },
                 onMoreOptionsClick = onMoreOptionsClick,
                 onSwipeToQueue = onSwipeToQueue?.let { { it(song) } },
                 isSelected = isSelected,
                 selectionIndex = selectionIndex,
                 isSelectionMode = isSelectionMode,
                 onLongPress = onLongPress
             )
             
             if (isLastInAlbum) Spacer(Modifier.height(8.dp))
        }
    }
}
