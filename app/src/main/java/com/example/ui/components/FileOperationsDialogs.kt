package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.DocumentClassifier
import com.example.data.model.FileItem
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.AppFormatting
import com.example.util.LocalAppPreferences
import kotlinx.coroutines.launch
import java.io.File

enum class FileDestinationMode {
    MOVE,
    COPY
}

data class FileDestinationRequest(
    val file: FileItem,
    val mode: FileDestinationMode
)

@Composable
fun EmptySearchResultsState(
    query: String,
    categoryLabel: String,
    accentColor: Color = LocalAppPreferences.current.accentColor,
    onClearSearch: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = stringResource(R.string.comp_no_results_found),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (query.isNotBlank()) {
                    stringResource(R.string.comp_no_match_query_fmt, categoryLabel, query)
                } else {
                    stringResource(R.string.comp_no_match_filter_fmt, categoryLabel)
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            TextButton(
                onClick = onClearSearch,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.comp_clear_search),
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FileRenameDialog(
    file: FileItem,
    primaryAccent: Color,
    titleText: String = stringResource(R.string.documents_rename_title),
    titleTestTag: String = "document_rename_dialog_title",
    inputTestTag: String = "document_rename_input",
    confirmTestTag: String = "confirm_document_rename_button",
    onDismiss: () -> Unit,
    onConfirmRename: (String) -> Unit
) {
    val context = LocalContext.current
    var nameInput by remember(file.path) { mutableStateOf(file.name) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .widthIn(min = 280.dp, max = 560.dp),
        title = {
            Text(
                text = titleText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(titleTestTag)
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        errorMsg = null
                    },
                    singleLine = true,
                    label = {
                        Text(
                            stringResource(
                                if (file.isDirectory) R.string.documents_folder_name_label
                                else R.string.documents_file_name_label
                            )
                        )
                    },
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(inputTestTag)
                )
                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = nameInput.trim()
                    val parent = File(file.path).parentFile
                    when {
                        trimmed.isEmpty() -> errorMsg = context.getString(R.string.documents_err_empty_name)
                        trimmed.contains('/') -> errorMsg = context.getString(R.string.documents_err_slash)
                        trimmed == file.name -> errorMsg = context.getString(R.string.documents_err_unchanged)
                        parent != null && File(parent, trimmed).exists() ->
                            errorMsg = context.getString(R.string.documents_err_exists, trimmed)
                        else -> onConfirmRename(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                modifier = Modifier.testTag(confirmTestTag)
            ) {
                Text(stringResource(R.string.documents_menu_rename), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun FileDestinationPickerDialog(
    file: FileItem,
    mode: FileDestinationMode,
    primaryAccent: Color,
    getQuickFolders: () -> List<File>,
    listSubdirectories: suspend (String) -> List<File>,
    onCreateFolder: suspend (String, String) -> File?,
    titleTestTag: String = "document_folder_picker_title",
    confirmTestTag: String = "confirm_document_folder_button",
    onDismiss: () -> Unit,
    onConfirmDestination: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quickFolders = remember { getQuickFolders() }
    val defaultPath = remember(file, quickFolders) {
        val srcParent = File(file.path).parentFile
        quickFolders.firstOrNull {
            srcParent == null || it.absolutePath != srcParent.absolutePath
        }?.absolutePath
            ?: quickFolders.firstOrNull()?.absolutePath
            ?: File(file.path).parent
            ?: ""
    }

    var currentDirPath by remember { mutableStateOf(defaultPath) }
    var subdirectories by remember { mutableStateOf<List<File>>(emptyList()) }
    var showCreateFolderField by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var folderError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentDirPath) {
        if (currentDirPath.isNotBlank()) {
            subdirectories = listSubdirectories(currentDirPath)
        }
    }

    val currentDirFile = File(currentDirPath)
    val rootBoundary = quickFolders.firstOrNull()?.absolutePath?.trimEnd('/') ?: ""
    val canGoUp = currentDirFile.parentFile != null &&
        currentDirPath.trimEnd('/') != rootBoundary &&
        currentDirFile.parentFile?.canRead() == true

    val titleText = if (mode == FileDestinationMode.MOVE) {
        stringResource(R.string.documents_move_title)
    } else {
        stringResource(R.string.documents_copy_title)
    }
    val actionLabel = stringResource(
        if (mode == FileDestinationMode.MOVE) R.string.documents_move_here else R.string.documents_copy_here
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .widthIn(min = 280.dp, max = 560.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = titleText,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag(titleTestTag)
                )
                Text(
                    text = file.name,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (quickFolders.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickFolders, key = { it.absolutePath }) { folder ->
                            val isSelected = currentDirPath == folder.absolutePath
                            val label = if (folder.absolutePath.trimEnd('/') == rootBoundary) {
                                stringResource(R.string.files_breadcrumb_storage)
                            } else {
                                folder.name
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { currentDirPath = folder.absolutePath },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryAccent,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("picker_quick_${folder.name}")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canGoUp) {
                            IconButton(
                                onClick = {
                                    currentDirFile.parentFile?.let { currentDirPath = it.absolutePath }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("picker_up_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.documents_parent_folder_desc),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = currentDirFile.name.ifBlank { currentDirPath },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            showCreateFolderField = !showCreateFolderField
                            folderError = null
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("picker_new_folder_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = stringResource(R.string.files_new_folder),
                            tint = primaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (showCreateFolderField) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = {
                                newFolderName = it
                                folderError = null
                            },
                            singleLine = true,
                            label = { Text(stringResource(R.string.documents_folder_name_label), fontSize = 12.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_new_folder_input")
                        )
                        OutlinedButton(
                            onClick = {
                                val trimmed = newFolderName.trim()
                                if (trimmed.isEmpty() || trimmed.contains('/')) {
                                    folderError = context.getString(R.string.documents_err_folder_name)
                                } else {
                                    scope.launch {
                                        val created = onCreateFolder(currentDirPath, trimmed)
                                        if (created != null) {
                                            newFolderName = ""
                                            showCreateFolderField = false
                                            currentDirPath = created.absolutePath
                                        } else {
                                            folderError = context.getString(R.string.documents_err_create_folder)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("picker_create_folder_button")
                        ) {
                            Text(stringResource(R.string.documents_create_btn), fontSize = 11.sp)
                        }
                    }
                    folderError?.let { msg ->
                        Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                if (subdirectories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.documents_no_subfolders),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .testTag("picker_subfolders_list"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(subdirectories, key = { it.absolutePath }) { subDir ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentDirPath = subDir.absolutePath }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                    .testTag("picker_folder_${subDir.name}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = Color(0xFFFFB300),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = subDir.name,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDestination(currentDirPath) },
                enabled = currentDirPath.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                modifier = Modifier.testTag(confirmTestTag)
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun FileMoveToTrashConfirmDialog(
    item: FileItem,
    confirmTestTag: String = "confirm_move_to_trash_button",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_move_trash_title), fontWeight = FontWeight.Bold) },
        text = {
            Text(
                stringResource(R.string.documents_move_trash_msg, item.name),
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                modifier = Modifier.testTag(confirmTestTag)
            ) {
                Text(stringResource(R.string.files_move_to_trash), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun FileDetailsDialog(
    item: FileItem,
    primaryAccent: Color,
    titleTestTag: String = "file_details_dialog_title",
    onDismiss: () -> Unit,
    onOpen: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val appPrefs = LocalAppPreferences.current
    val (createdMs, modifiedMs) = remember(item.path, item.modifiedTime) {
        DocumentClassifier.readCreatedAndModifiedTimes(item)
    }
    val modifiedText = AppFormatting.formatDateTime(
        modifiedMs,
        appPrefs.dateFormatPattern,
        appPrefs.is24HourTime,
        appPrefs.languageTag
    )
    val createdText = createdMs?.let {
        AppFormatting.formatDateTime(
            it,
            appPrefs.dateFormatPattern,
            appPrefs.is24HourTime,
            appPrefs.languageTag
        )
    }
    val typeLabel = if (item.isDirectory) {
        stringResource(R.string.files_folder_badge)
    } else if (DocumentClassifier.isDocument(item)) {
        "${DocumentClassifier.getTypeLabel(context, item)} (${item.mimeType})"
    } else {
        "${item.extension.uppercase().ifBlank { stringResource(R.string.comp_type_file_fallback) }} (${item.mimeType})"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.comp_details_title),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(titleTestTag)
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                FileDetailFieldRow(stringResource(R.string.detail_name), item.name)
                FileDetailFieldRow(stringResource(R.string.comp_label_type), typeLabel)
                if (!item.isDirectory) {
                    FileDetailFieldRow(
                        stringResource(R.string.comp_label_size),
                        stringResource(R.string.documents_size_bytes_fmt, item.formattedSize, item.sizeBytes)
                    )
                }
                FileDetailFieldRow(stringResource(R.string.detail_location), item.path)
                if (createdText != null) {
                    FileDetailFieldRow(stringResource(R.string.documents_detail_date_created), createdText)
                }
                FileDetailFieldRow(stringResource(R.string.documents_detail_date_modified), modifiedText)
            }
        },
        confirmButton = {
            if (onOpen != null) {
                TextButton(onClick = onOpen) {
                    Text(
                        text = stringResource(R.string.documents_menu_open),
                        color = primaryAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_ok))
            }
        }
    )
}

@Composable
private fun FileDetailFieldRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
