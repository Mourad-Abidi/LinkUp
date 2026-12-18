package com.example.data.local

import android.content.Context
import com.example.data.model.Note
import com.example.data.model.Notebook
import com.example.ui.screens.premium.blocknote.BlockNoteAttachment
import com.example.ui.screens.premium.blocknote.BlockNoteAttachmentType
import com.example.ui.screens.premium.blocknote.BlockNoteRichDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BlockNoteBackupEntry(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val noteCount: Int,
    val isSingleNote: Boolean,
    val isValid: Boolean
)

data class BackupValidationResult(
    val isValid: Boolean,
    val noteCount: Int = 0,
    val notebookCount: Int = 0,
    val attachmentCount: Int = 0,
    val createdAtMillis: Long = 0L,
    val errorMessage: String? = null
)

data class BackupRestoreOutcome(
    val restoredNotesCount: Int,
    val restoredFoldersCount: Int,
    val restoredAssetsCount: Int
)

object BlockNoteBackupManager {

    private const val MANIFEST_FORMAT = "LINKUP_BLOC_NOTE_BACKUP"
    private const val MANIFEST_VERSION = 2
    private const val MANIFEST_ENTRY = "backup_manifest.json"
    private const val DIGEST_ENTRY = "checksum.sha256"

    suspend fun backupAllNotes(
        context: Context,
        noteRepository: NoteRepository
    ): Result<File> = withContext(Dispatchers.IO) {
        val notes = noteRepository.getAllNotesDirect().filter { !it.isTrashed }
        val notebooks = noteRepository.allNotebooks.first()
        createBackupArchive(
            context = context,
            notes = notes,
            notebooks = notebooks,
            archivePrefix = "BlocNote_AllNotes",
            isSingleNote = false
        )
    }

    suspend fun backupSelectedNotes(
        context: Context,
        notes: List<Note>,
        notebooks: List<Notebook>,
        archivePrefix: String = "BlocNote_Selection"
    ): Result<File> = withContext(Dispatchers.IO) {
        createBackupArchive(
            context = context,
            notes = notes,
            notebooks = notebooks,
            archivePrefix = archivePrefix,
            isSingleNote = notes.size == 1
        )
    }

    suspend fun backupSingleNote(
        context: Context,
        note: Note,
        notebooks: List<Notebook>
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeTitle = LinkupStorageManager.sanitizeFileName(note.title.ifBlank { "Note_${note.id}" })
            .substringBeforeLast('.')
            .take(28)
        createBackupArchive(
            context = context,
            notes = listOf(note),
            notebooks = notebooks.filter { it.name == note.notebookName },
            archivePrefix = "BlocNote_$safeTitle",
            isSingleNote = true
        )
    }

    fun listBackups(context: Context): List<BlockNoteBackupEntry> {
        val dir = BlockNoteStorageManager.getSubfolder(context, BlocNoteSubfolder.BACKUPS)
        return dir.listFiles { f -> f.isFile && f.extension.equals("zip", true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val validation = validateBackupFileSync(file)
                BlockNoteBackupEntry(
                    file = file,
                    name = file.name,
                    sizeBytes = file.length(),
                    createdAtMillis = if (validation.createdAtMillis > 0L) validation.createdAtMillis else file.lastModified(),
                    noteCount = validation.noteCount,
                    isSingleNote = validation.noteCount == 1,
                    isValid = validation.isValid
                )
            }
            .orEmpty()
    }

    suspend fun validateBackup(file: File): BackupValidationResult = withContext(Dispatchers.IO) {
        validateBackupFileSync(file)
    }

    fun deleteBackup(file: File): Boolean {
        return file.exists() && file.delete()
    }

    suspend fun restoreBackup(
        context: Context,
        backupFile: File,
        noteRepository: NoteRepository,
        overwriteExisting: Boolean
    ): Result<BackupRestoreOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val validation = validateBackupFileSync(backupFile)
            require(validation.isValid) { validation.errorMessage ?: "Invalid Bloc Note backup archive" }

            val structure = BlockNoteStorageManager.ensureStructure(context)
            val tempDir = File(context.cacheDir, "blocnote_restore_${System.currentTimeMillis()}").apply {
                mkdirs()
            }
            try {
                ZipFile(backupFile).extractAll(tempDir.absolutePath)
                val manifestFile = File(tempDir, MANIFEST_ENTRY)
                val manifest = JSONObject(manifestFile.readText())

                // 1. Restore folders/notebooks
                var foldersRestored = 0
                val existingNotebooks = noteRepository.allNotebooks.first().associateBy { it.name.lowercase() }
                val nbArray = manifest.optJSONArray("notebooks") ?: JSONArray()
                for (i in 0 until nbArray.length()) {
                    val nbObj = nbArray.getJSONObject(i)
                    val name = nbObj.optString("name", "").trim()
                    if (name.isNotBlank() && !name.equals("General", true)) {
                        val existing = existingNotebooks[name.lowercase()]
                        if (existing == null) {
                            noteRepository.insertNotebook(
                                Notebook(
                                    name = name,
                                    color = nbObj.optLong("color", 0xFF6366F1),
                                    iconName = nbObj.optString("iconName", "Folder"),
                                    description = nbObj.optString("description", "")
                                )
                            )
                            foldersRestored++
                        } else if (overwriteExisting) {
                            noteRepository.updateNotebook(
                                existing.copy(
                                    color = nbObj.optLong("color", existing.color),
                                    description = nbObj.optString("description", existing.description)
                                )
                            )
                        }
                    }
                }

                // 2. Restore assets (Images, Drawings, Mind Maps) and map relative bundle path -> restored file path
                val restoredAssetPaths = mutableMapOf<String, String>()
                var assetsRestored = 0
                val assetsIndex = manifest.optJSONArray("assets") ?: JSONArray()
                for (i in 0 until assetsIndex.length()) {
                    val assetObj = assetsIndex.getJSONObject(i)
                    val zipRel = assetObj.optString("zipPath", "")
                    val destSub = assetObj.optString("subfolder", "")
                    val fileName = assetObj.optString("fileName", "")
                    val srcFile = File(tempDir, zipRel)
                    if (!srcFile.exists() || !srcFile.isFile || fileName.isBlank()) continue
                    val targetSub = when (destSub) {
                        BlocNoteSubfolder.IMAGES.folderName -> structure.imagesDir
                        BlocNoteSubfolder.DRAWINGS.folderName -> structure.drawingsDir
                        BlocNoteSubfolder.MIND_MAPS.folderName -> structure.mindMapsDir
                        else -> continue
                    }
                    val targetFile = File(targetSub, LinkupStorageManager.sanitizeFileName(fileName))
                    srcFile.copyTo(targetFile, overwrite = true)
                    restoredAssetPaths[zipRel] = targetFile.absolutePath
                    assetsRestored++
                }

                // 3. Restore notes + rich JSON documents (including appearance, rich spans, checklists, attachments)
                val existingNotes = noteRepository.getAllNotesDirect()
                val notesArray = manifest.optJSONArray("notes") ?: JSONArray()
                var notesRestored = 0
                for (i in 0 until notesArray.length()) {
                    val noteObj = notesArray.getJSONObject(i)
                    val sourceNoteId = noteObj.optLong("sourceId", 0L)
                    val title = noteObj.optString("title", "Untitled Note")
                    val richObj = noteObj.optJSONObject("richDocument")
                    val parsedRich = richObj?.let { BlockNoteRichDocument.fromJson(it.toString()) }

                    // Remap restored asset paths
                    val remappedAttachments = parsedRich?.attachments?.map { att ->
                        val remappedFile = restoredAssetPaths[att.filePath] ?: att.filePath
                        val remappedMeta = if (att.metaPath.isNotBlank()) {
                            restoredAssetPaths[att.metaPath] ?: att.metaPath
                        } else ""
                        att.copy(filePath = remappedFile, metaPath = remappedMeta)
                    }.orEmpty()
                    val remappedBgImg = if (parsedRich != null && parsedRich.bgImagePath.isNotBlank()) {
                        restoredAssetPaths[parsedRich.bgImagePath] ?: parsedRich.bgImagePath
                    } else ""

                    val match = existingNotes.firstOrNull {
                        (sourceNoteId > 0L && it.id == sourceNoteId) ||
                            (it.title == title && it.notebookName == noteObj.optString("notebookName", "General"))
                    }

                    val noteEntity = Note(
                        id = if (overwriteExisting && match != null) match.id else 0L,
                        title = if (!overwriteExisting && match != null) "$title (Restored)" else title,
                        content = noteObj.optString("content", parsedRich?.bodyText.orEmpty()),
                        category = noteObj.optString("category", "NOTES"),
                        isPinned = noteObj.optBoolean("isPinned", false),
                        isFavorite = noteObj.optBoolean("isFavorite", false),
                        isArchived = noteObj.optBoolean("isArchived", false),
                        isTrashed = noteObj.optBoolean("isTrashed", false),
                        isLocked = noteObj.optBoolean("isLocked", false),
                        inVault = false,
                        colorTag = noteObj.optLong("colorTag", 0xFF0284C7),
                        notebookName = noteObj.optString("notebookName", "General"),
                        tags = noteObj.optString("tags", ""),
                        checklistJson = noteObj.optString("checklistJson", ""),
                        drawingData = noteObj.optString("drawingData", ""),
                        attachments = noteObj.optString("attachments", ""),
                        timestamp = noteObj.optLong("timestamp", System.currentTimeMillis()),
                        createdTimestamp = noteObj.optLong("createdTimestamp", System.currentTimeMillis())
                    )

                    val savedId = if (noteEntity.id > 0L) {
                        noteRepository.updateNote(noteEntity)
                        noteEntity.id
                    } else {
                        noteRepository.insertNote(noteEntity)
                    }

                    val finalRich = (parsedRich ?: BlockNoteRichDocument(bodyText = noteEntity.content))
                        .copy(
                            noteId = savedId,
                            attachments = remappedAttachments,
                            bgImagePath = remappedBgImg
                        )
                    BlockNoteStorageManager.saveRichNoteDocument(context, savedId, finalRich)
                    notesRestored++
                }

                BackupRestoreOutcome(
                    restoredNotesCount = notesRestored,
                    restoredFoldersCount = foldersRestored,
                    restoredAssetsCount = assetsRestored
                )
            } finally {
                runCatching { tempDir.deleteRecursively() }
            }
        }
    }

    private fun createBackupArchive(
        context: Context,
        notes: List<Note>,
        notebooks: List<Notebook>,
        archivePrefix: String,
        isSingleNote: Boolean
    ): Result<File> = runCatching {
        require(notes.isNotEmpty()) { "No notes selected for backup." }
        val structure = BlockNoteStorageManager.ensureStructure(context)
        val stageDir = File(context.cacheDir, "blocnote_backup_stage_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        try {
            val assetsIndex = JSONArray()
            val stagedPathMap = mutableMapOf<String, String>() // originalAbsPath -> zipRelativePath

            fun stageAsset(absPath: String, subfolder: BlocNoteSubfolder): String {
                if (absPath.isBlank()) return ""
                stagedPathMap[absPath]?.let { return it }
                val src = File(absPath)
                if (!src.exists() || !src.isFile) return absPath
                val relDir = File(stageDir, "assets/${subfolder.folderName}").apply { mkdirs() }
                val dest = LinkupStorageManager.resolveUniqueFile(relDir, src.name)
                src.copyTo(dest, overwrite = true)
                val zipRel = "assets/${subfolder.folderName}/${dest.name}"
                stagedPathMap[absPath] = zipRel
                assetsIndex.put(
                    JSONObject().apply {
                        put("zipPath", zipRel)
                        put("subfolder", subfolder.folderName)
                        put("fileName", dest.name)
                    }
                )
                return zipRel
            }

            // Include standalone drawings/mind maps during full backup as well
            if (!isSingleNote) {
                structure.drawingsDir.listFiles()?.filter { it.isFile }?.forEach {
                    stageAsset(it.absolutePath, BlocNoteSubfolder.DRAWINGS)
                }
                structure.mindMapsDir.listFiles()?.filter { it.isFile }?.forEach {
                    stageAsset(it.absolutePath, BlocNoteSubfolder.MIND_MAPS)
                }
                structure.imagesDir.listFiles()?.filter { it.isFile }?.forEach {
                    stageAsset(it.absolutePath, BlocNoteSubfolder.IMAGES)
                }
            }

            val notesArray = JSONArray()
            for (note in notes) {
                val rich = BlockNoteStorageManager.loadRichNoteDocument(context, note)
                val stagedAttachments = rich.attachments.map { att ->
                    val sub = when (att.type) {
                        BlockNoteAttachmentType.IMAGE -> BlocNoteSubfolder.IMAGES
                        BlockNoteAttachmentType.DRAWING -> BlocNoteSubfolder.DRAWINGS
                        BlockNoteAttachmentType.MIND_MAP -> BlocNoteSubfolder.MIND_MAPS
                    }
                    val relPrimary = stageAsset(att.filePath, sub)
                    val relMeta = if (att.metaPath.isNotBlank()) stageAsset(att.metaPath, sub) else ""
                    att.copy(filePath = relPrimary, metaPath = relMeta)
                }
                val relBg = if (rich.bgImagePath.isNotBlank()) {
                    stageAsset(rich.bgImagePath, BlocNoteSubfolder.IMAGES)
                } else ""
                val stagedRich = rich.copy(attachments = stagedAttachments, bgImagePath = relBg)

                notesArray.put(
                    JSONObject().apply {
                        put("sourceId", note.id)
                        put("title", note.title)
                        put("content", note.content)
                        put("category", note.category)
                        put("isPinned", note.isPinned)
                        put("isFavorite", note.isFavorite)
                        put("isArchived", note.isArchived)
                        put("isTrashed", note.isTrashed)
                        put("isLocked", note.isLocked)
                        put("colorTag", note.colorTag)
                        put("notebookName", note.notebookName)
                        put("tags", note.tags)
                        put("checklistJson", note.checklistJson)
                        put("drawingData", note.drawingData)
                        put("attachments", note.attachments)
                        put("timestamp", note.timestamp)
                        put("createdTimestamp", note.createdTimestamp)
                        put("richDocument", stagedRich.toJson())
                    }
                )
            }

            val nbArray = JSONArray()
            notebooks.forEach { nb ->
                nbArray.put(
                    JSONObject().apply {
                        put("name", nb.name)
                        put("color", nb.color)
                        put("iconName", nb.iconName)
                        put("description", nb.description)
                    }
                )
            }

            val createdAt = System.currentTimeMillis()
            val manifest = JSONObject().apply {
                put("format", MANIFEST_FORMAT)
                put("version", MANIFEST_VERSION)
                put("createdAt", createdAt)
                put("isSingleNote", isSingleNote)
                put("noteCount", notes.size)
                put("notebooks", nbArray)
                put("assets", assetsIndex)
                put("notes", notesArray)
            }

            val manifestJson = manifest.toString(2)
            val manifestFile = File(stageDir, MANIFEST_ENTRY)
            manifestFile.writeText(manifestJson)

            val sha256 = sha256Hex(manifestJson.toByteArray(Charsets.UTF_8))
            val digestFile = File(stageDir, DIGEST_ENTRY)
            digestFile.writeText(sha256)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(createdAt))
            val outZip = LinkupStorageManager.resolveUniqueFile(
                structure.backupsDir,
                "${archivePrefix}_$stamp.zip",
                "zip"
            )
            val zip = ZipFile(outZip)
            val params = ZipParameters()
            zip.addFile(manifestFile, params)
            zip.addFile(digestFile, params)
            val assetsRoot = File(stageDir, "assets")
            if (assetsRoot.exists() && assetsRoot.isDirectory) {
                zip.addFolder(assetsRoot, params)
            }
            outZip
        } finally {
            runCatching { stageDir.deleteRecursively() }
        }
    }

    private fun validateBackupFileSync(file: File): BackupValidationResult {
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            return BackupValidationResult(false, errorMessage = "Backup file is missing or empty.")
        }
        return runCatching {
            val zip = ZipFile(file)
            if (!zip.isValidZipFile) {
                return BackupValidationResult(false, errorMessage = "Backup archive is corrupted.")
            }
            val manifestHeader = zip.getFileHeader(MANIFEST_ENTRY)
                ?: return BackupValidationResult(false, errorMessage = "Missing Bloc Note backup manifest.")
            val manifestText = zip.getInputStream(manifestHeader).bufferedReader().use { it.readText() }
            val digestHeader = zip.getFileHeader(DIGEST_ENTRY)
            if (digestHeader != null) {
                val expectedSha = zip.getInputStream(digestHeader).bufferedReader().use { it.readText().trim() }
                val actualSha = sha256Hex(manifestText.toByteArray(Charsets.UTF_8))
                if (expectedSha != actualSha) {
                    return BackupValidationResult(false, errorMessage = "Backup integrity checksum mismatch.")
                }
            }
            val obj = JSONObject(manifestText)
            val format = obj.optString("format", "")
            val version = obj.optInt("version", 0)
            if (format != MANIFEST_FORMAT || version <= 0) {
                return BackupValidationResult(false, errorMessage = "Unsupported backup format.")
            }
            val notesArr = obj.optJSONArray("notes") ?: JSONArray()
            val nbArr = obj.optJSONArray("notebooks") ?: JSONArray()
            val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
            BackupValidationResult(
                isValid = true,
                noteCount = notesArr.length(),
                notebookCount = nbArr.length(),
                attachmentCount = assetsArr.length(),
                createdAtMillis = obj.optLong("createdAt", file.lastModified())
            )
        }.getOrElse { err ->
            BackupValidationResult(false, errorMessage = err.message ?: "Unable to read backup archive.")
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
