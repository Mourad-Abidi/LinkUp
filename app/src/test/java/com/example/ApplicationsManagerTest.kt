package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.InstalledAppsRepository
import com.example.data.model.InstalledAppFilter
import com.example.data.model.InstalledAppInfo
import com.example.data.model.InstalledAppSort
import com.example.data.model.InstalledAppsCatalogUtils
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.apps.ApplicationsManagerScreen
import com.example.ui.search.UnifiedSearchBarStrip
import com.example.ui.search.UnifiedSearchTypeFilter
import com.example.ui.theme.LinkUpTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ApplicationsManagerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var repository: InstalledAppsRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        repository = InstalledAppsRepository.getInstance(context)
    }

    private fun makeApp(
        packageName: String,
        appName: String,
        sizeBytes: Long,
        firstInstallTimeMs: Long,
        lastUpdateTimeMs: Long,
        isSystemApp: Boolean = false,
        isUpdatedSystemApp: Boolean = false,
        isLaunchable: Boolean = true,
        isSelfApp: Boolean = false
    ) = InstalledAppInfo(
        packageName = packageName,
        appName = appName,
        versionName = "1.2.3",
        versionCode = 12L,
        sizeBytes = sizeBytes,
        apkSizeBytes = sizeBytes / 2,
        firstInstallTimeMs = firstInstallTimeMs,
        lastUpdateTimeMs = lastUpdateTimeMs,
        isSystemApp = isSystemApp,
        isUpdatedSystemApp = isUpdatedSystemApp,
        isEnabled = true,
        isLaunchable = isLaunchable,
        isSelfApp = isSelfApp,
        targetSdkVersion = 36,
        minSdkVersion = 24,
        sourceDir = "/data/app/$packageName/base.apk"
    )

    @Test
    fun catalogUtilsFiltersSortsAndSearchesAccurately() {
        val now = 1_750_000_000_000L
        val recentDay = 3L * 24L * 60L * 60L * 1000L
        val oldDay = 90L * 24L * 60L * 60L * 1000L

        val alphaUser = makeApp(
            packageName = "com.user.alpha",
            appName = "Alpha Notes",
            sizeBytes = 12_000_000L,
            firstInstallTimeMs = now - recentDay,
            lastUpdateTimeMs = now - recentDay
        )
        val betaUserUpdated = makeApp(
            packageName = "com.user.beta",
            appName = "Beta Music",
            sizeBytes = 48_000_000L,
            firstInstallTimeMs = now - oldDay,
            lastUpdateTimeMs = now - recentDay
        )
        val sysSettings = makeApp(
            packageName = "com.android.settings",
            appName = "Settings",
            sizeBytes = 8_000_000L,
            firstInstallTimeMs = now - oldDay,
            lastUpdateTimeMs = now - oldDay,
            isSystemApp = true
        )

        val all = listOf(sysSettings, betaUserUpdated, alphaUser)

        assertEquals(
            listOf("Alpha Notes", "Beta Music", "Settings"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.ALL, InstalledAppSort.NAME_ASC, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Settings", "Beta Music", "Alpha Notes"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.ALL, InstalledAppSort.NAME_DESC, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Beta Music", "Alpha Notes", "Settings"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.ALL, InstalledAppSort.LARGEST_SIZE, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Alpha Notes", "Beta Music"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.USER, InstalledAppSort.NAME_ASC, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Settings"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.SYSTEM, InstalledAppSort.NAME_ASC, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Alpha Notes"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.RECENTLY_INSTALLED, InstalledAppSort.RECENTLY_INSTALLED, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Beta Music"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.RECENTLY_UPDATED, InstalledAppSort.RECENTLY_UPDATED, "", now)
                .map { it.appName }
        )
        assertEquals(
            listOf("Beta Music"),
            InstalledAppsCatalogUtils.filterAndSort(all, InstalledAppFilter.ALL, InstalledAppSort.NAME_ASC, "user.beta", now)
                .map { it.appName }
        )
    }

    @Test
    fun repositoryQueriesPackageManagerLoadsPermissionsAndProtectsSystemUninstall() {
        val shadowPm = Shadows.shadowOf(context.packageManager)

        val userPkg = PackageInfo().apply {
            packageName = "com.example.sampleuserapp"
            versionName = "2.4.0"
            longVersionCode = 24L
            firstInstallTime = System.currentTimeMillis() - 10_000L
            lastUpdateTime = System.currentTimeMillis() - 5_000L
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.sampleuserapp"
                name = "Sample User App"
                nonLocalizedLabel = "Sample User App"
                flags = 0
                enabled = true
                targetSdkVersion = 35
            }
            requestedPermissions = arrayOf("android.permission.CAMERA", "android.permission.INTERNET")
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED, 0)
        }
        val camPerm = PermissionInfo().apply {
            name = "android.permission.CAMERA"
            nonLocalizedLabel = "Camera"
            protectionLevel = PermissionInfo.PROTECTION_DANGEROUS
        }
        shadowPm.addPermissionInfo(camPerm)
        shadowPm.installPackage(userPkg)

        val loaded = runBlocking { repository.refreshApps(forceReload = true) }
        val discoveredUser = loaded.firstOrNull { it.packageName == "com.example.sampleuserapp" }
        assertNotNull(discoveredUser)
        assertFalse(discoveredUser!!.isSystemApp)
        assertTrue(discoveredUser.canUninstall)

        val perms = runBlocking { repository.loadPermissions("com.example.sampleuserapp") }
        assertEquals(2, perms.size)
        val cameraPermInfo = perms.first { it.permissionName == "android.permission.CAMERA" }
        assertTrue(cameraPermInfo.isGranted)
        assertTrue(cameraPermInfo.isRuntimeDangerous)

        val shareIntent = repository.createShareAppIntent(
            app = discoveredUser,
            formattedSize = "12.0 MB",
            shareSubject = "Share Sample",
            shareBody = "Sample body"
        )
        assertEquals(Intent.ACTION_CHOOSER, shareIntent.action)

        val systemApp = makeApp(
            packageName = "com.android.systemcore",
            appName = "System Core",
            sizeBytes = 5_000_000L,
            firstInstallTimeMs = 1_000L,
            lastUpdateTimeMs = 1_000L,
            isSystemApp = true
        )
        assertFalse(systemApp.canUninstall)
        assertFalse(repository.requestUninstall(context, systemApp))
    }

    @Test
    fun toolsScreenFreeTabIncludesApplicationsAndDispatchesRoute() {
        var clickedToolId: String? = null
        composeRule.setContent {
            LinkUpTheme {
                ToolsScreen(
                    onToolClick = { clickedToolId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tools_screen")
            .performScrollToNode(hasTestTag("tool_card_applications_manager"))
        composeRule.onNodeWithTag("tool_card_applications_manager").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_card_applications_manager").performClick()
        composeRule.waitForIdle()

        assertEquals("applications_manager", clickedToolId)
    }

    @Test
    fun applicationsManagerUiFiltersSearchesAndOpensAppDetails() {
        val now = System.currentTimeMillis()
        val userApp = makeApp(
            packageName = "com.demo.notes",
            appName = "Notes Pro",
            sizeBytes = 25_000_000L,
            firstInstallTimeMs = now - 60_000L,
            lastUpdateTimeMs = now - 60_000L,
            isSystemApp = false
        )
        val systemApp = makeApp(
            packageName = "com.android.calculator2",
            appName = "Calculator",
            sizeBytes = 4_000_000L,
            firstInstallTimeMs = now - 100L * 24L * 60L * 60L * 1000L,
            lastUpdateTimeMs = now - 100L * 24L * 60L * 60L * 1000L,
            isSystemApp = true
        )

        composeRule.setContent {
            LinkUpTheme {
                var query by remember { mutableStateOf("") }
                Column {
                    UnifiedSearchBarStrip(
                        query = query,
                        onQueryChange = { query = it },
                        onClearQuery = { query = "" },
                        onClose = { query = "" },
                        placeholder = "Search apps",
                        showTypeFilters = false,
                        selectedFilter = UnifiedSearchTypeFilter.ALL,
                        onSelectFilter = {},
                        requestFocusOnMount = false
                    )
                    ApplicationsManagerScreen(
                        repository = repository,
                        apps = listOf(userApp, systemApp),
                        isLoading = false,
                        onRefreshApps = {},
                        onBack = {},
                        onShowMessage = {},
                        externalSearchQuery = query,
                        onClearExternalSearch = { query = "" }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("applications_manager_screen").assertIsDisplayed()
        composeRule.onAllNodesWithTag("apps_search_input").assertCountEquals(0)
        composeRule.onNodeWithTag("app_item_com.demo.notes").assertIsDisplayed()
        composeRule.onNodeWithTag("app_item_com.android.calculator2").assertIsDisplayed()

        // Filter to System apps -> hides Notes Pro
        composeRule.onNodeWithTag("apps_filter_system").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("app_item_com.demo.notes").assertCountEquals(0)
        composeRule.onNodeWithTag("app_item_com.android.calculator2").assertIsDisplayed()

        // Filter back to All and search via top-bar unified search for Notes
        composeRule.onNodeWithTag("apps_filter_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unified_search_input").performTextInput("Notes")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_item_com.demo.notes").assertIsDisplayed()
        composeRule.onAllNodesWithTag("app_item_com.android.calculator2").assertCountEquals(0)

        // Open details page
        composeRule.onNodeWithTag("app_item_com.demo.notes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("application_details_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("com.demo.notes")[0].assertIsDisplayed()
        composeRule.onNodeWithTag("app_detail_open_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("app_detail_info_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("app_detail_share_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("app_detail_uninstall_btn").assertIsDisplayed()

        // Open permissions dialog
        composeRule.onNodeWithTag("app_detail_permissions_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_permissions_dialog").assertIsDisplayed()
    }
}
