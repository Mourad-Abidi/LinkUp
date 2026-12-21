package com.example.ui.screens.toolpages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.RecentFileEntity
import com.example.data.local.RecentFilesFilter
import com.example.data.local.RecentFilesRepository
import com.example.data.local.RecentFilesSort
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.ui.components.GlassmorphicLabel
import com.example.ui.components.LocalUnifiedShareHandler
import com.example.ui.components.getFileIcon
import com.example.ui.search.UnifiedSearchEmptyState
import com.example.ui.search.UnifiedSearchMatcher
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.AppFormatting
import com.example.util.LocalAppPreferences
import java.io.File

@Composable
fun RecentFilesScreen(
    recentEntries: List<RecentFileEntity>,
    onBack: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onShareFile: (FileItem) -> Unit = {},
    onRenameFile: (FileItem, String) -> Unit,
    onDeleteFile: (FileItem) -> Unit,
    onOpenByPath: (FileItem) -> Unit,
    onClearHistory: () -> Unit,
    externalSearchQuery: String = "",
    onClearExternalSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val appPrefs = LocalAppPreferences.current
    val accent = appPrefs.accentColor
    val unifiedShareHandler = LocalUnifiedShareHandler.current

    var selectedFilter by remember { mutableStateOf(RecentFilesFilter.ALL) }
    var selectedSort by remember { mutableStateOf(RecentFilesSort.RECENTLY_ACCESSED) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<FileItem?>(null) }
    var detailsTarget by remember { mutableStateOf<RecentFileEntity?>(null) }

    val filteredEntries = remember(recentEntries, selectedFilter, selectedSort, externalSearchQuery) {
        val base = recentEntries.filter { entry ->
            val asItem = entry.toFileItem()
            val matchesFilter = RecentFilesRepository.matchesRecentFilter(asItem, selectedFilter)
            val matchesSearch = if (externalSearchQuery.isBlank()) {
                true
            } else {
                UnifiedSearchMatcher.matchesAnyField(
                    externalSearchQuery,
                    entry.name,
                    entry.path,
                    entry.extension
                )
            }
            matchesFilter && matchesSearch
        }

        when (selectedSort) {
            RecentFilesSort.RECENTLY_ACCESSED -> base.sortedByDescending { it.accessedTime }
            RecentFilesSort.RECENTLY_MODIFIED -> base.sortedByDescending { it.modifiedTime }
            RecentFilesSort.NAME -> base.sortedBy { it.name.lowercase() }
            RecentFilesSort.FILE_TYPE -> base.sortedWith(
                compareBy<RecentFileEntity> { it.extension.lowercase() }.thenBy { it.name.lowercase() }
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("recent_files_screen")
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("recent_files_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recent_files_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.recent_files_count_fmt, filteredEntries.size),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier.testTag("recent_files_sort_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.recent_files_sort_desc),
                        tint = accent
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    RecentFilesSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(sortLabelRes(option))) },
                            leadingIcon = {
                                if (selectedSort == option) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = accent
                                    )
                                }
                            },
                            modifier = Modifier.testTag("recent_files_sort_${option.name.lowercase()}"),
                            onClick = {
                                selectedSort = option
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            if (recentEntries.isNotEmpty()) {
                IconButton(
                    onClick = { showClearHistoryDialog = true },
                    modifier = Modifier.testTag("recent_files_clear_history_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = stringResource(R.string.recent_files_clear_history),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Fixed Top Filter Row (All, Images, Videos, Music, Documents, PDFs, Archives, Applications, Other files)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("recent_files_filter_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(RecentFilesFilter.entries) { filter ->
                val isSelected = selectedFilter == filter
                GlassmorphicLabel(
                    text = stringResource(filterLabelRes(filter)),
                    isSelected = isSelected,
                    accentColor = accent,
                    fontSize = 12.sp,
                    horizontalPadding = 12.dp,
                    verticalPadding = 8.dp,
                    modifier = Modifier.testTag("recent_filter_${filter.name.lowercase()}"),
                    onClick = { selectedFilter = filter }
                )
            }
        }

        if (filteredEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (externalSearchQuery.isNotBlank()) {
                    UnifiedSearchEmptyState(
                        query = externalSearchQuery,
                        onClearSearch = onClearExternalSearch,
                        testTag = "recent_files_search_empty_state"
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("recent_files_empty_state")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.65f),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = stringResource(R.string.recent_files_empty_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.recent_files_empty_desc),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("recent_files_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filteredEntries,
                    key = { it.normalizedPath }
                ) { entry ->
                    val asItem = remember(entry) { entry.toFileItem() }
                    RecentFileHistoryRow(
                        entry = entry,
                        fileItem = asItem,
                        isDark = isDark,
                        accent = accent,
                        onClick = { onOpenFile(asItem) },
                        onOpen = { onOpenFile(asItem) },
                        onShare = {
                            if (unifiedShareHandler != null) {
                                unifiedShareHandler.invoke(listOf(asItem))
                            } else {
                                onShareFile(asItem)
                            }
                        },
                        onRename = {
                            renameText = asItem.name
                            renameTarget = asItem
                        },
                        onDelete = { deleteTarget = asItem },
                        onOpenByPath = { onOpenByPath(asItem) },
                        onViewDetails = { detailsTarget = entry }
                    )
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text(stringResource(R.string.recent_files_clear_history_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.recent_files_clear_history_msg)) },
            confirmButton = {
                TextButton(
                    modifier = Modifier.testTag("recent_files_confirm_clear_btn"),
                    onClick = {
                        showClearHistoryDialog = false
                        onClearHistory()
                    }
                ) {
                    Text(
                        stringResource(R.string.recent_files_clear_action),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.documents_menu_rename), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        renameTarget = null
                        if (trimmed.isNotEmpty() && trimmed != target.name) {
                            onRenameFile(target, trimmed)
                        }
                    }
                ) {
                    Text(stringResource(R.string.documents_menu_rename), color = accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.files_move_trash_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.comp_move_trash_single_msg, target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteFile(target)
                    }
                ) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    detailsTarget?.let { entry ->
        val accessedFormatted = AppFormatting.formatDateTime(
            entry.accessedTime,
            appPrefs.dateFormatPattern,
            appPrefs.is24HourTime,
            appPrefs.languageTag
        )
        val modifiedFormatted = AppFormatting.formatDateTime(
            entry.modifiedTime,
            appPrefs.dateFormatPattern,
            appPrefs.is24HourTime,
            appPrefs.languageTag
        )
        val asItem = entry.toFileItem()
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            title = { Text(stringResource(R.string.comp_action_file_properties), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecentDetailRow(stringResource(R.string.detail_name), entry.name)
                    RecentDetailRow(stringResource(R.string.comp_prop_full_path), entry.path)
                    RecentDetailRow(stringResource(R.string.comp_prop_size), asItem.formattedSize)
                    RecentDetailRow(stringResource(R.string.comp_prop_mime_type), entry.mimeType)
                    RecentDetailRow(stringResource(R.string.recent_files_last_accessed), accessedFormatted)
                    RecentDetailRow(stringResource(R.string.comp_prop_modified), modifiedFormatted)
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) {
                    Text(stringResource(R.string.action_ok), color = accent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun RecentFileHistoryRow(
    entry: RecentFileEntity,
    fileItem: FileItem,
    isDark: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpenByPath: () -> Unit,
    onViewDetails: () -> Unit
) {
    val context = LocalContext.current
    val appPrefs = LocalAppPreferences.current
    val (icon, iconColor) = getFileIcon(fileItem)
    val displayName = AppFormatting.formatDisplayFileName(fileItem, appPrefs.showFileExtensions)
    val timestampText = AppFormatting.formatDateTime(
        entry.accessedTime,
        appPrefs.dateFormatPattern,
        appPrefs.is24HourTime,
        appPrefs.languageTag
    )
    var showMenu by remember { mutableStateOf(false) }

    val showThumbnail = (fileItem.category == FileCategory.IMAGES || fileItem.category == FileCategory.VIDEOS) &&
        File(fileItem.path).exists()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF10203A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(
            0.8.dp,
            if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.45f) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("recent_file_row_${entry.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (showThumbnail) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(fileItem.contentUriString ?: File(fileItem.path))
                            .crossfade(true)
                            .build(),
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
                            }
                        }
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = displayName,
                        tint = iconColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.parentDirectory.ifBlank { entry.path },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (appPrefs.displayFileSizes) {
                        Text(
                            text = fileItem.formattedSize,
                            fontSize = 11.sp,
                            color = accent,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "•",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = timestampText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("recent_file_more_${entry.name}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.documents_options_for_desc, entry.name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.documents_menu_open)) },
                        leadingIcon = { Icon(Icons.Default.OpenInNew, contentDescription = null) },
                        onClick = { showMenu = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open_by_path)) },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null, tint = accent) },
                        modifier = Modifier.testTag("recent_menu_open_by_path_${entry.name}"),
                        onClick = { showMenu = false; onOpenByPath() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.documents_menu_share)) },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        modifier = Modifier.testTag("recent_menu_share_${entry.name}"),
                        onClick = { showMenu = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.documents_menu_rename)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = { showMenu = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.recent_files_view_details)) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                        onClick = { showMenu = false; onViewDetails() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { showMenu = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentDetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun filterLabelRes(filter: RecentFilesFilter): Int = when (filter) {
    RecentFilesFilter.ALL -> R.string.downloads_filter_all
    RecentFilesFilter.IMAGES -> R.string.downloads_filter_images
    RecentFilesFilter.VIDEOS -> R.string.downloads_filter_videos
    RecentFilesFilter.MUSIC -> R.string.downloads_filter_music
    RecentFilesFilter.DOCUMENTS -> R.string.downloads_filter_documents
    RecentFilesFilter.PDFS -> R.string.recent_filter_pdfs
    RecentFilesFilter.ARCHIVES -> R.string.downloads_filter_archives
    RecentFilesFilter.APPLICATIONS -> R.string.downloads_filter_apks
    RecentFilesFilter.OTHER -> R.string.downloads_filter_other
}

private fun sortLabelRes(sort: RecentFilesSort): Int = when (sort) {
    RecentFilesSort.RECENTLY_ACCESSED -> R.string.recent_sort_accessed
    RecentFilesSort.RECENTLY_MODIFIED -> R.string.recent_sort_modified
    RecentFilesSort.NAME -> R.string.sort_name
    RecentFilesSort.FILE_TYPE -> R.string.sort_type
}
