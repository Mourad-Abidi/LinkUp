package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageSource

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey val normalizedPath: String,
    val id: String,
    val name: String,
    val path: String,
    val parentDirectory: String,
    val sizeBytes: Long,
    val modifiedTime: Long,
    val accessedTime: Long,
    val extension: String,
    val categoryName: String,
    val sourceName: String,
    val mimeType: String,
    val contentUriString: String?,
    val isHidden: Boolean,
    val actionType: String = ACTION_OPENED
) {
    fun toFileItem(): FileItem {
        val cat = runCatching { FileCategory.valueOf(categoryName) }.getOrDefault(FileCategory.OTHER)
        val src = runCatching { StorageSource.valueOf(sourceName) }.getOrDefault(StorageSource.LOCAL)
        return FileItem(
            id = id,
            name = name,
            path = path,
            sizeBytes = sizeBytes,
            modifiedTime = modifiedTime,
            isDirectory = false,
            extension = extension,
            category = cat,
            source = src,
            isFavorite = false,
            isInVault = false,
            isSelected = false,
            mimeType = mimeType,
            contentUriString = contentUriString,
            parentDirectory = parentDirectory,
            isHidden = isHidden
        )
    }

    companion object {
        const val ACTION_OPENED = "OPENED"
        const val ACTION_MODIFIED = "MODIFIED"
        const val ACTION_CREATED = "CREATED"
        const val ACTION_EXTRACTED = "EXTRACTED"

        fun fromFileItem(
            item: FileItem,
            accessedTime: Long = System.currentTimeMillis(),
            actionType: String = ACTION_OPENED
        ): RecentFileEntity {
            val normalized = StorageScannerEngine.normalizePathKey(item.path)
            val parent = item.parentDirectory.ifBlank {
                java.io.File(item.path).parent.orEmpty()
            }
            return RecentFileEntity(
                normalizedPath = normalized,
                id = item.id.ifBlank { "recent_${normalized.hashCode()}" },
                name = item.name,
                path = item.path,
                parentDirectory = parent,
                sizeBytes = item.sizeBytes,
                modifiedTime = item.modifiedTime,
                accessedTime = accessedTime,
                extension = item.extension,
                categoryName = item.category.name,
                sourceName = item.source.name,
                mimeType = item.mimeType,
                contentUriString = item.contentUriString,
                isHidden = item.isHidden,
                actionType = actionType
            )
        }
    }
}
