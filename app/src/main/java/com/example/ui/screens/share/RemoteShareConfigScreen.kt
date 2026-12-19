package com.example.ui.screens.share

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RemoteShareSessionEntity
import com.example.data.model.formatSize
import com.example.share.LinkUpShareManager
import com.example.share.ShareScreenDestination
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.components.GlassmorphicLabel
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.LightPrimaryBlue
import com.example.util.LocalAppPreferences

@Composable
fun RemoteShareConfigScreen(
    shareManager: LinkUpShareManager,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val accent = LocalAppPreferences.current.accentColor
    val primaryAccent = if (isDark) DarkElectricBlue else LightPrimaryBlue
    val clipboard = LocalClipboardManager.current

    val selectedFiles by shareManager.selectedFiles.collectAsState()
    val remoteSessions by shareManager.remoteSessions.collectAsState(initial = emptyList())
    val isOnline = shareManager.remoteEngine.isNetworkAvailable()

    var senderEmail by remember { mutableStateOf("user@linkup.app") }
    var recipientEmail by remember { mutableStateOf("") }
    var expirationHours by remember { mutableLongStateOf(24L) }
    var downloadLimit by remember { mutableIntStateOf(3) }
    var passcode by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val totalBytes = selectedFiles.sumOf { it.declaredSizeBytes.coerceAtLeast(0L) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("remote_share_config_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Offline connectivity notice
        if (!isOnline) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEF4444).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_offline_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.WifiOff, contentDescription = null, tint = Color(0xFFEF4444))
                        Text(
                            text = "No internet connection detected. LinkUp never uploads in the background; connect to create an encrypted remote link.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Header Card + Staged Files Add/Remove
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.85f else 0.95f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.7f) else Color(0xFFE2E8F0),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF7C3AED).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = "Remote Share",
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Remote Share Link",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                GlassmorphicBadge(text = "E2E AES-256", badgeColor = Color(0xFF7C3AED))
                            }
                            Text(
                                text = "${selectedFiles.size} file(s) staged • ${formatSize(totalBytes)}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { shareManager.navigateTo(ShareScreenDestination.FILE_SELECTION) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("remote_edit_files_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Files", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (selectedFiles.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selectedFiles, key = { it.fileId }) { file ->
                                InputChip(
                                    selected = true,
                                    onClick = { shareManager.removeSelectedFile(file.fileId) },
                                    label = {
                                        Text(
                                            text = file.fileName,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${file.fileName}",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Configuration Fields: Sender, Recipient, Passcode, Expiry & Download Limit
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = senderEmail,
                    onValueChange = { senderEmail = it },
                    label = { Text("Sender Label / Account") },
                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = accent) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = recipientEmail,
                    onValueChange = { recipientEmail = it },
                    label = { Text("Recipient Label or Email (optional)") },
                    placeholder = { Text("anyone-with-link") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = accent) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_recipient_input")
                )

                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it },
                    label = { Text("Optional Link Passcode (SHA-256 protected)") },
                    leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, tint = accent) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_passcode_input")
                )

                Text(
                    text = "Link Expiration",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1L to "1 Hour", 24L to "24 Hours", 168L to "7 Days").forEach { (hours, label) ->
                        GlassmorphicLabel(
                            text = label,
                            isSelected = expirationHours == hours,
                            accentColor = accent,
                            horizontalPadding = 12.dp,
                            verticalPadding = 8.dp,
                            modifier = Modifier.testTag("remote_expiry_${hours}h"),
                            onClick = { expirationHours = hours }
                        )
                    }
                }

                Text(
                    text = "Download Limit",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1 to "1", 3 to "3", 10 to "10", 0 to "Unlimited").forEach { (limit, label) ->
                        GlassmorphicLabel(
                            text = label,
                            isSelected = downloadLimit == limit,
                            accentColor = accent,
                            horizontalPadding = 12.dp,
                            verticalPadding = 8.dp,
                            modifier = Modifier.testTag("remote_limit_$limit"),
                            onClick = { downloadLimit = limit }
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            item {
                Text(
                    text = errorMessage!!,
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            Button(
                onClick = {
                    if (selectedFiles.isEmpty()) {
                        errorMessage = "Select at least one file to share remotely."
                        return@Button
                    }
                    errorMessage = null
                    val targetRecipient = recipientEmail.trim().ifBlank { "Anyone with link" }
                    shareManager.initiateRemoteUpload(
                        senderEmail = senderEmail.trim().ifBlank { "LinkUp User" },
                        recipientEmail = targetRecipient,
                        expirationHours = expirationHours,
                        downloadLimit = downloadLimit,
                        passcode = passcode.takeIf { it.isNotBlank() },
                        onSuccess = {},
                        onError = { err -> errorMessage = err }
                    )
                },
                enabled = selectedFiles.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("initiate_remote_share_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Confirm & Create Remote Link", fontWeight = FontWeight.Bold)
            }
        }

        if (remoteSessions.isNotEmpty()) {
            item {
                Text(
                    text = "Your Remote Links (${remoteSessions.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            items(remoteSessions, key = { it.invitationId }) { session ->
                val effectiveStatus = session.effectiveStatus
                val isActive = effectiveStatus == RemoteShareSessionEntity.STATUS_ACTIVE
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.72f else 0.90f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_session_card_${session.invitationId}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = session.fileNamesSummary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            GlassmorphicBadge(
                                text = effectiveStatus,
                                badgeColor = when (effectiveStatus) {
                                    RemoteShareSessionEntity.STATUS_ACTIVE -> Color(0xFF10B981)
                                    RemoteShareSessionEntity.STATUS_REVOKED -> Color(0xFFEF4444)
                                    else -> Color(0xFFF59E0B)
                                }
                            )
                        }
                        Text(
                            text = "${session.shareUrl} • Code: ${session.accessCode}",
                            fontSize = 11.sp,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Downloads: ${session.downloadCount}/" +
                                    if (session.maxDownloads <= 0) "∞" else "${session.maxDownloads}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        clipboard.setText(
                                            AnnotatedString("${session.shareUrl} (Code: ${session.accessCode})")
                                        )
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("copy_remote_link_${session.invitationId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy remote link",
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Copy",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                                if (isActive) {
                                    TextButton(
                                        onClick = { shareManager.revokeRemoteSession(session.invitationId) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("revoke_remote_link_${session.invitationId}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = "Revoke link",
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Revoke",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFEF4444)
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
}
