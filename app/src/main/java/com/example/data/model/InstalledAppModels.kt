package com.example.data.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R

enum class InstalledAppFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.apps_filter_all),
    USER(R.string.apps_filter_user),
    SYSTEM(R.string.apps_filter_system),
    RECENTLY_INSTALLED(R.string.apps_filter_recent_installed),
    RECENTLY_UPDATED(R.string.apps_filter_recent_updated)
}

enum class InstalledAppSort(@param:StringRes val labelRes: Int) {
    NAME_ASC(R.string.apps_sort_name_asc),
    NAME_DESC(R.string.apps_sort_name_desc),
    LARGEST_SIZE(R.string.apps_sort_largest_size),
    RECENTLY_INSTALLED(R.string.apps_sort_recently_installed),
    RECENTLY_UPDATED(R.string.apps_sort_recently_updated)
}

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val sizeBytes: Long,
    val apkSizeBytes: Long,
    val firstInstallTimeMs: Long,
    val lastUpdateTimeMs: Long,
    val isSystemApp: Boolean,
    val isUpdatedSystemApp: Boolean,
    val isEnabled: Boolean,
    val isLaunchable: Boolean,
    val isSelfApp: Boolean,
    val targetSdkVersion: Int,
    val minSdkVersion: Int,
    val sourceDir: String,
    val categoryId: Int = -1
) {
    val isUserApp: Boolean get() = !isSystemApp
    val canUninstall: Boolean get() = !isSystemApp && !isSelfApp
}

@Immutable
data class InstalledAppPermissionInfo(
    val permissionName: String,
    val shortName: String,
    val label: String,
    val description: String,
    val isGranted: Boolean,
    val isRuntimeDangerous: Boolean
)

object InstalledAppsCatalogUtils {
    const val RECENT_WINDOW_MS = 30L * 24L * 60L * 60L * 1000L

    fun isRecentlyInstalled(
        app: InstalledAppInfo,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (app.firstInstallTimeMs <= 0L) return false
        val age = (nowMs - app.firstInstallTimeMs).coerceAtLeast(0L)
        return age <= RECENT_WINDOW_MS
    }

    fun isRecentlyUpdated(
        app: InstalledAppInfo,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (app.lastUpdateTimeMs <= 0L) return false
        if (app.lastUpdateTimeMs <= app.firstInstallTimeMs) return false
        val age = (nowMs - app.lastUpdateTimeMs).coerceAtLeast(0L)
        return age <= RECENT_WINDOW_MS
    }

    fun filterAndSort(
        apps: List<InstalledAppInfo>,
        filter: InstalledAppFilter,
        sort: InstalledAppSort,
        query: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<InstalledAppInfo> {
        val trimmedQuery = query.trim()
        val filtered = apps.filter { app ->
            val matchesFilter = when (filter) {
                InstalledAppFilter.ALL -> true
                InstalledAppFilter.USER -> app.isUserApp
                InstalledAppFilter.SYSTEM -> app.isSystemApp
                InstalledAppFilter.RECENTLY_INSTALLED -> isRecentlyInstalled(app, nowMs)
                InstalledAppFilter.RECENTLY_UPDATED -> isRecentlyUpdated(app, nowMs)
            }
            if (!matchesFilter) return@filter false
            if (trimmedQuery.isEmpty()) return@filter true
            app.appName.contains(trimmedQuery, ignoreCase = true) ||
                app.packageName.contains(trimmedQuery, ignoreCase = true)
        }

        return when (sort) {
            InstalledAppSort.NAME_ASC -> filtered.sortedWith(
                compareBy<InstalledAppInfo> { it.appName.lowercase() }.thenBy { it.packageName.lowercase() }
            )
            InstalledAppSort.NAME_DESC -> filtered.sortedWith(
                compareByDescending<InstalledAppInfo> { it.appName.lowercase() }.thenBy { it.packageName.lowercase() }
            )
            InstalledAppSort.LARGEST_SIZE -> filtered.sortedWith(
                compareByDescending<InstalledAppInfo> { it.sizeBytes }
                    .thenBy { it.appName.lowercase() }
            )
            InstalledAppSort.RECENTLY_INSTALLED -> filtered.sortedWith(
                compareByDescending<InstalledAppInfo> { it.firstInstallTimeMs }
                    .thenBy { it.appName.lowercase() }
            )
            InstalledAppSort.RECENTLY_UPDATED -> filtered.sortedWith(
                compareByDescending<InstalledAppInfo> { it.lastUpdateTimeMs }
                    .thenBy { it.appName.lowercase() }
            )
        }
    }
}
