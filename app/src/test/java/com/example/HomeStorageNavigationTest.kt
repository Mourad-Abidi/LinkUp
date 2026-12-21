package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.cloud.CloudAccount
import com.example.data.cloud.CloudBreadcrumb
import com.example.data.cloud.CloudBrowserUiState
import com.example.data.cloud.CloudConnectionStatus
import com.example.data.cloud.CloudFileItem
import com.example.data.cloud.CloudProvider
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageDashboardStats
import com.example.data.model.StorageDevice
import com.example.data.model.StorageSource
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.toolpages.StorageAnalyzerPage
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeStorageNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val internalDevice = StorageDevice(
        source = StorageSource.LOCAL,
        totalBytes = 128L * 1024 * 1024 * 1024,
        freeBytes = 64L * 1024 * 1024 * 1024,
        isConnected = true,
        mountPath = "/storage/emulated/0",
        volumeLabel = "Internal Storage"
    )

    private val sdCardDevice = StorageDevice(
        source = StorageSource.SD_CARD,
        totalBytes = 64L * 1024 * 1024 * 1024,
        freeBytes = 40L * 1024 * 1024 * 1024,
        isConnected = true,
        mountPath = "/storage/1234-5678",
        volumeLabel = "SanDisk SD"
    )

    private val usbDevice = StorageDevice(
        source = StorageSource.USB,
        totalBytes = 32L * 1024 * 1024 * 1024,
        freeBytes = 20L * 1024 * 1024 * 1024,
        isConnected = true,
        mountPath = "/storage/USB-OTG",
        volumeLabel = "Kingston USB"
    )

    private val connectedDrive = CloudAccount(
        id = "gd_connected_1",
        provider = CloudProvider.GOOGLE_DRIVE,
        displayName = "Alex LinkUp",
        emailOrUsername = "alex@gmail.com",
        storageName = "My Google Drive",
        quotaTotalBytes = 15L * 1024 * 1024 * 1024,
        quotaUsedBytes = 4L * 1024 * 1024 * 1024,
        status = CloudConnectionStatus.CONNECTED
    )

    private val expiredDrive = CloudAccount(
        id = "gd_expired_2",
        provider = CloudProvider.GOOGLE_DRIVE,
        displayName = "Old Account",
        emailOrUsername = "old@gmail.com",
        storageName = "Expired Drive",
        quotaTotalBytes = 15L * 1024 * 1024 * 1024,
        quotaUsedBytes = 2L * 1024 * 1024 * 1024,
        status = CloudConnectionStatus.EXPIRED
    )

    private fun sampleLocalFiles(root: String, source: StorageSource): List<FileItem> = listOf(
        FileItem(
            id = "$root/Docs",
            name = "Docs",
            path = "$root/Docs",
            sizeBytes = 0L,
            modifiedTime = 1_700_000_000_000L,
            isDirectory = true,
            source = source
        ),
        FileItem(
            id = "$root/Report.pdf",
            name = "Report.pdf",
            path = "$root/Report.pdf",
            sizeBytes = 2048L,
            modifiedTime = 1_700_000_001_000L,
            isDirectory = false,
            extension = "pdf",
            category = FileCategory.PDF,
            source = source
        )
    )

    @Test
    fun homeScreen_removesManageButton_keepsQuickAccess_andHeaderClickOpensLocalStorageManagement() {
        var openedLocalViaHeader = 0

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                HomeScreen(
                    devices = listOf(internalDevice),
                    recentFiles = emptyList(),
                    onStorageClick = {},
                    onQuickAccessClick = {},
                    onFileClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onOpenStorageAnalyzer = { openedLocalViaHeader++ },
                    onOpenLargeFiles = {},
                    onOpenVault = {},
                    onSeeAllTools = {},
                    dashboardStats = StorageDashboardStats(
                        totalBytes = internalDevice.totalBytes,
                        usedBytes = internalDevice.usedBytes,
                        availableBytes = internalDevice.freeBytes,
                        totalFilesCount = 12,
                        totalFoldersCount = 3
                    )
                )
            }
        }
        composeRule.waitForIdle()

        // Manage button is completely removed
        composeRule.onAllNodesWithText("Manage").assertCountEquals(0)
        // Quick Access remains unchanged
        composeRule.onNodeWithTag("quick_access_grid").assertIsDisplayed()
        // Entire Local Storage header is clickable and opens storage management
        composeRule.onNodeWithTag("home_local_storage_header").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedLocalViaHeader)

        // Clicking directly on the Local Storage header text label also triggers header click
        composeRule.onAllNodesWithText("Local Storage").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(2, openedLocalViaHeader)
    }

    @Test
    fun dynamicAvailability_showsOnlyConnectedStorageTypes_andHidesDisconnectedOnes() {
        val disconnectedSd = sdCardDevice.copy(isConnected = false)
        val disconnectedUsb = usbDevice.copy(isConnected = false)

        composeRule.setContent {
            LinkUpTheme {
                HomeScreen(
                    devices = listOf(internalDevice, disconnectedSd, disconnectedUsb),
                    recentFiles = emptyList(),
                    cloudAccounts = listOf(expiredDrive),
                    onStorageClick = {},
                    onQuickAccessClick = {},
                    onFileClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onOpenStorageAnalyzer = {},
                    onOpenLargeFiles = {},
                    onOpenVault = {},
                    onSeeAllTools = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("storage_card_local").assertIsDisplayed()
        composeRule.onAllNodesWithTag("storage_card_sd_card").assertCountEquals(0)
        composeRule.onAllNodesWithTag("storage_card_usb").assertCountEquals(0)
        composeRule.onAllNodesWithTag("storage_card_google_drive").assertCountEquals(0)
    }

    @Test
    fun navigation_opensCorrespondingManagementPageForInternalSdUsbAndGoogleDrive() {
        val driveFiles = listOf(
            CloudFileItem(
                id = "folder_drive_1",
                accountId = connectedDrive.id,
                provider = CloudProvider.GOOGLE_DRIVE,
                name = "Work Drive Folder",
                remotePath = "/Work Drive Folder",
                parentId = "root",
                isDirectory = true,
                sizeBytes = 0L,
                modifiedTimeMs = 1_700_000_000_000L
            ),
            CloudFileItem(
                id = "file_drive_1",
                accountId = connectedDrive.id,
                provider = CloudProvider.GOOGLE_DRIVE,
                name = "Budget.xlsx",
                remotePath = "/Budget.xlsx",
                parentId = "root",
                isDirectory = false,
                sizeBytes = 4096L,
                modifiedTimeMs = 1_700_000_002_000L
            )
        )

        composeRule.setContent {
            LinkUpTheme {
                var activeSource by remember { mutableStateOf<StorageSource?>(null) }
                var activeCloudId by remember { mutableStateOf<String?>(null) }
                var currentPath by remember { mutableStateOf("") }

                val devices = listOf(internalDevice, sdCardDevice, usbDevice)
                val clouds = listOf(connectedDrive)

                if (activeSource == null) {
                    HomeScreen(
                        devices = devices,
                        recentFiles = emptyList(),
                        cloudAccounts = clouds,
                        onStorageClick = { dev ->
                            activeSource = dev.source
                            if (dev.source == StorageSource.GOOGLE_DRIVE) {
                                activeCloudId = dev.mountPath
                            } else {
                                currentPath = dev.mountPath
                            }
                        },
                        onQuickAccessClick = {},
                        onFileClick = {},
                        onFileFavoriteToggle = {},
                        onFileMoreClick = {},
                        onOpenStorageAnalyzer = {
                            activeSource = StorageSource.LOCAL
                            currentPath = internalDevice.mountPath
                        },
                        onOpenLargeFiles = {},
                        onOpenVault = {},
                        onSeeAllTools = {}
                    )
                } else {
                    val src = activeSource!!
                    val dev = devices.firstOrNull { it.source == src }
                    val acc = if (src == StorageSource.GOOGLE_DRIVE) {
                        clouds.firstOrNull { it.id == activeCloudId } ?: clouds.firstOrNull()
                    } else null
                    val files = when (src) {
                        StorageSource.LOCAL -> sampleLocalFiles(internalDevice.mountPath, StorageSource.LOCAL)
                        StorageSource.SD_CARD -> sampleLocalFiles(sdCardDevice.mountPath, StorageSource.SD_CARD)
                        StorageSource.USB -> sampleLocalFiles(usbDevice.mountPath, StorageSource.USB)
                        else -> emptyList()
                    }
                    StorageAnalyzerPage(
                        managedSource = src,
                        breakdown = mapOf(FileCategory.PDF to 2048L),
                        storageDevice = dev,
                        dashboardStats = StorageDashboardStats(
                            totalBytes = dev?.totalBytes ?: 0L,
                            usedBytes = dev?.usedBytes ?: 0L,
                            availableBytes = dev?.freeBytes ?: 0L,
                            totalFilesCount = 1,
                            totalFoldersCount = 1,
                            totalIndexedBytes = 2048L,
                            categoryCounts = mapOf(FileCategory.PDF to 1)
                        ),
                        onCleanCache = {},
                        onBack = { activeSource = null },
                        currentPath = currentPath,
                        files = files,
                        onNavigateToFolder = { path -> currentPath = path },
                        onNavigateUp = {
                            currentPath = dev?.mountPath.orEmpty()
                            true
                        },
                        cloudAccount = acc,
                        cloudBrowserState = CloudBrowserUiState(
                            activeAccountId = acc?.id,
                            breadcrumbs = listOf(CloudBreadcrumb("root", "My Drive")),
                            items = driveFiles
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // All 4 connected storage cards should be visible on Home
        composeRule.onNodeWithTag("storage_card_local").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_card_sd_card").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_card_usb").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_card_google_drive").assertIsDisplayed()

        // 1. Tap Local Storage header -> opens Internal Storage management page
        composeRule.onNodeWithTag("home_local_storage_header").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_management_screen_local").assertIsDisplayed()
        composeRule.onNodeWithText("Docs").assertIsDisplayed()
        composeRule.onNodeWithText("Report.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_mgmt_new_folder_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_mgmt_full_browser_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_page_back_button").performClick()
        composeRule.waitForIdle()

        // 2. Tap Internal Storage card -> opens the exact same Internal Storage management page
        composeRule.onNodeWithTag("storage_card_local").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_management_screen_local").assertIsDisplayed()
        composeRule.onNodeWithText("Report.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_page_back_button").performClick()
        composeRule.waitForIdle()

        // 3. Tap SD Card -> opens SD Card management page with its info & files
        composeRule.onNodeWithTag("storage_card_sd_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_management_screen_sd_card").assertIsDisplayed()
        composeRule.onNodeWithText("SanDisk SD").assertIsDisplayed()
        composeRule.onNodeWithText("Docs").assertIsDisplayed()
        composeRule.onNodeWithText("Report.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_page_back_button").performClick()
        composeRule.waitForIdle()

        // 4. Tap USB / OTG -> opens USB management page with its info & files
        composeRule.onNodeWithTag("storage_card_usb").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_management_screen_usb").assertIsDisplayed()
        composeRule.onNodeWithText("Kingston USB").assertIsDisplayed()
        composeRule.onNodeWithText("Report.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_page_back_button").performClick()
        composeRule.waitForIdle()

        // 5. Tap Google Drive -> opens Google Drive management page with quota info & Drive files
        composeRule.onNodeWithTag("storage_card_google_drive").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_management_screen_google_drive").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_mgmt_drive_info_card").assertIsDisplayed()
        composeRule.onNodeWithText("Work Drive Folder").assertIsDisplayed()
        composeRule.onNodeWithText("Budget.xlsx").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_page_back_button").performClick()
        composeRule.waitForIdle()

        // Returned cleanly to Home
        composeRule.onNodeWithTag("home_local_storage_section").assertIsDisplayed()
    }

    @Test
    fun storageManagement_handlesUnavailableOrDisconnectedStorageGracefully() {
        var openCloudHubCount = 0

        composeRule.setContent {
            LinkUpTheme {
                StorageAnalyzerPage(
                    managedSource = StorageSource.GOOGLE_DRIVE,
                    breakdown = emptyMap(),
                    storageDevice = null,
                    onCleanCache = {},
                    onBack = {},
                    cloudAccount = null,
                    onOpenCloudHub = { openCloudHubCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("storage_mgmt_unavailable_card").assertIsDisplayed()
        composeRule.onNodeWithText("Open Cloud Storage").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openCloudHubCount)
    }

    @Test
    fun storageManagement_folderNavigationAndUpWorkCorrectly() {
        var currentPathState = sdCardDevice.mountPath

        composeRule.setContent {
            LinkUpTheme {
                var path by remember { mutableStateOf(sdCardDevice.mountPath) }
                val items = if (path == sdCardDevice.mountPath) {
                    sampleLocalFiles(sdCardDevice.mountPath, StorageSource.SD_CARD)
                } else {
                    listOf(
                        FileItem(
                            id = "$path/NestedNote.txt",
                            name = "NestedNote.txt",
                            path = "$path/NestedNote.txt",
                            sizeBytes = 512L,
                            modifiedTime = 1_700_000_005_000L,
                            isDirectory = false,
                            extension = "txt",
                            category = FileCategory.DOCUMENTS,
                            source = StorageSource.SD_CARD
                        )
                    )
                }
                StorageAnalyzerPage(
                    managedSource = StorageSource.SD_CARD,
                    breakdown = emptyMap(),
                    storageDevice = sdCardDevice,
                    onCleanCache = {},
                    onBack = {},
                    currentPath = path,
                    files = items,
                    onNavigateToFolder = {
                        path = it
                        currentPathState = it
                    },
                    onNavigateUp = {
                        path = sdCardDevice.mountPath
                        currentPathState = sdCardDevice.mountPath
                        true
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Docs").performClick()
        composeRule.waitForIdle()
        assertTrue(currentPathState.endsWith("/Docs"))
        composeRule.onNodeWithText("NestedNote.txt").assertIsDisplayed()
        composeRule.onNodeWithTag("storage_mgmt_up_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(sdCardDevice.mountPath, currentPathState)
        composeRule.onNodeWithText("Report.pdf").assertIsDisplayed()
    }
}
