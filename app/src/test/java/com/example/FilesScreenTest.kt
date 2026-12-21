package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.ui.search.UnifiedSearchBarStrip
import com.example.ui.search.UnifiedSearchTypeFilter
import com.example.data.cloud.CloudAccount
import com.example.data.cloud.CloudBreadcrumb
import com.example.data.cloud.CloudBrowserUiState
import com.example.data.cloud.CloudConnectionStatus
import com.example.data.cloud.CloudFileItem
import com.example.data.cloud.CloudProvider
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageSource
import com.example.ui.screens.FilesScreen
import com.example.ui.theme.LinkUpTheme
import com.example.ui.viewmodel.FileSortBy
import com.example.ui.viewmodel.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class FilesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun filesScreenShowsLocalAndCloudStorageSwitcherAndOmitsCategoryFilterLabels() {
        composeRule.setContent {
            LinkUpTheme {
                FilesScreen(
                    currentSource = StorageSource.LOCAL,
                    availableSources = listOf(StorageSource.LOCAL),
                    currentPath = "/storage/emulated/0",
                    files = emptyList(),
                    viewMode = ViewMode.LIST,
                    sortBy = FileSortBy.NAME,
                    sortAscending = true,
                    selectedCategory = FileCategory.ALL,
                    selectedFiles = emptySet(),
                    isMultiSelectMode = false,
                    hasClipboard = false,
                    onSourceChange = {},
                    onNavigateTo = {},
                    onNavigateUp = {},
                    onToggleViewMode = {},
                    onSortChange = {},
                    onCategoryChange = {},
                    onFileClick = {},
                    onFileLongClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onDeleteSelected = {},
                    onCopySelected = {},
                    onCutSelected = {},
                    onPasteClipboard = {},
                    onCompressSelected = {},
                    onCreateFolder = {},
                    onCreateTextFile = { _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()

        // Compact Local Storage | Cloud Storage switcher is shown
        composeRule.onNodeWithTag("source_tab_local").assertIsDisplayed()
        composeRule.onNodeWithTag("source_tab_cloud_storage").assertIsDisplayed()
        composeRule.onNodeWithText("Local Storage").assertIsDisplayed()
        composeRule.onNodeWithText("Cloud Storage").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("SD Card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("USB / OTG").fetchSemanticsNodes().isEmpty())

        // Hide icon button is removed from the File page top controls, while other controls stay intact
        assertTrue(
            "Expected Hide icon button to be removed from File page",
            composeRule.onAllNodesWithTag("toggle_hidden_button").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("rescan_files_button").assertIsDisplayed()

        // Category labels ("All Files", "Images", "Videos", "Documents", etc.) are removed
        val removedLabels = listOf(
            "All Files",
            "Images",
            "Videos",
            "Audio",
            "Documents",
            "PDF",
            "APK",
            "Archives",
            "Applications",
            "Downloads",
            "Other Files"
        )
        removedLabels.forEach { label ->
            assertTrue(
                "Expected category label '$label' to be absent on FilesScreen",
                composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
            )
        }
    }

    @Test
    fun filesScreenShowsSecondaryMountOnlyWhenAvailableAndCloudConnectCardWhenEmpty() {
        var connectClicked = false
        composeRule.setContent {
            LinkUpTheme {
                FilesScreen(
                    currentSource = StorageSource.LOCAL,
                    availableSources = listOf(StorageSource.LOCAL, StorageSource.SD_CARD),
                    currentPath = "/storage/emulated/0",
                    files = emptyList(),
                    viewMode = ViewMode.LIST,
                    sortBy = FileSortBy.NAME,
                    sortAscending = true,
                    selectedCategory = FileCategory.ALL,
                    selectedFiles = emptySet(),
                    isMultiSelectMode = false,
                    hasClipboard = false,
                    onSourceChange = {},
                    onNavigateTo = {},
                    onNavigateUp = {},
                    onToggleViewMode = {},
                    onSortChange = {},
                    onCategoryChange = {},
                    onFileClick = {},
                    onFileLongClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onDeleteSelected = {},
                    onCopySelected = {},
                    onCutSelected = {},
                    onPasteClipboard = {},
                    onCompressSelected = {},
                    onCreateFolder = {},
                    onCreateTextFile = { _, _ -> },
                    cloudAccounts = emptyList(),
                    onOpenCloudConnect = { connectClicked = true }
                )
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("source_tab_local").assertIsDisplayed()
        composeRule.onNodeWithTag("source_tab_cloud_storage").assertIsDisplayed()
        composeRule.onNodeWithTag("source_tab_sd_card").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("USB / OTG").fetchSemanticsNodes().isEmpty())

        // Switch to Cloud Storage with 0 accounts connected -> shows "Connect a cloud account" card
        composeRule.onNodeWithTag("source_tab_cloud_storage").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("files_cloud_connect_card").assertIsDisplayed()
        composeRule.onNodeWithText("Connect a cloud account").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("fab_new_folder").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("files_cloud_connect_button").performClick()
        composeRule.waitForIdle()
        assertTrue(connectClicked)
    }

    @Test
    fun filesScreenRendersInlineCloudBrowserWhenGoogleDriveConnected() {
        val driveAccount = CloudAccount(
            id = "gd_1",
            provider = CloudProvider.GOOGLE_DRIVE,
            displayName = "Alex Mercer",
            emailOrUsername = "alex@gmail.com",
            storageName = "Google Drive",
            quotaTotalBytes = 15_000_000_000L,
            quotaUsedBytes = 3_000_000_000L,
            status = CloudConnectionStatus.CONNECTED
        )
        val cloudFile = CloudFileItem(
            id = "file_1",
            accountId = "gd_1",
            provider = CloudProvider.GOOGLE_DRIVE,
            name = "DriveReport.pdf",
            remotePath = "/DriveReport.pdf",
            parentId = "root",
            isDirectory = false,
            sizeBytes = 2048L,
            modifiedTimeMs = 1_700_000_000_000L,
            mimeType = "application/pdf"
        )
        val browserState = CloudBrowserUiState(
            activeAccountId = "gd_1",
            breadcrumbs = listOf(CloudBreadcrumb("root", "Google Drive")),
            items = listOf(cloudFile),
            isLoading = false
        )

        composeRule.setContent {
            LinkUpTheme {
                var query by remember { mutableStateOf("") }
                var filter by remember { mutableStateOf(UnifiedSearchTypeFilter.ALL) }
                Column {
                    UnifiedSearchBarStrip(
                        query = query,
                        onQueryChange = { query = it },
                        onClearQuery = { query = "" },
                        onClose = { query = "" },
                        placeholder = "Search cloud files",
                        showTypeFilters = true,
                        selectedFilter = filter,
                        onSelectFilter = { filter = it },
                        requestFocusOnMount = false
                    )
                    FilesScreen(
                        currentSource = StorageSource.GOOGLE_DRIVE,
                        availableSources = listOf(StorageSource.LOCAL),
                        currentPath = "/storage/emulated/0",
                        files = emptyList(),
                        viewMode = ViewMode.LIST,
                        sortBy = FileSortBy.NAME,
                        sortAscending = true,
                        selectedCategory = FileCategory.ALL,
                        selectedFiles = emptySet(),
                        isMultiSelectMode = false,
                        hasClipboard = false,
                        onSourceChange = {},
                        onNavigateTo = {},
                        onNavigateUp = {},
                        onToggleViewMode = {},
                        onSortChange = {},
                        onCategoryChange = {},
                        onFileClick = {},
                        onFileLongClick = {},
                        onFileFavoriteToggle = {},
                        onFileMoreClick = {},
                        onSelectAll = {},
                        onClearSelection = {},
                        onDeleteSelected = {},
                        onCopySelected = {},
                        onCutSelected = {},
                        onPasteClipboard = {},
                        onCompressSelected = {},
                        onCreateFolder = {},
                        onCreateTextFile = { _, _ -> },
                        cloudAccounts = listOf(driveAccount),
                        cloudBrowserState = browserState,
                        externalSearchQuery = query,
                        externalTypeFilter = filter,
                        onClearExternalSearch = { query = "" }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithTag("cloud_search_input").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("DriveReport.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_search_input").performTextInput("DriveReport")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("DriveReport.pdf").assertIsDisplayed()
    }

    @Test
    fun filesScreenCombinesNewFileAndNewFolderIntoSingleAddFab() {
        composeRule.setContent {
            LinkUpTheme {
                FilesScreen(
                    currentSource = StorageSource.LOCAL,
                    availableSources = listOf(StorageSource.LOCAL),
                    currentPath = "/storage/emulated/0",
                    files = emptyList(),
                    viewMode = ViewMode.LIST,
                    sortBy = FileSortBy.NAME,
                    sortAscending = true,
                    selectedCategory = FileCategory.ALL,
                    selectedFiles = emptySet(),
                    isMultiSelectMode = false,
                    hasClipboard = false,
                    onSourceChange = {},
                    onNavigateTo = {},
                    onNavigateUp = {},
                    onToggleViewMode = {},
                    onSortChange = {},
                    onCategoryChange = {},
                    onFileClick = {},
                    onFileLongClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onDeleteSelected = {},
                    onCopySelected = {},
                    onCutSelected = {},
                    onPasteClipboard = {},
                    onCompressSelected = {},
                    onCreateFolder = {},
                    onCreateTextFile = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Single '+' FAB is visible, while separate file/folder FABs are not directly displayed
        composeRule.onNodeWithTag("fab_create_menu").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("fab_new_folder").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("fab_new_file").fetchSemanticsNodes().isEmpty())

        // Opening the '+' FAB shows both New Folder and New Text File options
        composeRule.onNodeWithTag("fab_create_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_new_folder").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_new_file").assertIsDisplayed()

        // Clicking New Folder opens the folder creation dialog
        composeRule.onNodeWithTag("fab_new_folder").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("New Folder").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // Re-opening '+' FAB and clicking New Text File opens the text file creation dialog
        composeRule.onNodeWithTag("fab_create_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_new_file").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("New Text File").assertIsDisplayed()
    }

    @Test
    fun filesScreenGridShowsSixFoldersPerRowWithoutFolderOrSizeLabels() {
        var navigatedPath = ""
        val folderNames = listOf("DCIM", "Documents", "Download", "Music", "Movies", "Pictures", "Podcasts")
        val sampleItems = folderNames.mapIndexed { idx, name ->
            FileItem(
                id = "dir_$idx",
                name = name,
                path = "/storage/emulated/0/$name",
                sizeBytes = 0L,
                modifiedTime = 1_700_000_000_000L,
                isDirectory = true,
                extension = "",
                category = FileCategory.ALL
            )
        } + FileItem(
            id = "file_note",
            name = "notes.txt",
            path = "/storage/emulated/0/notes.txt",
            sizeBytes = 1024L,
            modifiedTime = 1_700_000_000_000L,
            isDirectory = false,
            extension = "txt",
            category = FileCategory.DOCUMENTS
        )

        composeRule.setContent {
            LinkUpTheme {
                FilesScreen(
                    currentSource = StorageSource.LOCAL,
                    availableSources = listOf(StorageSource.LOCAL),
                    currentPath = "/storage/emulated/0",
                    files = sampleItems,
                    viewMode = ViewMode.GRID,
                    sortBy = FileSortBy.NAME,
                    sortAscending = true,
                    selectedCategory = FileCategory.ALL,
                    selectedFiles = emptySet(),
                    isMultiSelectMode = false,
                    hasClipboard = false,
                    onSourceChange = {},
                    onNavigateTo = { navigatedPath = it },
                    onNavigateUp = {},
                    onToggleViewMode = {},
                    onSortChange = {},
                    onCategoryChange = {},
                    onFileClick = {},
                    onFileLongClick = {},
                    onFileFavoriteToggle = {},
                    onFileMoreClick = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onDeleteSelected = {},
                    onCopySelected = {},
                    onCutSelected = {},
                    onPasteClipboard = {},
                    onCompressSelected = {},
                    onCreateFolder = {},
                    onCreateTextFile = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Path header section, its back arrow, and folder/file count are completely removed
        assertTrue(
            "Expected '/storage/emulated/0' path header to be removed",
            composeRule.onAllNodesWithText("/storage/emulated/0").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected path header back button to be removed",
            composeRule.onAllNodesWithTag("file_list_nav_up").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected folder/file count badge to be removed",
            composeRule.onAllNodesWithText("7 folders, 1 files").fetchSemanticsNodes().isEmpty()
        )

        // "Folder" label and item size labels are completely removed from the compact grid
        assertTrue(
            "Expected 'Folder' badge label to be removed under folder names",
            composeRule.onAllNodesWithText("Folder", ignoreCase = true).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected '0 B' size label to be removed",
            composeRule.onAllNodesWithText("0 B").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected '1.0 KB' size label to be removed from compact grid",
            composeRule.onAllNodesWithText("1.0 KB").fetchSemanticsNodes().isEmpty()
        )

        // Breadcrumb navigation and refresh button remain intact
        composeRule.onNodeWithText("Storage").assertIsDisplayed()
        composeRule.onNodeWithText("storage").assertIsDisplayed()
        composeRule.onNodeWithText("emulated").assertIsDisplayed()
        composeRule.onNodeWithText("0").assertIsDisplayed()
        composeRule.onNodeWithTag("rescan_files_button").assertIsDisplayed()

        // Exactly 6 folders per horizontal row (sorted alphabetically: DCIM, Documents, Download, Movies, Music, Pictures on row 1; Podcasts on row 2)
        val firstRowNames = listOf("DCIM", "Documents", "Download", "Movies", "Music", "Pictures")
        val firstRowTops = firstRowNames.map { name ->
            composeRule.onNodeWithTag("folder_grid_item_$name").fetchSemanticsNode().boundsInRoot.top
        }
        val expectedTop = firstRowTops.first()
        firstRowTops.forEachIndexed { idx, top ->
            assertEquals("Expected ${firstRowNames[idx]} on row 1", expectedTop, top, 2f)
        }
        val seventhTop = composeRule.onNodeWithTag("folder_grid_item_Podcasts").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected 7th folder (Podcasts) to wrap to row 2", seventhTop > expectedTop + 10f)

        // Folder icon renders cleanly and tapping navigates into the folder
        composeRule.onNodeWithTag("folder_grid_icon_DCIM", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("folder_grid_item_DCIM").performClick()
        assertEquals("/storage/emulated/0/DCIM", navigatedPath)
    }
}

