package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.AppNotificationEntity
import com.example.data.local.NotificationCategory
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.LocalAppPreferences
import java.text.DateFormat
import java.util.Date

@Composable
fun NotificationCenterScreen(
    notifications: List<AppNotificationEntity>,
    unreadCount: Int,
    onDismiss: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteNotification: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenTarget: (AppNotificationEntity) -> Unit,
    onOpenSettings: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryAccent = LocalAppPreferences.current.accentColor
    var selectedCategory by remember { mutableStateOf<NotificationCategory?>(null) }

    val filteredNotifications = remember(notifications, selectedCategory) {
        if (selectedCategory == null) notifications
        else notifications.filter { NotificationCategory.fromRaw(it.category) == selectedCategory }
    }

    val unreadByCategory = remember(notifications) {
        NotificationCategory.entries.associateWith { cat ->
            notifications.count { !it.isRead && NotificationCategory.fromRaw(it.category) == cat }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        val bgBrush = if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF071124),
                    Color(0xFF0B1933),
                    Color(0xFF060E1E)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.surface
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("notification_center_screen")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.72f else 0.92f),
                    border = BorderStroke(
                        0.8.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.25f else 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = primaryAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.modal_notif_center_title),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (unreadCount > 0) {
                                        stringResource(R.string.notif_center_unread_fmt, unreadCount)
                                    } else {
                                        stringResource(R.string.notif_center_all_caught_up)
                                    },
                                    fontSize = 12.sp,
                                    color = if (unreadCount > 0) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.testTag("notif_center_unread_summary")
                                )
                            }

                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("notif_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = stringResource(R.string.notif_center_settings_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("notif_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (notifications.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = onMarkAllRead,
                                    enabled = unreadCount > 0,
                                    modifier = Modifier.testTag("notif_mark_all_read_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.notif_center_mark_all_read),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                TextButton(
                                    onClick = onClearAll,
                                    modifier = Modifier.testTag("notif_clear_all_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.notif_center_clear_all),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }
                }

                // Category Filter Bar
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .testTag("notif_filter_row"),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        val selected = selectedCategory == null
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = null },
                            label = {
                                Text(
                                    text = if (unreadCount > 0) "${stringResource(R.string.notif_cat_all)} ($unreadCount)"
                                    else stringResource(R.string.notif_cat_all),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primaryAccent.copy(alpha = 0.22f),
                                selectedLabelColor = primaryAccent
                            ),
                            modifier = Modifier.testTag("notif_filter_ALL")
                        )
                    }

                    items(NotificationCategory.entries) { cat ->
                        val selected = selectedCategory == cat
                        val catUnread = unreadByCategory[cat] ?: 0
                        val meta = categoryVisuals(cat)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            leadingIcon = {
                                Icon(
                                    imageVector = meta.icon,
                                    contentDescription = null,
                                    tint = if (selected) meta.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                val labelText = stringResource(meta.labelRes)
                                Text(
                                    text = if (catUnread > 0) "$labelText ($catUnread)" else labelText,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = meta.color.copy(alpha = 0.20f),
                                selectedLabelColor = meta.color
                            ),
                            modifier = Modifier.testTag("notif_filter_${cat.name}")
                        )
                    }
                }

                // Notification Cards List
                if (filteredNotifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedCategory == null) {
                                    stringResource(R.string.modal_notif_empty)
                                } else {
                                    stringResource(R.string.notif_center_empty_filtered)
                                },
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("notif_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredNotifications, key = { it.id }) { entity ->
                            NotificationEntityCard(
                                entity = entity,
                                isDark = isDark,
                                primaryAccent = primaryAccent,
                                onClick = {
                                    if (!entity.isRead) onMarkRead(entity.id)
                                    onOpenTarget(entity)
                                },
                                onMarkRead = { onMarkRead(entity.id) },
                                onDelete = { onDeleteNotification(entity.id) }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationEntityCard(
    entity: AppNotificationEntity,
    isDark: Boolean,
    primaryAccent: Color,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit
) {
    val cat = NotificationCategory.fromRaw(entity.category)
    val meta = categoryVisuals(cat)

    val containerColor by animateColorAsState(
        targetValue = if (!entity.isRead) {
            if (isDark) Color(0xFF132645).copy(alpha = 0.92f)
            else primaryAccent.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.56f else 0.80f)
        },
        label = "notif_card_bg"
    )

    val borderColor = if (!entity.isRead) {
        meta.color.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.22f else 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (!entity.isRead) 1.2.dp else 0.7.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("notif_item_${entity.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(meta.color.copy(alpha = if (!entity.isRead) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = meta.icon,
                    contentDescription = stringResource(meta.labelRes),
                    tint = meta.color,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!entity.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(primaryAccent)
                                .testTag("notif_unread_dot_${entity.id}")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Text(
                        text = entity.title,
                        fontSize = 14.sp,
                        fontWeight = if (!entity.isRead) FontWeight.Bold else FontWeight.Medium,
                        color = if (!entity.isRead) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = entity.message,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (!entity.isRead) 0.95f else 0.75f
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = meta.color.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = stringResource(meta.labelRes),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = meta.color,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = formatNotificationTimestamp(entity.createdAtMillis),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Top
            ) {
                if (!entity.isRead) {
                    IconButton(
                        onClick = onMarkRead,
                        modifier = Modifier.testTag("notif_mark_read_${entity.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.notif_center_mark_read_desc),
                            tint = primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("notif_delete_${entity.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.notif_center_delete_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private data class CategoryVisualMeta(
    val labelRes: Int,
    val icon: ImageVector,
    val color: Color
)

private fun categoryVisuals(category: NotificationCategory): CategoryVisualMeta = when (category) {
    NotificationCategory.TASKS -> CategoryVisualMeta(R.string.notif_cat_tasks, Icons.Default.TaskAlt, Color(0xFF3B82F6))
    NotificationCategory.TRANSFER -> CategoryVisualMeta(R.string.notif_cat_transfer, Icons.Default.SwapHoriz, Color(0xFF00D4FF))
    NotificationCategory.REMOTE_SHARE -> CategoryVisualMeta(R.string.notif_cat_remote_share, Icons.Default.CloudDone, Color(0xFF6366F1))
    NotificationCategory.STORAGE -> CategoryVisualMeta(R.string.notif_cat_storage, Icons.Default.Storage, Color(0xFFF59E0B))
    NotificationCategory.SUBSCRIPTION -> CategoryVisualMeta(R.string.notif_cat_subscription, Icons.Default.Diamond, Color(0xFFA855F7))
    NotificationCategory.APP_UPDATE -> CategoryVisualMeta(R.string.notif_cat_app_update, Icons.Default.SystemUpdate, Color(0xFF10B981))
    NotificationCategory.SECURITY -> CategoryVisualMeta(R.string.notif_cat_security, Icons.Default.Security, Color(0xFFEF4444))
    NotificationCategory.GENERAL -> CategoryVisualMeta(R.string.notif_cat_general, Icons.Default.Notifications, Color(0xFF0EA5E9))
}

private fun formatNotificationTimestamp(createdAtMillis: Long): String {
    val diff = (System.currentTimeMillis() - createdAtMillis).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(createdAtMillis))
    }
}
