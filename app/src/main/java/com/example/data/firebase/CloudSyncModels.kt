package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

enum class CloudNoteCategory(val wireValue: String, val label: String) {
    NOTE("note", "Note"),
    BOOKMARK("bookmark", "Bookmark"),
    BACKUP("backup", "Backup");

    companion object {
        fun fromWire(raw: String?): CloudNoteCategory =
            entries.firstOrNull { it.wireValue == raw } ?: NOTE
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val accountNumber: Long = 0L,
    val storageUsedBytes: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = CloudNoteCategory.NOTE.wireValue,
    val pinned: Boolean = false,
    val tag: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): CloudNoteCategory = CloudNoteCategory.fromWire(category)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val cleanTag = tag?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TAG_LENGTH)
        return mapOf(
            "userId" to ownerUid,
            "title" to title.trim().take(MAX_TITLE_LENGTH),
            "content" to content.trim().take(MAX_CONTENT_LENGTH),
            "category" to resolvedCategory().wireValue,
            "pinned" to pinned,
            "tag" to cleanTag,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
            .mapValues { (_, v) -> v!! }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 120
        const val MAX_CONTENT_LENGTH = 4000
        const val MAX_TAG_LENGTH = 40
        const val MAX_DISPLAY_NAME_LENGTH = 80
        const val MAX_EMAIL_LENGTH = 254
    }
}
