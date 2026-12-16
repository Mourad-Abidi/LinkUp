package com.example.ui.screens.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.music.MusicPlaylist
import com.example.data.music.MusicSection
import com.example.data.music.MusicSettingsState
import com.example.data.music.MusicTrack
import com.example.data.music.MusicUiState
import com.example.ui.components.FileDestinationMode
import com.example.ui.components.FileDestinationPickerDialog
import com.example.ui.components.FileMoveToTrashConfirmDialog
import com.example.ui.components.FileRenameDialog
import com.example.util.ShareActionResult
import com.example.util.ShareHelper
import com.example.widget.MusicWidgetUpdater
import java.io.File

@Composable
fun MusicMainScreen(
    state: MusicUiState,
    initialSection: MusicSection = MusicSection.ALL_SONGS,
    resolvePlaylistTracks: (MusicPlaylist) -> List<MusicTrack>,
    onBack: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayAll: (List<MusicTrack>, Boolean) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToQueue: (MusicTrack) -> Unit,
    onToggleFavorite: (MusicTrack) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onMoveTrackInPlaylist: (String, Int, Int) -> Unit,
    onClearRecentlyPlayed: () -> Unit,
    onUpdateSettings: ((MusicSettingsState) -> MusicSettingsState) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onRefreshConnections: () -> Unit,
    onClearMusicCache: () -> Long,
    onCheckUpdates: () -> String,
    onOpenFullPlayer: () -> Unit,
    onShowMessage: (String) -> Unit,
    useTransparentBackground: Boolean = false,
    modifier: Modifier = Modifier,
    confirmBeforeDelete: Boolean = true,
    onRenameTrack: (MusicTrack, String) -> Unit = { _, _ -> },
    onMoveTrack: (MusicTrack, String) -> Unit = { _, _ -> },
    onCopyTrack: (MusicTrack, String) -> Unit = { _, _ -> },
    onDeleteTrack: (MusicTrack) -> Unit = {},
    getQuickFolders: () -> List<File> = { emptyList() },
    listSubdirectories: suspend (String) -> List<File> = { emptyList() },
    onCreateFolder: suspend (String, String) -> File? = { _, _ -> null },
    externalSearchQuery: String = "",
    onClearExternalSearch: () -> Unit = {},
    onSectionChanged: (MusicSection) -> Unit = {},
    onRequestPermissions: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onRefreshLibrary: () -> Unit = {}
) {
    val context = LocalContext.current
    val unifiedShareHandler = com.example.ui.components.LocalUnifiedShareHandler.current
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var menuSourcePlaylist by remember { mutableStateOf<MusicPlaylist?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var infoTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var renameTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var destinationTarget by remember { mutableStateOf<Pair<MusicTrack, FileDestinationMode>?>(null) }
    var deleteConfirmTrack by remember { mutableStateOf<MusicTrack?>(null) }

    LaunchedEffect(selectedSection) {
        onSectionChanged(selectedSection)
    }

    BackHandler(enabled = true) {
        if (selectedSection != MusicSection.ALL_SONGS) {
            selectedSection = MusicSection.ALL_SONGS
        } else {
            onBack()
        }
    }

    val screenBg = if (useTransparentBackground) Color.Transparent else MusicPalette.Background

    Surface(
        color = screenBg,
        modifier = modifier
            .fillMaxSize()
            .testTag("music_main_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBg)
        ) {
            // Theme-adaptive LinkUp Header + 5-Category Navigation Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .musicCardSurface(shape = RoundedCornerShape(0.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("music_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MusicPalette.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    val songsLabel = stringResource(
                        if (state.allTracks.size == 1) R.string.music_song_count_one else R.string.music_song_count_many,
                        state.allTracks.size
                    )
                    val playlistsLabel = stringResource(
                        if (state.playlists.size == 1) R.string.music_playlist_count_one else R.string.music_playlist_count_many,
                        state.playlists.size
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.shortcut_music_short),
                            color = MusicPalette.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.isLoadingLibrary && state.allTracks.isEmpty()) {
                                stringResource(R.string.music_scanning_audio)
                            } else {
                                "$songsLabel • $playlistsLabel"
                            },
                            color = MusicPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    IconButton(
                        onClick = {
                            val launched = MusicWidgetUpdater.requestPinMusicWidget(context)
                            onShowMessage(
                                context.getString(
                                    if (launched) R.string.music_pin_widget_prompt_opened
                                    else R.string.music_pin_widget_manual_hint
                                )
                            )
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("music_pin_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Widgets,
                            contentDescription = stringResource(R.string.music_pin_widget_desc),
                            tint = MusicPalette.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (state.currentTrack != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onOpenFullPlayer,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MusicPalette.RedAccentSoft)
                                .border(1.dp, MusicPalette.RedAccent.copy(alpha = 0.45f), CircleShape)
                                .testTag("music_header_now_playing")
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = stringResource(R.string.music_open_full_player_desc),
                                tint = MusicPalette.RedAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

            // 5-Category Navigation Bar (Strictly: All Songs, Playlists, Favorites, Recently Played, Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicSection.entries.forEach { section ->
                    val selected = section == selectedSection
                    val icon = sectionIcon(section)
                    val badgeCount = when (section) {
                        MusicSection.ALL_SONGS -> state.allTracks.size
                        MusicSection.PLAYLISTS -> state.playlists.size
                        MusicSection.FAVORITES -> state.favoriteTracks.size
                        MusicSection.RECENTLY_PLAYED -> state.recentlyPlayed.size
                        MusicSection.SETTINGS -> null
                    }

                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .then(
                                if (selected) {
                                    Modifier
                                        .clip(RoundedCornerShape(17.dp))
                                        .background(MusicPalette.RedAccent)
                                        .border(1.dp, MusicPalette.RedAccent, RoundedCornerShape(17.dp))
                                } else {
                                    Modifier.musicCardSurface(shape = RoundedCornerShape(17.dp))
                                }
                            )
                            .clickable { selectedSection = section }
                            .padding(horizontal = 10.dp)
                            .testTag("music_category_${section.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) MusicPalette.OnAccent else MusicPalette.RedAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(section.labelRes),
                            color = if (selected) MusicPalette.OnAccent else MusicPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (badgeCount != null && badgeCount > 0) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) MusicPalette.OnAccent.copy(alpha = 0.22f)
                                        else MusicPalette.RedAccentSoft
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = badgeCount.toString(),
                                    color = if (selected) MusicPalette.OnAccent else MusicPalette.RedAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            }

            HorizontalDivider(color = MusicPalette.BorderSubtle.copy(alpha = 0.45f))

            if (state.isLoadingLibrary) {
                LinearProgressIndicator(
                    color = MusicPalette.RedAccent,
                    trackColor = MusicPalette.SurfaceElevated.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .testTag("music_loading_indicator")
                )
            }

            if (!state.permissionState.hasPermission) {
                MusicPermissionBanner(
                    message = state.permissionState.statusMessage
                        ?: stringResource(R.string.music_permission_message),
                    onGrantClick = onRequestPermissions,
                    onSettingsClick = onOpenAppSettings
                )
            }

            // Active Category Content
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "music_section_transition",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { section ->
                when (section) {
                    MusicSection.ALL_SONGS -> MusicAllSongsTab(
                        state = state,
                        onPlayTrack = onPlayTrack,
                        onPlayAll = onPlayAll,
                        onMoreTrackClick = { trk ->
                            menuSourcePlaylist = null
                            menuTrack = trk
                        },
                        onToggleHideShortClips = { enabled ->
                            onUpdateSettings { it.copy(hideShortClipsUnder30s = enabled) }
                        },
                        onToggleHideSmallFiles = { enabled ->
                            onUpdateSettings { it.copy(hideSmallFilesUnder100Kb = enabled) }
                        },
                        onToggleExcludeVoice = { enabled ->
                            onUpdateSettings { it.copy(excludeVoiceRecordings = enabled) }
                        },
                        externalSearchQuery = externalSearchQuery,
                        onClearExternalSearch = onClearExternalSearch
                    )

                    MusicSection.PLAYLISTS -> MusicPlaylistsTab(
                        state = state,
                        resolvePlaylistTracks = resolvePlaylistTracks,
                        onCreatePlaylist = { name ->
                            onCreatePlaylist(name, emptyList())
                            onShowMessage(context.getString(R.string.music_playlist_created_fmt, name))
                        },
                        onRenamePlaylist = { id, newName ->
                            onRenamePlaylist(id, newName)
                            onShowMessage(context.getString(R.string.music_playlist_renamed))
                        },
                        onDeletePlaylist = { id ->
                            onDeletePlaylist(id)
                            onShowMessage(context.getString(R.string.music_playlist_deleted))
                        },
                        onAddTrackToPlaylist = { pid, path ->
                            onAddTrackToPlaylist(pid, path)
                        },
                        onRemoveTrackFromPlaylist = { pid, path ->
                            onRemoveTrackFromPlaylist(pid, path)
                        },
                        onMoveTrackInPlaylist = { pid, from, to ->
                            onMoveTrackInPlaylist(pid, from, to)
                        },
                        onPlayTrack = onPlayTrack,
                        onPlayAll = onPlayAll,
                        onMoreTrackClick = { trk, srcPl ->
                            menuSourcePlaylist = srcPl
                            menuTrack = trk
                        },
                        externalSearchQuery = externalSearchQuery,
                        onClearExternalSearch = onClearExternalSearch
                    )

                    MusicSection.FAVORITES -> MusicFavoritesTab(
                        state = state,
                        onPlayTrack = onPlayTrack,
                        onPlayAll = onPlayAll,
                        onToggleFavorite = onToggleFavorite,
                        onMoreTrackClick = { trk ->
                            menuSourcePlaylist = null
                            menuTrack = trk
                        },
                        externalSearchQuery = externalSearchQuery,
                        onClearExternalSearch = onClearExternalSearch
                    )

                    MusicSection.RECENTLY_PLAYED -> MusicRecentlyPlayedTab(
                        state = state,
                        onPlayTrack = onPlayTrack,
                        onClearHistory = {
                            onClearRecentlyPlayed()
                            onShowMessage(context.getString(R.string.music_recent_cleared))
                        },
                        onMoreTrackClick = { trk ->
                            menuSourcePlaylist = null
                            menuTrack = trk
                        },
                        externalSearchQuery = externalSearchQuery,
                        onClearExternalSearch = onClearExternalSearch
                    )

                    MusicSection.SETTINGS -> MusicSettingsScreen(
                        state = state,
                        onUpdateSettings = onUpdateSettings,
                        onSetSleepTimer = onSetSleepTimer,
                        onCancelSleepTimer = onCancelSleepTimer,
                        onRefreshConnections = onRefreshConnections,
                        onClearMusicCache = onClearMusicCache,
                        onCheckUpdates = onCheckUpdates,
                        onShowMessage = onShowMessage
                    )
                }
            }
        }
    }

    menuTrack?.let { trk ->
        val srcPl = menuSourcePlaylist
        MusicTrackMenuSheet(
            track = trk,
            extraActionLabel = if (srcPl != null) stringResource(R.string.music_remove_from_playlist_fmt, srcPl.name) else null,
            onExtraAction = if (srcPl != null) {
                { onRemoveTrackFromPlaylist(srcPl.id, trk.path) }
            } else {
                null
            },
            onDismiss = {
                menuTrack = null
                menuSourcePlaylist = null
            },
            onPlayNow = { onPlayTrack(trk, state.allTracks) },
            onPlayNext = {
                onPlayNext(trk)
                onShowMessage(context.getString(R.string.music_queued_next_fmt, trk.title))
            },
            onAddToQueue = {
                onAddToQueue(trk)
                onShowMessage(context.getString(R.string.music_added_to_queue_fmt, trk.title))
            },
            onToggleFavorite = { onToggleFavorite(trk) },
            onAddToPlaylist = { addToPlaylistTrack = trk },
            onShare = {
                if (unifiedShareHandler != null) {
                    unifiedShareHandler(listOf(trk.toFileItem()))
                } else {
                    when (val res = ShareHelper.shareFiles(context, listOf(trk.toFileItem()))) {
                        is ShareActionResult.Launched -> onShowMessage(res.message)
                        is ShareActionResult.Failure -> onShowMessage(res.error)
                    }
                }
            },
            onShowInfo = { infoTrack = trk },
            onRename = { renameTrack = trk },
            onMove = { destinationTarget = trk to FileDestinationMode.MOVE },
            onCopy = { destinationTarget = trk to FileDestinationMode.COPY },
            onDelete = {
                if (confirmBeforeDelete) {
                    deleteConfirmTrack = trk
                } else {
                    onDeleteTrack(trk)
                }
            }
        )
    }

    addToPlaylistTrack?.let { trk ->
        MusicAddToPlaylistDialog(
            track = trk,
            playlists = state.playlists,
            onAddTrackToExisting = { pl ->
                onAddTrackToPlaylist(pl.id, trk.path)
                onShowMessage(context.getString(R.string.music_added_to_playlist_fmt, trk.title, pl.name))
            },
            onCreatePlaylistAndAdd = { name ->
                onCreatePlaylist(name, listOf(trk.path))
                onShowMessage(context.getString(R.string.music_created_playlist_with_track_fmt, name, trk.title))
            },
            onDismiss = { addToPlaylistTrack = null }
        )
    }

    infoTrack?.let { trk ->
        MusicTrackInfoDialog(
            track = trk,
            onDismiss = { infoTrack = null }
        )
    }

    renameTrack?.let { trk ->
        FileRenameDialog(
            file = trk.toFileItem(),
            primaryAccent = MusicPalette.RedAccent,
            titleText = stringResource(R.string.music_rename_audio_title),
            onDismiss = { renameTrack = null },
            onConfirmRename = { newName ->
                onRenameTrack(trk, newName)
                renameTrack = null
            }
        )
    }

    destinationTarget?.let { (trk, mode) ->
        FileDestinationPickerDialog(
            file = trk.toFileItem(),
            mode = mode,
            primaryAccent = MusicPalette.RedAccent,
            getQuickFolders = getQuickFolders,
            listSubdirectories = listSubdirectories,
            onCreateFolder = onCreateFolder,
            onDismiss = { destinationTarget = null },
            onConfirmDestination = { destPath ->
                when (mode) {
                    FileDestinationMode.MOVE -> onMoveTrack(trk, destPath)
                    FileDestinationMode.COPY -> onCopyTrack(trk, destPath)
                }
                destinationTarget = null
            }
        )
    }

    deleteConfirmTrack?.let { trk ->
        FileMoveToTrashConfirmDialog(
            item = trk.toFileItem(),
            onDismiss = { deleteConfirmTrack = null },
            onConfirm = {
                onDeleteTrack(trk)
                deleteConfirmTrack = null
            }
        )
    }
}

private fun sectionIcon(section: MusicSection): ImageVector = when (section) {
    MusicSection.ALL_SONGS -> Icons.Default.LibraryMusic
    MusicSection.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
    MusicSection.FAVORITES -> Icons.Default.Favorite
    MusicSection.RECENTLY_PLAYED -> Icons.Default.History
    MusicSection.SETTINGS -> Icons.Default.Settings
}

@Composable
private fun MusicPermissionBanner(
    message: String,
    onGrantClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .musicCardSurface(shape = RoundedCornerShape(14.dp), isSelected = true)
            .padding(12.dp)
            .testTag("music_permission_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.music_permission_needed_title),
            color = MusicPalette.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = message,
            color = MusicPalette.TextSecondary,
            fontSize = 12.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MusicPalette.RedAccent,
                    contentColor = MusicPalette.OnAccent
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("music_grant_permission_button")
            ) {
                Text(stringResource(R.string.music_grant_access), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onSettingsClick,
                border = androidx.compose.foundation.BorderStroke(1.dp, musicSecondaryBorderColor()),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = musicSecondaryContainerColor(),
                    contentColor = MusicPalette.TextPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("music_open_settings_button")
            ) {
                Text(stringResource(R.string.music_open_settings), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
