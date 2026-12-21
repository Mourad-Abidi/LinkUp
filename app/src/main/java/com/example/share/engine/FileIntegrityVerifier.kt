package com.example.share.engine

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

object FileIntegrityVerifier {

    const val DEFAULT_BUFFER_SIZE = 256 * 1024 // 256 KB streaming buffer for high-speed large transfers

    /**
     * Computes the SHA-256 hash of a file without reading the entire file into memory.
     */
    fun calculateSha256(file: File, bufferSize: Int = DEFAULT_BUFFER_SIZE): String {
        if (!file.exists() || !file.canRead()) return ""
        return try {
            FileInputStream(file).use { calculateSha256(it, bufferSize) }
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Computes the SHA-256 hash from an InputStream using streaming reads.
     */
    fun calculateSha256(inputStream: InputStream, bufferSize: Int = DEFAULT_BUFFER_SIZE): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(bufferSize.coerceAtLeast(8 * 1024))
        var bytesRead: Int
        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
            digest.update(buffer, 0, bytesRead)
        }
        return toHexString(digest.digest())
    }

    /**
     * Computes the SHA-256 hash of a byte slice (used for per-chunk integrity verification).
     */
    fun calculateSha256Bytes(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(data, offset, length)
        return toHexString(digest.digest())
    }

    /**
     * Updates a running MessageDigest across an existing prefix of a file (used when resuming
     * a multi-GB transfer from the last verified chunk).
     */
    fun feedFilePrefixIntoDigest(file: File, lengthBytes: Long, digest: MessageDigest, bufferSize: Int = DEFAULT_BUFFER_SIZE): Long {
        if (lengthBytes <= 0L || !file.exists()) return 0L
        var remaining = lengthBytes
        var fed = 0L
        val buffer = ByteArray(bufferSize.coerceAtLeast(8 * 1024))
        RandomAccessFile(file, "r").use { raf ->
            while (remaining > 0L) {
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = raf.read(buffer, 0, toRead)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                remaining -= read.toLong()
                fed += read.toLong()
            }
        }
        return fed
    }

    /**
     * Computes SHA-256 of a specific 64-bit byte range within a file.
     */
    fun calculateRangeSha256(file: File, offset: Long, length: Long): String {
        if (!file.exists() || length < 0L || offset < 0L) return ""
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(minOf(DEFAULT_BUFFER_SIZE.toLong(), maxOf(8192L, length)).toInt())
        var remaining = length
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            while (remaining > 0L) {
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = raf.read(buffer, 0, toRead)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                remaining -= read.toLong()
            }
        }
        return toHexString(digest.digest())
    }

    /**
     * Verifies whether the computed SHA-256 checksum of a file matches the expected checksum.
     */
    fun verifyChecksum(file: File, expectedSha256: String): Boolean {
        if (expectedSha256.isBlank()) return false
        val computed = calculateSha256(file)
        return computed.equals(expectedSha256.trim(), ignoreCase = true)
    }

    fun toHexString(hashBytes: ByteArray): String {
        val hexString = StringBuilder(hashBytes.size * 2)
        for (b in hashBytes) {
            val hex = 0xff and b.toInt()
            if (hex < 0x10) hexString.append('0')
            hexString.append(Integer.toHexString(hex))
        }
        return hexString.toString()
    }
}
