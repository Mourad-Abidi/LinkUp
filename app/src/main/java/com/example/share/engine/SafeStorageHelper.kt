package com.example.share.engine

import android.content.Context
import android.os.StatFs
import java.io.File

object SafeStorageHelper {

    private const val PARTIAL_DIR_NAME = ".linkup_partial"
    private const val SAFETY_BUFFER_BYTES = 5L * 1024L * 1024L // 5 MB headroom

    /**
     * Sanitizes an incoming filename against directory traversal, control characters, and OS-reserved characters.
     */
    fun sanitizeFileName(rawName: String): String {
        var clean = rawName.trim()
        clean = clean.replace("\\", "/")
        clean = clean.substringAfterLast("/")
        clean = clean.replace("..", "")
        clean = clean.replace(Regex("[\\\\/:*?\"<>|\u0000-\u001F]"), "_")
        if (clean.isBlank() || clean == ".") {
            clean = "received_file_${System.currentTimeMillis()}"
        }
        return clean
    }

    /**
     * Sanitizes a relative folder path (e.g., "Photos/Vacation/img1.jpg") while strictly blocking
     * path traversal (".."), absolute roots ("/", "C:"), null bytes, and reserved characters.
     */
    fun sanitizeRelativePath(rawRelativePath: String, fallbackFileName: String): String {
        val cleanedRaw = rawRelativePath.replace("\\", "/").trim()
        if (cleanedRaw.isBlank()) {
            return sanitizeFileName(fallbackFileName)
        }
        // Strip Windows drive letter prefix like "C:"
        val withoutDrive = cleanedRaw.replace(Regex("^[a-zA-Z]:"), "")
        val segments = withoutDrive
            .split("/")
            .map { seg -> seg.trim() }
            .filter { seg -> seg.isNotEmpty() && seg != "." && seg != ".." }
            .map { seg ->
                seg.replace("..", "")
                    .replace(Regex("[\\\\/:*?\"<>|\u0000-\u001F]"), "_")
                    .trim()
            }
            .filter { it.isNotEmpty() && it != "." }

        if (segments.isEmpty()) {
            return sanitizeFileName(fallbackFileName)
        }
        return segments.joinToString("/")
    }

    /**
     * Returns available free space in bytes using 64-bit StatFs counters. Returns -1L if unavailable.
     */
    fun getAvailableBytes(directory: File): Long {
        return try {
            var probe: File? = directory
            while (probe != null && !probe.exists()) {
                probe = probe.parentFile
            }
            val target = probe ?: return -1L
            val stat = StatFs(target.path)
            val available = stat.availableBytes
            if (available > 0L) {
                available
            } else if (stat.blockCountLong > 0L && stat.blockSizeLong > 0L) {
                stat.availableBlocksLong * stat.blockSizeLong
            } else {
                target.usableSpace.takeIf { it > 0L } ?: -1L
            }
        } catch (_: Exception) {
            try {
                directory.usableSpace.takeIf { it > 0L } ?: -1L
            } catch (_: Exception) {
                -1L
            }
        }
    }

    /**
     * Checks if target storage has enough free space for the declared 64-bit byte size.
     */
    fun hasAvailableSpace(directory: File, requiredBytes: Long): Boolean {
        if (requiredBytes <= 0L) return true
        val available = getAvailableBytes(directory)
        if (available < 0L) return true // StatFs unavailable on exotic virtual path
        return available > (requiredBytes + SAFETY_BUFFER_BYTES)
    }

    /**
     * Resolves the Linkup/Received directory for all incoming shared files in real device storage.
     */
    fun getReceivedFilesDirectory(context: Context): File {
        return com.example.data.local.LinkupStorageManager.getSubfolder(
            context,
            com.example.data.local.LinkupFolderCategory.RECEIVED
        )
    }

    /**
     * Resolves the Linkup/Received directory for an incoming shared file.
     */
    fun getReceivedDirectoryForFile(context: Context, fileName: String, mimeType: String? = null): File {
        return getReceivedFilesDirectory(context)
    }

    /**
     * Resolves the safe parent directory and unique destination file preserving folder structure.
     * Guarantees the resolved canonical path stays strictly inside [targetDir].
     */
    fun createSafeDestinationFile(targetDir: File, rawFileName: String): File {
        val cleanName = sanitizeFileName(rawFileName)
        return com.example.data.local.LinkupStorageManager.resolveUniqueFile(targetDir, cleanName)
    }

    fun resolveDestinationWithRelativePath(
        targetDir: File,
        rawFileName: String,
        rawRelativePath: String
    ): File {
        val safeRel = sanitizeRelativePath(rawRelativePath, rawFileName)
        val lastSlash = safeRel.lastIndexOf('/')
        val destParent = if (lastSlash > 0) {
            val subPath = safeRel.substring(0, lastSlash)
            val candidate = File(targetDir, subPath)
            val rootCanonical = runCatching { targetDir.canonicalPath }.getOrDefault(targetDir.absolutePath)
            val candidateCanonical = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
            if (candidateCanonical.startsWith(rootCanonical)) {
                candidate.mkdirs()
                candidate
            } else {
                targetDir
            }
        } else {
            targetDir
        }
        val leafName = if (lastSlash >= 0) safeRel.substring(lastSlash + 1) else safeRel
        return File(destParent, sanitizeFileName(leafName))
    }

    /**
     * Returns an isolated temporary `.linkup_part` file for chunked/resumable downloads so
     * incomplete or corrupted data is never exposed as a completed file in LinkUp storage.
     */
    fun getPartFile(targetDir: File, transferId: String, fileId: String): File {
        val partialDir = File(targetDir, PARTIAL_DIR_NAME).apply { mkdirs() }
        val safeTid = sanitizeFileName(transferId).take(48)
        val safeFid = sanitizeFileName(fileId).take(48)
        return File(partialDir, "${safeTid}_${safeFid}.linkup_part")
    }
}
