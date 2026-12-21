package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.CloudNote
import com.example.data.firebase.CloudNoteCategory
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.CloudUiState
import com.example.data.firebase.GoogleSignInButton
import com.example.data.firebase.safeFirebaseAuth
import com.example.data.firebase.signOutFirebase
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.util.LocalAppPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun FirebaseCloudSyncCard(
    displayName: String,
    email: String,
    accountNumber: Long,
    storageUsedBytes: Long,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val firebaseAuth = remember(context) { safeFirebaseAuth(context) }
    var currentFirebaseUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth?.currentUser) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentFirebaseUser = auth.currentUser
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val primaryColor = LocalAppPreferences.current.accentColor

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenSurface else if (isDark) Color(0xFF0F1E36).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0),
                RoundedCornerShape(16.dp)
            )
            .testTag("firebase_cloud_sync_card")
    ) {
        val activeUser = currentFirebaseUser
        if (activeUser == null) {
            CloudSyncSignedOutContent(
                primaryColor = primaryColor,
                onAuthSuccess = { user ->
                    currentFirebaseUser = user
                    onShowMessage(context.getString(R.string.firebase_google_connected_msg))
                },
                onAuthError = { msg -> onShowMessage(msg) }
            )
        } else {
            key(activeUser.uid) {
                CloudSyncAuthenticatedContent(
                    currentUserId = activeUser.uid,
                    fallbackDisplayName = activeUser.displayName ?: displayName,
                    fallbackEmail = activeUser.email ?: email,
                    accountNumber = accountNumber,
                    storageUsedBytes = storageUsedBytes,
                    primaryColor = primaryColor,
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}

@Composable
private fun CloudSyncSignedOutContent(
    primaryColor: Color,
    onAuthSuccess: (com.google.firebase.auth.FirebaseUser?) -> Unit,
    onAuthError: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(primaryColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.firebase_cloud_sync_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.firebase_cloud_sync_signed_out_desc),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        GoogleSignInButton(
            onAuthSuccess = onAuthSuccess,
            onAuthError = onAuthError
        )
    }
}

@Composable
private fun CloudSyncAuthenticatedContent(
    currentUserId: String,
    fallbackDisplayName: String,
    fallbackEmail: String,
    accountNumber: Long,
    storageUsedBytes: Long,
    primaryColor: Color,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cloudViewModel: CloudSyncViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CloudSyncViewModel(CloudSyncRepository(db), currentUserId)
            }
        }
    )

    val profileState by cloudViewModel.profileState.collectAsStateWithLifecycle()
    val notesState by cloudViewModel.notesState.collectAsStateWithLifecycle()
    val isSaving by cloudViewModel.isSaving.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentUserId, fallbackDisplayName, fallbackEmail, accountNumber) {
        cloudViewModel.syncProfile(
            displayName = fallbackDisplayName,
            email = fallbackEmail,
            accountNumber = accountNumber,
            storageUsedBytes = storageUsedBytes
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF10B981).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.firebase_cloud_sync_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fallbackEmail,
                        fontSize = 11.sp,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF10B981).copy(alpha = 0.14f)
            ) {
                Text(
                    text = stringResource(R.string.firebase_cloud_synced_badge),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF10B981),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        when (val pState = profileState) {
            is CloudUiState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.firebase_syncing_profile),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is CloudUiState.Error -> {
                Text(
                    text = pState.message,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is CloudUiState.Success -> {
                val syncedAt = pState.data?.updatedAt?.toDate()
                val syncedText = if (syncedAt != null) {
                    SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(syncedAt)
                } else {
                    stringResource(R.string.firebase_just_now)
                }
                Text(
                    text = stringResource(R.string.firebase_last_synced_fmt, syncedText),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    cloudViewModel.syncProfile(
                        displayName = fallbackDisplayName,
                        email = fallbackEmail,
                        accountNumber = accountNumber,
                        storageUsedBytes = storageUsedBytes
                    ) { res ->
                        res.onSuccess {
                            onShowMessage(context.getString(R.string.firebase_profile_synced_msg))
                        }.onFailure { err ->
                            onShowMessage(err.localizedMessage ?: context.getString(R.string.firebase_sync_failed_msg))
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("firebase_sync_now_button")
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.firebase_sync_now), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { showAddDialog = true },
                enabled = !isSaving,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("firebase_add_cloud_note_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.firebase_add_cloud_note), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Synced Cloud Notes list
        when (val nState = notesState) {
            is CloudUiState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            is CloudUiState.Error -> {
                Text(
                    text = nState.message,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is CloudUiState.Success -> {
                val notes = nState.data
                if (notes.isEmpty()) {
                    Text(
                        text = stringResource(R.string.firebase_cloud_notes_empty),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notes.take(5).forEach { note ->
                            CloudNoteRow(
                                note = note,
                                primaryColor = primaryColor,
                                onTogglePin = {
                                    cloudViewModel.togglePin(note) { res ->
                                        res.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "Failed to update note")
                                        }
                                    }
                                },
                                onDelete = {
                                    cloudViewModel.deleteNote(note.id) { res ->
                                        res.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "Failed to delete note")
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = {
                signOutFirebase(context, scope) {
                    onShowMessage(context.getString(R.string.firebase_disconnected_msg))
                }
            },
            modifier = Modifier
                .align(Alignment.End)
                .height(48.dp)
                .testTag("firebase_disconnect_button")
        ) {
            Text(
                text = stringResource(R.string.firebase_disconnect_google),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    if (showAddDialog) {
        AddCloudNoteDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, content, category, tag ->
                cloudViewModel.addNote(
                    title = title,
                    content = content,
                    category = category,
                    tag = tag
                ) { res ->
                    res.onSuccess {
                        showAddDialog = false
                        onShowMessage(context.getString(R.string.firebase_note_saved_msg))
                    }.onFailure { err ->
                        onShowMessage(err.localizedMessage ?: "Failed to save cloud note")
                    }
                }
            }
        )
    }
}

@Composable
private fun CloudNoteRow(
    note: CloudNote,
    primaryColor: Color,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (note.content.isNotBlank()) {
                    Text(
                        text = note.content,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = note.resolvedCategory().label.uppercase(Locale.US),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                    if (!note.tag.isNullOrBlank()) {
                        Text(
                            text = "#${note.tag}",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (note.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.firebase_toggle_pin_desc),
                    tint = if (note.pinned) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AddCloudNoteDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, category: CloudNoteCategory, tag: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CloudNoteCategory.NOTE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.firebase_add_cloud_note)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= CloudNote.MAX_TITLE_LENGTH) title = it },
                    label = { Text(stringResource(R.string.firebase_note_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= CloudNote.MAX_CONTENT_LENGTH) content = it },
                    label = { Text(stringResource(R.string.firebase_note_content_label)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { if (it.length <= CloudNote.MAX_TAG_LENGTH) tag = it },
                    label = { Text(stringResource(R.string.firebase_note_tag_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CloudNoteCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isNotEmpty()) {
                        onSave(title.trim(), content.trim(), selectedCategory, tag.trim().ifBlank { null })
                    }
                },
                enabled = title.trim().isNotEmpty()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
