package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.util.AppFormatting
import com.example.util.LocalAppPreferences

internal fun compactFolderColumnCount(maxWidth: Dp): Int = when {
    maxWidth >= 320.dp -> 6
    maxWidth >= 250.dp -> 5
    maxWidth >= 190.dp -> 4
    else -> 3
}

/**
 * FileListScreen displaying files and folders in a responsive LazyVerticalGrid.
 */
@Composable
fun FileListScreen(
    currentPath: String,
    files: List<FileItem>,
    onFileClick: (FileItem) -> Unit,
    onFolderClick: (FileItem) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit = {},
    highlightedFilePath: String? = null,
    onClearHighlightedFile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("file_list_screen")
    ) {
        if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = stringResource(R.string.files_empty_directory_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.files_folder_empty),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.files_no_subdirs),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                val gridState = rememberLazyGridState()
                val normalizedHighlight = highlightedFilePath?.trim()?.trimEnd('/')
                LaunchedEffect(normalizedHighlight, files) {
                    if (!normalizedHighlight.isNullOrBlank() && files.isNotEmpty()) {
                        val idx = files.indexOfFirst {
                            it.path.trim().trimEnd('/').equals(normalizedHighlight, ignoreCase = true)
                        }
                        if (idx >= 0) {
                            gridState.animateScrollToItem(idx)
                        }
                    }
                }
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columnCount = remember(maxWidth) { compactFolderColumnCount(maxWidth) }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columnCount),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("file_list_grid")
                    ) {
                        items(
                            items = files,
                            key = { it.id },
                            contentType = { if (it.isDirectory) "folder" else "file" }
                        ) { item ->
                            val isTargetHighlighted = !normalizedHighlight.isNullOrBlank() &&
                                item.path.trim().trimEnd('/').equals(normalizedHighlight, ignoreCase = true)
                            FileFolderGridItem(
                                item = item,
                                isHighlighted = isTargetHighlighted,
                                onClick = {
                                    if (isTargetHighlighted) onClearHighlightedFile()
                                    if (item.isDirectory) {
                                        onFolderClick(item)
                                    } else {
                                        onFileClick(item)
                                    }
                                }
                            )
                        }
                    }
                }
            }
    }
}

/**
 * Grid Item representing a File or Folder with icon, title, and metadata.
 */
@Composable
fun FileFolderGridItem(
    item: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val primaryAccent = LocalAppPreferences.current.accentColor
    // 70% transparent glassmorphism in light mode
    val cardBg = when {
        isHighlighted -> primaryAccent.copy(alpha = if (isDark) 0.28f else 0.22f)
        isDark -> Color(0xFF131F33)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.30f)
    }
    val borderColor = when {
        isHighlighted -> primaryAccent
        isDark -> Color(0xFF1E293B)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.85f)
    }

    val (iconVector, iconColor, bgTint) = when {
        item.isDirectory -> Triple(Icons.Default.Folder, Color(0xFF3B82F6), Color(0xFF3B82F6).copy(alpha = 0.15f))
        item.category == FileCategory.IMAGES -> Triple(Icons.Default.Image, Color(0xFF10B981), Color(0xFF10B981).copy(alpha = 0.15f))
        item.category == FileCategory.VIDEOS -> Triple(Icons.Default.Movie, Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.15f))
        item.category == FileCategory.AUDIO -> Triple(Icons.Default.MusicNote, Color(0xFFF59E0B), Color(0xFFF59E0B).copy(alpha = 0.15f))
        item.category == FileCategory.DOCUMENTS -> Triple(Icons.Default.Description, Color(0xFF0284C7), Color(0xFF0284C7).copy(alpha = 0.15f))
        item.category == FileCategory.PDF -> Triple(Icons.Default.PictureAsPdf, Color(0xFFEF4444), Color(0xFFEF4444).copy(alpha = 0.15f))
        item.category == FileCategory.APK -> Triple(Icons.Default.Android, Color(0xFF84CC16), Color(0xFF84CC16).copy(alpha = 0.15f))
        item.category == FileCategory.ARCHIVES -> Triple(Icons.Default.FolderZip, Color(0xFFEC4899), Color(0xFFEC4899).copy(alpha = 0.15f))
        item.category == FileCategory.APPLICATIONS -> Triple(Icons.Default.Apps, Color(0xFF6366F1), Color(0xFF6366F1).copy(alpha = 0.15f))
        item.category == FileCategory.DOWNLOADS -> Triple(Icons.Default.Download, Color(0xFF14B8A6), Color(0xFF14B8A6).copy(alpha = 0.15f))
        item.isInVault -> Triple(Icons.Default.Lock, Color(0xFFEF4444), Color(0xFFEF4444).copy(alpha = 0.15f))
        else -> Triple(Icons.Default.InsertDriveFile, Color(0xFF64748B), Color(0xFF64748B).copy(alpha = 0.15f))
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(if (isHighlighted) 1.5.dp else 0.75.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(
                when {
                    isHighlighted -> "highlighted_file_grid_item_${item.name}"
                    item.isDirectory -> "folder_grid_item_${item.name}"
                    else -> "file_grid_item_${item.name}"
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = item.name,
                    tint = iconColor,
                    modifier = Modifier
                        .size(if (item.isDirectory) 24.dp else 20.dp)
                        .then(
                            if (item.isDirectory) Modifier.testTag("folder_grid_icon_${item.name}")
                            else Modifier
                        )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            val appPrefs = LocalAppPreferences.current
            val displayName = if (item.isDirectory) {
                item.name
            } else {
                AppFormatting.formatDisplayFileName(item, appPrefs.showFileExtensions)
            }
            Text(
                text = displayName,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                lineHeight = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 1.dp)
            )
        }
    }
}
