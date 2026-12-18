package com.example.data.local

import com.example.data.model.Note
import com.example.data.model.Notebook
import com.example.data.model.NoteTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Repository to handle CRUD operations, folders, favorites, security, and backup
 * for the LinkUp Bloc Note application.
 */
class NoteRepository(private val noteDao: NoteDao) {

    companion object {
        private val mutationListeners = CopyOnWriteArrayList<() -> Unit>()
        @Volatile
        private var primaryListener: (() -> Unit)? = null

        fun setPrimaryMutationListener(listener: () -> Unit) {
            primaryListener = listener
        }

        fun registerMutationListener(listener: () -> Unit) {
            mutationListeners.addIfAbsent(listener)
        }

        private fun notifyListeners() {
            primaryListener?.let { runCatching { it() } }
            mutationListeners.forEach { runCatching { it() } }
        }
    }

    val allNotes: Flow<List<Note>> = noteDao.getAllNotes()
    val pinnedNotes: Flow<List<Note>> = noteDao.getPinnedNotes()
    val favoriteNotes: Flow<List<Note>> = noteDao.getFavoriteNotes()
    val archivedNotes: Flow<List<Note>> = noteDao.getArchivedNotes()
    val trashedNotes: Flow<List<Note>> = noteDao.getTrashedNotes()
    val privateNotes: Flow<List<Note>> = noteDao.getPrivateNotes()
    val allNotebooks: Flow<List<Notebook>> = noteDao.getAllNotebooks()
    val allTags: Flow<List<NoteTag>> = noteDao.getAllTags()

    fun getNoteById(id: Long): Flow<Note?> = noteDao.getNoteById(id)

    suspend fun getNoteByIdDirect(id: Long): Note? = noteDao.getNoteByIdDirect(id)

    suspend fun getAllNotesDirect(): List<Note> = noteDao.getAllNotesRawSync()

    fun getNotesByNotebook(notebookName: String): Flow<List<Note>> = noteDao.getNotesByNotebook(notebookName)

    fun getNotesByCategory(category: String): Flow<List<Note>> = noteDao.getNotesByCategory(category)

    fun searchNotes(query: String): Flow<List<Note>> = noteDao.searchNotes(query)

    suspend fun insertNote(note: Note): Long {
        val id = noteDao.insertNote(note)
        notifyListeners()
        return id
    }

    suspend fun updateNote(note: Note) {
        noteDao.updateNote(note)
        notifyListeners()
    }

    suspend fun deleteNote(note: Note) {
        noteDao.deleteNote(note)
        notifyListeners()
    }

    suspend fun deleteNoteById(id: Long) {
        noteDao.deleteNoteById(id)
        notifyListeners()
    }

    suspend fun trashNote(note: Note) {
        noteDao.updateNote(note.copy(isTrashed = true, isPinned = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun restoreFromTrash(note: Note) {
        noteDao.updateNote(note.copy(isTrashed = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun emptyTrash() {
        noteDao.emptyTrash()
        notifyListeners()
    }

    suspend fun archiveNote(note: Note) {
        noteDao.updateNote(note.copy(isArchived = true, isPinned = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun unarchiveNote(note: Note) {
        noteDao.updateNote(note.copy(isArchived = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun togglePin(note: Note) {
        noteDao.updateNote(note.copy(isPinned = !note.isPinned, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun toggleFavorite(note: Note) {
        noteDao.updateNote(note.copy(isFavorite = !note.isFavorite, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun toggleDone(note: Note) {
        noteDao.updateNote(note.copy(isDone = !note.isDone, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun toggleLock(note: Note) {
        val nextLocked = !note.isLocked
        noteDao.updateNote(note.copy(isLocked = nextLocked, inVault = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun setLocked(note: Note, locked: Boolean) {
        noteDao.updateNote(note.copy(isLocked = locked, inVault = false, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun duplicateNote(note: Note): Long {
        val copy = note.copy(
            id = 0,
            title = "${note.title.ifBlank { "Untitled Note" }} (Copy)",
            createdTimestamp = System.currentTimeMillis(),
            timestamp = System.currentTimeMillis()
        )
        val id = noteDao.insertNote(copy)
        notifyListeners()
        return id
    }

    suspend fun moveNoteToNotebook(note: Note, notebookName: String) {
        noteDao.updateNote(note.copy(notebookName = notebookName, timestamp = System.currentTimeMillis()))
        notifyListeners()
    }

    suspend fun bulkMoveToNotebook(notes: List<Note>, notebookName: String) {
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            noteDao.updateNote(n.copy(notebookName = notebookName, timestamp = now))
        }
        notifyListeners()
    }

    suspend fun bulkSetPinned(notes: List<Note>, pinned: Boolean) {
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            noteDao.updateNote(n.copy(isPinned = pinned, timestamp = now))
        }
        notifyListeners()
    }

    suspend fun bulkSetFavorite(notes: List<Note>, favorite: Boolean) {
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            noteDao.updateNote(n.copy(isFavorite = favorite, timestamp = now))
        }
        notifyListeners()
    }

    suspend fun bulkArchive(notes: List<Note>) {
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            noteDao.updateNote(n.copy(isArchived = true, isPinned = false, timestamp = now))
        }
        notifyListeners()
    }

    suspend fun bulkTrash(notes: List<Note>) {
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            noteDao.updateNote(n.copy(isTrashed = true, isPinned = false, timestamp = now))
        }
        notifyListeners()
    }

    suspend fun insertNotebook(notebook: Notebook): Long {
        val id = noteDao.insertNotebook(notebook)
        notifyListeners()
        return id
    }

    suspend fun updateNotebook(notebook: Notebook, previousName: String? = null) {
        noteDao.updateNotebook(notebook)
        if (!previousName.isNullOrBlank() && previousName != notebook.name) {
            noteDao.renameNotebookOnNotes(previousName, notebook.name)
        }
        notifyListeners()
    }

    suspend fun deleteNotebook(notebook: Notebook, moveNotesTo: String = "General") {
        noteDao.renameNotebookOnNotes(notebook.name, moveNotesTo)
        noteDao.deleteNotebook(notebook)
        notifyListeners()
    }

    suspend fun deleteNotebookById(id: Long) {
        noteDao.deleteNotebookById(id)
        notifyListeners()
    }

    suspend fun insertTag(tag: NoteTag): Long = noteDao.insertTag(tag)

    suspend fun deleteTag(tag: NoteTag) = noteDao.deleteTag(tag)

    suspend fun exportBackupJson(): String {
        val notes = getAllNotesDirect()
        val notebooks = allNotebooks.first()

        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val notesArray = JSONArray()
        for (n in notes) {
            val obj = JSONObject()
            obj.put("id", n.id)
            obj.put("title", n.title)
            obj.put("content", n.content)
            obj.put("category", n.category)
            obj.put("colorTag", n.colorTag)
            obj.put("notebookName", n.notebookName)
            obj.put("isPinned", n.isPinned)
            obj.put("isFavorite", n.isFavorite)
            obj.put("isArchived", n.isArchived)
            obj.put("isTrashed", n.isTrashed)
            obj.put("isLocked", n.isLocked)
            obj.put("tags", n.tags)
            obj.put("checklistJson", n.checklistJson)
            obj.put("drawingData", n.drawingData)
            obj.put("attachments", n.attachments)
            obj.put("timestamp", n.timestamp)
            obj.put("createdTimestamp", n.createdTimestamp)
            notesArray.put(obj)
        }
        root.put("notes", notesArray)

        val notebooksArray = JSONArray()
        for (nb in notebooks) {
            val obj = JSONObject()
            obj.put("name", nb.name)
            obj.put("color", nb.color)
            obj.put("iconName", nb.iconName)
            obj.put("description", nb.description)
            notebooksArray.put(obj)
        }
        root.put("notebooks", notebooksArray)

        return root.toString(2)
    }

    suspend fun restoreBackupJson(jsonString: String): Int {
        return try {
            val root = JSONObject(jsonString)
            val notesArray = root.optJSONArray("notes") ?: return 0
            val nbArray = root.optJSONArray("notebooks")
            if (nbArray != null) {
                val existingNbs = allNotebooks.first().map { it.name.lowercase() }.toSet()
                for (i in 0 until nbArray.length()) {
                    val nbObj = nbArray.getJSONObject(i)
                    val nbName = nbObj.optString("name", "").trim()
                    if (nbName.isNotBlank() && !nbName.equals("General", true) && nbName.lowercase() !in existingNbs) {
                        noteDao.insertNotebook(
                            Notebook(
                                name = nbName,
                                color = nbObj.optLong("color", 0xFF6366F1),
                                iconName = nbObj.optString("iconName", "Folder"),
                                description = nbObj.optString("description", "")
                            )
                        )
                    }
                }
            }
            var imported = 0
            for (i in 0 until notesArray.length()) {
                val obj = notesArray.getJSONObject(i)
                val note = Note(
                    title = obj.optString("title", "Untitled"),
                    content = obj.optString("content", ""),
                    category = obj.optString("category", "NOTES"),
                    colorTag = obj.optLong("colorTag", 0xFF2563EB),
                    notebookName = obj.optString("notebookName", "General"),
                    isPinned = obj.optBoolean("isPinned", false),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    isArchived = obj.optBoolean("isArchived", false),
                    isTrashed = obj.optBoolean("isTrashed", false),
                    isLocked = obj.optBoolean("isLocked", false),
                    tags = obj.optString("tags", ""),
                    checklistJson = obj.optString("checklistJson", ""),
                    drawingData = obj.optString("drawingData", ""),
                    attachments = obj.optString("attachments", ""),
                    timestamp = System.currentTimeMillis()
                )
                insertNote(note)
                imported++
            }
            imported
        } catch (e: Exception) {
            0
        }
    }
}
