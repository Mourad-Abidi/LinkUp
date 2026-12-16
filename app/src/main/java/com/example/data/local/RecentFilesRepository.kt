package com.example.data.local

import android.content.Context
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class RecentFilesRepository private constructor(
    private val dao: RecentFileDao
) {

    fun observeRecentFiles(): Flow<List<RecentFileEntity>> = dao.observeAll()

    suspend fun getRecentFilesSnapshot(): List<RecentFileEntity> = withContext(Dispatchers.IO) {
        dao.getAllSnapshot()
    }

    suspend fun recordAccess(
        item: FileItem,
        actionType: String = RecentFileEntity.ACTION_OPENED,
        accessedAtMillis: Long = System.currentTimeMillis()
    ) {
        if (item.isDirectory || item.path.isBlank()) return
        withContext(Dispatchers.IO) {
            dao.upsert(
                RecentFileEntity.fromFileItem(
                    item = item,
                    accessedTime = accessedAtMillis,
                    actionType = actionType
                )
            )
        }
    }

    suspend fun recordLocalFile(
        file: File,
        source: StorageSource = StorageSource.LOCAL,
        actionType: String = RecentFileEntity.ACTION_CREATED
    ) {
        if (!file.exists() || !file.isFile) return
        val ext = file.extension.lowercase()
        val mime = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        val item = FileItem(
            id = "local_${file.absolutePath.hashCode()}",
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            modifiedTime = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            isDirectory = false,
            extension = ext,
            category = StorageScannerEngine.determineCategory(ext, mime, file.absolutePath, false),
            source = source,
            mimeType = mime,
            parentDirectory = file.parent.orEmpty(),
            isHidden = file.isHidden || file.name.startsWith(".")
        )
        recordAccess(item, actionType = actionType, accessedAtMillis = System.currentTimeMillis())
    }

    suspend fun seedFromIndexedFilesIfEmpty(indexedFiles: List<FileItem>, maxCount: Int = 20) {
        if (indexedFiles.isEmpty()) return
        withContext(Dispatchers.IO) {
            if (dao.count() > 0) return@withContext
            val candidates = indexedFiles
                .asSequence()
                .filter { !it.isDirectory && it.path.isNotBlank() }
                .sortedByDescending { it.modifiedTime }
                .take(maxCount)
                .map {
                    RecentFileEntity.fromFileItem(
                        item = it,
                        accessedTime = it.modifiedTime,
                        actionType = RecentFileEntity.ACTION_MODIFIED
                    )
                }
                .toList()
            if (candidates.isNotEmpty()) {
                dao.upsertAll(candidates)
            }
        }
    }

    suspend fun onRenamedOrMoved(oldPath: String, newItem: FileItem) {
        if (newItem.isDirectory) return
        withContext(Dispatchers.IO) {
            val oldNorm = StorageScannerEngine.normalizePathKey(oldPath)
            dao.deleteByPath(oldPath, oldNorm)
            dao.upsert(
                RecentFileEntity.fromFileItem(
                    item = newItem,
                    accessedTime = System.currentTimeMillis(),
                    actionType = RecentFileEntity.ACTION_MODIFIED
                )
            )
        }
    }

    suspend fun onDeleted(path: String) {
        if (path.isBlank()) return
        withContext(Dispatchers.IO) {
            val norm = StorageScannerEngine.normalizePathKey(path)
            dao.deleteByPath(path, norm)
            dao.deleteByPathPrefix(path.trimEnd('/') + "/")
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            dao.clearAll()
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: RecentFilesRepository? = null

        fun getInstance(context: Context): RecentFilesRepository {
            val appCtx = context.applicationContext
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RecentFilesRepository(
                    AppDatabase.getDatabase(appCtx).recentFileDao()
                ).also { INSTANCE = it }
            }
        }

        fun matchesRecentFilter(item: FileItem, filter: RecentFilesFilter): Boolean {
            val ext = item.extension.lowercase().ifBlank { item.name.substringAfterLast('.', "").lowercase() }
            return when (filter) {
                RecentFilesFilter.ALL -> true
                RecentFilesFilter.IMAGES -> item.category == FileCategory.IMAGES || ext in IMAGE_EXTS
                RecentFilesFilter.VIDEOS -> item.category == FileCategory.VIDEOS || ext in VIDEO_EXTS
                RecentFilesFilter.MUSIC -> item.category == FileCategory.AUDIO || ext in AUDIO_EXTS
                RecentFilesFilter.DOCUMENTS -> item.category == FileCategory.DOCUMENTS ||
                    item.category == FileCategory.NOTES || ext in DOC_EXTS
                RecentFilesFilter.PDFS -> item.category == FileCategory.PDF || ext == "pdf"
                RecentFilesFilter.ARCHIVES -> item.category == FileCategory.ARCHIVES || ext in ARCHIVE_EXTS
                RecentFilesFilter.APPLICATIONS -> item.category == FileCategory.APK ||
                    item.category == FileCategory.APPLICATIONS || ext in APP_EXTS
                RecentFilesFilter.OTHER -> !matchesRecentFilter(item, RecentFilesFilter.IMAGES) &&
                    !matchesRecentFilter(item, RecentFilesFilter.VIDEOS) &&
                    !matchesRecentFilter(item, RecentFilesFilter.MUSIC) &&
                    !matchesRecentFilter(item, RecentFilesFilter.DOCUMENTS) &&
                    !matchesRecentFilter(item, RecentFilesFilter.PDFS) &&
                    !matchesRecentFilter(item, RecentFilesFilter.ARCHIVES) &&
                    !matchesRecentFilter(item, RecentFilesFilter.APPLICATIONS)
            }
        }

        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v")
        private val AUDIO_EXTS = setOf("mp3", "aac", "wav", "flac", "ogg", "m4a", "opus", "wma")
        private val DOC_EXTS = setOf("doc", "docx", "txt", "md", "rtf", "odt", "xls", "xlsx", "csv", "ppt", "pptx")
        private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
        private val APP_EXTS = setOf("apk", "apks", "xapk", "aab")
    }
}

enum class RecentFilesFilter {
    ALL,
    IMAGES,
    VIDEOS,
    MUSIC,
    DOCUMENTS,
    PDFS,
    ARCHIVES,
    APPLICATIONS,
    OTHER
}

enum class RecentFilesSort {
    RECENTLY_ACCESSED,
    RECENTLY_MODIFIED,
    NAME,
    FILE_TYPE
}
