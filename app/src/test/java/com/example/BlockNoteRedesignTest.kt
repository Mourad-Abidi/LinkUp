package com.example

import android.Manifest
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionStorage
import com.example.data.local.BlocNoteSubfolder
import com.example.data.local.BlockNoteBackupManager
import com.example.data.local.BlockNoteStorageManager
import com.example.data.local.LinkupStorageManager
import com.example.data.local.NoteRepository
import com.example.data.local.TaskRepository
import com.example.data.local.VaultManager
import com.example.data.model.Note
import com.example.data.model.Notebook
import com.example.data.model.TaskPriority
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.premium.blocknote.BlockNoteAiAction
import com.example.ui.screens.premium.blocknote.BlockNoteAiWritingRegistry
import com.example.ui.screens.premium.blocknote.BlockNoteAiWritingService
import com.example.ui.screens.premium.blocknote.BlockNoteAlignment
import com.example.ui.screens.premium.blocknote.BlockNoteAttachment
import com.example.ui.screens.premium.blocknote.BlockNoteAttachmentType
import com.example.ui.screens.premium.blocknote.BlockNoteDataSecurityScreen
import com.example.ui.screens.premium.blocknote.BlockNoteEditorScreen
import com.example.ui.screens.premium.blocknote.BlockNoteHomeScreen
import com.example.ui.screens.premium.blocknote.BlockNoteHyperlink
import com.example.ui.screens.premium.blocknote.BlockNoteMainContainer
import com.example.ui.screens.premium.blocknote.BlockNotePaperStyle
import com.example.ui.screens.premium.blocknote.BlockNoteRichDocument
import com.example.ui.screens.premium.blocknote.BlockNoteRichTextEngine
import com.example.ui.screens.premium.blocknote.ChecklistItem
import com.example.ui.screens.premium.blocknote.DrawPoint
import com.example.ui.screens.premium.blocknote.DrawStroke
import com.example.ui.screens.premium.blocknote.DrawTool
import com.example.ui.screens.premium.blocknote.DrawingDocument
import com.example.ui.screens.premium.blocknote.MindMapDocument
import com.example.ui.screens.premium.blocknote.MindMapNodeShape
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.example.util.BiometricAuthHelper
import com.example.widget.BlockNoteWidgetConfig
import com.example.widget.BlockNoteWidgetDisplayMode
import com.example.widget.BlockNoteWidgetProvider
import com.example.widget.BlockNoteWidgetRemoteViewsFactory
import com.example.widget.BlockNoteWidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BlockNoteRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var noteRepository: NoteRepository
    private lateinit var taskRepository: TaskRepository
    private lateinit var vaultManager: VaultManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AuthManager.seedAuthenticatedSessionForTesting(context)
        vaultManager = VaultManager(context)
        vaultManager.activateOffer("vip_monthly")

        val db = AppDatabase.getDatabase(context)
        noteRepository = NoteRepository(db.noteDao())
        taskRepository = TaskRepository.getInstance(context)

        clearBlocNoteState()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        BlockNoteWidgetUpdater.cancelPendingRefreshForTesting()
        BiometricAuthHelper.testAuthenticateOverride = null
        BlockNoteAiWritingRegistry.activeService = null
        clearBlocNoteState()
        vaultManager.activateOffer("vip_monthly")
        BlockNoteWidgetUpdater.cancelPendingRefreshForTesting()
        AuthSessionStorage(context).clearSession()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clearBlocNoteState() {
        runBlocking {
            noteRepository.getAllNotesDirect().forEach {
                noteRepository.deleteNote(it)
            }
            noteRepository.allNotebooks.first().forEach { nb ->
                noteRepository.deleteNotebookById(nb.id)
            }
            taskRepository.getAllTasksSync().forEach { t ->
                taskRepository.deleteTask(t.id)
            }
        }
        val structure = BlockNoteStorageManager.ensureStructure(context)
        structure.blocNoteRoot.deleteRecursively()
        BlockNoteStorageManager.ensureStructure(context)
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    @Test
    fun premiumToolsPlacement_freeToolsNeverShowsBlockNote_premiumLocksOnExpiryAndPreservesNotes() {
        // Seed an existing note BEFORE expiry to prove data is never deleted on expiry
        val savedId = runBlocking {
            noteRepository.insertNote(
                Note(title = "Important Contract Draft", content = "Do not lose on expiry", notebookName = "Work")
            )
        }
        assertTrue(savedId > 0L)

        // 1. Verify ToolsScreen placement: Free tab does NOT contain block_note; Premium tab DOES
        var clickedPaywall = 0
        var clickedTool: String? = null
        vaultManager.setSubscriptionStatus("EXPIRED")

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                ToolsScreen(
                    onToolClick = { clickedTool = it },
                    onOpenPremiumPaywall = { clickedPaywall++ },
                    vaultManager = vaultManager
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("tool_card_block_note").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("tool_tab_premium").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("premium_tool_card_block_note").assertIsDisplayed()
        composeRule.onNodeWithTag("premium_tool_card_block_note").performClick()
        composeRule.waitForIdle()

        assertEquals(null, clickedTool)
        assertEquals(1, clickedPaywall)

        // All existing notes remain intact after expiration
        val stillPresent = runBlocking { noteRepository.getAllNotesDirect() }
        assertEquals(1, stillPresent.size)
        assertEquals("Important Contract Draft", stillPresent.first().title)
    }

    @Test
    fun premiumGate_blocksExpiredUserAndRestoresFullAccessOnRenewalWithoutDeletingData() {
        val id = runBlocking {
            val inserted = noteRepository.insertNote(
                Note(title = "Preserved Journal", content = "Safe content across expiry", isPinned = true)
            )
            BlockNoteStorageManager.saveRichNoteDocument(
                context,
                inserted,
                BlockNoteRichDocument(noteId = inserted, bodyText = "Safe content across expiry", paperStyle = BlockNotePaperStyle.WARM_CREAM)
            )
            inserted
        }

        vaultManager.setSubscriptionStatus("EXPIRED")
        var upgradeTapped = 0
        var isPremiumState by mutableStateOf(vaultManager.isPremiumActive())

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                BlockNoteMainContainer(
                    noteRepository = noteRepository,
                    isPremiumActive = isPremiumState,
                    onOpenPremiumPaywall = { upgradeTapped++ },
                    onBackToTools = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("block_note_premium_locked_card").assertIsDisplayed()
        waitUntil {
            composeRule.onAllNodesWithText("1 existing note", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("block_note_preserved_count").assertTextContains("1 existing note", substring = true)
        composeRule.onNodeWithTag("block_note_upgrade_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, upgradeTapped)

        // Simulate renewal
        vaultManager.activateOffer("vip_monthly")
        isPremiumState = vaultManager.isPremiumActive()
        waitUntil {
            composeRule.onAllNodesWithTag("block_note_home_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("block_note_card_$id").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Preserved Journal").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun tasksIsolation_blocNoteHomeHasNoTodoOrTasksTab_andTasksToolRemainsUntouched() {
        runBlocking {
            taskRepository.createTask(
                title = "Independent Task Item",
                dueAtMillis = System.currentTimeMillis() + 3600_000L,
                priority = TaskPriority.HIGH
            )
            noteRepository.insertNote(Note(title = "Pure Note", content = "Note body", category = "NOTES"))
        }

        val notebooks = runBlocking { noteRepository.allNotebooks.first() }
        val notes = runBlocking { noteRepository.getAllNotesDirect() }

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.LIGHT) {
                BlockNoteHomeScreen(
                    allNotes = notes,
                    notebooks = notebooks,
                    noteRepository = noteRepository,
                    onBackToTools = {},
                    onOpenNote = {},
                    onCreateChecklistNote = {},
                    onOpenDrawing = {},
                    onOpenMindMap = {},
                    onOpenNotebooks = {},
                    onOpenDataSecurity = {},
                    onOpenSettings = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Must NOT display TODO / Tasks / Reminders filter pills inside Bloc Note
        assertEquals(0, composeRule.onAllNodesWithText("TODO").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Tasks").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Reminders").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("block_note_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("block_note_filter_pinned").assertIsDisplayed()
        composeRule.onNodeWithTag("block_note_filter_favorites").assertIsDisplayed()

        // Separate TaskRepository still intact
        val tasks = runBlocking { taskRepository.getAllTasksSync() }
        assertEquals(1, tasks.size)
        assertEquals("Independent Task Item", tasks.first().title)
    }

    @Test
    fun storageAndMigration_createsExactLinkupBlocNoteHierarchy_andMigratesLegacyRoomNotes() {
        val structure = BlockNoteStorageManager.ensureStructure(context)
        val linkupRoot = LinkupStorageManager.getLinkupRootDirectory(context)

        assertEquals(File(linkupRoot, "Bloc Note").absolutePath, structure.blocNoteRoot.absolutePath)
        assertEquals("Notes", structure.notesDir.name)
        assertEquals("Images", structure.imagesDir.name)
        assertEquals("Drawings", structure.drawingsDir.name)
        assertEquals("Mind Maps", structure.mindMapsDir.name)
        assertEquals("Backups", structure.backupsDir.name)
        assertEquals("Exports", structure.exportsDir.name)
        assertTrue(structure.notesDir.isDirectory)
        assertTrue(structure.imagesDir.isDirectory)
        assertTrue(structure.drawingsDir.isDirectory)
        assertTrue(structure.mindMapsDir.isDirectory)
        assertTrue(structure.backupsDir.isDirectory)
        assertTrue(structure.exportsDir.isDirectory)

        val legacyNoteId = runBlocking {
            val id = noteRepository.insertNote(
                Note(
                    title = "Legacy Room Entry",
                    content = "Legacy body line",
                    category = "TODO",
                    checklistJson = """[{"id":"c1","text":"Legacy Step","isDone":true}]"""
                )
            )
            BlockNoteStorageManager.migrateExistingRoomNotes(context, noteRepository)
            id
        }

        val migratedEntity = runBlocking { noteRepository.getNoteByIdDirect(legacyNoteId) }!!
        assertEquals("NOTES", migratedEntity.category)

        val jsonFile = BlockNoteStorageManager.noteJsonFile(context, legacyNoteId)
        assertTrue(jsonFile.exists())
        val loadedRich = BlockNoteStorageManager.loadRichNoteDocument(context, migratedEntity)
        assertEquals("Legacy body line", loadedRich.bodyText)
        assertEquals(1, loadedRich.checklist.size)
        assertEquals("Legacy Step", loadedRich.checklist.first().text)
        assertTrue(loadedRich.checklist.first().isDone)
    }

    @Test
    fun richTextEngineAndEditor_supportsSpansListsWordCountChecklistAppearanceAndConditionalAi() {
        // 1. Engine formatting tests
        var doc = BlockNoteRichDocument(bodyText = "Hello LinkUp Pro")
        doc = BlockNoteRichTextEngine.toggleBold(doc, TextRange(0, 5))
        doc = BlockNoteRichTextEngine.applyTextColor(doc, TextRange(6, 12), 0xFF0284C7L)
        doc = BlockNoteRichTextEngine.applyHeading(doc, TextRange(6, 12), 1)
        assertTrue(doc.spans.any { it.bold && it.start == 0 && it.end == 5 })
        assertTrue(doc.spans.any { it.textColorHex == 0xFF0284C7L && it.headingLevel == 1 })

        val (_, bulletedField) = BlockNoteRichTextEngine.insertListPrefixAtLine(
            textField = TextFieldValue("Alpha", TextRange(5)),
            doc = BlockNoteRichDocument(bodyText = "Alpha"),
            numbered = false
        )
        assertEquals("• Alpha", bulletedField.text)

        val (_, numberedField) = BlockNoteRichTextEngine.insertListPrefixAtLine(
            textField = TextFieldValue("First", TextRange(5)),
            doc = BlockNoteRichDocument(bodyText = "First"),
            numbered = true
        )
        assertEquals("1. First", numberedField.text)

        // 2. Editor UI with NO AI service (AI button must be hidden)
        BlockNoteAiWritingRegistry.activeService = null
        val seedId = runBlocking {
            val id = noteRepository.insertNote(Note(title = "", content = ""))
            BlockNoteStorageManager.saveRichNoteDocument(
                context,
                id,
                BlockNoteRichDocument(
                    noteId = id,
                    bodyText = "Initial rich note body",
                    alignment = BlockNoteAlignment.CENTER,
                    paperStyle = BlockNotePaperStyle.WARM_CREAM,
                    checklist = listOf(ChecklistItem(text = "Review design", isDone = false)),
                    links = listOf(BlockNoteHyperlink(label = "LinkUp Site", url = "https://example.com"))
                )
            )
            id
        }
        val initialEntity = runBlocking { noteRepository.getNoteByIdDirect(seedId)!! }
        var recomposeEpoch by mutableIntStateOf(0)

        composeRule.setContent {
            val tick = recomposeEpoch
            LinkUpTheme(themeMode = AppThemeMode.LIGHT) {
                androidx.compose.runtime.key(tick) {
                    BlockNoteEditorScreen(
                        initialNote = initialEntity,
                        notebooks = emptyList(),
                        noteRepository = noteRepository,
                        onBack = {},
                        onLaunchDrawingForNote = { _, _ -> },
                        onLaunchMindMapForNote = { _, _ -> },
                        onShowMessage = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // No fake AI button when real AI service is not available
        assertEquals(0, composeRule.onAllNodesWithTag("block_note_ai_btn").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("block_note_title_input").performTextInput("Weekly Planning")
        composeRule.onNodeWithTag("inline_checklist_input").performTextInput("Publish APK")
        composeRule.onNodeWithTag("inline_checklist_add_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("block_note_word_char_count").assertTextContains("words", substring = true)
        composeRule.onNodeWithText("Publish APK").assertIsDisplayed()
        composeRule.onNodeWithText("LinkUp Site").assertIsDisplayed()

        // Save via back button
        composeRule.onNodeWithTag("editor_back_btn").performClick()
        waitUntil {
            runBlocking { noteRepository.getNoteByIdDirect(seedId)?.title == "Weekly Planning" }
        }
        val reloaded = BlockNoteStorageManager.loadRichNoteDocument(
            context,
            runBlocking { noteRepository.getNoteByIdDirect(seedId)!! }
        )
        assertEquals(BlockNotePaperStyle.WARM_CREAM, reloaded.paperStyle)
        assertEquals(BlockNoteAlignment.CENTER, reloaded.alignment)
        assertEquals(2, reloaded.checklist.size)

        // 3. When real AI service IS available, AI button becomes visible cleanly
        BlockNoteAiWritingRegistry.activeService = object : BlockNoteAiWritingService {
            override fun isAvailable(): Boolean = true
            override suspend fun performAction(
                action: BlockNoteAiAction,
                inputText: String,
                promptHint: String
            ): Result<String> = Result.success("Summarized output")
        }
        recomposeEpoch++
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("block_note_ai_btn").assertIsDisplayed()
    }

    @Test
    fun drawingCanvasAndMindMap_saveEditAndReloadInsideLinkupBlocNoteDirectories() {
        val drawing = DrawingDocument(
            title = "UI Sketch",
            backgroundColorHex = 0xFFFFFFFFL,
            strokes = listOf(
                DrawStroke(
                    points = listOf(DrawPoint(10f, 10f), DrawPoint(120f, 95f), DrawPoint(220f, 180f)),
                    colorHex = 0xFF0284C7L,
                    strokeWidth = 8f,
                    tool = DrawTool.PEN
                ),
                DrawStroke(
                    points = listOf(DrawPoint(40f, 50f), DrawPoint(160f, 50f)),
                    colorHex = 0xFFFACC15L,
                    strokeWidth = 18f,
                    tool = DrawTool.HIGHLIGHTER
                )
            )
        )
        val savedDrawing = runBlocking {
            BlockNoteStorageManager.saveDrawingDocument(context, drawing).getOrThrow()
        }
        assertTrue(File(savedDrawing.pngPath).exists())
        assertTrue(File(savedDrawing.jsonPath).exists())
        assertEquals(BlocNoteSubfolder.DRAWINGS.folderName, File(savedDrawing.pngPath).parentFile?.name)
        val listedDrawings = BlockNoteStorageManager.listDrawings(context)
        assertTrue(listedDrawings.any { it.title == "UI Sketch" && it.strokes.size == 2 })

        // Mind map creation, branching, node move/style update, branch delete (root protected), save & reload
        var map = MindMapDocument(title = "Product Roadmap")
            .addChildNode("root", "Design", colorHex = 0xFF0284C7L, shape = MindMapNodeShape.PILL)
            .addChildNode("root", "Engineering", colorHex = 0xFF7C3AEDL, shape = MindMapNodeShape.BOX)
        val designNode = map.nodes.first { it.text == "Design" }
        map = map.addChildNode(designNode.id, "Wireframes")
            .moveNode(designNode.id, 40f, -25f)
            .updateNode(designNode.id, text = "UX & Visuals")

        assertEquals(4, map.nodes.size)
        // Deleting Design branch removes Design + Wireframes cleanly
        val afterBranchDelete = map.deleteNodeAndDescendants(designNode.id)
        assertEquals(2, afterBranchDelete.nodes.size)
        // Deleting root is safely ignored
        assertEquals(2, afterBranchDelete.deleteNodeAndDescendants("root").nodes.size)

        val savedMap = runBlocking {
            BlockNoteStorageManager.saveMindMapDocument(context, map).getOrThrow()
        }
        assertTrue(File(savedMap.filePath).exists())
        assertEquals(BlocNoteSubfolder.MIND_MAPS.folderName, File(savedMap.filePath).parentFile?.name)

        val reloadedMap = BlockNoteStorageManager.loadMindMap(savedMap.filePath)
        assertNotNull(reloadedMap)
        assertEquals(4, reloadedMap!!.nodes.size)
        assertTrue(reloadedMap.nodes.any { it.text == "UX & Visuals" })
    }

    @Test
    fun folderOrganizationBackupValidationRestoreAndExportPdfTxt_preserveAllData() {
        runBlocking {
            noteRepository.insertNotebook(Notebook(name = "Projects", color = 0xFF0284C7L))
        }
        val notebooksBefore = runBlocking { noteRepository.allNotebooks.first() }
        val projectsNb = notebooksBefore.first { it.name == "Projects" }

        val n1Id = runBlocking {
            val id = noteRepository.insertNote(
                Note(
                    title = "Architecture Spec",
                    content = "Modular Compose screens & Room",
                    notebookName = "Projects",
                    isPinned = true,
                    isFavorite = true
                )
            )
            BlockNoteStorageManager.saveRichNoteDocument(
                context,
                id,
                BlockNoteRichDocument(
                    noteId = id,
                    bodyText = "Modular Compose screens & Room",
                    paperStyle = BlockNotePaperStyle.LINED,
                    checklist = listOf(ChecklistItem(text = "Unit tests", isDone = true))
                )
            )
            id
        }

        // Rename folder updates existing note's folder cleanly
        runBlocking {
            noteRepository.updateNotebook(projectsNb.copy(name = "Engineering"), previousName = "Projects")
        }
        assertEquals("Engineering", runBlocking { noteRepository.getNoteByIdDirect(n1Id) }!!.notebookName)

        // Export PDF & TXT inside Linkup/Bloc Note/Exports/
        val note1 = runBlocking { noteRepository.getNoteByIdDirect(n1Id) }!!
        val doc1 = BlockNoteStorageManager.loadRichNoteDocument(context, note1)
        val pdfFile = runBlocking { BlockNoteStorageManager.exportNoteToPdf(context, note1, doc1).getOrThrow() }
        val txtFile = runBlocking { BlockNoteStorageManager.exportNoteToTxt(context, note1, doc1).getOrThrow() }
        assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
        assertTrue(pdfFile.readBytes().take(5).toByteArray().decodeToString().startsWith("%PDF-"))
        assertTrue(txtFile.exists() && txtFile.readText().contains("Architecture Spec"))
        assertEquals(BlocNoteSubfolder.EXPORTS.folderName, pdfFile.parentFile?.name)

        // Offline ZIP Backup creation & integrity validation
        val backupZip = runBlocking {
            BlockNoteBackupManager.backupAllNotes(context, noteRepository).getOrThrow()
        }
        assertTrue(backupZip.exists())
        assertEquals(BlocNoteSubfolder.BACKUPS.folderName, backupZip.parentFile?.name)
        val validation = runBlocking { BlockNoteBackupManager.validateBackup(backupZip) }
        assertTrue(validation.isValid)
        assertEquals(1, validation.noteCount)

        // Corrupt ZIP fails validation safely
        val corruptZip = File(BlockNoteStorageManager.getSubfolder(context, BlocNoteSubfolder.BACKUPS), "corrupt.zip")
        corruptZip.writeText("not-a-valid-zip-archive")
        assertFalse(runBlocking { BlockNoteBackupManager.validateBackup(corruptZip) }.isValid)
        corruptZip.delete()

        // Delete folder moves notes safely to "General", never deleting notes
        val engNb = runBlocking { noteRepository.allNotebooks.first() }.first { it.name == "Engineering" }
        runBlocking { noteRepository.deleteNotebook(engNb, moveNotesTo = "General") }
        assertEquals("General", runBlocking { noteRepository.getNoteByIdDirect(n1Id) }!!.notebookName)

        // Wipe DB and restore from backup ZIP
        runBlocking {
            noteRepository.getAllNotesDirect().forEach { noteRepository.deleteNote(it) }
            BlockNoteStorageManager.deleteRichNoteFiles(context, n1Id)
        }
        assertTrue(runBlocking { noteRepository.getAllNotesDirect() }.isEmpty())

        val outcome = runBlocking {
            BlockNoteBackupManager.restoreBackup(context, backupZip, noteRepository, overwriteExisting = true).getOrThrow()
        }
        assertEquals(1, outcome.restoredNotesCount)
        val restoredNotes = runBlocking { noteRepository.getAllNotesDirect() }
        assertEquals(1, restoredNotes.size)
        val restored = restoredNotes.first()
        assertEquals("Architecture Spec", restored.title)
        assertEquals("Engineering", restored.notebookName)
        assertTrue(restored.isPinned)
        val restoredDoc = BlockNoteStorageManager.loadRichNoteDocument(context, restored)
        assertEquals(BlockNotePaperStyle.LINED, restoredDoc.paperStyle)
        assertEquals("Unit tests", restoredDoc.checklist.first().text)

        // Security UI shows backups & overwrite confirmation dialog
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.LIGHT) {
                BlockNoteDataSecurityScreen(
                    noteRepository = noteRepository,
                    onOpenNote = {},
                    onBack = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.onNodeWithTag("security_tab_backups").performClick()
        waitUntil {
            composeRule.onAllNodesWithTag("backup_restore_${backupZip.name}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("backup_restore_${backupZip.name}").performClick()
        waitUntil {
            composeRule.onAllNodesWithTag("backup_restore_confirm_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("backup_restore_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_overwrite_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_keep_existing_btn").assertIsDisplayed()
    }

    @Test
    fun individualNoteLock_unlockingOneNoteNeverUnlocksAnotherLockedNote() {
        val noteAId = runBlocking {
            noteRepository.insertNote(Note(title = "Secret Alpha", content = "Alpha body", isLocked = true))
        }
        val noteBId = runBlocking {
            noteRepository.insertNote(Note(title = "Secret Beta", content = "Beta body", isLocked = true))
        }
        val noteA = runBlocking { noteRepository.getNoteByIdDirect(noteAId)!! }
        val noteB = runBlocking { noteRepository.getNoteByIdDirect(noteBId)!! }

        BiometricAuthHelper.testAuthenticateOverride = { _, _, onSuccess, _, _ ->
            onSuccess()
        }

        var currentNote by mutableStateOf(noteA)

        // Open Note A -> shows lock gate -> unlock Note A
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.LIGHT) {
                BlockNoteEditorScreen(
                    initialNote = currentNote,
                    notebooks = emptyList(),
                    noteRepository = noteRepository,
                    onBack = {},
                    onLaunchDrawingForNote = { _, _ -> },
                    onLaunchMindMapForNote = { _, _ -> },
                    onShowMessage = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("block_note_lock_gate").assertIsDisplayed()
        composeRule.onNodeWithTag("block_note_unlock_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("block_note_editor_screen").assertIsDisplayed()

        // Switch to Note B -> MUST STILL show lock gate independently!
        currentNote = noteB
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("block_note_lock_gate").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("block_note_editor_screen").fetchSemanticsNodes().size)
    }

    @Test
    fun homeWidget_displaysNotesMasksLockedContentAndLocksOnSubscriptionExpiry() {
        val manager = AppWidgetManager.getInstance(context)
        Shadows.shadowOf(manager).createWidgets(
            BlockNoteWidgetProvider::class.java,
            R.layout.widget_linkup_blocknote,
            1
        )
        val widgetId = manager.getAppWidgetIds(ComponentName(context, BlockNoteWidgetProvider::class.java)).first()

        val now = System.currentTimeMillis()
        runBlocking {
            noteRepository.insertNote(Note(title = "Pinned Brief", content = "Public brief body", isPinned = true, timestamp = now))
            noteRepository.insertNote(Note(title = "Private Keys", content = "Ultra secret tokens", isLocked = true, timestamp = now - 1000))
        }
        val notes = runBlocking { noteRepository.getAllNotesDirect() }

        // 1. Active Premium widget view
        val activeRv = BlockNoteWidgetUpdater.buildRemoteViews(
            context = context,
            notes = notes,
            options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 240)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            },
            config = BlockNoteWidgetConfig(displayMode = BlockNoteWidgetDisplayMode.RECENT),
            isPremiumActive = true,
            appWidgetId = widgetId
        )
        val activeView = activeRv.apply(context, null)
        assertEquals(View.GONE, activeView.findViewById<View>(R.id.blocknote_widget_locked_banner).visibility)
        assertEquals(View.VISIBLE, activeView.findViewById<View>(R.id.blocknote_widget_listview).visibility)

        // Verify RemoteViewsFactory item rendering & locked note preview masking
        val factory = BlockNoteWidgetRemoteViewsFactory(
            context,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        )
        factory.onCreate()
        assertEquals(2, factory.count)
        val row0 = factory.getViewAt(0)!!.apply(context, null)
        assertEquals("Pinned Brief", row0.findViewById<TextView>(R.id.blocknote_widget_item_title).text.toString())
        val row1 = factory.getViewAt(1)!!.apply(context, null)
        assertEquals("Private Keys", row1.findViewById<TextView>(R.id.blocknote_widget_item_title).text.toString())
        assertEquals(
            context.getString(R.string.blocknote_widget_locked_preview),
            row1.findViewById<TextView>(R.id.blocknote_widget_item_preview).text.toString()
        )
        assertFalse(row1.findViewById<TextView>(R.id.blocknote_widget_item_preview).text.toString().contains("Ultra secret"))

        // 2. Expired Premium widget view shows locked banner while keeping notes in DB
        vaultManager.setSubscriptionStatus("EXPIRED")
        val expiredRv = BlockNoteWidgetUpdater.buildRemoteViews(
            context = context,
            notes = notes,
            options = Bundle(),
            config = BlockNoteWidgetConfig(displayMode = BlockNoteWidgetDisplayMode.RECENT),
            isPremiumActive = false,
            appWidgetId = widgetId
        )
        val expiredView = expiredRv.apply(context, null)
        assertEquals(View.VISIBLE, expiredView.findViewById<View>(R.id.blocknote_widget_locked_banner).visibility)
        assertEquals(2, runBlocking { noteRepository.getAllNotesDirect() }.size)
    }
}
