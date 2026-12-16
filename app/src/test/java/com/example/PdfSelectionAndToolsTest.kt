package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.FileCategory
import com.example.data.model.FileItem
import com.example.data.model.StorageSource
import com.example.data.processing.PdfProcessingEngine
import com.example.data.processing.ToolResult
import com.example.ui.components.PdfSelectionPanel
import com.example.ui.screens.premium.tools.PdfProfessionalScreen
import com.example.ui.screens.toolpages.PdfToolsPage
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class PdfSelectionAndToolsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var sourceDir: File
    private lateinit var customOutDir: File
    private lateinit var pdfOne: File
    private lateinit var pdfTwo: File
    private lateinit var pdfItems: List<FileItem>

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        sourceDir = File(context.cacheDir, "pdf_src_${System.nanoTime()}").apply { mkdirs() }
        customOutDir = File(context.cacheDir, "pdf_custom_out_${System.nanoTime()}").apply { mkdirs() }
        pdfOne = createSamplePdf(File(sourceDir, "alpha_doc.pdf"), "Alpha Page 1")
        pdfTwo = createSamplePdf(File(sourceDir, "beta_doc.pdf"), "Beta Page 1")
        pdfItems = listOf(pdfOne, pdfTwo).map { file ->
            FileItem(
                id = "pdf_${file.name}",
                name = file.name,
                path = file.absolutePath,
                sizeBytes = file.length(),
                modifiedTime = file.lastModified(),
                isDirectory = false,
                extension = "pdf",
                category = FileCategory.PDF,
                source = StorageSource.LOCAL,
                mimeType = "application/pdf",
                parentDirectory = sourceDir.absolutePath
            )
        }
    }

    @After
    fun tearDown() {
        sourceDir.deleteRecursively()
        customOutDir.deleteRecursively()
    }

    private fun createSamplePdf(target: File, text: String): File {
        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(50f, 700f)
                cs.showText(text)
                cs.endText()
            }
            doc.save(target)
        }
        return target
    }

    @Test
    fun pdfSelectionPanel_checkboxesSelectAllAndChipRemovalWork() {
        var selected by mutableStateOf<List<FileItem>>(emptyList())

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                PdfSelectionPanel(
                    indexedPdfs = pdfItems,
                    selectedPdfs = selected,
                    onSelectionChanged = { selected = it },
                    initialBrowsePath = sourceDir.absolutePath
                )
            }
        }
        composeRule.waitForIdle()

        // Toggle single checkbox
        composeRule.onNodeWithTag("pdf_checkbox_alpha_doc.pdf").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("alpha_doc.pdf"), selected.map { it.name })
        composeRule.onNodeWithTag("pdf_selected_chip_alpha_doc.pdf").assertIsDisplayed()

        // Select All selects both files
        composeRule.onNodeWithTag("pdf_select_all_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("alpha_doc.pdf", "beta_doc.pdf"), selected.map { it.name }.toSet())

        // Clicking removable chip removes that PDF
        composeRule.onNodeWithTag("pdf_selected_chip_alpha_doc.pdf").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("beta_doc.pdf"), selected.map { it.name })

        // Deselect All clears remaining selection
        composeRule.onNodeWithTag("pdf_select_all_btn").performClick() // now "Select All" since 1/2 selected -> selects all
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pdf_select_all_btn").performClick() // now "Deselect All" -> clears
        composeRule.waitForIdle()
        assertTrue(selected.isEmpty())
    }

    @Test
    fun pdfToolsPage_enforcesSelectionCounts_andMergesRealPdfIntoCustomFolder() {
        val engine = PdfProcessingEngine(context)
        var lastMergedDir: String? = null
        var mergedFile: File? = null

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                PdfToolsPage(
                    allPdfs = pdfItems,
                    onMerge = { _, _ -> ToolResult.Error("Expected custom-dir callback") },
                    onSplit = { _, _, _ -> ToolResult.Error("Unused") },
                    onCompress = { _ -> ToolResult.Error("Unused") },
                    onBack = {},
                    quickFolders = listOf("CustomOut" to customOutDir),
                    onMergeToDir = { list, outName, dirPath ->
                        lastMergedDir = dirPath
                        val targetDir = dirPath?.let(::File) ?: customOutDir
                        val outFile = File(targetDir, if (outName.endsWith(".pdf")) outName else "$outName.pdf")
                        mergedFile = outFile
                        engine.mergePdfs(list.map { File(it.path) }, outFile)
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Choose custom folder via FolderPickerDialog ("CustomOut")
        composeRule.onNodeWithTag("pdf_choose_dest_folder_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("CustomOut").performClick()
        composeRule.onNodeWithText("Confirm").performClick()
        composeRule.waitForIdle()

        // Selecting 1 PDF leaves Merge disabled
        composeRule.onNodeWithTag("pdf_checkbox_alpha_doc.pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Merge Selected PDFs").assertIsNotEnabled()

        // Selecting 2nd PDF enables Merge
        composeRule.onNodeWithTag("pdf_checkbox_beta_doc.pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Merge Selected PDFs").assertIsEnabled()

        // Execute real merge into customOutDir
        composeRule.onNodeWithText("Merge Selected PDFs").performClick()
        val deadline = System.currentTimeMillis() + 5_000L
        while (mergedFile == null || !mergedFile!!.exists() || mergedFile!!.length() == 0L) {
            if (System.currentTimeMillis() >= deadline) break
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }

        assertEquals(customOutDir.absolutePath, lastMergedDir)
        assertTrue(mergedFile != null && mergedFile!!.exists())
        val inspect = runBlocking { engine.inspectPdf(mergedFile!!) }
        assertTrue(inspect is ToolResult.Success && inspect.data.pageCount == 2)
    }

    @Test
    fun pdfProfessionalScreen_displaysSelectionPanelAndDestinationCard() {
        val engine = PdfProcessingEngine(context)

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                PdfProfessionalScreen(
                    allFiles = pdfItems,
                    onInspectPdf = { file -> engine.inspectPdf(File(file.path)) },
                    onMergePdfs = { _, _ -> ToolResult.Error("Unused") },
                    onSplitPdf = { _, _, _ -> ToolResult.Error("Unused") },
                    onCompressPdf = { _, _, _, _ -> ToolResult.Error("Unused") },
                    onRotatePdf = { _, _, _, _ -> ToolResult.Error("Unused") },
                    onWatermarkPdf = { _, _, _ -> ToolResult.Error("Unused") },
                    onBack = {},
                    quickFolders = listOf("CustomOut" to customOutDir),
                    onMergePdfsToDir = { list, name, dir ->
                        val out = File(dir ?: customOutDir.absolutePath, name)
                        engine.mergePdfs(list.map { File(it.path) }, out)
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_professional_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_selection_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_choose_dest_folder_btn").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithTag("pdf_checkbox_alpha_doc.pdf").fetchSemanticsNodes().size)
    }
}
