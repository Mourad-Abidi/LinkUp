package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CloudUserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
        )
    }

    fun observeCloudNotes(userId: String): Flow<List<CloudNote>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        emitAll(
            db.collection("users").document(uid).collection("cloud_notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
        )
    }

    suspend fun syncUserProfile(
        displayName: String,
        email: String,
        accountNumber: Long,
        storageUsedBytes: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val safeName = displayName.trim().ifBlank { "LinkUp User" }
                .take(CloudNote.MAX_DISPLAY_NAME_LENGTH)
            val safeEmail = email.trim().ifBlank { "user@linkup.local" }
                .take(CloudNote.MAX_EMAIL_LENGTH)
            require(safeName.isNotEmpty()) { "Display name must not be empty" }
            require(safeEmail.length >= 3) { "Email must be at least 3 characters" }
            val safeAccountNumber = accountNumber.coerceIn(0L, 999_999_999L)
            val safeStorageBytes = storageUsedBytes.coerceAtLeast(0L)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "accountNumber" to safeAccountNumber,
                    "storageUsedBytes" to safeStorageBytes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "accountNumber" to safeAccountNumber,
                    "storageUsedBytes" to safeStorageBytes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCloudNote(
        title: String,
        content: String,
        category: CloudNoteCategory = CloudNoteCategory.NOTE,
        pinned: Boolean = false,
        tag: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloud_notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(CloudNote.MAX_TITLE_LENGTH)
            val cleanContent = content.trim().take(CloudNote.MAX_CONTENT_LENGTH)
            require(cleanTitle.isNotEmpty()) { "Title cannot be blank" }

            val docRef = db.collection("users").document(uid).collection("cloud_notes").document()
            docPath = docRef.path

            val model = CloudNote(
                userId = uid,
                title = cleanTitle,
                content = cleanContent,
                category = category.wireValue,
                pinned = pinned,
                tag = tag?.trim()?.takeIf { it.isNotEmpty() }?.take(CloudNote.MAX_TAG_LENGTH)
            )
            docRef.set(model.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePin(userId: String, noteId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user update." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("cloud_notes").document(noteId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudNote(
        userId: String,
        noteId: String,
        title: String,
        content: String,
        category: CloudNoteCategory,
        pinned: Boolean,
        tag: String?
    ): Result<Unit> {
        var docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user update." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }

            val cleanTitle = title.trim().take(CloudNote.MAX_TITLE_LENGTH)
            val cleanContent = content.trim().take(CloudNote.MAX_CONTENT_LENGTH)
            require(cleanTitle.isNotEmpty()) { "Title cannot be blank" }

            val cleanTag = tag?.trim()?.takeIf { it.isNotEmpty() }?.take(CloudNote.MAX_TAG_LENGTH)
            val docRef = db.collection("users").document(uid).collection("cloud_notes").document(noteId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "content" to cleanContent,
                "category" to category.wireValue,
                "pinned" to pinned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanTag != null) {
                updates["tag"] = cleanTag
            } else {
                updates["tag"] = FieldValue.delete()
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudNote(userId: String, noteId: String): Result<Unit> {
        var docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("cloud_notes").document(noteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
