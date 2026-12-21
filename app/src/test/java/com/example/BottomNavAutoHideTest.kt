package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionStorage
import com.example.ui.navigation.LinkUpNavigationState
import com.example.ui.navigation.MainNavDestination
import com.example.ui.screens.settings.SettingsSubPage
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
class BottomNavAutoHideTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AuthManager.seedAuthenticatedSessionForTesting(context)
        context.getSharedPreferences("linkup_preferences", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initial_storage_permission_requested", true)
            .commit()
    }

    @After
    fun tearDown() {
        AuthSessionStorage(context).clearSession()
    }

    private fun assertBottomNavVisible() {
        composeRule.onNodeWithTag("nav_tab_explore").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_files").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_settings").assertIsDisplayed()
    }

    private fun assertBottomNavHidden() {
        composeRule.onAllNodesWithTag("nav_tab_explore").assertCountEquals(0)
        composeRule.onAllNodesWithTag("nav_tab_files").assertCountEquals(0)
        composeRule.onAllNodesWithTag("nav_tab_home").assertCountEquals(0)
        composeRule.onAllNodesWithTag("nav_tab_tools").assertCountEquals(0)
        composeRule.onAllNodesWithTag("nav_tab_settings").assertCountEquals(0)
    }

    @Test
    fun centralizedNavigationStateShowsBottomNavOnlyOnFiveMainSections() {
        MainNavDestination.entries.forEach { dest ->
            val state = LinkUpNavigationState(selectedTab = dest.tabIndex)
            assertTrue("Expected bottom nav visible on $dest", state.shouldShowBottomNav)
            assertTrue(state.isMainDestination)
        }

        // Any existing or future secondary route hides bottom navigation automatically
        assertFalse(
            LinkUpNavigationState(
                selectedTab = MainNavDestination.HOME.tabIndex,
                secondaryRouteStack = listOf("any_future_tool_route")
            ).shouldShowBottomNav
        )

        // Settings submenu hides bottom navigation
        SettingsSubPage.entries.forEach { subPage ->
            assertFalse(
                LinkUpNavigationState(
                    selectedTab = MainNavDestination.SETTINGS.tabIndex,
                    settingsSubPage = subPage
                ).shouldShowBottomNav
            )
        }

        // Readers, players, viewers, overlays, and lock gate hide bottom navigation
        assertFalse(LinkUpNavigationState(selectedTab = 2, isDocumentReaderOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isVideoPlayerOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isMusicFullPlayerOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isImageViewerOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isNotificationCenterOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isProfileOverlayOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isVaultDialogOpen = true).shouldShowBottomNav)
        assertFalse(LinkUpNavigationState(selectedTab = 2, isAppLocked = true).shouldShowBottomNav)
    }

    @Test
    fun bottomNavVisibleOnAllFiveMainTabsAndReclaimsSpaceWhenHidden() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            // Home (default tab)
            composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
            assertBottomNavVisible()
            val homeBottom = composeRule.onNodeWithTag("home_screen").getUnclippedBoundsInRoot().bottom

            // Explore
            composeRule.onNodeWithTag("nav_tab_explore").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("explore_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Files
            composeRule.onNodeWithTag("nav_tab_files").performClick()
            composeRule.waitForIdle()
            assertBottomNavVisible()

            // Tools
            composeRule.onNodeWithTag("nav_tab_tools").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tools_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Settings root
            composeRule.onNodeWithTag("nav_tab_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Return to Home and open Storage Management -> bottom nav hides and content reclaims space
            composeRule.onNodeWithTag("nav_tab_home").performClick()
            composeRule.waitForIdle()
            assertBottomNavVisible()

            composeRule.onNodeWithTag("home_local_storage_header").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("storage_management_screen_local").assertIsDisplayed()
            assertBottomNavHidden()

            val storageMgmtBottom = composeRule
                .onNodeWithTag("storage_management_screen_local")
                .getUnclippedBoundsInRoot()
                .bottom
            assertTrue(
                "Expected secondary screen bottom ($storageMgmtBottom) to expand below Home bottom ($homeBottom)",
                storageMgmtBottom > homeBottom
            )

            // Back restores Home and bottom navigation
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
            assertBottomNavVisible()
        }
    }

    @Test
    fun toolsAndPremiumToolsHideBottomNavAndBackPreservesToolsTabState() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            // Switch to Tools tab
            composeRule.onNodeWithTag("nav_tab_tools").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tools_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Open a free tool -> bottom nav disappears
            composeRule.onNodeWithTag("tools_screen")
                .performScrollToNode(hasTestTag("tool_card_compress_zip"))
            composeRule.onNodeWithTag("tool_card_compress_zip").performClick()
            composeRule.waitForIdle()
            assertBottomNavHidden()

            // Back returns to Tools tab and restores bottom nav
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tools_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Switch to Premium tab on Tools and open a premium tool -> hides bottom nav
            composeRule.onNodeWithTag("tool_tab_premium").performClick()
            composeRule.waitForIdle()
            assertBottomNavVisible()

            composeRule.onNodeWithTag("tools_screen")
                .performScrollToNode(hasTestTag("premium_tool_card_tasks_tool"))
            composeRule.onNodeWithTag("premium_tool_card_tasks_tool").performClick()
            composeRule.waitForIdle()
            assertBottomNavHidden()

            // Back restores Tools tab with Premium tab preserved and bottom nav visible
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tools_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("premium_tool_card_tasks_tool").assertExists()
            assertBottomNavVisible()
        }
    }

    @Test
    fun quickAccessFeaturesHideBottomNavAndBackRestoresHome() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            assertBottomNavVisible()

            val quickAccessTags = listOf(
                "quick_access_quick_favorite",
                "quick_access_quick_music",
                "quick_access_quick_downloads",
                "quick_access_quick_cloud_storage"
            )

            quickAccessTags.forEach { tag ->
                composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                composeRule.waitForIdle()
                assertBottomNavHidden()

                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
                assertBottomNavVisible()
            }
        }
    }

    @Test
    fun exploreDiscoveryPagesAndNotificationCenterHideAndRestoreBottomNav() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            // Notification Center overlay hides bottom nav and Back restores Home
            composeRule.onNodeWithTag("topbar_notifications_button").performClick()
            composeRule.waitForIdle()
            assertBottomNavHidden()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Explore -> Smart File Discovery hides bottom nav and Back restores Explore
            composeRule.onNodeWithTag("nav_tab_explore").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("explore_screen").assertIsDisplayed()
            assertBottomNavVisible()

            composeRule.onNodeWithTag("explore_screen")
                .performScrollToKey("explore_smart_discovery_widget")
            composeRule.onNodeWithTag("explore_discovery_large_files").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertBottomNavHidden()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("explore_screen").assertIsDisplayed()
            assertBottomNavVisible()
        }
    }

    @Test
    fun settingsSubmenusAndNestedToolNavigationHideBottomNavUntilReturningToSettingsRoot() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("nav_tab_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Settings -> Appearance submenu hides bottom nav; Back returns to Settings root
            composeRule.onNodeWithTag("settings_screen")
                .performScrollToNode(hasTestTag("setting_row_appearance"))
            composeRule.onNodeWithTag("setting_row_appearance").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("appearance_settings_page").assertIsDisplayed()
            assertBottomNavHidden()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
            assertBottomNavVisible()

            // Settings -> Data & Storage -> Storage Analyzer -> Back to Data & Storage -> Back to Settings root
            composeRule.onNodeWithTag("settings_screen")
                .performScrollToNode(hasTestTag("setting_row_data_storage"))
            composeRule.onNodeWithTag("setting_row_data_storage").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("data_storage_settings_page").assertIsDisplayed()
            assertBottomNavHidden()

            composeRule.onNodeWithTag("storage_analyzer_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("storage_management_screen_local").assertIsDisplayed()
            assertBottomNavHidden()

            // First Back pops Storage Analyzer back to Data & Storage submenu (bottom nav stays hidden)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("data_storage_settings_page").assertIsDisplayed()
            assertBottomNavHidden()

            // Second Back returns to Settings root and restores bottom nav
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
            assertBottomNavVisible()
            assertEquals(true, true)
        }
    }
}
