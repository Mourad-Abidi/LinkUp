package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CloudNote
import com.example.data.firebase.CloudNoteCategory
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.CloudUiState
import com.example.data.firebase.CloudUserProfile
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class CloudSyncViewModel(
    private val repository: CloudSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    val profileState: StateFlow<CloudUiState<CloudUserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<CloudUserProfile?, CloudUiState<CloudUserProfile?>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                handleFirestoreError(rootError, OperationType.GET, "users/$currentUserId")
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    val notesState: StateFlow<CloudUiState<List<CloudNote>>> =
        repository.observeCloudNotes(currentUserId)
            .map<List<CloudNote>, CloudUiState<List<CloudNote>>> { list ->
                CloudUiState.Success(list.sortedByDescending { it.pinned })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                handleFirestoreError(rootError, OperationType.LIST, "users/$currentUserId/cloud_notes")
                emit(CloudUiState.Error(rootError.message ?: "Failed to observe cloud notes"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun syncProfile(
        displayName: String,
        email: String,
        accountNumber: Long,
        storageUsedBytes: Long,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.syncUserProfile(displayName, email, accountNumber, storageUsedBytes)
            _isSaving.value = false
            onResult(res)
        }
    }

    fun addNote(
        title: String,
        content: String,
        category: CloudNoteCategory = CloudNoteCategory.NOTE,
        tag: String? = null,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.addCloudNote(
                title = title,
                content = content,
                category = category,
                pinned = false,
                tag = tag
            )
            _isSaving.value = false
            onResult(res)
        }
    }

    fun togglePin(note: CloudNote, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.togglePin(currentUserId, note.id, !note.pinned)
            onResult(res)
        }
    }

    fun deleteNote(noteId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteCloudNote(currentUserId, noteId)
            onResult(res)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
