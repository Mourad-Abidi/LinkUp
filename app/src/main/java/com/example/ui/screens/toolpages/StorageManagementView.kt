package com.example.ui.screens.toolpages

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.cloud.CloudAccount
import com.example.data.cloud.CloudBrowserUiState
import com.example.data.cloud.CloudConnectionStatus
import com.example.data.cloud.CloudFileItem
import com.example.data.cloud.CloudProvider
import com.example.data.cloud.CloudTransferTask
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageDashboardStats
import com.example.data.model.StorageDevice
import com.example.data.model.StorageScanState
import com.example.data.model.StorageSource
import com.example.ui.components.FileItemRow
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.components.StorageBreakdownDonutDashboard
import com.example.ui.screens.cloud.CloudBrowserBody
import com.example.ui.search.UnifiedSearchEmptyState
import com.example.ui.search.UnifiedSearchMatcher
import com.example.ui.search.UnifiedSearchTypeFilter
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.LightPrimaryBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageManagementScreen(
    managedSource: StorageSource,
    breakdown: Map<FileCategory, Long>,
    storageDevice: StorageDevice?,
    onCleanCache: () -> Unit,
    onBack: () -> Unit,
    dashboardStats: StorageDashboardStats = StorageDashboardStats(),
    scanState: StorageScanState = StorageScanState(),
    onRescan: () -> Unit = {},
    hasStoragePermission: Boolean = true,
    onRequestStoragePermission: () -> Unit = {},
    currentPath: String = "",
    files: List<FileItem> = emptyList(),
    onNavigateToFolder: (String) -> Unit = {},
    onNavigateUp: () -> Boolean = { false },
    onFileClick: (FileItem) -> Unit = {},
    onFileFavoriteToggle: (FileItem) -> Unit = {},
    onFileMoreClick: (FileItem) -> Unit = {},
    onCreateFolder: (String) -> Unit = {},
    onOpenFullBrowser: () -> Unit = {},
    cloudAccount: CloudAccount? = null,
    cloudBrowserState: CloudBrowserUiState = CloudBrowserUiState(),
    cloudTransfers: List<CloudTransferTask> = emptyList(),
    onNavigateIntoCloudFolder: (CloudFileItem) -> Unit = {},
    onNavigateBackCloudFolder: () -> Boolean = { false },
    onNavigateToCloudBreadcrumb: (Int) -> Unit = {},
    onRefreshCloudFolder: () -> Unit = {},
    onReconnectCloudAccount: (CloudAccount) -> Unit = {},
    onOpenCloudFile: (CloudFileItem) -> Unit = {},
    onDownloadCloudFile: (CloudFileItem) -> Unit = {},
    onShareCloudFile: (CloudFileItem) -> Unit = {},
    onUploadCloudUri: (String, Uri, String) -> Unit = { _, _, _ -> },
    onCreateCloudFolder: (String) -> Unit = {},
    onRenameCloudItem: (CloudFileItem, String) -> Unit = { _, _ -> },
    onMoveCloudItem: (CloudFileItem, String) -> Unit = { _, _ -> },
    onCopyCloudItem: (CloudFileItem, String) -> Unit = { _, _ -> },
    onDeleteCloudItem: (CloudFileItem) -> Unit = {},
    onListCloudSubfoldersForPicker: suspend (String, String) -> List<CloudFileItem> = { _, _ -> emptyList() },
    onCancelCloudTransfer: (String) -> Unit = {},
    onDismissCloudTransfer: (String) -> Unit = {},
    onOpenCloudHub: () -> Unit = {},
    externalSearchQuery: String = "",
    externalTypeFilter: UnifiedSearchTypeFilter = UnifiedSearchTypeFilter.ALL,
    onClearExternalSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryAccent = if (isDark) DarkElectricBlue else LightPrimaryBlue

    if (managedSource == StorageSource.GOOGLE_DRIVE) {
        GoogleDriveStorageManagementContent(
            cloudAccount = cloudAccount,
            cloudBrowserState = cloudBrowserState,
            cloudTransfers = cloudTransfers,
            onBack = onBack,
            onNavigateIntoCloudFolder = onNavigateIntoCloudFolder,
            onNavigateBackCloudFolder = onNavigateBackCloudFolder,
            onNavigateToCloudBreadcrumb = onNavigateToCloudBreadcrumb,
            onRefreshCloudFolder = onRefreshCloudFolder,
            onReconnectCloudAccount = onReconnectCloudAccount,
            onOpenCloudFile = onOpenCloudFile,
            onDownloadCloudFile = onDownloadCloudFile,
            onShareCloudFile = onShareCloudFile,
            onUploadCloudUri = onUploadCloudUri,
            onCreateCloudFolder = onCreateCloudFolder,
            onRenameCloudItem = onRenameCloudItem,
            onMoveCloudItem = onMoveCloudItem,
            onCopyCloudItem = onCopyCloudItem,
            onDeleteCloudItem = onDeleteCloudItem,
            onListCloudSubfoldersForPicker = onListCloudSubfoldersForPicker,
            onCancelCloudTransfer = onCancelCloudTransfer,
            onDismissCloudTransfer = onDismissCloudTransfer,
            onOpenCloudHub = onOpenCloudHub,
            externalSearchQuery = externalSearchQuery,
            externalTypeFilter = externalTypeFilter,
            onClearExternalSearch = onClearExternalSearch,
            modifier = modifier
        )
        return
    }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val (pageIcon, pageIconBg, pageTitle) = when (managedSource) {
        StorageSource.SD_CARD -> Triple(
            Icons.Default.SdCard,
            Color(0xFF10B981),
            storageDevice?.volumeLabel?.ifBlank { null } ?: stringResource(R.string.explore_sd_card)
        )
        StorageSource.USB -> Triple(
            Icons.Default.Usb,
            Color(0xFFF97316),
            storageDevice?.volumeLabel?.ifBlank { null } ?: stringResource(R.string.files_source_usb)
        )
        else -> Triple(
            Icons.Default.PhoneAndroid,
            Color(0xFF0284C7),
            stringResource(R.string.explore_internal_storage)
        )
    }

    val rootMountPath = storageDevice?.mountPath?.trimEnd('/').orEmpty()
    val normalizedCurrentPath = currentPath.trimEnd('/')
    val canNavigateUp = normalizedCurrentPath.isNotBlank() &&
        rootMountPath.isNotBlank() &&
        normalizedCurrentPath != rootMountPath &&
        normalizedCurrentPath.startsWith("$rootMountPath/")

    BackHandler(enabled = canNavigateUp) {
        onNavigateUp()
    }

    val isSearchFiltering = externalSearchQuery.isNotBlank() || externalTypeFilter != UnifiedSearchTypeFilter.ALL
    val sortedFiles = remember(files, externalSearchQuery, externalTypeFilter, isSearchFiltering) {
        val filtered = if (isSearchFiltering) {
            files.filter { UnifiedSearchMatcher.matchesFileItem(it, externalSearchQuery, externalTypeFilter) }
        } else {
            files
        }
        filtered.sortedWith(compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    val orderedCategories = listOf(
        Triple(FileCategory.IMAGES, stringResource(R.string.category_images), Color(0xFF10B981)),
        Triple(FileCategory.VIDEOS, stringResource(R.string.category_videos), Color(0xFF8B5CF6)),
        Triple(FileCategory.AUDIO, stringResource(R.string.category_audio), Color(0xFFF59E0B)),
        Triple(FileCategory.DOCUMENTS, stringResource(R.string.category_documents), Color(0xFF0284C7)),
        Triple(FileCategory.PDF, stringResource(R.string.category_pdf), Color(0xFFEF4444)),
        Triple(FileCategory.APK, stringResource(R.string.category_apk), Color(0xFF84CC16)),
        Triple(FileCategory.ARCHIVES, stringResource(R.string.category_archives), Color(0xFFEC4899)),
        Triple(FileCategory.APPLICATIONS, stringResource(R.string.category_applications), Color(0xFF6366F1)),
        Triple(FileCategory.DOWNLOADS, stringResource(R.string.category_downloads), Color(0xFF14B8A6)),
        Triple(FileCategory.OTHER, stringResource(R.string.category_other_files), Color(0xFF64748B))
    )
    val totalIndexed = dashboardStats.totalIndexedBytes.coerceAtLeast(breakdown.values.sum()).coerceAtLeast(1L)

    ToolPageLayout(
        title = pageTitle,
        subtitle = storageDevice?.mountPath?.ifBlank { null } ?: stringResource(R.string.sec_storage_dashboard_sub),
        icon = pageIcon,
        iconBg = pageIconBg,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = onRescan,
                modifier = Modifier.testTag("storage_mgmt_rescan_action")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sec_storage_rescan_desc),
                    tint = primaryAccent
                )
            }
        },
        modifier = modifier.testTag("storage_management_screen_${managedSource.name.lowercase()}")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (storageDevice == null || !storageDevice.isConnected) {
                item {
                    StorageUnavailableBanner(
                        title = stringResource(R.string.storage_mgmt_unavailable_title),
                        description = stringResource(R.string.storage_mgmt_unavailable_desc),
                        actionLabel = stringResource(R.string.action_rescan),
                        onAction = onRescan,
                        accentColor = pageIconBg
                    )
                }
            } else {
                if (!hasStoragePermission) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = primaryAccent.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Storage, contentDescription = null, tint = primaryAccent)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.home_permission_message_default),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = onRequestStoragePermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(R.string.action_grant), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (scanState.isScanning) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = primaryAccent.copy(alpha = 0.10f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(scanState.statusMessage, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                                    Text(stringResource(R.string.storage_files_folders_count, scanState.discoveredFilesCount, scanState.discoveredFoldersCount), fontSize = 11.sp)
                                }
                                LinearProgressIndicator(
                                    progress = { scanState.progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = primaryAccent
                                )
                            }
                        }
                    }
                }

                item {
                    StorageBreakdownDonutDashboard(
                        breakdown = breakdown,
                        storageDevice = storageDevice,
                        dashboardStats = dashboardStats,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRescan,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_rescan), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        if (managedSource == StorageSource.LOCAL) {
                            Button(
                                onClick = onCleanCache,
                                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.sec_storage_clean_cache), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = { showCreateFolderDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("storage_mgmt_new_folder_btn")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.storage_mgmt_new_folder), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenFullBrowser,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("storage_mgmt_full_browser_btn")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.storage_mgmt_open_full_browser), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // Files & Folders browser section for this storage location
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storage_mgmt_files_header")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.storage_mgmt_files_folders_header),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = currentPath.ifBlank { storageDevice.mountPath },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canNavigateUp) {
                                TextButton(
                                    onClick = { onNavigateUp() },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("storage_mgmt_up_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.storage_mgmt_up_folder),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.storage_mgmt_up_folder), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (sortedFiles.isEmpty()) {
                    item {
                        if (isSearchFiltering) {
                            UnifiedSearchEmptyState(
                                query = externalSearchQuery,
                                onClearSearch = onClearExternalSearch,
                                testTag = "storage_mgmt_search_empty"
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier.padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.storage_mgmt_empty_folder),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(sortedFiles, key = { it.path }) { item ->
                        FileItemRow(
                            item = item,
                            isMultiSelectMode = false,
                            isSelected = false,
                            onClick = {
                                if (item.isDirectory) {
                                    onNavigateToFolder(item.path)
                                } else {
                                    onFileClick(item)
                                }
                            },
                            onLongClick = { onFileMoreClick(item) },
                            onFavoriteToggle = { onFileFavoriteToggle(item) },
                            onMoreClick = { onFileMoreClick(item) }
                        )
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.sec_storage_usage_cat), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(R.string.storage_files_folders_count, dashboardStats.totalFilesCount, dashboardStats.totalFoldersCount),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            orderedCategories.forEach { (cat, label, color) ->
                                val bytes = breakdown[cat] ?: 0L
                                val count = dashboardStats.categoryCounts[cat] ?: 0
                                val fraction = (bytes.toFloat() / totalIndexed.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.sec_storage_count_fmt, label, count), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Text(
                                            StorageDevice.formatBytes(bytes),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                        color = color,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = {
                showCreateFolderDialog = false
                newFolderName = ""
            },
            title = { Text(stringResource(R.string.storage_mgmt_new_folder), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(stringResource(R.string.storage_mgmt_new_folder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateFolder(trimmed)
                        }
                        showCreateFolderDialog = false
                        newFolderName = ""
                    }
                ) {
                    Text(stringResource(R.string.documents_create_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateFolderDialog = false
                        newFolderName = ""
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun GoogleDriveStorageManagementContent(
    cloudAccount: CloudAccount?,
    cloudBrowserState: CloudBrowserUiState,
    cloudTransfers: List<CloudTransferTask>,
    onBack: () -> Unit,
    onNavigateIntoCloudFolder: (CloudFileItem) -> Unit,
    onNavigateBackCloudFolder: () -> Boolean,
    onNavigateToCloudBreadcrumb: (Int) -> Unit,
    onRefreshCloudFolder: () -> Unit,
    onReconnectCloudAccount: (CloudAccount) -> Unit,
    onOpenCloudFile: (CloudFileItem) -> Unit,
    onDownloadCloudFile: (CloudFileItem) -> Unit,
    onShareCloudFile: (CloudFileItem) -> Unit,
    onUploadCloudUri: (String, Uri, String) -> Unit,
    onCreateCloudFolder: (String) -> Unit,
    onRenameCloudItem: (CloudFileItem, String) -> Unit,
    onMoveCloudItem: (CloudFileItem, String) -> Unit,
    onCopyCloudItem: (CloudFileItem, String) -> Unit,
    onDeleteCloudItem: (CloudFileItem) -> Unit,
    onListCloudSubfoldersForPicker: suspend (String, String) -> List<CloudFileItem>,
    onCancelCloudTransfer: (String) -> Unit,
    onDismissCloudTransfer: (String) -> Unit,
    onOpenCloudHub: () -> Unit,
    externalSearchQuery: String,
    externalTypeFilter: UnifiedSearchTypeFilter,
    onClearExternalSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val driveColor = Color(CloudProvider.GOOGLE_DRIVE.brandColorHex)
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    val uploadPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val acc = cloudAccount ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            onUploadCloudUri(acc.id, uri, cloudBrowserState.currentFolderId)
        }
    }

    BackHandler(enabled = cloudBrowserState.breadcrumbs.size > 1) {
        onNavigateBackCloudFolder()
    }

    val activeAccount = cloudAccount?.takeIf {
        it.status == CloudConnectionStatus.CONNECTED ||
            it.status == CloudConnectionStatus.REFRESHING ||
            it.needsReauthentication
    }
    val isAvailable = activeAccount != null

    ToolPageLayout(
        title = cloudAccount?.storageName ?: stringResource(R.string.cloud_storage_title),
        subtitle = cloudAccount?.emailOrUsername?.ifBlank { stringResource(R.string.cloud_google_drive_name) }
            ?: stringResource(R.string.cloud_accounts_subtitle_empty),
        icon = Icons.Default.Cloud,
        iconBg = Color(0xFF16A34A),
        onBack = onBack,
        actions = {
            if (isAvailable) {
                IconButton(
                    onClick = { showCreateFolderDialog = true },
                    modifier = Modifier.testTag("storage_mgmt_drive_new_folder")
                ) {
                    Icon(
                        imageVector = Icons.Default.CreateNewFolder,
                        contentDescription = stringResource(R.string.cloud_new_folder),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { uploadPickerLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("storage_mgmt_drive_upload")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = stringResource(R.string.cloud_upload_from_device),
                        tint = driveColor
                    )
                }
                IconButton(
                    onClick = onRefreshCloudFolder,
                    modifier = Modifier.testTag("storage_mgmt_drive_refresh")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        modifier = modifier.testTag("storage_management_screen_google_drive")
    ) {
        if (activeAccount == null) {
            StorageUnavailableBanner(
                title = stringResource(R.string.storage_mgmt_unavailable_title),
                description = stringResource(R.string.storage_mgmt_cloud_unavailable_desc),
                actionLabel = stringResource(R.string.storage_mgmt_open_cloud_hub),
                onAction = onOpenCloudHub,
                accentColor = Color(0xFF16A34A)
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Google Drive Storage Info Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("storage_mgmt_drive_info_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeAccount.displayName.ifBlank { activeAccount.storageName },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeAccount.emailOrUsername,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            GlassmorphicBadge(
                                text = activeAccount.status.label,
                                badgeColor = if (activeAccount.needsReauthentication) MaterialTheme.colorScheme.error else Color(0xFF10B981)
                            )
                        }
                        if (activeAccount.quotaTotalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { activeAccount.usedRatio },
                                color = Color(0xFF16A34A),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Text(
                                text = activeAccount.quotaSummary,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = if (activeAccount.quotaUsedBytes > 0L) {
                                    activeAccount.quotaSummary
                                } else {
                                    stringResource(R.string.storage_mgmt_quota_syncing)
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                CloudBrowserBody(
                    account = activeAccount,
                    browserState = cloudBrowserState,
                    activeTransfers = cloudTransfers,
                    onNavigateIntoFolder = onNavigateIntoCloudFolder,
                    onNavigateToBreadcrumb = onNavigateToCloudBreadcrumb,
                    onRefresh = onRefreshCloudFolder,
                    onReconnectAccount = onReconnectCloudAccount,
                    onOpenFile = onOpenCloudFile,
                    onDownloadFile = onDownloadCloudFile,
                    onShareFile = onShareCloudFile,
                    onUploadSelectedUri = { uri, folderId ->
                        onUploadCloudUri(activeAccount.id, uri, folderId)
                    },
                    onCreateFolder = onCreateCloudFolder,
                    onRenameItem = onRenameCloudItem,
                    onMoveItem = onMoveCloudItem,
                    onCopyItem = onCopyCloudItem,
                    onDeleteItem = onDeleteCloudItem,
                    onListSubfoldersForPicker = onListCloudSubfoldersForPicker,
                    onCancelTransfer = onCancelCloudTransfer,
                    onDismissTransfer = onDismissCloudTransfer,
                    showInlineToolbar = true,
                    onNavigateUpFolder = onNavigateBackCloudFolder,
                    externalShowCreateFolderDialog = showCreateFolderDialog,
                    onExternalDismissCreateFolderDialog = { showCreateFolderDialog = false },
                    externalTriggerUpload = { uploadPickerLauncher.launch(arrayOf("*/*")) },
                    externalTriggerCreateFolder = { showCreateFolderDialog = true },
                    externalSearchQuery = externalSearchQuery,
                    externalTypeFilter = externalTypeFilter,
                    onClearExternalSearch = onClearExternalSearch,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StorageUnavailableBanner(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    accentColor: Color
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_mgmt_unavailable_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}
