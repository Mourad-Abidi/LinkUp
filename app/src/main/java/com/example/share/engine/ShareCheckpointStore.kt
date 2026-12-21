package com.example.share.engine

import android.content.Context
import com.example.share.model.TransferSavedFileRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class FileChunkCheckpoint(
    val fileId: String,
    val fileName: String,
    val relativePath: String,
    val partFilePath: String,
    val declaredSizeBytes: Long,
    val chunkSizeBytes: Int,
    val lastVerifiedChunkIndex: Int, // -1 if no chunk verified yet
    val bytesVerified: Long,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class TransferResumeRecord(
    val transferId: String,
    val direction: String, // "SEND" or "RECEIVE"
    val peerName: String,
    val peerIp: String,
    val peerPort: Int,
    val sessionPin: String,
    val chunkSizeBytes: Int,
    val fileCheckpoints: Map<String, FileChunkCheckpoint>,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

/**
 * Persistent JSON store for chunk-level transfer resume checkpoints and saved file paths
 * (enables resuming multi-GB files after pause/interruption and opening received files from History).
 */
class ShareCheckpointStore(context: Context) {

    private val storeDir = File(context.applicationContext.filesDir, "share_checkpoints").apply { mkdirs() }
    private val savedIndexFile = File(storeDir, "saved_files_index.json")
    private val lock = Any()

    private fun checkpointFile(transferId: String): File {
        val safeId = SafeStorageHelper.sanitizeFileName(transferId).take(64)
        return File(storeDir, "cp_${safeId}.json")
    }

    fun saveCheckpoint(record: TransferResumeRecord) {
        synchronized(lock) {
            try {
                val root = JSONObject().apply {
                    put("transferId", record.transferId)
                    put("direction", record.direction)
                    put("peerName", record.peerName)
                    put("peerIp", record.peerIp)
                    put("peerPort", record.peerPort)
                    put("sessionPin", record.sessionPin)
                    put("chunkSizeBytes", record.chunkSizeBytes)
                    put("updatedAtEpochMs", record.updatedAtEpochMs)
                    val arr = JSONArray()
                    record.fileCheckpoints.values.forEach { cp ->
                        arr.put(JSONObject().apply {
                            put("fileId", cp.fileId)
                            put("fileName", cp.fileName)
                            put("relativePath", cp.relativePath)
                            put("partFilePath", cp.partFilePath)
                            put("declaredSizeBytes", cp.declaredSizeBytes)
                            put("chunkSizeBytes", cp.chunkSizeBytes)
                            put("lastVerifiedChunkIndex", cp.lastVerifiedChunkIndex)
                            put("bytesVerified", cp.bytesVerified)
                            put("updatedAtEpochMs", cp.updatedAtEpochMs)
                        })
                    }
                    put("files", arr)
                }
                val target = checkpointFile(record.transferId)
                val tmp = File(storeDir, "${target.name}.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(root.toString())
                    tmp.delete()
                }
            } catch (_: Exception) {
                // Best-effort persistence
            }
        }
    }

    fun loadCheckpoint(transferId: String): TransferResumeRecord? {
        synchronized(lock) {
            val file = checkpointFile(transferId)
            if (!file.exists()) return null
            return try {
                val root = JSONObject(file.readText())
                val filesArr = root.optJSONArray("files") ?: JSONArray()
                val map = LinkedHashMap<String, FileChunkCheckpoint>()
                for (i in 0 until filesArr.length()) {
                    val obj = filesArr.getJSONObject(i)
                    val cp = FileChunkCheckpoint(
                        fileId = obj.getString("fileId"),
                        fileName = obj.optString("fileName", ""),
                        relativePath = obj.optString("relativePath", ""),
                        partFilePath = obj.optString("partFilePath", ""),
                        declaredSizeBytes = obj.optLong("declaredSizeBytes", 0L),
                        chunkSizeBytes = obj.optInt("chunkSizeBytes", 4 * 1024 * 1024),
                        lastVerifiedChunkIndex = obj.optInt("lastVerifiedChunkIndex", -1),
                        bytesVerified = obj.optLong("bytesVerified", 0L),
                        updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L)
                    )
                    map[cp.fileId] = cp
                }
                TransferResumeRecord(
                    transferId = root.getString("transferId"),
                    direction = root.optString("direction", "RECEIVE"),
                    peerName = root.optString("peerName", ""),
                    peerIp = root.optString("peerIp", ""),
                    peerPort = root.optInt("peerPort", 8989),
                    sessionPin = root.optString("sessionPin", ""),
                    chunkSizeBytes = root.optInt("chunkSizeBytes", 4 * 1024 * 1024),
                    fileCheckpoints = map,
                    updatedAtEpochMs = root.optLong("updatedAtEpochMs", 0L)
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    fun clearCheckpoint(transferId: String) {
        synchronized(lock) {
            runCatching { checkpointFile(transferId).delete() }
        }
    }

    fun getLatestResumable(direction: String? = null): TransferResumeRecord? {
        synchronized(lock) {
            val files = storeDir.listFiles { f -> f.name.startsWith("cp_") && f.name.endsWith(".json") }
                ?: return null
            return files
                .sortedByDescending { it.lastModified() }
                .mapNotNull { file ->
                    val tid = file.name.removePrefix("cp_").removeSuffix(".json")
                    loadCheckpoint(tid)
                }
                .firstOrNull { rec ->
                    (direction == null || rec.direction == direction) &&
                        rec.fileCheckpoints.values.any { it.bytesVerified < it.declaredSizeBytes }
                }
        }
    }

    fun recordSavedFiles(record: TransferSavedFileRecord) {
        synchronized(lock) {
            try {
                val all = loadAllSavedFilesInternal().toMutableMap()
                all[record.transferId] = record
                // Keep latest 120 entries bounded
                val trimmed = all.values.sortedByDescending { it.timestamp }.take(120)
                val arr = JSONArray()
                trimmed.forEach { rec ->
                    arr.put(JSONObject().apply {
                        put("transferId", rec.transferId)
                        put("rootDirectory", rec.rootDirectory)
                        put("direction", rec.direction)
                        put("peerName", rec.peerName)
                        put("timestamp", rec.timestamp)
                        val pathsArr = JSONArray()
                        rec.filePaths.forEach { pathsArr.put(it) }
                        put("filePaths", pathsArr)
                    })
                }
                savedIndexFile.writeText(arr.toString())
            } catch (_: Exception) {
                // Non-fatal
            }
        }
    }

    fun getSavedFiles(transferId: String): TransferSavedFileRecord? {
        synchronized(lock) {
            return loadAllSavedFilesInternal()[transferId]
        }
    }

    fun getAllSavedFiles(): Map<String, TransferSavedFileRecord> {
        synchronized(lock) {
            return loadAllSavedFilesInternal()
        }
    }

    private fun loadAllSavedFilesInternal(): Map<String, TransferSavedFileRecord> {
        if (!savedIndexFile.exists()) return emptyMap()
        return try {
            val arr = JSONArray(savedIndexFile.readText())
            val map = LinkedHashMap<String, TransferSavedFileRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val pathsArr = obj.optJSONArray("filePaths") ?: JSONArray()
                val paths = mutableListOf<String>()
                for (j in 0 until pathsArr.length()) {
                    val p = pathsArr.optString(j)
                    if (p.isNotBlank()) paths.add(p)
                }
                val rec = TransferSavedFileRecord(
                    transferId = obj.getString("transferId"),
                    filePaths = paths,
                    rootDirectory = obj.optString("rootDirectory", ""),
                    direction = obj.optString("direction", "RECEIVE"),
                    peerName = obj.optString("peerName", ""),
                    timestamp = obj.optLong("timestamp", 0L)
                )
                map[rec.transferId] = rec
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
