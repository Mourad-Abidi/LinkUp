package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.CloudNote
import com.example.data.firebase.CloudNoteCategory
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionState
import com.example.data.local.AuthSessionStorage
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class FirebaseIntegrationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).clearSession()
        AuthSessionStorage(context).setIntroCompleted(true)
    }

    @After
    fun tearDown() {
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).clearSession()
    }

    @Test
    fun authScreenDisplaysGoogleSignInButtonAlongsideEmailAndGuest() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("auth_email_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("auth_email_input").assertIsDisplayed()
            composeRule.onNodeWithTag("google_signin_button").assertIsDisplayed()
            composeRule.onNodeWithTag("auth_guest_button").assertIsDisplayed()
        }
    }

    @Test
    fun googleSessionIntegrationTransitionsAuthStateAndLogsOutCleanly() = runBlocking {
        val manager = AuthManager(context)
        val account = manager.completeFirebaseGoogleSignIn(
            firebaseUid = "uid_google_123",
            email = "Alex.Mercer@Gmail.com",
            displayName = "Alex Mercer"
        )
        assertEquals("uid_google_123", account.id)
        assertEquals("alex.mercer@gmail.com", account.email)
        assertTrue(manager.authState.value is AuthSessionState.Authenticated)
        assertTrue(manager.ensureValidSession())

        manager.logout()
        assertNull(manager.currentUser.value)
        assertTrue(manager.authState.value is AuthSessionState.Unauthenticated)
    }

    @Test
    fun cloudNoteCreateMapMatchesFirestoreRulesAndOmitsNullsAndId() {
        val withoutTag = CloudNote(
            id = "doc_123",
            userId = "uid_1",
            title = "  Backup Notes  ",
            content = "  Vault sync ready  ",
            category = CloudNoteCategory.BACKUP.wireValue,
            pinned = true,
            tag = "   "
        ).toCreateMap("uid_1")

        assertFalse("Must never write @DocumentId id inside document data", withoutTag.containsKey("id"))
        assertFalse("Must omit blank/null tag to satisfy !('tag' in data)", withoutTag.containsKey("tag"))
        assertEquals("uid_1", withoutTag["userId"])
        assertEquals("Backup Notes", withoutTag["title"])
        assertEquals("backup", withoutTag["category"])
        assertEquals(true, withoutTag["pinned"])

        val withTag = CloudNote(
            userId = "uid_1",
            title = "Work Bookmark",
            content = "Docs link",
            category = CloudNoteCategory.BOOKMARK.wireValue,
            pinned = false,
            tag = "work"
        ).toCreateMap("uid_1")

        assertEquals("work", withTag["tag"])
        assertEquals("bookmark", withTag["category"])
        assertEquals(CloudNoteCategory.NOTE, CloudNoteCategory.fromWire("unknown_future_value"))
    }

    @Test
    fun unauthenticatedRepositoryMutationsFailSafelyWithoutCrashing() = runBlocking {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        val repo = CloudSyncRepository(db)

        val syncResult = repo.syncUserProfile("Tester", "tester@gmail.com", 1L, 512L)
        assertTrue(syncResult.isFailure)

        val noteResult = repo.addCloudNote("Title", "Content", CloudNoteCategory.NOTE, false, null)
        assertTrue(noteResult.isFailure)

        val jsonStr = handleFirestoreError(
            IllegalStateException("Missing or insufficient permissions"),
            OperationType.WRITE,
            "users/unknown"
        )
        val parsed = JSONObject(jsonStr)
        assertEquals("write", parsed.getString("operationType"))
        assertEquals("users/unknown", parsed.getString("path"))
        assertTrue(parsed.has("authInfo"))
    }
}
