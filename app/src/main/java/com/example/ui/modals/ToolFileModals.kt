package com.example.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FileItem
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.LightPrimaryBlue

// 1. PDF READER MODAL
@Composable
fun PdfReaderModal(
    pdfFile: FileItem?,
    allPdfs: List<FileItem>,
    onDismiss: () -> Unit
) {
    var currentPdf by remember { mutableStateOf(pdfFile ?: allPdfs.firstOrNull()) }
    var currentPage by remember { mutableIntStateOf(1) }
    val totalPages = 8
    var zoomLevel by remember { mutableFloatStateOf(1.0f) }
    var readingTheme by remember { mutableStateOf("DARK") } // DARK, LIGHT, SEPIA

    val bgColor = when (readingTheme) {
        "LIGHT" -> Color(0xFFF8FAFC)
        "SEPIA" -> Color(0xFFFBF0D9)
        else -> Color(0xFF0F172A)
    }
    val textColor = when (readingTheme) {
        "LIGHT" -> Color(0xFF1E293B)
        "SEPIA" -> Color(0xFF5F4326)
        else -> Color(0xFFE2E8F0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .testTag("pdf_reader_modal"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        currentPdf?.name ?: stringResource(R.string.modal_pdf_default_name),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Reader Controls Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Page Stepper
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { if (currentPage > 1) currentPage-- },
                            enabled = currentPage > 1
                        ) { Text(stringResource(R.string.modal_pdf_prev_btn)) }
                        Text(stringResource(R.string.modal_pdf_page_fmt, currentPage, totalPages), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(
                            onClick = { if (currentPage < totalPages) currentPage++ },
                            enabled = currentPage < totalPages
                        ) { Text(stringResource(R.string.modal_pdf_next_btn)) }
                    }

                    // Theme selector
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("DARK" to Color(0xFF1E293B), "LIGHT" to Color(0xFFF1F5F9), "SEPIA" to Color(0xFFFDE68A)).forEach { (mode, col) ->
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(if (readingTheme == mode) 2.dp else 0.5.dp, if (readingTheme == mode) Color(0xFFEF4444) else Color.Gray, CircleShape)
                                    .clickable { readingTheme = mode }
                            )
                        }
                    }
                }

                // Document Page Canvas Simulation
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(14.dp)
                ) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(
                                stringResource(R.string.modal_pdf_spec_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = (14 * zoomLevel).sp,
                                color = textColor
                            )
                            Text(
                                stringResource(R.string.modal_pdf_spec_sec_fmt, currentPage),
                                fontSize = (11 * zoomLevel).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor.copy(alpha = 0.8f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        item {
                            Text(
                                stringResource(R.string.modal_pdf_spec_body),
                                fontSize = (11 * zoomLevel).sp,
                                color = textColor
                            )
                        }
                        item {
                            Text(
                                stringResource(R.string.modal_pdf_spec_bullets),
                                fontSize = (10 * zoomLevel).sp,
                                color = textColor
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.modal_pdf_end_page_fmt, currentPage, totalPages),
                                fontSize = (9 * zoomLevel).sp,
                                color = textColor.copy(alpha = 0.5f)
                            )
                        }
                    }
                }

                // Zoom controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { zoomLevel = (zoomLevel - 0.2f).coerceAtLeast(0.6f) }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = stringResource(R.string.modal_zoom_out_desc))
                    }
                    Text(stringResource(R.string.modal_zoom_pct_fmt, (zoomLevel * 100).toInt()), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { zoomLevel = (zoomLevel + 0.2f).coerceAtMost(1.8f) }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = stringResource(R.string.modal_zoom_in_desc))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

// 2. PDF TOOLS MODAL (Merge, Split, Compress, Images to PDF)
@Composable
fun PdfToolsModal(
    allPdfs: List<FileItem>,
    onMerge: (List<FileItem>, String) -> Unit,
    onSplit: (FileItem, String) -> Unit,
    onCompress: (FileItem) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val selectedFiles = remember { mutableStateListOf<FileItem>() }
    var outputFileName by remember { mutableStateOf("Compiled_Document") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .testTag("pdf_tools_modal"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.modal_pdf_suite_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.modal_pdf_tab_merge), fontSize = 12.sp) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.modal_pdf_tab_split), fontSize = 12.sp) })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(stringResource(R.string.modal_pdf_tab_compress), fontSize = 12.sp) })
                }

                when (selectedTab) {
                    0 -> { // MERGE
                        Text(stringResource(R.string.modal_pdf_merge_prompt), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(allPdfs) { pdf ->
                                val isChecked = selectedFiles.contains(pdf)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isChecked) Color(0xFFEF4444).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (isChecked) selectedFiles.remove(pdf) else selectedFiles.add(pdf)
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = isChecked, onCheckedChange = {
                                            if (it) selectedFiles.add(pdf) else selectedFiles.remove(pdf)
                                        })
                                        Text(pdf.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Text(pdf.formattedSize, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = outputFileName,
                            onValueChange = { outputFileName = it },
                            label = { Text(stringResource(R.string.modal_pdf_merged_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onMerge(selectedFiles.toList(), outputFileName)
                                onDismiss()
                            },
                            enabled = selectedFiles.size >= 2,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) {
                            Text(stringResource(R.string.modal_pdf_merge_btn_fmt, selectedFiles.size), color = Color.White)
                        }
                    }

                    1 -> { // SPLIT
                        Text(stringResource(R.string.modal_pdf_split_prompt), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        var splitTarget by remember { mutableStateOf(allPdfs.firstOrNull()) }
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(allPdfs) { pdf ->
                                val isSel = splitTarget?.id == pdf.id
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) Color(0xFFEF4444).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable { splitTarget = pdf }
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(pdf.name, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                splitTarget?.let { onSplit(it, "${it.name.substringBeforeLast(".")}_split") }
                                onDismiss()
                            },
                            enabled = splitTarget != null,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) {
                            Text(stringResource(R.string.modal_pdf_split_btn), color = Color.White)
                        }
                    }

                    2 -> { // COMPRESS
                        Text(stringResource(R.string.modal_pdf_compress_prompt), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        var compressTarget by remember { mutableStateOf(allPdfs.firstOrNull()) }
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(allPdfs) { pdf ->
                                val isSel = compressTarget?.id == pdf.id
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) Color(0xFFEF4444).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable { compressTarget = pdf }
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(pdf.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Text(pdf.formattedSize, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                compressTarget?.let { onCompress(it) }
                                onDismiss()
                            },
                            enabled = compressTarget != null,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) {
                            Text(stringResource(R.string.modal_pdf_compress_btn), color = Color.White)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

// 3. ZIP COMPRESS MODAL
@Composable
fun ZipCompressModal(
    allFiles: List<FileItem>,
    onCompress: (List<FileItem>, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedFiles = remember { mutableStateListOf<FileItem>() }
    var zipName by remember { mutableStateOf("LinkUp_Archive.zip") }
    var compressionRatio by remember { mutableStateOf("Standard") }
    var hasPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .testTag("zip_compress_modal"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderZip, contentDescription = null, tint = Color(0xFF0284C7))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.comp_create_zip_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.modal_zip_select_files), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(allFiles.filter { !it.isDirectory }) { file ->
                        val isChecked = selectedFiles.contains(file)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isChecked) Color(0xFF0284C7).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (isChecked) selectedFiles.remove(file) else selectedFiles.add(file)
                            }
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isChecked, onCheckedChange = {
                                    if (it) selectedFiles.add(file) else selectedFiles.remove(file)
                                })
                                Text(file.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(file.formattedSize, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = zipName,
                    onValueChange = { zipName = it },
                    label = { Text(stringResource(R.string.modal_zip_archive_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Fast" to stringResource(R.string.modal_zip_ratio_fast),
                        "Standard" to stringResource(R.string.modal_zip_ratio_standard),
                        "Maximum" to stringResource(R.string.modal_zip_ratio_max)
                    ).forEach { (ratio, label) ->
                        FilterChip(
                            selected = compressionRatio == ratio,
                            onClick = { compressionRatio = ratio },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCompress(selectedFiles.toList(), zipName, compressionRatio)
                    onDismiss()
                },
                enabled = selectedFiles.isNotEmpty()
            ) {
                Text(stringResource(R.string.modal_zip_compress_btn_fmt, selectedFiles.size))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// 4. ZIP EXTRACT MODAL
@Composable
fun ZipExtractModal(
    archives: List<FileItem>,
    onExtract: (FileItem) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedArchive by remember { mutableStateOf(archives.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF0284C7))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.modal_extract_archive_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.modal_extract_select_prompt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (archives.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.modal_extract_none_found), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(archives) { arc ->
                            val isSel = arc.id == selectedArchive?.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) Color(0xFF0284C7).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth().clickable { selectedArchive = arc }
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.FolderZip, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(arc.name, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                    Text(arc.formattedSize, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedArchive?.let { onExtract(it) }
                    onDismiss()
                },
                enabled = selectedArchive != null
            ) {
                Text(stringResource(R.string.modal_extract_to_folder_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// 5. FILE CONVERTER MODAL
@Composable
fun FileConverterModal(
    allFiles: List<FileItem>,
    onConvert: (FileItem, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFile by remember { mutableStateOf(allFiles.firstOrNull { !it.isDirectory }) }
    var targetFormat by remember { mutableStateOf("pdf") }

    val formats = when (selectedFile?.extension?.lowercase()) {
        "txt", "md", "json" -> listOf("pdf", "html", "doc")
        "jpg", "jpeg", "png", "bmp" -> listOf("webp", "png", "jpg")
        "mp4", "mkv" -> listOf("mp3", "webm", "avi")
        "wav" -> listOf("mp3", "aac", "flac")
        else -> listOf("pdf", "zip", "txt")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f).testTag("file_converter_modal"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sync, contentDescription = null, tint = Color(0xFF0284C7))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.modal_converter_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.modal_converter_select_prompt), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(allFiles.filter { !it.isDirectory }) { file ->
                        val isSel = file.id == selectedFile?.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) Color(0xFF0284C7).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedFile = file
                                targetFormat = formats.first()
                            }
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(file.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(".${file.extension}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        }
                    }
                }

                Text(stringResource(R.string.modal_converter_to_label), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    formats.forEach { fmt ->
                        FilterChip(
                            selected = targetFormat == fmt,
                            onClick = { targetFormat = fmt },
                            label = { Text(".$fmt", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedFile?.let { onConvert(it, targetFormat) }
                    onDismiss()
                },
                enabled = selectedFile != null
            ) {
                Text(stringResource(R.string.modal_converter_btn_fmt, targetFormat))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// 6. IMAGE EDITOR MODAL
@Composable
fun ImageEditorModal(
    allImages: List<FileItem>,
    onSaveImage: (FileItem, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedImg by remember { mutableStateOf(allImages.firstOrNull()) }
    var activeFilter by remember { mutableStateOf("Cyber Cyan") }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }

    val filterOptions = listOf(
        "Normal" to stringResource(R.string.modal_filter_normal),
        "Cyber Cyan" to stringResource(R.string.modal_filter_cyber_cyan),
        "Vivid" to stringResource(R.string.modal_filter_vivid),
        "Monochrome" to stringResource(R.string.modal_filter_monochrome),
        "Sepia" to stringResource(R.string.modal_filter_sepia)
    )
    val activeFilterLabel = filterOptions.firstOrNull { it.first == activeFilter }?.second ?: activeFilter

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f).testTag("image_editor_modal"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color(0xFF10B981))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.modal_image_studio_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Image Canvas Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(selectedImg?.name ?: stringResource(R.string.modal_image_no_image), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.modal_image_preview_meta_fmt, activeFilterLabel, brightness.toInt()), color = Color(0xFF6EE7B7), fontSize = 10.sp)
                    }
                }

                // Filter Presets
                Text(stringResource(R.string.modal_image_filter_presets), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    filterOptions.forEach { (key, label) ->
                        FilterChip(
                            selected = activeFilter == key,
                            onClick = { activeFilter = key },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }

                // Brightness Slider
                Text(stringResource(R.string.modal_image_brightness_fmt, brightness.toInt()), fontSize = 11.sp)
                Slider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = -50f..50f,
                    modifier = Modifier.fillMaxWidth()
                )

                // Contrast Slider
                Text(stringResource(R.string.modal_image_contrast_fmt, contrast.toInt()), fontSize = 11.sp)
                Slider(
                    value = contrast,
                    onValueChange = { contrast = it },
                    valueRange = -50f..50f,
                    modifier = Modifier.fillMaxWidth()
                )

                // Images selector
                Text(stringResource(R.string.modal_image_select_picture), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(allImages) { img ->
                        val isSel = img.id == selectedImg?.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable { selectedImg = img }
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(img.name, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(img.formattedSize, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedImg?.let {
                        val base = it.name.substringBeforeLast(".")
                        onSaveImage(it, activeFilter, "${base}_${activeFilter.replace(" ", "_")}.jpg")
                    }
                    onDismiss()
                },
                enabled = selectedImg != null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text(stringResource(R.string.modal_image_save_copy))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
