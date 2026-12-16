package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.NotificationItem
import java.text.DateFormat
import java.util.Date

enum class NotificationCategory {
    TASKS,
    TRANSFER,
    REMOTE_SHARE,
    STORAGE,
    SUBSCRIPTION,
    APP_UPDATE,
    SECURITY,
    GENERAL;

    companion object {
        fun fromRaw(raw: String?): NotificationCategory {
            val upper = raw?.trim()?.uppercase().orEmpty()
            return when (upper) {
                "TASKS", "TASK", "REMINDER" -> TASKS
                "TRANSFER", "TRANSFERS", "LINKUP_SHARE" -> TRANSFER
                "REMOTE_SHARE", "REMOTE" -> REMOTE_SHARE
                "STORAGE", "SUGGESTION" -> STORAGE
                "SUBSCRIPTION", "BILLING", "PAYMENT" -> SUBSCRIPTION
                "APP_UPDATE", "UPDATE" -> APP_UPDATE
                "SECURITY", "VAULT" -> SECURITY
                else -> GENERAL
            }
        }
    }
}

@Entity(tableName = "app_notifications")
data class AppNotificationEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String,
    val message: String,
    val createdAtMillis: Long,
    val isRead: Boolean = false,
    val targetRoute: String? = null,
    val targetArg: String? = null,
    val isImportant: Boolean = false
) {
    fun toNotificationItem(): NotificationItem {
        val now = System.currentTimeMillis()
        val diff = (now - createdAtMillis).coerceAtLeast(0L)
        val formatted = when {
            diff < 60_000L -> "Just now"
            diff < 3_600_000L -> "${diff / 60_000L}m ago"
            diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
            else -> DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(createdAtMillis))
        }
        return NotificationItem(
            id = id,
            title = title,
            message = message,
            timeFormatted = formatted,
            isRead = isRead,
            type = NotificationCategory.fromRaw(category).name
        )
    }

    companion object {
        fun defaultTargetRouteFor(cat: NotificationCategory): String = when (cat) {
            NotificationCategory.TASKS -> "tasks_tool"
            NotificationCategory.TRANSFER -> "linkup_share"
            NotificationCategory.REMOTE_SHARE -> "remote_sharing"
            NotificationCategory.STORAGE -> "storage_analyzer"
            NotificationCategory.SUBSCRIPTION -> "subscription_page"
            NotificationCategory.APP_UPDATE -> "settings_about"
            NotificationCategory.SECURITY -> "private_vault"
            NotificationCategory.GENERAL -> "home"
        }
    }
}
