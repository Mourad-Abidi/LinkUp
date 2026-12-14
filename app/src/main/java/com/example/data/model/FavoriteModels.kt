package com.example.data.model

import androidx.annotation.StringRes
import com.example.R
import com.example.data.local.StorageScannerEngine
import java.io.File
import java.util.Locale

enum class FavoriteFilter(val label: String, @param:StringRes val labelRes: Int) {
    ALL("All", R.string.search_filter_all),
    IMAGES("Images", R.string.search_filter_images),
    VIDEOS("Videos", R.string.search_filter_videos),
    AUDIO("Audio", R.string.category_audio),
    DOCUMENTS("Documents", R.string.search_filter_documents),
    FOLDERS("Folders", R.string.search_filter_folders),
    OTHER("Other files", R.string.fav_filter_other)
}

enum class FavoriteSortBy(val label: String, @param:StringRes val labelRes: Int) {
    NAME("Name", R.string.sort_name),
    FILE_TYPE("File type", R.string.sort_file_type),
    FILE_SIZE("File size", R.string.sort_file_size)
}

data class FavoriteItem(
    val normalizedPath: String,
    val path: String,
    val name: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val category: FileCategory,
    val extension: String,
    val mimeType: String,
    val contentUriString: String?,
    val addedAt: Long,
    val modifiedTime: Long,
    val isAvailable: Boolean = true
) {
    val formattedSize: String
        get() = if (isDirectory) {
            if (sizeBytes > 0L) "Folder • ${StorageDevice.formatBytes(sizeBytes)}" else "Folder"
        } else {
            StorageDevice.formatBytes(sizeBytes)
        }

    val fileTypeLabel: String
        get() {
            if (isDirectory) return "Folder"
            val extUpper = extension.trim().uppercase(Locale.ROOT)
            return when {
                category == FileCategory.IMAGES -> if (extUpper.isNotEmpty()) "$extUpper Image" else "Image"
                category == FileCategory.VIDEOS -> if (extUpper.isNotEmpty()) "$extUpper Video" else "Video"
                category == FileCategory.AUDIO -> if (extUpper.isNotEmpty()) "$extUpper Audio" else "Audio"
                category == FileCategory.PDF -> "PDF Document"
                category == FileCategory.DOCUMENTS -> if (extUpper.isNotEmpty()) "$extUpper Document" else "Document"
                category == FileCategory.ARCHIVES -> if (extUpper.isNotEmpty()) "$extUpper Archive" else "Archive"
                category == FileCategory.APK -> "Android Package"
                extUpper.isNotEmpty() -> "$extUpper File"
                else -> category.displayName
            }
        }

    val locationDisplay: String
        get() = parentPath.ifBlank {
            File(path).parent?.takeIf { it.isNotBlank() } ?: path.ifBlank { "Internal Storage" }
        }

    fun matchesFilter(filter: FavoriteFilter): Boolean = when (filter) {
        FavoriteFilter.ALL -> true
        FavoriteFilter.IMAGES -> !isDirectory && category == FileCategory.IMAGES
        FavoriteFilter.VIDEOS -> !isDirectory && category == FileCategory.VIDEOS
        FavoriteFilter.AUDIO -> !isDirectory && category == FileCategory.AUDIO
        FavoriteFilter.DOCUMENTS -> !isDirectory && (category == FileCategory.DOCUMENTS || category == FileCategory.PDF)
        FavoriteFilter.FOLDERS -> isDirectory
        FavoriteFilter.OTHER -> !isDirectory && category !in listOf(
            FileCategory.IMAGES,
            FileCategory.VIDEOS,
            FileCategory.AUDIO,
            FileCategory.DOCUMENTS,
            FileCategory.PDF
        )
    }

    fun toFileItem(): FileItem {
        val normExt = extension.ifBlank {
            if (isDirectory) "" else StorageScannerEngine.extractExtension(name)
        }
        return FileItem(
            id = path.ifBlank { normalizedPath },
            name = name,
            path = path,
            sizeBytes = sizeBytes,
            modifiedTime = modifiedTime,
            isDirectory = isDirectory,
            extension = normExt,
            category = category,
            source = StorageSource.LOCAL,
            isFavorite = true,
            mimeType = mimeType,
            contentUriString = contentUriString,
            parentDirectory = parentPath,
            isHidden = name.startsWith(".")
        )
    }
}
