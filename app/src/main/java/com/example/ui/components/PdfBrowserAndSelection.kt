package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.StorageScannerEngine
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageSource
import com.example.data.model.formatSize
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.LocalAppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfSelectionPanel(
    indexedPdfs: List<FileItem>,
    selectedPdfs: List<FileItem>,
    onSelectionChanged: (List<FileItem>) -> Unit,
    initialBrowsePath: String = "",
    listDirectoryItems: (suspend (String) -> List<FileItem>)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val accent = LocalAppPreferences.current.accentColor
    val scope = rememberCoroutineScope()

    var showFolderBrowser by remember { mutableStateOf(false) }
    var browsePath by remember(initialBrowsePath) {
        mutableStateOf(
            initialBrowsePath.ifBlank {
                indexedPdfs.firstOrNull()?.parentDirectory
                    ?: android.os.Environment.getExternalStorageDirectory().absolutePath
            }
        )
    }
    var folderEntries by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoadingFolder by remember { mutableStateOf(false) }
    var importedSafPdfs by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    val allKnownPdfs = remember(indexedPdfs, importedSafPdfs) {
        (importedSafPdfs + indexedPdfs)
            .filter { !it.isDirectory && (it.extension.equals("pdf", true) || it.name.endsWith(".pdf", true)) }
            .distinctBy { it.path }
    }

    LaunchedEffect(showFolderBrowser, browsePath, listDirectoryItems) {
        if (showFolderBrowser) {
            isLoadingFolder = true
            folderEntries = withContext(Dispatchers.IO) {
                val listed = if (listDirectoryItems != null) {
                    listDirectoryItems(browsePath)
                } else {
                    val dir = File(browsePath)
                    dir.listFiles()?.mapNotNull { f ->
                        if (f.isDirectory) {
                            FileItem(
                                id = "dir_${f.absolutePath.hashCode()}",
                                name = f.name,
                                path = f.absolutePath,
                                sizeBytes = 0L,
                                modifiedTime = f.lastModified(),
                                isDirectory = true,
                                extension = "",
                                category = FileCategory.OTHER,
                                source = StorageSource.LOCAL,
                                mimeType = "inode/directory",
                                parentDirectory = f.parent.orEmpty()
                            )
                        } else if (f.extension.equals("pdf", true)) {
                            FileItem(
                                id = "pdf_${f.absolutePath.hashCode()}",
                                name = f.name,
                                path = f.absolutePath,
                                sizeBytes = f.length(),
                                modifiedTime = f.lastModified(),
                                isDirectory = false,
                                extension = "pdf",
                                category = FileCategory.PDF,
                                source = StorageSource.LOCAL,
                                mimeType = "application/pdf",
                                parentDirectory = f.parent.orEmpty()
                            )
                        } else null
                    }?.sortedWith(compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
                        ?: emptyList()
                }
                listed.filter { it.isDirectory || it.extension.equals("pdf", true) || it.name.endsWith(".pdf", true) }
            }
            isLoadingFolder = false
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    uris.mapNotNull { importPdfUriToReadableFileItem(context, it) }
                }
                if (imported.isNotEmpty()) {
                    importedSafPdfs = (imported + importedSafPdfs).distinctBy { it.path }
                    val mergedSelection = (selectedPdfs + imported).distinctBy { it.path }
                    onSelectionChanged(mergedSelection)
                }
            }
        }
    }

    val visiblePdfs = remember(showFolderBrowser, folderEntries, allKnownPdfs) {
        if (showFolderBrowser) folderEntries.filter { !it.isDirectory }
        else allKnownPdfs
    }
    val selectedPaths = remember(selectedPdfs) { selectedPdfs.mapTo(HashSet()) { it.path } }
    val allVisibleSelected = visiblePdfs.isNotEmpty() && visiblePdfs.all { it.path in selectedPaths }
    val totalSelectedBytes = selectedPdfs.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pdf_selection_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Source Switcher & Pick PDF Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassmorphicLabel(
                text = stringResource(R.string.pdf_source_all_fmt, allKnownPdfs.size),
                isSelected = !showFolderBrowser,
                accentColor = accent,
                fontSize = 11.sp,
                horizontalPadding = 10.dp,
                verticalPadding = 8.dp,
                modifier = Modifier.testTag("pdf_source_all_tab"),
                onClick = { showFolderBrowser = false }
            )
            GlassmorphicLabel(
                text = stringResource(R.string.pdf_source_folders),
                isSelected = showFolderBrowser,
                accentColor = accent,
                fontSize = 11.sp,
                horizontalPadding = 10.dp,
                verticalPadding = 8.dp,
                modifier = Modifier.testTag("pdf_source_folders_tab"),
                onClick = { showFolderBrowser = true }
            )
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = { safLauncher.launch(arrayOf("application/pdf")) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("pdf_saf_picker_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.pdf_browse_files_btn), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Selection Summary + Select All / Deselect All
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedPdfs.isEmpty()) {
                        stringResource(R.string.pdf_none_selected_hint)
                    } else {
                        stringResource(R.string.pdf_selected_summary_fmt, selectedPdfs.size, formatSize(totalSelectedBytes))
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selectedPdfs.isNotEmpty()) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (visiblePdfs.isNotEmpty()) {
                TextButton(
                    onClick = {
                        if (allVisibleSelected) {
                            val visibleSet = visiblePdfs.mapTo(HashSet()) { it.path }
                            onSelectionChanged(selectedPdfs.filterNot { it.path in visibleSet })
                        } else {
                            onSelectionChanged((selectedPdfs + visiblePdfs).distinctBy { it.path })
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pdf_select_all_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.SelectAll,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (allVisibleSelected) R.string.pdf_deselect_all else R.string.pdf_select_all
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
        }

        // Removable Selected PDFs Chips
        if (selectedPdfs.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_selected_chips_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(selectedPdfs, key = { "chip_${it.path}" }) { pdf ->
                    InputChip(
                        selected = true,
                        onClick = { onSelectionChanged(selectedPdfs.filterNot { it.path == pdf.path }) },
                        label = {
                            Text(
                                text = pdf.name,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.pdf_remove_file_desc, pdf.name),
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        modifier = Modifier.testTag("pdf_selected_chip_${pdf.name}")
                    )
                }
            }
        }

        // Folder Breadcrumb when browsing folders
        if (showFolderBrowser) {
            val parentDir = remember(browsePath) { File(browsePath).parentFile }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (parentDir != null && parentDir.canRead()) {
                                browsePath = parentDir.absolutePath
                            }
                        },
                        enabled = parentDir != null && parentDir.canRead(),
                        modifier = Modifier.testTag("pdf_folder_up_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.documents_parent_folder_desc)
                        )
                    }
                    Text(
                        text = browsePath,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Scrollable Browser List
        val browserEntries = if (showFolderBrowser) folderEntries else visiblePdfs
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isDark) Color(0xFF0E1D34).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.78f),
            border = BorderStroke(0.8.dp, if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.4f) else Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 230.dp)
        ) {
            if (isLoadingFolder) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(28.dp))
                }
            } else if (browserEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.pdf_none_indexed),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_browser_list"),
                    contentPadding = PaddingValues(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(browserEntries, key = { it.path }) { entry ->
                        if (entry.isDirectory) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { browsePath = entry.path }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                    .testTag("pdf_folder_row_${entry.name}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = entry.name,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = entry.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            val isChecked = entry.path in selectedPaths
                            val toggle: () -> Unit = {
                                if (isChecked) {
                                    onSelectionChanged(selectedPdfs.filterNot { it.path == entry.path })
                                } else {
                                    onSelectionChanged((selectedPdfs + entry).distinctBy { it.path })
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isChecked) accent.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable(onClick = toggle)
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("pdf_item_row_${entry.name}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { toggle() },
                                    colors = CheckboxDefaults.colors(checkedColor = accent),
                                    modifier = Modifier.testTag("pdf_checkbox_${entry.name}")
                                )
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        fontSize = 13.sp,
                                        fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.formattedSize} • ${entry.parentDirectory.ifBlank { entry.path }}",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfDestinationFolderCard(
    destinationDir: File,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val accent = LocalAppPreferences.current.accentColor

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) Color(0xFF10203A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(0.8.dp, if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.45f) else Color(0xFFE2E8F0)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pdf_output_folder_label),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = destinationDir.absolutePath,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onChangeFolderClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("pdf_choose_dest_folder_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_change),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }
    }
}

private fun importPdfUriToReadableFileItem(context: Context, uri: Uri): FileItem? {
    return try {
        var displayName = "imported_${System.currentTimeMillis()}.pdf"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val raw = cursor.getString(idx)
                    if (!raw.isNullOrBlank()) displayName = raw
                }
            }
        }
        val safeName = if (displayName.endsWith(".pdf", ignoreCase = true)) displayName else "$displayName.pdf"
        val cacheFolder = File(context.cacheDir, "pdf_imports").apply { mkdirs() }
        val targetFile = File(cacheFolder, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { out ->
                input.copyTo(out)
            }
        } ?: return null
        if (!targetFile.exists() || targetFile.length() == 0L) return null
        FileItem(
            id = "saf_pdf_${targetFile.absolutePath.hashCode()}",
            name = safeName,
            path = targetFile.absolutePath,
            sizeBytes = targetFile.length(),
            modifiedTime = targetFile.lastModified(),
            isDirectory = false,
            extension = "pdf",
            category = FileCategory.PDF,
            source = StorageSource.LOCAL,
            mimeType = StorageScannerEngine.detectMimeType(safeName, "pdf", null),
            contentUriString = uri.toString(),
            parentDirectory = targetFile.parent.orEmpty()
        )
    } catch (_: Exception) {
        null
    }
}
