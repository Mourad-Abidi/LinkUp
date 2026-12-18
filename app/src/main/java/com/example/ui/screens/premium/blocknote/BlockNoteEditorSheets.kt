package com.example.ui.screens.premium.blocknote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun InsertHyperlinkDialog(
    initialLabel: String = "",
    onDismiss: () -> Unit,
    onInsert: (label: String, url: String) -> Unit
) {
    var label by remember { mutableStateOf(initialLabel) }
    var url by remember { mutableStateOf("https://") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF0284C7)) },
        title = { Text("Insert Hyperlink", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Text (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hyperlink_label_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hyperlink_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onInsert(label.trim(), url.trim()) },
                enabled = url.trim().length > 4 && url.trim() != "https://",
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.testTag("hyperlink_confirm_btn")
            ) {
                Text("Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockNoteAppearanceSheet(
    richDoc: BlockNoteRichDocument,
    noteColorTag: Long,
    onUpdateDoc: (BlockNoteRichDocument) -> Unit,
    onUpdateColorTag: (Long) -> Unit,
    onPickBackgroundImage: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .testTag("block_note_appearance_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = Color(0xFF0284C7))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Note Appearance", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) { Text("Done") }
            }

            // Paper Style
            Text("Paper Style & Pattern", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BlockNotePaperStyle.entries) { style ->
                    val selected = richDoc.paperStyle == style
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(style.defaultLightBgHex),
                        modifier = Modifier
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color(0xFF0284C7) else Color(0xFF94A3B8).copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onUpdateDoc(richDoc.copy(paperStyle = style, customBgColorHex = 0L))
                            }
                            .testTag("paper_style_${style.name.lowercase()}")
                    ) {
                        Text(
                            text = style.displayName,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Custom Background Color
            Text("Custom Background Tint", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BlockNoteTheme.PaperBgPalette) { hex ->
                    val isSelected = richDoc.customBgColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (hex == 0L) MaterialTheme.colorScheme.surfaceVariant else Color(hex))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF0284C7) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable {
                                onUpdateDoc(richDoc.copy(customBgColorHex = hex))
                            }
                            .testTag("paper_color_$hex"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hex == 0L) {
                            Icon(Icons.Default.Close, contentDescription = "Reset", modifier = Modifier.size(14.dp))
                        } else if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Background Image
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickBackgroundImage,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_bg_image_btn")
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (richDoc.bgImagePath.isBlank()) "Custom Background Image" else "Change Background Image",
                        fontSize = 12.sp
                    )
                }
                if (richDoc.bgImagePath.isNotBlank()) {
                    TextButton(onClick = { onUpdateDoc(richDoc.copy(bgImagePath = "")) }) {
                        Text("Clear", color = Color(0xFFEF4444))
                    }
                }
            }

            // Default Text Color
            Text("Default Ink Color", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BlockNoteTheme.TextColorPalette) { hex ->
                    val isSelected = richDoc.defaultTextColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (hex == 0L) MaterialTheme.colorScheme.onSurface else Color(hex))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF0284C7) else Color.White.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                            .clickable {
                                onUpdateDoc(richDoc.copy(defaultTextColorHex = hex))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // Base Font Size Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Base Font Size", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${richDoc.baseFontSizeSp.toInt()} sp", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = richDoc.baseFontSizeSp.coerceIn(12f, 24f),
                    onValueChange = { nextSize ->
                        onUpdateDoc(richDoc.copy(baseFontSizeSp = nextSize))
                    },
                    valueRange = 12f..24f
                )
            }

            // Note Accent Color Tag
            Text("Card Accent Badge Color", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BlockNoteTheme.NoteColors) { tagHex ->
                    val selected = noteColorTag == tagHex
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(tagHex))
                            .border(if (selected) 2.dp else 0.dp, Color.White, CircleShape)
                            .clickable { onUpdateColorTag(tagHex) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun BlockNoteAiWritingDialog(
    isLoading: Boolean,
    onActionSelected: (BlockNoteAiAction, String) -> Unit,
    onDismiss: () -> Unit
) {
    var promptHint by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF7C3AED)) },
        title = { Text("AI Writing Assistant", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = promptHint,
                    onValueChange = { promptHint = it },
                    label = { Text("Topic or instructions (for Generate)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else {
                    val actions = listOf(
                        BlockNoteAiAction.GENERATE_TEXT to "Generate Text",
                        BlockNoteAiAction.REWRITE_CONTENT to "Rewrite & Polish",
                        BlockNoteAiAction.CORRECT_GRAMMAR to "Correct Grammar",
                        BlockNoteAiAction.SUMMARIZE_NOTE to "Summarize Note",
                        BlockNoteAiAction.EXPAND_CONTENT to "Expand Content"
                    )
                    actions.forEach { (action, label) ->
                        OutlinedButton(
                            onClick = { onActionSelected(action, promptHint) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
