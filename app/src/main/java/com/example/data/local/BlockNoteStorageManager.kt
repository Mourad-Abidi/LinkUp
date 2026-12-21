package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.Note
import com.example.data.model.StorageSource
import com.example.ui.screens.premium.blocknote.BlockNoteRichDocument
import com.example.ui.screens.premium.blocknote.ChecklistItem
import com.example.ui.screens.premium.blocknote.DrawStroke
import com.example.ui.screens.premium.blocknote.DrawTool
import com.example.ui.screens.premium.blocknote.DrawingDocument
import com.example.ui.screens.premium.blocknote.MindMapDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class BlocNoteSubfolder(val folderName: String) {
    NOTES("Notes"),
    IMAGES("Images"),
    DRAWINGS("Drawings"),
    MIND_MAPS("Mind Maps"),
    BACKUPS("Backups"),
    EXPORTS("Exports")
}

data class BlocNoteDirectoryStructure(
    val linkupRoot: File,
    val blocNoteRoot: File,
    val notesDir: File,
    val imagesDir: File,
    val drawingsDir: File,
    val mindMapsDir: File,
    val backupsDir: File,
    val exportsDir: File
)

object BlockNoteStorageManager {

    const val BLOC_NOTE_FOLDER_NAME = "Bloc Note"

    fun ensureStructure(context: Context): BlocNoteDirectoryStructure {
        val linkupRoot = LinkupStorageManager.getLinkupRootDirectory(context)
        val blocNoteRoot = resolveOrCreateDir(linkupRoot, BLOC_NOTE_FOLDER_NAME)
        val notesDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.NOTES.folderName)
        val imagesDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.IMAGES.folderName)
        val drawingsDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.DRAWINGS.folderName)
        val mindMapsDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.MIND_MAPS.folderName)
        val backupsDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.BACKUPS.folderName)
        val exportsDir = resolveOrCreateDir(blocNoteRoot, BlocNoteSubfolder.EXPORTS.folderName)
        return BlocNoteDirectoryStructure(
            linkupRoot = linkupRoot,
            blocNoteRoot = blocNoteRoot,
            notesDir = notesDir,
            imagesDir = imagesDir,
            drawingsDir = drawingsDir,
            mindMapsDir = mindMapsDir,
            backupsDir = backupsDir,
            exportsDir = exportsDir
        )
    }

    fun getSubfolder(context: Context, subfolder: BlocNoteSubfolder): File {
        val structure = ensureStructure(context)
        return when (subfolder) {
            BlocNoteSubfolder.NOTES -> structure.notesDir
            BlocNoteSubfolder.IMAGES -> structure.imagesDir
            BlocNoteSubfolder.DRAWINGS -> structure.drawingsDir
            BlocNoteSubfolder.MIND_MAPS -> structure.mindMapsDir
            BlocNoteSubfolder.BACKUPS -> structure.backupsDir
            BlocNoteSubfolder.EXPORTS -> structure.exportsDir
        }
    }

    fun noteJsonFile(context: Context, noteId: Long): File {
        val notesDir = getSubfolder(context, BlocNoteSubfolder.NOTES)
        return File(notesDir, "note_$noteId.json")
    }

    suspend fun saveRichNoteDocument(
        context: Context,
        noteId: Long,
        doc: BlockNoteRichDocument
    ): File = withContext(Dispatchers.IO) {
        val file = noteJsonFile(context, noteId)
        file.parentFile?.mkdirs()
        val payload = doc.copy(noteId = noteId, updatedAt = System.currentTimeMillis()).toJson().toString(2)
        file.writeText(payload)
        file
    }

    fun loadRichNoteDocument(context: Context, note: Note): BlockNoteRichDocument {
        val file = noteJsonFile(context, note.id)
        if (file.exists() && file.isFile) {
            val loaded = runCatching {
                BlockNoteRichDocument.fromJson(file.readText())
            }.getOrNull()
            if (loaded != null) {
                return loaded
            }
        }
        // Fallback / migration from legacy Room fields without losing any existing content
        val parsedChecklist = parseLegacyChecklistJson(note.checklistJson)
        return BlockNoteRichDocument(
            noteId = note.id,
            bodyText = note.content,
            checklist = parsedChecklist,
            updatedAt = note.timestamp
        )
    }

    suspend fun deleteRichNoteFiles(context: Context, noteId: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val f = noteJsonFile(context, noteId)
            if (f.exists()) f.delete()
        }
    }

    suspend fun migrateExistingRoomNotes(
        context: Context,
        noteRepository: NoteRepository
    ): Int = withContext(Dispatchers.IO) {
        val structure = ensureStructure(context)
        val notes = runCatching { noteRepository.getAllNotesDirect() }.getOrElse {
            noteRepository.allNotes.first()
        }
        var migratedCount = 0
        for (note in notes) {
            val target = File(structure.notesDir, "note_${note.id}.json")
            if (!target.exists()) {
                val checklist = parseLegacyChecklistJson(note.checklistJson)
                val rich = BlockNoteRichDocument(
                    noteId = note.id,
                    bodyText = note.content,
                    checklist = checklist,
                    updatedAt = note.timestamp
                )
                target.writeText(rich.toJson().toString(2))
                migratedCount++
            }
            if (note.category.equals("TODO", ignoreCase = true)) {
                noteRepository.updateNote(note.copy(category = "NOTES"))
            }
        }
        migratedCount
    }

    suspend fun importImageFromUri(
        context: Context,
        uri: Uri,
        prefix: String = "img"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val imagesDir = getSubfolder(context, BlocNoteSubfolder.IMAGES)
            val ext = resolveExtensionForUri(context, uri) ?: "jpg"
            val outFile = LinkupStorageManager.resolveUniqueFile(
                imagesDir,
                "${prefix}_${System.currentTimeMillis()}.${ext}"
            )
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot read selected image")
            stream.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            LinkupStorageManager.notifyMediaScanner(context, outFile)
            outFile
        }
    }

    suspend fun saveDrawingDocument(
        context: Context,
        doc: DrawingDocument,
        widthPx: Int = 1080,
        heightPx: Int = 1080
    ): Result<DrawingDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val drawingsDir = getSubfolder(context, BlocNoteSubfolder.DRAWINGS)
            val safeBase = LinkupStorageManager.sanitizeFileName(doc.title.ifBlank { "Sketch" })
                .substringBeforeLast('.')
            val pngFile = if (doc.pngPath.isNotBlank()) {
                File(doc.pngPath).also { it.parentFile?.mkdirs() }
            } else {
                LinkupStorageManager.resolveUniqueFile(drawingsDir, "${safeBase}_${doc.id.take(6)}.png")
            }
            val jsonFile = if (doc.jsonPath.isNotBlank()) {
                File(doc.jsonPath).also { it.parentFile?.mkdirs() }
            } else {
                File(drawingsDir, "${pngFile.nameWithoutExtension}.json")
            }

            renderDrawingBitmap(doc.strokes, doc.backgroundColorHex, widthPx, heightPx).let { bmp ->
                try {
                    FileOutputStream(pngFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                } finally {
                    bmp.recycle()
                }
            }

            val updatedDoc = doc.copy(
                pngPath = pngFile.absolutePath,
                jsonPath = jsonFile.absolutePath,
                updatedAt = System.currentTimeMillis()
            )
            jsonFile.writeText(updatedDoc.toJson().toString(2))
            LinkupStorageManager.notifyMediaScanner(context, pngFile)
            updatedDoc
        }
    }

    fun listDrawings(context: Context): List<DrawingDocument> {
        val dir = getSubfolder(context, BlocNoteSubfolder.DRAWINGS)
        val jsonFiles = dir.listFiles { f -> f.isFile && f.extension.equals("json", true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        return jsonFiles.mapNotNull { file ->
            DrawingDocument.fromJson(runCatching { file.readText() }.getOrDefault(""))
                ?.copy(jsonPath = file.absolutePath)
        }
    }

    suspend fun saveMindMapDocument(
        context: Context,
        doc: MindMapDocument
    ): Result<MindMapDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val mindMapsDir = getSubfolder(context, BlocNoteSubfolder.MIND_MAPS)
            val safeBase = LinkupStorageManager.sanitizeFileName(doc.title.ifBlank { "MindMap" })
                .substringBeforeLast('.')
            val target = if (doc.filePath.isNotBlank()) {
                File(doc.filePath).also { it.parentFile?.mkdirs() }
            } else {
                LinkupStorageManager.resolveUniqueFile(mindMapsDir, "${safeBase}_${doc.id.take(6)}.json")
            }
            val updated = doc.copy(
                filePath = target.absolutePath,
                updatedAt = System.currentTimeMillis()
            )
            target.writeText(updated.toJson().toString(2))
            updated
        }
    }

    fun loadMindMap(path: String): MindMapDocument? {
        val f = File(path)
        if (!f.exists() || !f.isFile) return null
        return MindMapDocument.fromJson(runCatching { f.readText() }.getOrDefault(""))
            ?.copy(filePath = f.absolutePath)
    }

    fun listMindMaps(context: Context): List<MindMapDocument> {
        val dir = getSubfolder(context, BlocNoteSubfolder.MIND_MAPS)
        return dir.listFiles { f -> f.isFile && f.extension.equals("json", true) }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { f ->
                MindMapDocument.fromJson(runCatching { f.readText() }.getOrDefault(""))
                    ?.copy(filePath = f.absolutePath)
            }
            .orEmpty()
    }

    fun deleteMindMap(path: String): Boolean {
        val f = File(path)
        return f.exists() && f.delete()
    }

    suspend fun exportNoteToTxt(
        context: Context,
        note: Note,
        richDoc: BlockNoteRichDocument
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = getSubfolder(context, BlocNoteSubfolder.EXPORTS)
            val safeName = LinkupStorageManager.sanitizeFileName(
                note.title.ifBlank { "BlocNote_${note.id}" },
                "txt"
            )
            val outFile = LinkupStorageManager.resolveUniqueFile(exportsDir, safeName, "txt")
            outFile.writeText(richDoc.toPlainExportText(note.title))
            LinkupStorageManager.notifyMediaScanner(context, outFile)
            outFile
        }
    }

    suspend fun exportNoteToPdf(
        context: Context,
        note: Note,
        richDoc: BlockNoteRichDocument
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = getSubfolder(context, BlocNoteSubfolder.EXPORTS)
            val safeBase = LinkupStorageManager.sanitizeFileName(
                note.title.ifBlank { "BlocNote_${note.id}" }
            ).substringBeforeLast('.')
            val outFile = LinkupStorageManager.resolveUniqueFile(exportsDir, "$safeBase.pdf", "pdf")

            val canvasRendered = runCatching {
                renderNoteWithAndroidPdfDocument(outFile, note, richDoc)
            }.isSuccess

            if (!canvasRendered) {
                renderNoteWithPdfBoxFallback(context, outFile, note, richDoc)
            }

            LinkupStorageManager.notifyMediaScanner(context, outFile)
            outFile
        }
    }

    private fun renderNoteWithAndroidPdfDocument(
        outFile: File,
        note: Note,
        richDoc: BlockNoteRichDocument
    ) {
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val margin = 44f
        val contentWidth = (pageWidth - (margin * 2)).toInt()

        val pdf = PdfDocument()
        try {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > pageHeight - margin) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin
                }
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#0F172A")
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#64748B")
                textSize = 10f
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (richDoc.defaultTextColorHex != 0L) {
                    richDoc.defaultTextColorHex.toInt()
                } else {
                    android.graphics.Color.parseColor("#1E293B")
                }
                textSize = 12.5f
            }

            val displayTitle = note.title.ifBlank { "Untitled Note" }
            canvas.drawText(displayTitle.take(70), margin, y + 18f, titlePaint)
            y += 28f
            canvas.drawText("Notebook: ${note.notebookName}", margin, y + 10f, metaPaint)
            y += 22f

            // Rich spanned body rendered chunk by chunk across pages
            val spannedBody = richDoc.toSpannedForPdf(bodyPaint.color)
            if (spannedBody.isNotEmpty()) {
                val alignment = when (richDoc.alignment) {
                    com.example.ui.screens.premium.blocknote.BlockNoteAlignment.START -> Layout.Alignment.ALIGN_NORMAL
                    com.example.ui.screens.premium.blocknote.BlockNoteAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                    com.example.ui.screens.premium.blocknote.BlockNoteAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
                }
                val layout = StaticLayout.Builder.obtain(
                    spannedBody,
                    0,
                    spannedBody.length,
                    bodyPaint,
                    contentWidth
                )
                    .setAlignment(alignment)
                    .setLineSpacing(4f, 1.15f)
                    .build()

                for (line in 0 until layout.lineCount) {
                    val lineHeight = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                    newPageIfNeeded(lineHeight + 4f)
                    val lineStart = layout.getLineStart(line)
                    val lineEnd = layout.getLineEnd(line)
                    val lineSpan = spannedBody.subSequence(lineStart, lineEnd)
                    val singleLine = StaticLayout.Builder.obtain(
                        lineSpan,
                        0,
                        lineSpan.length,
                        bodyPaint,
                        contentWidth
                    ).setAlignment(alignment).build()
                    canvas.save()
                    canvas.translate(margin, y)
                    singleLine.draw(canvas)
                    canvas.restore()
                    y += lineHeight
                }
                y += 12f
            }

            // Checklist section
            if (richDoc.checklist.isNotEmpty()) {
                newPageIfNeeded(24f)
                val sectionPaint = TextPaint(titlePaint).apply { textSize = 14f }
                canvas.drawText("Checklist", margin, y + 14f, sectionPaint)
                y += 22f
                richDoc.checklist.forEach { item ->
                    newPageIfNeeded(20f)
                    val prefix = if (item.isDone) "[x] " else "[ ] "
                    canvas.drawText("$prefix${item.text}", margin, y + 12f, bodyPaint)
                    y += 18f
                }
                y += 8f
            }

            // Embedded images / drawings
            richDoc.attachments.forEach { att ->
                val imgFile = File(att.filePath)
                if (imgFile.exists() && imgFile.isFile) {
                    val bmp = runCatching { BitmapFactory.decodeFile(imgFile.absolutePath) }.getOrNull()
                    if (bmp != null) {
                        val maxW = contentWidth.toFloat()
                        val scale = (maxW / bmp.width.coerceAtLeast(1)).coerceAtMost(1f)
                        val drawW = (bmp.width * scale).coerceAtLeast(40f)
                        val drawH = (bmp.height * scale).coerceAtLeast(40f).coerceAtMost(280f)
                        newPageIfNeeded(drawH + 20f)
                        val dest = android.graphics.RectF(margin, y, margin + drawW, y + drawH)
                        canvas.drawBitmap(bmp, null, dest, null)
                        bmp.recycle()
                        y += drawH + 14f
                    }
                }
            }

            // Hyperlinks
            if (richDoc.links.isNotEmpty()) {
                newPageIfNeeded(24f)
                val sectionPaint = TextPaint(titlePaint).apply { textSize = 13f }
                canvas.drawText("Links", margin, y + 14f, sectionPaint)
                y += 20f
                richDoc.links.forEach { link ->
                    newPageIfNeeded(18f)
                    canvas.drawText("${link.label.ifBlank { "Link" }}: ${link.url}", margin, y + 12f, metaPaint)
                    y += 16f
                }
            }

            pdf.finishPage(page)
            FileOutputStream(outFile).use { out ->
                pdf.writeTo(out)
            }
        } finally {
            runCatching { pdf.close() }
        }
    }

    private fun renderNoteWithPdfBoxFallback(
        context: Context,
        outFile: File,
        note: Note,
        richDoc: BlockNoteRichDocument
    ) {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        val exportLines = mutableListOf<String>()
        exportLines.add(note.title.ifBlank { "Untitled Note" })
        exportLines.add("Notebook: ${note.notebookName}")
        exportLines.add("")
        richDoc.toPlainExportText(note.title)
            .lines()
            .drop(1) // avoid duplicating title line already added above
            .forEach { exportLines.add(it) }

        val wrappedLines = exportLines.flatMap { raw ->
            val clean = sanitizeForType1Font(raw)
            if (clean.length <= 82) {
                listOf(clean)
            } else {
                clean.chunked(82)
            }
        }

        PDDocument().use { document ->
            var page = PDPage(PDRectangle.A4)
            document.addPage(page)
            var stream = PDPageContentStream(document, page)
            var y = PDRectangle.A4.height - 52f
            val leftMargin = 46f

            wrappedLines.forEachIndexed { idx, line ->
                if (y < 52f) {
                    stream.close()
                    page = PDPage(PDRectangle.A4)
                    document.addPage(page)
                    stream = PDPageContentStream(document, page)
                    y = PDRectangle.A4.height - 52f
                }
                val isTitle = idx == 0
                val font = if (isTitle) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                val fontSize = if (isTitle) 18f else 11.5f
                stream.beginText()
                stream.setFont(font, fontSize)
                stream.newLineAtOffset(leftMargin, y)
                stream.showText(line)
                stream.endText()
                y -= if (isTitle) 24f else 16f
            }
            stream.close()
            document.save(outFile)
        }
    }

    private fun sanitizeForType1Font(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\t' -> sb.append("  ")
                ch.code in 32..126 -> sb.append(ch)
                ch == '\u2022' -> sb.append('*')
                ch == '\u2014' || ch == '\u2013' -> sb.append('-')
                ch == '\u201C' || ch == '\u201D' -> sb.append('"')
                ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
                ch.code >= 128 -> sb.append(' ')
                else -> Unit
            }
        }
        return sb.toString()
    }

    suspend fun importTextFileFromUri(
        context: Context,
        uri: Uri
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected file")
            val text = stream.bufferedReader().use { it.readText() }
            val rawName = resolveDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.ifBlank { "Imported Note" }
                ?: "Imported Note"
            rawName to text
        }
    }

    fun toFileItem(file: File): FileItem {
        val ext = file.extension.lowercase()
        val mime = when (ext) {
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
        val cat = when (ext) {
            "pdf", "txt" -> FileCategory.DOCUMENTS
            "png", "jpg", "jpeg" -> FileCategory.IMAGES
            else -> FileCategory.OTHER
        }
        return FileItem(
            id = "blocnote:${file.absolutePath}",
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            modifiedTime = file.lastModified(),
            isDirectory = false,
            extension = ext,
            mimeType = mime,
            category = cat,
            source = StorageSource.LOCAL,
            parentDirectory = file.parent.orEmpty()
        )
    }

    private fun renderDrawingBitmap(
        strokes: List<DrawStroke>,
        backgroundColorHex: Long,
        width: Int,
        height: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(64), height.coerceAtLeast(64), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(backgroundColorHex.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { st ->
            if (st.points.size >= 2) {
                paint.color = if (st.tool == DrawTool.ERASER) backgroundColorHex.toInt() else st.colorHex.toInt()
                paint.strokeWidth = st.strokeWidth.coerceAtLeast(1f)
                paint.alpha = when (st.tool) {
                    DrawTool.HIGHLIGHTER -> 90
                    DrawTool.PENCIL -> 185
                    else -> (st.alpha * 255).toInt().coerceIn(20, 255)
                }
                val path = Path()
                path.moveTo(st.points.first().x, st.points.first().y)
                for (i in 1 until st.points.size) {
                    path.lineTo(st.points[i].x, st.points[i].y)
                }
                canvas.drawPath(path, paint)
            }
        }
        return bmp
    }

    private fun parseLegacyChecklistJson(checklistJson: String): List<ChecklistItem> {
        if (checklistJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(checklistJson)
            val list = mutableListOf<ChecklistItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ChecklistItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        text = obj.optString("text", ""),
                        isDone = obj.optBoolean("isDone", false)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun resolveExtensionForUri(context: Context, uri: Uri): String? {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        return when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("gif") -> "gif"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            else -> uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun resolveOrCreateDir(parent: File, name: String): File {
        val direct = File(parent, name)
        if (direct.exists() && direct.isDirectory) return direct
        val existing = runCatching {
            parent.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(name, ignoreCase = true) }
        }.getOrNull()
        val target = existing ?: direct
        if (!target.exists()) {
            runCatching { target.mkdirs() }
        }
        return target
    }
}
