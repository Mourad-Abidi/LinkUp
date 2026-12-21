package com.example.ui.screens.share

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.share.LinkUpShareManager
import com.example.share.ShareScreenDestination
import com.example.share.model.ShareFormatters
import com.example.share.model.TransferMode
import com.example.share.model.TransferState
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.GoldenPrimary
import com.example.ui.theme.GoldenDivider
import com.example.ui.theme.LightPrimaryBlue
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsGoldenTheme

@Composable
fun TransferProgressScreen(
    shareManager: LinkUpShareManager,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isGolden = LocalIsGoldenTheme.current
    val primaryAccent = if (isGolden) GoldenPrimary else if (isDark) DarkElectricBlue else LightPrimaryBlue
    val cardBorder = if (isGolden) GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.7f) else Color(0xFFE2E8F0)

    val activeMode by shareManager.activeMode.collectAsState()
    val isRemote = activeMode == TransferMode.REMOTE_SECURE

    val nearbyState by shareManager.nearbyState.collectAsState()
    val nearbyProgress by shareManager.nearbyProgress.collectAsState()

    val remoteState by shareManager.remoteState.collectAsState()
    val remoteProgress by shareManager.remoteProgress.collectAsState()

    val currentState = if (isRemote) remoteState else nearbyState
    val currentProgress = if (isRemote) remoteProgress else nearbyProgress
    val isPaused = currentState == TransferState.PAUSED
    val isInterrupted = currentState == TransferState.INTERRUPTED

    val animatedProgress by animateFloatAsState(
        targetValue = currentProgress.progressPercentage,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "animated_transfer_progress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "sync_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    // Auto navigate to Results only on terminal states (stay here on PAUSED / INTERRUPTED so user can resume!)
    LaunchedEffect(currentState) {
        if (currentState == TransferState.COMPLETED ||
            currentState == TransferState.PARTIALLY_COMPLETED ||
            currentState == TransferState.FAILED ||
            currentState == TransferState.CANCELLED ||
            currentState == TransferState.REJECTED ||
            currentState == TransferState.EXPIRED
        ) {
            shareManager.navigateTo(ShareScreenDestination.TRANSFER_RESULTS)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("transfer_progress_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main Progress Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.85f else 0.95f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .graphicsLayer(
                                    scaleX = if (currentState == TransferState.TRANSFERRING) pulseScale else 1f,
                                    scaleY = if (currentState == TransferState.TRANSFERRING) pulseScale else 1f
                                )
                                .clip(CircleShape)
                                .background(primaryAccent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = currentProgress.peerDeviceName.ifBlank {
                                    if (isRemote) "Remote Transfer" else "LinkUp Share"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "File ${currentProgress.currentFileIndex} of ${currentProgress.totalFiles}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    GlassmorphicBadge(
                        text = currentState.name,
                        badgeColor = when (currentState) {
                            TransferState.TRANSFERRING -> Color(0xFF10B981)
                            TransferState.PAUSED, TransferState.INTERRUPTED -> Color(0xFFF59E0B)
                            else -> primaryAccent
                        }
                    )
                }

                // Encryption & Current File Indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.InsertDriveFile,
                        contentDescription = null,
                        tint = primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = currentProgress.currentFileName.ifBlank { "Preparing encrypted transfer…" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentProgress.isEncrypted && !isRemote) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "AES-256 Encrypted",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Overall Percentage, Transferred & Remaining Data
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${(currentProgress.progressPercentage * 100f).toInt()}%",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryAccent
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${ShareFormatters.formatBytes(currentProgress.bytesTransferred)} / ${ShareFormatters.formatBytes(currentProgress.totalBytes)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Remaining: ${currentProgress.formattedRemainingBytes}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isInterrupted || isPaused) Color(0xFFF59E0B) else primaryAccent,
                        trackColor = primaryAccent.copy(alpha = 0.2f)
                    )
                }

                // Real Speed & ETA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPaused || isInterrupted) "0 KB/s" else currentProgress.formattedSpeed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                isPaused -> "Paused"
                                isInterrupted -> "Interrupted"
                                else -> currentProgress.formattedRemainingTime
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (currentProgress.statusMessage.isNotBlank()) {
                    Text(
                        text = currentProgress.statusMessage,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Individual File Progress List
        if (currentProgress.perFileProgress.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Files (${currentProgress.perFileProgress.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(currentProgress.perFileProgress, key = { it.fileId }) { file ->
                    val statusColor = when (file.status) {
                        "VERIFIED" -> Color(0xFF10B981)
                        "FAILED" -> Color(0xFFEF4444)
                        "PAUSED" -> Color(0xFFF59E0B)
                        else -> primaryAccent
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.7f else 0.88f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, cardBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when (file.status) {
                                        "VERIFIED" -> Icons.Default.CheckCircle
                                        "FAILED" -> Icons.Default.Error
                                        else -> Icons.Default.InsertDriveFile
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = file.relativePath.ifBlank { file.fileName },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${file.formattedTransferred} / ${file.formattedTotal}",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { file.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = statusColor,
                                trackColor = statusColor.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Action Controls: Pause / Resume / Retry / Cancel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isRemote && (isPaused || isInterrupted)) {
                Button(
                    onClick = {
                        if (isInterrupted) shareManager.reconnectActiveTransfer()
                        else shareManager.resumeActiveTransfer()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isGolden) GoldenPrimary else Color(0xFF10B981),
                        contentColor = if (isGolden) Color(0xFF111111) else Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("resume_transfer_btn")
                ) {
                    Icon(
                        imageVector = if (isInterrupted) Icons.Default.Refresh else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isInterrupted) "Reconnect" else "Resume", fontWeight = FontWeight.Bold)
                }
            } else if (!isRemote && currentState == TransferState.TRANSFERRING) {
                OutlinedButton(
                    onClick = { shareManager.pauseActiveTransfer() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pause_transfer_btn")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null, tint = primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pause", color = primaryAccent, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = { shareManager.cancelActiveTransfer() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("cancel_transfer_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cancel", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
            }
        }
    }
}
