package com.example.ui.screens.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TransferRecordEntity
import com.example.share.LinkUpShareManager
import com.example.ui.search.UnifiedSearchEmptyState
import com.example.ui.search.UnifiedSearchMatcher
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.GoldenPrimary
import com.example.ui.theme.GoldenDivider
import com.example.ui.theme.LightPrimaryBlue
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsGoldenTheme
import java.io.File

enum class HistoryFilter {
    ALL,
    SENT,
    RECEIVED,
    NEARBY,
    REMOTE,
    COMPLETED,
    INTERRUPTED,
    FAILED
}

@Composable
fun TransferHistoryScreen(
    shareManager: LinkUpShareManager,
    onOpenFolder: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    externalSearchQuery: String = "",
    onClearExternalSearch: () -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val isGolden = LocalIsGoldenTheme.current
    val primaryAccent = if (isGolden) GoldenPrimary else if (isDark) DarkElectricBlue else LightPrimaryBlue

    val allTransfers by shareManager.allTransfers.collectAsState(initial = emptyList())
    val savedFilesMap by shareManager.savedFilesByTransferId.collectAsState()
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val filteredTransfers = remember(allTransfers, selectedFilter, externalSearchQuery) {
        allTransfers.filter { record ->
            val matchFilter = when (selectedFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SENT -> record.direction == "SEND"
                HistoryFilter.RECEIVED -> record.direction == "RECEIVE"
                HistoryFilter.NEARBY -> record.mode.startsWith("NEARBY")
                HistoryFilter.REMOTE -> record.mode == "REMOTE_SECURE"
                HistoryFilter.COMPLETED -> record.state == "COMPLETED"
                HistoryFilter.INTERRUPTED -> record.state == "PAUSED" || record.state == "INTERRUPTED" || record.state == "PARTIALLY_COMPLETED"
                HistoryFilter.FAILED -> record.state == "FAILED" || record.state == "CANCELLED" || record.state == "REJECTED" || record.state == "EXPIRED"
            }
            val matchQuery = UnifiedSearchMatcher.matchesAnyField(
                externalSearchQuery,
                record.fileNamesSummary,
                record.peerName
            )
            matchFilter && matchQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("transfer_history_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Transfer History (${allTransfers.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (allTransfers.isNotEmpty()) {
                TextButton(
                    onClick = { showClearConfirmDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_history_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear Log", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Filter Pills
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(HistoryFilter.entries) { filter ->
                val count = when (filter) {
                    HistoryFilter.ALL -> allTransfers.size
                    HistoryFilter.SENT -> allTransfers.count { it.direction == "SEND" }
                    HistoryFilter.RECEIVED -> allTransfers.count { it.direction == "RECEIVE" }
                    HistoryFilter.NEARBY -> allTransfers.count { it.mode.startsWith("NEARBY") }
                    HistoryFilter.REMOTE -> allTransfers.count { it.mode == "REMOTE_SECURE" }
                    HistoryFilter.COMPLETED -> allTransfers.count { it.state == "COMPLETED" }
                    HistoryFilter.INTERRUPTED -> allTransfers.count { it.state == "PAUSED" || it.state == "INTERRUPTED" || it.state == "PARTIALLY_COMPLETED" }
                    HistoryFilter.FAILED -> allTransfers.count { it.state == "FAILED" || it.state == "CANCELLED" || it.state == "REJECTED" || it.state == "EXPIRED" }
                }
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text("${filter.name.lowercase().replaceFirstChar { it.uppercase() }} ($count)", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = primaryAccent,
                        selectedLabelColor = if (isGolden) Color(0xFF111111) else Color.White
                    )
                )
            }
        }

        if (filteredTransfers.isEmpty()) {
            if (externalSearchQuery.isNotBlank()) {
                UnifiedSearchEmptyState(
                    query = externalSearchQuery,
                    onClearSearch = onClearExternalSearch
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No matching transfer records",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Completed, paused, interrupted and failed transfers are recorded here.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredTransfers, key = { it.id }) { record ->
                    val savedRec = savedFilesMap[record.transferId]
                    val firstExistingFile = savedRec?.filePaths?.firstOrNull { File(it).exists() }
                    val existingFolder = savedRec?.rootDirectory?.takeIf { it.isNotBlank() && File(it).exists() }
                        ?: firstExistingFile?.let { File(it).parent }

                    HistoryItemDetailCard(
                        record = record,
                        isDark = isDark,
                        primaryAccent = primaryAccent,
                        onOpenFile = firstExistingFile?.let { path -> { shareManager.openFileExternally(path) } },
                        onOpenFolder = existingFolder?.let { folder -> { onOpenFolder(folder) } },
                        onDelete = { shareManager.deleteHistoryItem(record.id) }
                    )
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear Transfer History?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This clears transfer log entries only. Your received and sent files stay safe on your device.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        shareManager.clearHistory()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun HistoryItemDetailCard(
    record: TransferRecordEntity,
    isDark: Boolean,
    primaryAccent: Color = DarkElectricBlue,
    onOpenFile: (() -> Unit)? = null,
    onOpenFolder: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val isSend = record.direction == "SEND"
    val statusColor = when (record.state) {
        "COMPLETED" -> Color(0xFF10B981)
        "PAUSED", "INTERRUPTED", "PARTIALLY_COMPLETED" -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    val cardBorder = if (LocalIsGoldenTheme.current) GoldenDivider
    else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0)

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.8f else 0.92f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSend) Color(0xFF2563EB).copy(alpha = 0.18f)
                            else Color(0xFF10B981).copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSend) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = record.direction,
                        tint = if (isSend) Color(0xFF2563EB) else Color(0xFF10B981),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = record.fileNamesSummary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(statusColor.copy(alpha = 0.18f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = record.state,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "${if (isSend) "To" else "From"}: ${record.peerName} • ${record.formattedSize}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "${record.formattedDate} • ${record.mode.replace('_', ' ')}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )

                    if (!record.failureReason.isNullOrBlank()) {
                        Text(
                            text = "Reason: ${record.failureReason}",
                            fontSize = 10.sp,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete record",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (onOpenFile != null || onOpenFolder != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenFile != null) {
                        TextButton(
                            onClick = onOpenFile,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_open_file_${record.transferId}")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = primaryAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open File", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                        }
                    }
                    if (onOpenFolder != null) {
                        TextButton(
                            onClick = onOpenFolder,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_open_folder_${record.transferId}")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = primaryAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open Folder", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                        }
                    }
                }
            }
        }
    }
}
