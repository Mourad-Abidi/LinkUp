package com.example.ui.screens.music

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.BuildConfig
import com.example.R
import com.example.data.model.StorageDevice
import com.example.data.music.MusicSettingsState
import com.example.data.music.MusicUiState
import com.example.widget.MusicWidgetUpdater

@Composable
fun MusicSettingsScreen(
    state: MusicUiState,
    onUpdateSettings: ((MusicSettingsState) -> MusicSettingsState) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onRefreshConnections: () -> Unit,
    onClearMusicCache: () -> Long,
    onCheckUpdates: () -> String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showLibraryFiltersDialog by remember { mutableStateOf(false) }
    var showHeadphoneDialog by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showAppInfoDialog by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onRefreshConnections()
    }

    val timerSubtitle = state.sleepTimerRemainingSec?.let { sec ->
        val m = sec / 60
        val s = sec % 60
        stringResource(R.string.music_sleep_timer_active_fmt, m, s)
    } ?: stringResource(R.string.music_sleep_timer_off)

    val activeFilterCount = listOf(
        state.settings.hideShortClipsUnder30s,
        state.settings.hideSmallFilesUnder100Kb,
        state.settings.excludeVoiceRecordings
    ).count { it }
    val activeOutputLabel = state.bluetoothStatus.activeOutputLabel.ifBlank {
        stringResource(R.string.music_output_phone_speaker)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("music_settings_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(stringResource(R.string.nav_settings), color = MusicPalette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.music_settings_subtitle), color = MusicPalette.TextSecondary, fontSize = 12.sp)
        }

        // 1. PLAYBACK
        item {
            SettingsGroupCard(title = stringResource(R.string.music_settings_group_playback)) {
                SettingsSwitchRow(
                    icon = Icons.Default.Animation,
                    title = stringResource(R.string.music_setting_animations_title),
                    subtitle = stringResource(R.string.music_setting_animations_sub),
                    checked = state.settings.playbackAnimationsEnabled,
                    testTag = "music_setting_animations",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(playbackAnimationsEnabled = enabled) }
                    }
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.Bedtime,
                    title = stringResource(R.string.music_setting_sleep_timer_title),
                    subtitle = timerSubtitle,
                    highlightSubtitle = state.sleepTimerRemainingSec != null,
                    testTag = "music_setting_sleep_timer",
                    onClick = { showSleepTimerDialog = true }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.PlayCircleOutline,
                    title = stringResource(R.string.music_setting_bg_playback_title),
                    subtitle = stringResource(R.string.music_setting_bg_playback_sub),
                    checked = state.settings.backgroundPlaybackEnabled,
                    testTag = "music_setting_bg_playback",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(backgroundPlaybackEnabled = enabled) }
                    }
                )
            }
        }

        // 2. CONNECTIONS
        item {
            SettingsGroupCard(title = stringResource(R.string.music_settings_group_connections)) {
                val btSummary = if (state.bluetoothStatus.isBluetoothConnected) {
                    stringResource(R.string.music_bt_connected_fmt, state.bluetoothStatus.bluetoothDeviceNames.joinToString(", "))
                } else {
                    stringResource(R.string.music_bt_output_fmt, activeOutputLabel)
                }
                SettingsActionRow(
                    icon = Icons.Default.BluetoothAudio,
                    title = stringResource(R.string.music_setting_bt_title),
                    subtitle = btSummary,
                    highlightSubtitle = state.bluetoothStatus.isBluetoothConnected,
                    testTag = "music_setting_bluetooth",
                    onClick = { showBluetoothDialog = true }
                )
                SettingsDivider()
                val hpUnplug = stringResource(
                    if (state.settings.pauseOnHeadphoneDisconnect) R.string.music_hp_pause_on_unplug else R.string.music_hp_keep_playing
                )
                val hpConnect = stringResource(
                    if (state.settings.autoPlayOnHeadphoneConnect) R.string.music_hp_auto_play else R.string.music_hp_manual
                )
                val hpSummary = "$hpUnplug • $hpConnect"
                SettingsActionRow(
                    icon = Icons.Default.Headphones,
                    title = stringResource(R.string.music_setting_headphone_title),
                    subtitle = hpSummary,
                    testTag = "music_setting_headphone",
                    onClick = { showHeadphoneDialog = true }
                )
            }
        }

        // 3. DISPLAY
        item {
            SettingsGroupCard(title = stringResource(R.string.music_settings_group_display)) {
                SettingsSwitchRow(
                    icon = Icons.Default.Lyrics,
                    title = stringResource(R.string.music_setting_lyrics_title),
                    subtitle = stringResource(R.string.music_setting_lyrics_sub),
                    checked = state.settings.lyricsDisplayEnabled,
                    testTag = "music_setting_lyrics",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(lyricsDisplayEnabled = enabled) }
                    }
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.FilterList,
                    title = stringResource(R.string.music_setting_library_filters_title),
                    subtitle = if (activeFilterCount == 0) {
                        stringResource(R.string.music_filters_all_tracks_fmt, state.rawTracksCount)
                    } else {
                        stringResource(R.string.music_filters_active_fmt, activeFilterCount, state.allTracks.size, state.rawTracksCount)
                    },
                    highlightSubtitle = activeFilterCount > 0,
                    testTag = "music_setting_library_filters",
                    onClick = { showLibraryFiltersDialog = true }
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.Widgets,
                    title = stringResource(R.string.music_setting_home_widget_title),
                    subtitle = stringResource(R.string.music_setting_home_widget_sub),
                    testTag = "music_setting_home_widget",
                    onClick = {
                        val launched = MusicWidgetUpdater.requestPinMusicWidget(context)
                        onShowMessage(
                            context.getString(
                                if (launched) R.string.music_pin_widget_prompt_opened
                                else R.string.music_pin_widget_manual_hint
                            )
                        )
                    }
                )
            }
        }

        // 4. STORAGE
        item {
            SettingsGroupCard(title = stringResource(R.string.music_settings_group_storage)) {
                SettingsActionRow(
                    icon = Icons.Default.SdStorage,
                    title = stringResource(R.string.music_setting_cache_title),
                    subtitle = StorageDevice.formatBytes(state.musicCacheSizeBytes),
                    showChevron = false,
                    onClick = {}
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.CleaningServices,
                    title = stringResource(R.string.music_setting_clear_cache_title),
                    subtitle = stringResource(R.string.music_setting_clear_cache_sub),
                    testTag = "music_setting_clear_cache",
                    onClick = { showClearCacheConfirm = true }
                )
            }
        }

        // 5. ABOUT
        item {
            SettingsGroupCard(title = stringResource(R.string.music_settings_group_about)) {
                SettingsActionRow(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.music_setting_app_info_title),
                    subtitle = stringResource(R.string.music_setting_app_info_engine),
                    testTag = "music_setting_app_info",
                    onClick = { showAppInfoDialog = true }
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.music_setting_version_title),
                    subtitle = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    showChevron = false,
                    onClick = {}
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Default.SystemUpdate,
                    title = stringResource(R.string.music_setting_check_updates_title),
                    subtitle = updateResult ?: stringResource(R.string.music_setting_check_updates_sub),
                    highlightSubtitle = updateResult != null,
                    testTag = "music_setting_check_updates",
                    onClick = {
                        val msg = onCheckUpdates()
                        updateResult = msg
                        onShowMessage(msg)
                    }
                )
            }
        }
    }

    if (showSleepTimerDialog) {
        val options = listOf(
            0 to stringResource(R.string.music_sleep_timer_off),
            10 to stringResource(R.string.music_sleep_min_fmt, 10),
            15 to stringResource(R.string.music_sleep_min_fmt, 15),
            30 to stringResource(R.string.music_sleep_min_fmt, 30),
            45 to stringResource(R.string.music_sleep_min_fmt, 45),
            60 to stringResource(R.string.music_sleep_min_fmt, 60)
        )
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            title = { Text(stringResource(R.string.music_sleep_timer_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    options.forEach { (mins, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MusicPalette.SurfaceElevated)
                                .clickable {
                                    if (mins == 0) {
                                        onCancelSleepTimer()
                                        onShowMessage(context.getString(R.string.music_sleep_cancelled))
                                    } else {
                                        onSetSleepTimer(mins)
                                        onShowMessage(context.getString(R.string.music_sleep_set_fmt, label))
                                    }
                                    showSleepTimerDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (mins == 0 && state.sleepTimerRemainingSec == null) {
                                Text(stringResource(R.string.music_sleep_active_badge), color = MusicPalette.RedAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    Text(stringResource(R.string.action_close), color = MusicPalette.RedAccent, fontSize = 13.sp)
                }
            }
        )
    }

    if (showBluetoothDialog) {
        AlertDialog(
            onDismissRequest = { showBluetoothDialog = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            title = { Text(stringResource(R.string.music_bluetooth_dialog_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (state.bluetoothStatus.isBluetoothConnected) {
                            stringResource(R.string.music_bt_connected_fmt, state.bluetoothStatus.bluetoothDeviceNames.joinToString(", "))
                        } else {
                            stringResource(R.string.music_bt_output_fmt, activeOutputLabel)
                        },
                        color = MusicPalette.TextSecondary,
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.music_bt_auto_resume), color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.music_bt_resume_on_connect), color = MusicPalette.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = state.settings.bluetoothAutoResume,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(bluetoothAutoResume = enabled) }
                            },
                            colors = musicSwitchColors()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBluetoothDialog = false
                        try {
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        } catch (_: Exception) {
                            onShowMessage(context.getString(R.string.music_bt_open_settings_hint))
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MusicPalette.RedAccent,
                        contentColor = MusicPalette.OnAccent
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(stringResource(R.string.music_bt_button), fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBluetoothDialog = false }) {
                    Text(stringResource(R.string.action_close), color = MusicPalette.TextSecondary, fontSize = 13.sp)
                }
            }
        )
    }

    if (showHeadphoneDialog) {
        AlertDialog(
            onDismissRequest = { showHeadphoneDialog = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            title = { Text(stringResource(R.string.music_headphones_dialog_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.music_hp_pause_on_unplug), color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.music_hp_stop_unplugged), color = MusicPalette.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = state.settings.pauseOnHeadphoneDisconnect,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(pauseOnHeadphoneDisconnect = enabled) }
                            },
                            colors = musicSwitchColors()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.music_hp_auto_play), color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.music_hp_play_on_connect), color = MusicPalette.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = state.settings.autoPlayOnHeadphoneConnect,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoPlayOnHeadphoneConnect = enabled) }
                            },
                            colors = musicSwitchColors()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHeadphoneDialog = false }) {
                    Text(stringResource(R.string.action_done), color = MusicPalette.RedAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showLibraryFiltersDialog) {
        AlertDialog(
            onDismissRequest = { showLibraryFiltersDialog = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            title = { Text(stringResource(R.string.music_library_filters_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterToggleRow(
                        title = stringResource(R.string.music_filter_hide_30s_title),
                        subtitle = stringResource(R.string.music_filter_hide_30s_sub),
                        checked = state.settings.hideShortClipsUnder30s,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(hideShortClipsUnder30s = enabled) }
                        }
                    )
                    FilterToggleRow(
                        title = stringResource(R.string.music_filter_hide_100kb_title),
                        subtitle = stringResource(R.string.music_filter_hide_100kb_sub),
                        checked = state.settings.hideSmallFilesUnder100Kb,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(hideSmallFilesUnder100Kb = enabled) }
                        }
                    )
                    FilterToggleRow(
                        title = stringResource(R.string.music_filter_no_voice_title),
                        subtitle = stringResource(R.string.music_filter_no_voice_sub),
                        checked = state.settings.excludeVoiceRecordings,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(excludeVoiceRecordings = enabled) }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLibraryFiltersDialog = false }) {
                    Text(stringResource(R.string.action_apply), color = MusicPalette.RedAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            textContentColor = MusicPalette.TextSecondary,
            title = { Text(stringResource(R.string.music_clear_cache_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.music_clear_cache_msg_fmt, StorageDevice.formatBytes(state.musicCacheSizeBytes)), fontSize = 14.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        val freed = onClearMusicCache()
                        showClearCacheConfirm = false
                        onShowMessage(
                            if (freed > 0L) context.getString(R.string.music_cleared_bytes_fmt, StorageDevice.formatBytes(freed))
                            else context.getString(R.string.music_cache_already_empty)
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MusicPalette.RedAccent,
                        contentColor = MusicPalette.OnAccent
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(stringResource(R.string.action_clear), fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = MusicPalette.TextSecondary, fontSize = 13.sp)
                }
            }
        )
    }

    if (showAppInfoDialog) {
        val tracksLabel = stringResource(
            if (state.allTracks.size == 1) R.string.music_track_count_one else R.string.music_track_count_many,
            state.allTracks.size
        )
        val playlistsLabel = stringResource(
            if (state.playlists.size == 1) R.string.music_playlist_count_one else R.string.music_playlist_count_many,
            state.playlists.size
        )
        AlertDialog(
            onDismissRequest = { showAppInfoDialog = false },
            containerColor = MusicPalette.SurfaceOpaque,
            titleContentColor = MusicPalette.TextPrimary,
            textContentColor = MusicPalette.TextSecondary,
            title = { Text(stringResource(R.string.music_engine_title), fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(R.string.music_setting_app_info_engine), color = MusicPalette.TextPrimary, fontSize = 14.sp)
                    Text(stringResource(R.string.music_engine_formats), fontSize = 12.sp)
                    Text("$tracksLabel • $playlistsLabel", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppInfoDialog = false }) {
                    Text(stringResource(R.string.action_ok), color = MusicPalette.RedAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title.uppercase(),
            color = MusicPalette.RedAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .musicCardSurface(shape = RoundedCornerShape(14.dp))
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MusicPalette.BorderSubtle.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 12.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MusicPalette.RedAccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MusicPalette.RedAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MusicPalette.TextSecondary, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = musicSwitchColors(),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlightSubtitle: Boolean = false,
    showChevron: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(enabled = showChevron, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MusicPalette.RedAccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MusicPalette.RedAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                color = if (highlightSubtitle) MusicPalette.RedAccent else MusicPalette.TextSecondary,
                fontSize = 12.sp
            )
        }
        if (showChevron) {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MusicPalette.TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FilterToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MusicPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MusicPalette.TextSecondary, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = musicSwitchColors())
    }
}

@Composable
private fun musicSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MusicPalette.OnAccent,
    checkedTrackColor = MusicPalette.RedAccent,
    uncheckedThumbColor = MusicPalette.TextSecondary,
    uncheckedTrackColor = MusicPalette.SurfaceElevated,
    uncheckedBorderColor = MusicPalette.BorderSubtle
)
