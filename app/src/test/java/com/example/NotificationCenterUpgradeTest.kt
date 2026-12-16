package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AppSettings
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationRepository
import com.example.data.model.TaskNotificationSound
import com.example.ui.components.LinkUpTopBar
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.settings.NotificationsSettingsPage
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.example.util.NotificationHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationCenterUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var testDb: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        testDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        testDb.close()
    }

    @Test
    fun topBar_showsNotificationBellInsteadOfProfileAvatar_andUpdatesUnreadBadge() {
        var notificationsClicked = 0
        var profileClicked = 0

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                LinkUpTopBar(
                    onThemeToggleClick = {},
                    onSearchClick = {},
                    onPremiumClick = {},
                    onProfileClick = { profileClicked++ },
                    unreadNotifications = 4,
                    onNotificationsClick = { notificationsClicked++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("topbar_notifications_button").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_unread_badge").assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("topbar_profile_button").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("topbar_notifications_button").performClick()
        assertEquals(1, notificationsClicked)
        assertEquals(0, profileClicked)
    }

    @Test
    fun topBar_hidesUnreadBadgeWhenCountIsZero() {
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                LinkUpTopBar(
                    onThemeToggleClick = {},
                    onSearchClick = {},
                    onPremiumClick = {},
                    onProfileClick = {},
                    unreadNotifications = 0,
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("topbar_notifications_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("notifications_unread_badge").fetchSemanticsNodes().size)
    }

    @Test
    fun notificationCenter_doesNotAutoMarkReadOnOpen_andSupportsFilteringAndActions() {
        val sampleNotifications = NotificationCategory.entries.mapIndexed { idx, cat ->
            AppNotificationEntity(
                id = "n_${cat.name}",
                category = cat.name,
                title = "Title ${cat.name}",
                message = "Body for ${cat.name}",
                createdAtMillis = 1_700_000_000_000L - idx * 60_000L,
                isRead = idx % 2 == 1,
                targetRoute = AppNotificationEntity.defaultTargetRouteFor(cat)
            )
        }
        val markedReadIds = mutableListOf<String>()
        val deletedIds = mutableListOf<String>()
        val openedTargets = mutableListOf<String>()
        var markAllCalled = 0
        var clearAllCalled = 0

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                NotificationCenterScreen(
                    notifications = sampleNotifications,
                    unreadCount = sampleNotifications.count { !it.isRead },
                    onDismiss = {},
                    onMarkRead = { markedReadIds.add(it) },
                    onMarkAllRead = { markAllCalled++ },
                    onDeleteNotification = { deletedIds.add(it) },
                    onClearAll = { clearAllCalled++ },
                    onOpenTarget = { openedTargets.add(it.id) },
                    onOpenSettings = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Opening NotificationCenter must NOT auto-mark unread items as read
        assertTrue(markedReadIds.isEmpty())
        composeRule.onNodeWithTag("notif_unread_dot_n_TASKS").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_center_unread_summary").assertIsDisplayed()

        // Filter by SECURITY and verify only SECURITY item shows
        composeRule.onNodeWithTag("notif_filter_row")
            .performScrollToNode(hasTestTag("notif_filter_SECURITY"))
        composeRule.onNodeWithTag("notif_filter_SECURITY").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("notif_item_n_SECURITY").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("notif_item_n_TASKS").fetchSemanticsNodes().size)

        // Filter back to ALL and verify mark-read & target opening work on click
        composeRule.onNodeWithTag("notif_filter_row")
            .performScrollToNode(hasTestTag("notif_filter_ALL"))
        composeRule.onNodeWithTag("notif_filter_ALL").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("notif_item_n_TASKS").performClick()
        assertTrue("n_TASKS" in markedReadIds)
        assertTrue("n_TASKS" in openedTargets)

        composeRule.onNodeWithTag("notif_mark_all_read_btn").performClick()
        assertEquals(1, markAllCalled)

        composeRule.onNodeWithTag("notif_delete_n_TASKS").performClick()
        assertTrue("n_TASKS" in deletedIds)

        composeRule.onNodeWithTag("notif_clear_all_btn").performClick()
        assertEquals(1, clearAllCalled)
    }

    @Test
    fun notificationDao_andHelper_persistAndRespectAllEightCategoryGates() = runBlocking {
        val dao = testDb.appNotificationDao()
        dao.upsert(
            AppNotificationEntity(
                id = "room_1",
                category = NotificationCategory.REMOTE_SHARE.name,
                title = "Remote Link Active",
                message = "2 files shared",
                createdAtMillis = System.currentTimeMillis(),
                isRead = false,
                targetRoute = "remote_sharing"
            )
        )
        assertEquals(1, dao.getUnreadCount())

        dao.markRead("room_1")
        assertEquals(0, dao.getUnreadCount())

        // Verify all 8 categories respect master + per-category settings
        val mutedMaster = AppSettings(notificationsEnabled = false)
        NotificationCategory.entries.forEach { cat ->
            assertFalse(NotificationHelper.isCategoryAllowed(mutedMaster, cat.name))
        }

        val selective = AppSettings(
            notificationsEnabled = true,
            notifyTasks = false,
            notifyFileTransfers = false,
            notifyRemoteShare = true,
            notifyLowStorage = false,
            notifySubscription = false,
            notifyAppUpdates = false,
            notifySecurityAlerts = false
        )
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.TASKS.name))
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.TRANSFER.name))
        assertTrue(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.REMOTE_SHARE.name))
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.STORAGE.name))
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.SUBSCRIPTION.name))
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.APP_UPDATE.name))
        assertFalse(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.SECURITY.name))
        assertTrue(NotificationHelper.isCategoryAllowed(selective, NotificationCategory.GENERAL.name))
    }

    @Test
    fun notificationsSettingsPage_rendersAllCategorySwitchesAndSoundChips() {
        var selectedSound = TaskNotificationSound.AURORA_PING.id
        var remoteShareToggled = false
        var subscriptionToggled = false

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                NotificationsSettingsPage(
                    onBack = {},
                    appSettings = AppSettings(notificationSoundId = selectedSound),
                    onToggleRemoteShare = { remoteShareToggled = it },
                    onToggleSubscription = { subscriptionToggled = it },
                    onSelectSoundId = { selectedSound = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("notifications_settings_page")
            .performScrollToNode(hasTestTag("notif_toggle_remote_share"))
        composeRule.onNodeWithTag("notif_toggle_remote_share").performClick()

        composeRule.onNodeWithTag("notifications_settings_page")
            .performScrollToNode(hasTestTag("notif_toggle_subscription"))
        composeRule.onNodeWithTag("notif_toggle_subscription").performClick()

        composeRule.onNodeWithTag("notifications_settings_page")
            .performScrollToNode(hasTestTag("notif_sound_golden_bell"))
        composeRule.onNodeWithTag("notif_sound_golden_bell").performClick()
        composeRule.waitForIdle()

        assertFalse(remoteShareToggled)
        assertFalse(subscriptionToggled)
        assertEquals(TaskNotificationSound.GOLDEN_BELL.id, selectedSound)
    }

    @Test
    fun notificationRepository_realDatabaseRoundTripWorks() = runBlocking {
        val repo = NotificationRepository.getInstance(context)
        repo.clearAll()
        val inserted = repo.postNotification(
            title = "Storage Check",
            message = "Low space on device",
            category = NotificationCategory.STORAGE
        )
        val snapshot = repo.getAllSnapshot()
        assertTrue(snapshot.any { it.id == inserted.id && !it.isRead })
        repo.markRead(inserted.id)
        assertTrue(repo.getAllSnapshot().first { it.id == inserted.id }.isRead)
        repo.clearAll()
    }
}
