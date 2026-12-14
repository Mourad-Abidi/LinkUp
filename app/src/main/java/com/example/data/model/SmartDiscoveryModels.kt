package com.example.data.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R

enum class CloudInsightProvider(
    val displayName: String,
    val brandColorHex: Long
) {
    GOOGLE_DRIVE("Google Drive", 0xFF1A73E8L),
    DROPBOX("Dropbox", 0xFF0061FFL),
    ONEDRIVE("OneDrive", 0xFF0078D4L);

    companion object {
        fun fromRawProvider(raw: String?): CloudInsightProvider? {
            val normalized = raw?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
            return when {
                normalized.contains("google") || normalized == "drive" -> GOOGLE_DRIVE
                normalized.contains("dropbox") -> DROPBOX
                normalized.contains("onedrive") || normalized.contains("one drive") || normalized.contains("microsoft") -> ONEDRIVE
                else -> null
            }
        }
    }
}

@Immutable
data class InternalStorageInsight(
    val isAvailable: Boolean = false,
    val volumeLabel: String = "Internal Storage",
    val mountPath: String = "",
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val indexedFilesCount: Int = 0,
    val categoryBreakdown: Map<FileCategory, Long> = emptyMap(),
    val categoryCounts: Map<FileCategory, Int> = emptyMap()
) {
    val usedRatio: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class SdCardStorageInsight(
    val isDetected: Boolean = false,
    val isMounted: Boolean = false,
    val isReadable: Boolean = false,
    val volumeLabel: String = "SD Card",
    val mountPath: String = "",
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val statusMessage: String = "No SD card detected",
    val categoryBreakdown: Map<FileCategory, Long> = emptyMap(),
    val categoryCounts: Map<FileCategory, Int> = emptyMap()
) {
    val usedRatio: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class CloudStorageInsight(
    val id: String,
    val provider: CloudInsightProvider,
    val accountName: String,
    val accountEmail: String,
    val totalQuotaBytes: Long,
    val usedBytes: Long,
    val availableBytes: Long,
    val hasQuotaMetadata: Boolean,
    val isConnected: Boolean,
    val statusLabel: String,
    val lastSyncLabel: String
) {
    val usedRatio: Float
        get() = if (totalQuotaBytes > 0L) (usedBytes.toFloat() / totalQuotaBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class StorageInsightsSummary(
    val internalStorage: InternalStorageInsight = InternalStorageInsight(),
    val sdCard: SdCardStorageInsight = SdCardStorageInsight(),
    val cloudAccounts: List<CloudStorageInsight> = emptyList(),
    val hasStoragePermission: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastUpdatedMs: Long = 0L
)

@Immutable
data class EmptyFolderItem(
    val name: String,
    val path: String,
    val modifiedTime: Long,
    val parentDirectory: String,
    val source: StorageSource = StorageSource.LOCAL
)

enum class LargeFilesSortOption(val label: String, @param:StringRes val labelRes: Int) {
    LARGEST("Largest", R.string.sort_largest),
    SMALLEST("Smallest", R.string.sort_smallest),
    FILE_TYPE("File Type", R.string.sort_file_type)
}

enum class OldDownloadsSortOption(val label: String, @param:StringRes val labelRes: Int) {
    DATE_OLDEST("Oldest First", R.string.sort_oldest_first),
    DATE_NEWEST("Newest First", R.string.sort_newest_first),
    SIZE("Size", R.string.files_sort_size),
    FILE_TYPE("File Type", R.string.sort_file_type)
}

enum class RecentlyModifiedSortOption(val label: String, @param:StringRes val labelRes: Int) {
    NEWEST("Newest", R.string.sort_newest),
    OLDEST("Oldest", R.string.sort_oldest)
}
