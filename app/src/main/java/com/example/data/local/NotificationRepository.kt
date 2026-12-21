package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

class NotificationRepository private constructor(
    private val context: Context,
    private val dao: AppNotificationDao
) {
    private val prefs by lazy {
        context.getSharedPreferences("linkup_notification_repo", Context.MODE_PRIVATE)
    }

    fun observeAll(): Flow<List<AppNotificationEntity>> = dao.observeAll()

    fun observeUnreadCount(): Flow<Int> = dao.observeUnreadCount()

    suspend fun getAllSnapshot(): List<AppNotificationEntity> = withContext(Dispatchers.IO) {
        dao.getAllSnapshot()
    }

    suspend fun seedInitialNotificationsIfNeeded() {
        withContext(Dispatchers.IO) {
            if (prefs.getBoolean(KEY_INITIAL_SEEDED, false)) return@withContext
            prefs.edit().putBoolean(KEY_INITIAL_SEEDED, true).apply()
            if (dao.count() > 0) return@withContext

            val now = System.currentTimeMillis()
            val seeds = listOf(
                AppNotificationEntity(
                    id = "seed_welcome_general",
                    category = NotificationCategory.GENERAL.name,
                    title = "Welcome to LinkUp Center",
                    message = "All your task reminders, transfers, remote share links, storage alerts, and security events appear here.",
                    createdAtMillis = now - 300_000L,
                    isRead = false,
                    targetRoute = AppNotificationEntity.defaultTargetRouteFor(NotificationCategory.GENERAL)
                ),
                AppNotificationEntity(
                    id = "seed_security_vault",
                    category = NotificationCategory.SECURITY.name,
                    title = "Encrypted Vault Ready",
                    message = "AES-256-GCM encryption is active to protect your private vault and remote shares.",
                    createdAtMillis = now - 1_800_000L,
                    isRead = false,
                    targetRoute = AppNotificationEntity.defaultTargetRouteFor(NotificationCategory.SECURITY)
                )
            )
            dao.upsertAll(seeds)
        }
    }

    suspend fun recordNotification(
        category: NotificationCategory,
        title: String,
        message: String,
        targetRoute: String? = AppNotificationEntity.defaultTargetRouteFor(category),
        targetArg: String? = null,
        isImportant: Boolean = false,
        id: String = "notif_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}",
        createdAtMillis: Long = System.currentTimeMillis()
    ): AppNotificationEntity = withContext(Dispatchers.IO) {
        val entity = AppNotificationEntity(
            id = id,
            category = category.name,
            title = title,
            message = message,
            createdAtMillis = createdAtMillis,
            isRead = false,
            targetRoute = targetRoute,
            targetArg = targetArg,
            isImportant = isImportant
        )
        dao.upsert(entity)
        entity
    }

    suspend fun postNotification(
        title: String,
        message: String,
        category: NotificationCategory,
        actionTargetRoute: String? = AppNotificationEntity.defaultTargetRouteFor(category),
        targetArg: String? = null,
        isImportant: Boolean = false
    ): AppNotificationEntity = recordNotification(
        category = category,
        title = title,
        message = message,
        targetRoute = actionTargetRoute,
        targetArg = targetArg,
        isImportant = isImportant
    )

    suspend fun markRead(id: String) {
        withContext(Dispatchers.IO) {
            dao.markRead(id)
        }
    }

    suspend fun markAllRead() {
        withContext(Dispatchers.IO) {
            dao.markAllRead()
        }
    }

    suspend fun deleteNotification(id: String) {
        withContext(Dispatchers.IO) {
            dao.deleteById(id)
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            dao.clearAll()
        }
    }

    companion object {
        private const val KEY_INITIAL_SEEDED = "initial_notifications_seeded_v1"

        @Volatile
        private var INSTANCE: NotificationRepository? = null

        fun getInstance(context: Context): NotificationRepository {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.context === appCtx) {
                return existing
            }
            return synchronized(this) {
                val cur = INSTANCE
                if (cur != null && cur.context === appCtx) {
                    cur
                } else {
                    NotificationRepository(
                        appCtx,
                        AppDatabase.getDatabase(appCtx).appNotificationDao()
                    ).also { INSTANCE = it }
                }
            }
        }
    }
}
