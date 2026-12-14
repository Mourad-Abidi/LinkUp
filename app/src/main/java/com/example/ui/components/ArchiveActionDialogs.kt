package com.example.ui.components

import android.content.IntentSender
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.HideActionOutcome
import com.example.data.model.FileItem
import com.example.data.model.StorageDevice
import com.example.data.processing.ArchiveDuplicatePolicy
import com.example.data.processing.ArchiveProgress
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.LightPrimaryBlue
import java.io.File

@Composable
fun CreateZipDialog(
    selectedItems: List<FileItem>,
    defaultDestinationDir: File,
    quickFolders: List<Pair<String, File>>,
    listSubdirectories: suspend (String) -> List<File>,
    onCreateFolder: suspend (String, String) -> Boolean,
    onConfirm: (
        archiveName: String,
        destDir: File,
        password: String?,
        compressionLevel: Int,
        duplicatePolicy: ArchiveDuplicatePolicy
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val initialName = remember(selectedItems) {
        if (selectedItems.size == 1) {
            val base = selectedItems.first().name.substringBeforeLast('.').ifBlank { selectedItems.first().name }
            "$base.zip"
        } else {
            "LinkUp_Archive.zip"
        }
    }
    var archiveName by remember(initialName) { mutableStateOf(initialName) }
    var destinationDir by remember(defaultDestinationDir) { mutableStateOf(defaultDestinationDir) }
    var duplicatePolicy by remember { mutableStateOf(ArchiveDuplicatePolicy.RENAME) }
    var usePassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showFolderPicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryAccent = if (isDark) DarkElectricBlue else LightPrimaryBlue

    if (showFolderPicker) {
        FolderPickerDialog(
            title = stringResource(R.string.comp_zip_dest_folder_title),
            initialDir = destinationDir,
            quickFolders = quickFolders,
            listSubdirectories = listSubdirectories,
            onCreateFolder = onCreateFolder,
            onConfirm = { picked ->
                destinationDir = picked
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_zip_dialog"),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.FolderZip,
                    contentDescription = null,
                    tint = Color(0xFF10B981)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.comp_create_zip_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val folderCount = selectedItems.count { it.isDirectory }
                val fileCount = selectedItems.size - folderCount
                val parts = buildList {
                    if (fileCount > 0) add(stringResource(R.string.comp_zip_files_count_fmt, fileCount))
                    if (folderCount > 0) add(stringResource(R.string.comp_zip_folders_count_fmt, folderCount))
                }.joinToString(", ")
                Text(
                    text = stringResource(R.string.comp_zip_selected_fmt, parts),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = archiveName,
                    onValueChange = {
                        archiveName = it
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.comp_zip_filename_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_zip_name_input")
                )

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFolderPicker = true }
                        .testTag("create_zip_destination_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.comp_zip_destination_label), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = destinationDir.absolutePath,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = stringResource(R.string.comp_action_change),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.comp_zip_if_exists),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ArchiveDuplicatePolicy.RENAME to stringResource(R.string.documents_menu_rename),
                            ArchiveDuplicatePolicy.OVERWRITE to stringResource(R.string.comp_policy_overwrite),
                            ArchiveDuplicatePolicy.FAIL to stringResource(R.string.comp_policy_error)
                        ).forEach { (policy, label) ->
                            FilterChip(
                                selected = duplicatePolicy == policy,
                                onClick = { duplicatePolicy = policy },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { usePassword = !usePassword },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = usePassword, onCheckedChange = { usePassword = it })
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = primaryAccent
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.comp_zip_protect_aes), fontSize = 13.sp)
                }

                if (usePassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.comp_zip_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_zip_password_input")
                    )
                }

                errorText?.let { msg ->
                    Text(msg, color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = archiveName.trim()
                    if (trimmed.isEmpty() || trimmed.contains('/')) {
                        errorText = context.getString(R.string.comp_zip_invalid_filename)
                        return@Button
                    }
                    if (usePassword && password.isBlank()) {
                        errorText = context.getString(R.string.comp_zip_password_required_or_uncheck)
                        return@Button
                    }
                    val normalizedName = if (trimmed.endsWith(".zip", ignoreCase = true)) trimmed else "$trimmed.zip"
                    onConfirm(
                        normalizedName,
                        destinationDir,
                        password.takeIf { usePassword && it.isNotBlank() },
                        5,
                        duplicatePolicy
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("create_zip_confirm_button")
            ) {
                Text(stringResource(R.string.comp_zip_action), fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ExtractZipDialog(
    archive: FileItem,
    defaultDestinationDir: File,
    isEncrypted: Boolean = false,
    quickFolders: List<Pair<String, File>>,
    listSubdirectories: suspend (String) -> List<File>,
    onCreateFolder: suspend (String, String) -> Boolean,
    onConfirm: (
        destDir: File,
        createSubfolder: Boolean,
        password: String?,
        duplicatePolicy: ArchiveDuplicatePolicy
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var destinationDir by remember(defaultDestinationDir) { mutableStateOf(defaultDestinationDir) }
    var createSubfolder by remember { mutableStateOf(true) }
    var duplicatePolicy by remember { mutableStateOf(ArchiveDuplicatePolicy.RENAME) }
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showFolderPicker by remember { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryAccent = if (isDark) DarkElectricBlue else LightPrimaryBlue

    if (showFolderPicker) {
        FolderPickerDialog(
            title = stringResource(R.string.comp_extract_dest_folder_title),
            initialDir = destinationDir,
            quickFolders = quickFolders,
            listSubdirectories = listSubdirectories,
            onCreateFolder = onCreateFolder,
            onConfirm = { picked ->
                destinationDir = picked
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extract_zip_dialog"),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderZip, contentDescription = null, tint = Color(0xFFF59E0B))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.comp_extract_zip_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${archive.name} (${archive.formattedSize})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFolderPicker = true }
                        .testTag("extract_zip_destination_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.comp_extract_to_label), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = destinationDir.absolutePath,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = stringResource(R.string.comp_action_change),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { createSubfolder = !createSubfolder },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = createSubfolder, onCheckedChange = { createSubfolder = it })
                    Text(
                        text = stringResource(R.string.comp_extract_create_folder_fmt, File(archive.path).nameWithoutExtension),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.comp_extract_if_exists),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ArchiveDuplicatePolicy.RENAME to stringResource(R.string.documents_menu_rename),
                            ArchiveDuplicatePolicy.OVERWRITE to stringResource(R.string.comp_policy_overwrite),
                            ArchiveDuplicatePolicy.FAIL to stringResource(R.string.comp_policy_error)
                        ).forEach { (policy, label) ->
                            FilterChip(
                                selected = duplicatePolicy == policy,
                                onClick = { duplicatePolicy = policy },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (isEncrypted) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.comp_extract_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extract_zip_password_input")
                    )
                }

                errorText?.let { msg ->
                    Text(msg, color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isEncrypted && password.isEmpty()) {
                        errorText = context.getString(R.string.comp_extract_password_required)
                        return@Button
                    }
                    onConfirm(
                        destinationDir,
                        createSubfolder,
                        password.takeIf { it.isNotEmpty() },
                        duplicatePolicy
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("extract_zip_confirm_button")
            ) {
                Text(stringResource(R.string.comp_extract_action), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ArchiveProgressOverlayDialog(
    progress: ArchiveProgress
) {
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryAccent = if (isDark) DarkElectricBlue else LightPrimaryBlue
    val fraction = (progress.percent.coerceIn(0, 100)) / 100f

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_progress_dialog"),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderZip, contentDescription = null, tint = primaryAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(progress.operationName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = primaryAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = progress.currentEntry.ifBlank { stringResource(R.string.comp_archive_working) },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.comp_percent_fmt, progress.percent),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryAccent
                    )
                }
                if (progress.totalBytes > 0L) {
                    Text(
                        text = "${StorageDevice.formatBytes(progress.processedBytes)} / ${StorageDevice.formatBytes(progress.totalBytes)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun ScopedStorageRestrictionDialog(
    restrictedItems: List<HideActionOutcome.ScopedStorageRestricted>,
    onOpenAllFilesAccess: () -> Unit,
    onLaunchSystemConsent: ((IntentSender) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val firstSender = remember(restrictedItems) {
        restrictedItems.firstNotNullOfOrNull { it.intentSender }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scoped_storage_restriction_dialog"),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.files_access_required_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.comp_scoped_restriction_desc_fmt, restrictedItems.size),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                restrictedItems.take(4).forEach { item ->
                    Text(
                        text = "• ${item.itemName}: ${item.reason}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenAllFilesAccess()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_all_files_access_button")
            ) {
                Text(stringResource(R.string.comp_all_files_access), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (firstSender != null && onLaunchSystemConsent != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onLaunchSystemConsent(firstSender)
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.comp_media_prompt))
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    )
}
