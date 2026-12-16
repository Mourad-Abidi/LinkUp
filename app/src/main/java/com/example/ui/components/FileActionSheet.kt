package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FileItem
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.AppFormatting
import com.example.util.LocalAppPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionSheet(
    fileItem: FileItem?,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onOpen: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit,
    onRename: (FileItem, String) -> Unit,
    onDelete: (FileItem) -> Unit,
    onFavoriteToggle: (FileItem) -> Unit,
    onMoveToVault: (FileItem) -> Unit,
    onExtract: (FileItem) -> Unit,
    onCompressToZip: (FileItem) -> Unit = {},
    onHide: (FileItem) -> Unit = {},
    onCopy: (FileItem) -> Unit = {},
    onCut: (FileItem) -> Unit = {},
    onMoveToTrash: (FileItem) -> Unit = {},
    onUploadToCloud: (FileItem) -> Unit = {},
    onOpenWith: (FileItem) -> Unit = {},
    onOpenByPath: (FileItem) -> Unit = {},
    showUploadToCloud: Boolean = true,
    confirmBeforeDelete: Boolean = true
) {
    if (fileItem == null) return

    val appPrefs = LocalAppPreferences.current
    val primaryAccent = appPrefs.accentColor
    val displayName = AppFormatting.formatDisplayFileName(fileItem, appPrefs.showFileExtensions)

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(fileItem) { mutableStateOf(fileItem.name) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val (icon, iconColor) = getFileIcon(fileItem)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("file_action_sheet")
        ) {
            // Header: Icon + Name + Size
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (appPrefs.displayFileSizes) "${fileItem.formattedSize} • ${fileItem.path}" else fileItem.path,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(8.dp))

            // Action Items
            SheetActionItem(
                label = stringResource(R.string.documents_menu_open),
                icon = Icons.Default.OpenInNew,
                onClick = { onDismiss(); onOpen(fileItem) }
            )

            if (!fileItem.isDirectory && com.example.util.ImageIntentHelper.isImageFileItem(fileItem)) {
                SheetActionItem(
                    label = stringResource(R.string.action_open_with),
                    icon = Icons.Default.OpenInNew,
                    iconTint = primaryAccent,
                    modifier = Modifier.testTag("file_action_sheet_open_with"),
                    onClick = { onDismiss(); onOpenWith(fileItem) }
                )
            }

            SheetActionItem(
                label = stringResource(R.string.action_open_by_path),
                icon = Icons.Default.FolderOpen,
                iconTint = primaryAccent,
                modifier = Modifier.testTag("file_action_sheet_open_by_path"),
                onClick = { onDismiss(); onOpenByPath(fileItem) }
            )

            SheetActionItem(
                label = stringResource(R.string.documents_menu_share),
                icon = Icons.Default.Share,
                modifier = Modifier.testTag("file_action_sheet_share"),
                onClick = { onDismiss(); onShare(fileItem) }
            )

            SheetActionItem(
                label = stringResource(R.string.files_copy),
                icon = Icons.Default.ContentCopy,
                onClick = { onDismiss(); onCopy(fileItem) }
            )

            SheetActionItem(
                label = stringResource(R.string.documents_menu_move),
                icon = Icons.Default.DriveFileMove,
                onClick = { onDismiss(); onCut(fileItem) }
            )

            SheetActionItem(
                label = stringResource(R.string.documents_menu_rename),
                icon = Icons.Default.Edit,
                onClick = { showRenameDialog = true }
            )

            SheetActionItem(
                label = stringResource(if (fileItem.isFavorite) R.string.favorites_remove else R.string.documents_reader_menu_add_favorite),
                icon = if (fileItem.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                iconTint = if (fileItem.isFavorite) Color(0xFFFFB300) else null,
                onClick = { onDismiss(); onFavoriteToggle(fileItem) }
            )

            if (!fileItem.isDirectory && showUploadToCloud) {
                SheetActionItem(
                    label = stringResource(R.string.comp_action_upload_cloud),
                    icon = Icons.Default.CloudUpload,
                    iconTint = Color(0xFF06B6D4),
                    onClick = { onDismiss(); onUploadToCloud(fileItem) }
                )
            }

            if (!fileItem.isDirectory) {
                SheetActionItem(
                    label = stringResource(R.string.comp_action_move_vault),
                    icon = Icons.Default.Lock,
                    iconTint = Color(0xFF7857FF),
                    onClick = { onDismiss(); onMoveToVault(fileItem) }
                )
            }

            SheetActionItem(
                label = stringResource(R.string.files_compress_zip),
                icon = Icons.Default.FolderZip,
                iconTint = Color(0xFF10B981),
                onClick = { onDismiss(); onCompressToZip(fileItem) }
            )

            if (fileItem.extension.lowercase() in listOf("zip", "rar", "7z", "tar", "gz")) {
                SheetActionItem(
                    label = stringResource(R.string.files_extract_zip),
                    icon = Icons.Default.FolderZip,
                    iconTint = Color(0xFF00A8FF),
                    onClick = { onDismiss(); onExtract(fileItem) }
                )
            }

            SheetActionItem(
                label = stringResource(R.string.files_hide),
                icon = Icons.Default.VisibilityOff,
                iconTint = Color(0xFF64748B),
                onClick = { onDismiss(); onHide(fileItem) }
            )

            SheetActionItem(
                label = stringResource(R.string.comp_action_file_properties),
                icon = Icons.Default.Info,
                onClick = { showDetailsDialog = true }
            )

            SheetActionItem(
                label = stringResource(R.string.files_move_to_trash),
                icon = Icons.Default.DeleteOutline,
                iconTint = MaterialTheme.colorScheme.error,
                onClick = {
                    if (confirmBeforeDelete) {
                        showDeleteConfirmDialog = true
                    } else {
                        onDismiss()
                        onMoveToTrash(fileItem)
                    }
                }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Rename Dialog
    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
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
                        showRenameDialog = false
                        onDismiss()
                        onRename(fileItem, renameText)
                    }
                ) {
                    Text(stringResource(R.string.documents_menu_rename), color = primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Details Dialog
    if (showDetailsDialog) {
        val dateFormatted = AppFormatting.formatDateTime(
            fileItem.modifiedTime,
            appPrefs.dateFormatPattern,
            appPrefs.is24HourTime,
            appPrefs.languageTag
        )
        AlertDialog(
            onDismissRequest = { showDetailsDialog = false },
            title = { Text(stringResource(R.string.comp_action_file_properties), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    DetailRow(label = stringResource(R.string.detail_name), value = fileItem.name)
                    DetailRow(label = stringResource(R.string.comp_prop_category), value = stringResource(fileItem.category.displayNameRes))
                    DetailRow(label = stringResource(R.string.comp_prop_full_path), value = fileItem.path)
                    if (fileItem.parentDirectory.isNotBlank()) {
                        DetailRow(label = stringResource(R.string.comp_prop_parent_dir), value = fileItem.parentDirectory)
                    }
                    if (!fileItem.contentUriString.isNullOrBlank()) {
                        DetailRow(label = stringResource(R.string.comp_prop_content_uri), value = fileItem.contentUriString)
                    }
                    DetailRow(
                        label = stringResource(R.string.comp_prop_size),
                        value = if (fileItem.isDirectory) {
                            stringResource(R.string.files_folder_badge)
                        } else {
                            stringResource(R.string.documents_size_bytes_fmt, fileItem.formattedSize, fileItem.sizeBytes)
                        }
                    )
                    DetailRow(label = stringResource(R.string.comp_prop_mime_type), value = fileItem.mimeType)
                    DetailRow(
                        label = stringResource(R.string.comp_prop_extension),
                        value = if (fileItem.isDirectory) {
                            stringResource(R.string.comp_prop_directory)
                        } else {
                            fileItem.extension.ifBlank { stringResource(R.string.comp_prop_none) }
                        }
                    )
                    DetailRow(label = stringResource(R.string.comp_prop_modified), value = dateFormatted)
                    DetailRow(
                        label = stringResource(R.string.comp_prop_hidden),
                        value = stringResource(if (fileItem.isHidden) R.string.comp_yes else R.string.comp_no)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetailsDialog = false; onDismiss() }) {
                    Text(stringResource(R.string.action_ok), color = primaryAccent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Move to Trash Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.files_move_trash_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.comp_move_trash_single_msg, fileItem.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDismiss()
                        onMoveToTrash(fileItem)
                    }
                ) {
                    Text(stringResource(R.string.files_move_to_trash), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SheetActionItem(
    label: String,
    icon: ImageVector,
    iconTint: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (iconTint == MaterialTheme.colorScheme.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}
