package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.StorageDevice
import com.example.data.model.StorageSource
import com.example.ui.theme.DarkCyan
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.LightCyan
import com.example.ui.theme.LightPrimaryBlue

@Composable
fun StorageCard(
    device: StorageDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val isGolden = com.example.ui.theme.LocalIsGoldenTheme.current
    val primaryAccent = when {
        isGolden -> com.example.ui.theme.GoldenPrimary
        isDark -> DarkElectricBlue
        else -> LightPrimaryBlue
    }

    val (icon, iconBg, iconColor) = when (device.source) {
        StorageSource.LOCAL -> Triple(Icons.Default.PhoneAndroid, Color(0xFF0284C7), Color.White)
        StorageSource.SD_CARD -> Triple(Icons.Default.SdCard, Color(0xFF10B981), Color.White)
        StorageSource.USB -> Triple(Icons.Default.Usb, Color(0xFFF97316), Color.White)
        StorageSource.GOOGLE_DRIVE -> Triple(Icons.Default.Cloud, Color(0xFF16A34A), Color.White)
        StorageSource.ADD_STORAGE -> Triple(Icons.Default.Add, Color(0xFF6366F1), Color.White)
    }

    val subtitle = when (device.source) {
        StorageSource.LOCAL -> stringResource(R.string.comp_storage_sub_internal)
        StorageSource.SD_CARD -> stringResource(R.string.comp_storage_sub_removable)
        StorageSource.USB -> stringResource(R.string.comp_storage_sub_external)
        StorageSource.GOOGLE_DRIVE -> stringResource(
            if (device.isConnected) R.string.comp_storage_sub_connected else R.string.comp_storage_sub_sign_in_gmail
        )
        StorageSource.ADD_STORAGE -> stringResource(R.string.comp_storage_sub_connect_drive)
    }

    val animatedRatio by animateFloatAsState(
        targetValue = if (device.totalBytes > 0) device.usedRatio else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "storage_ratio"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isGolden) 0.92f else if (isDark) 0.75f else 0.85f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (isGolden) 1.dp else 0.5.dp,
                color = when {
                    isGolden -> com.example.ui.theme.GoldenDivider
                    isDark -> Color(0xFF1E3A8A).copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .testTag("storage_card_${device.source.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(device.source.displayNameRes),
                        tint = iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(device.source.displayNameRes),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.sp,
                        color = if (device.source == StorageSource.GOOGLE_DRIVE && device.isConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (device.isConnected && device.totalBytes > 0) {
                if (device.source == StorageSource.GOOGLE_DRIVE && device.volumeLabel.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = device.volumeLabel,
                            fontSize = 10.sp,
                            color = Color(0xFF0284C7)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    val percentUsed = (device.usedRatio * 100).toInt()
                    Text(
                        text = stringResource(R.string.explore_percent_used, percentUsed),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                LinearProgressIndicator(
                    progress = { animatedRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (device.source == StorageSource.SD_CARD) Color(0xFF10B981) else primaryAccent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${device.formattedUsed} / ${device.formattedTotal}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (device.source == StorageSource.GOOGLE_DRIVE && device.isConnected) {
                if (device.volumeLabel.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = device.volumeLabel,
                            fontSize = 10.sp,
                            color = Color(0xFF0284C7)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = if (device.usedBytes > 0L) {
                        stringResource(R.string.storage_mgmt_cloud_used_fmt, device.formattedUsed)
                    } else {
                        stringResource(R.string.storage_mgmt_quota_syncing)
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stringResource(
                        when (device.source) {
                            StorageSource.USB -> R.string.comp_storage_connect_drive_hint
                            StorageSource.GOOGLE_DRIVE -> R.string.comp_storage_sub_sign_in_gmail
                            else -> R.string.comp_storage_sub_connect_drive
                        }
                    ),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
