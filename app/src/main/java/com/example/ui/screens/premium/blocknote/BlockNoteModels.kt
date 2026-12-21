package com.example.ui.screens.premium.blocknote

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class BlockNoteScreen {
    HOME,
    ALL_NOTES,
    NOTE_EDITOR,
    DRAWING,
    MIND_MAP,
    NOTEBOOKS,
    DATA_SECURITY,
    SETTINGS
}

data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isDone: Boolean = false
)

enum class BlockNoteAlignment(val label: String) {
    START("Left"),
    CENTER("Center"),
    END("Right")
}

enum class BlockNotePaperStyle(
    val displayName: String,
    val defaultLightBgHex: Long,
    val defaultDarkBgHex: Long,
    val isPatterned: Boolean = false
) {
    SOLID("Classic", 0xFFFFFFFF, 0xFF0B172B),
    LINED("Lined", 0xFFFFFDF7, 0xFF0E1D33, isPatterned = true),
    GRID("Grid", 0xFFF8FAFC, 0xFF0D1B2E, isPatterned = true),
    DOTTED("Dotted", 0xFFFAFAFF, 0xFF0F1E36, isPatterned = true),
    WARM_CREAM("Warm Cream", 0xFFFEF6E4, 0xFF231D14),
    MINT_PAPER("Mint Tint", 0xFFECFDF5, 0xFF0D251E),
    SKY_PAPER("Sky Tint", 0xFFEFF6FF, 0xFF0D1F38),
    LAVENDER_PAPER("Lavender", 0xFFF5F3FF, 0xFF1D1633)
}

enum class BlockNoteAttachmentType {
    IMAGE,
    DRAWING,
    MIND_MAP
}

data class BlockNoteAttachment(
    val id: String = UUID.randomUUID().toString(),
    val type: BlockNoteAttachmentType,
    val filePath: String,
    val metaPath: String = "",
    val caption: String = ""
)

data class BlockNoteHyperlink(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val url: String
)

data class BlockNoteRichSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val headingLevel: Int = 0, // 0 = body, 1 = H1, 2 = H2, 3 = H3
    val fontSizeScale: Float = 1.0f,
    val textColorHex: Long = 0L, // 0 = default theme text color
    val highlightColorHex: Long = 0L, // 0 = none
    val linkUrl: String? = null
) {
    val isEmptyFormatting: Boolean
        get() = !bold && !italic && !underline && !strikethrough &&
            headingLevel == 0 && fontSizeScale == 1.0f &&
            textColorHex == 0L && highlightColorHex == 0L && linkUrl.isNullOrBlank()
}

data class BlockNoteRichDocument(
    val noteId: Long = 0L,
    val bodyText: String = "",
    val spans: List<BlockNoteRichSpan> = emptyList(),
    val alignment: BlockNoteAlignment = BlockNoteAlignment.START,
    val paperStyle: BlockNotePaperStyle = BlockNotePaperStyle.SOLID,
    val customBgColorHex: Long = 0L, // 0 = derive from paperStyle
    val bgImagePath: String = "",
    val defaultTextColorHex: Long = 0L,
    val baseFontSizeSp: Float = 15f,
    val checklist: List<ChecklistItem> = emptyList(),
    val attachments: List<BlockNoteAttachment> = emptyList(),
    val links: List<BlockNoteHyperlink> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun wordCount(): Int {
        val textWords = bodyText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val checkWords = checklist.sumOf { item ->
            item.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        }
        return textWords + checkWords
    }

    fun charCount(): Int {
        return bodyText.length + checklist.sumOf { it.text.length }
    }

    fun toAnnotatedString(
        defaultTextColor: Color,
        linkColor: Color = Color(0xFF0284C7)
    ): AnnotatedString {
        val len = bodyText.length
        return buildAnnotatedString {
            append(bodyText)
            for (span in spans) {
                val s = span.start.coerceIn(0, len)
                val e = span.end.coerceIn(0, len)
                if (s >= e) continue
                val decorations = mutableListOf<TextDecoration>()
                if (span.underline || !span.linkUrl.isNullOrBlank()) {
                    decorations.add(TextDecoration.Underline)
                }
                if (span.strikethrough) {
                    decorations.add(TextDecoration.LineThrough)
                }
                val headingScale = when (span.headingLevel) {
                    1 -> 1.48f
                    2 -> 1.28f
                    3 -> 1.14f
                    else -> 1.0f
                }
                val effectiveSize = (baseFontSizeSp * span.fontSizeScale * headingScale)
                    .coerceIn(11f, 34f)
                val fgColor = when {
                    span.textColorHex != 0L -> Color(span.textColorHex)
                    !span.linkUrl.isNullOrBlank() -> linkColor
                    else -> defaultTextColor
                }
                val bgColor = if (span.highlightColorHex != 0L) Color(span.highlightColorHex) else Color.Unspecified
                addStyle(
                    style = SpanStyle(
                        color = fgColor,
                        background = bgColor,
                        fontSize = effectiveSize.sp,
                        fontWeight = if (span.bold || span.headingLevel in 1..2) FontWeight.Bold
                        else if (span.headingLevel == 3) FontWeight.SemiBold
                        else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        textDecoration = if (decorations.isNotEmpty()) TextDecoration.combine(decorations) else null
                    ),
                    start = s,
                    end = e
                )
            }
        }
    }

    fun toPlainExportText(title: String): String {
        val sb = StringBuilder()
        if (title.isNotBlank()) {
            sb.appendLine(title.trim())
            sb.appendLine("=".repeat(title.trim().length.coerceIn(3, 40)))
            sb.appendLine()
        }
        if (bodyText.isNotBlank()) {
            sb.appendLine(bodyText.trimEnd())
            sb.appendLine()
        }
        if (checklist.isNotEmpty()) {
            sb.appendLine("Checklist:")
            checklist.forEach { item ->
                sb.appendLine("${if (item.isDone) "[x]" else "[ ]"} ${item.text}")
            }
            sb.appendLine()
        }
        if (links.isNotEmpty()) {
            sb.appendLine("Links:")
            links.forEach { link ->
                sb.appendLine("- ${link.label.ifBlank { link.url }}: ${link.url}")
            }
            sb.appendLine()
        }
        if (attachments.isNotEmpty()) {
            sb.appendLine("Attachments:")
            attachments.forEach { att ->
                sb.appendLine("- [${att.type.name}] ${att.caption.ifBlank { att.filePath }}")
            }
        }
        return sb.toString().trim()
    }

    fun toSpannedForPdf(defaultColorInt: Int): CharSequence {
        val builder = SpannableStringBuilder(bodyText)
        val len = builder.length
        for (span in spans) {
            val s = span.start.coerceIn(0, len)
            val e = span.end.coerceIn(0, len)
            if (s >= e) continue
            if (span.bold || span.headingLevel in 1..3) {
                builder.setSpan(StyleSpan(android.graphics.Typeface.BOLD), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.italic) {
                builder.setSpan(StyleSpan(android.graphics.Typeface.ITALIC), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.underline || !span.linkUrl.isNullOrBlank()) {
                builder.setSpan(UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.strikethrough) {
                builder.setSpan(StrikethroughSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val scale = span.fontSizeScale * when (span.headingLevel) {
                1 -> 1.45f
                2 -> 1.25f
                3 -> 1.12f
                else -> 1.0f
            }
            if (scale != 1.0f) {
                builder.setSpan(RelativeSizeSpan(scale), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.textColorHex != 0L) {
                builder.setSpan(ForegroundColorSpan(span.textColorHex.toInt()), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (!span.linkUrl.isNullOrBlank()) {
                builder.setSpan(ForegroundColorSpan(0xFF0284C7.toInt()), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                builder.setSpan(ForegroundColorSpan(defaultColorInt), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.highlightColorHex != 0L) {
                builder.setSpan(BackgroundColorSpan(span.highlightColorHex.toInt()), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return builder
    }

    fun toJson(): JSONObject {
        val root = JSONObject()
        root.put("noteId", noteId)
        root.put("bodyText", bodyText)
        root.put("alignment", alignment.name)
        root.put("paperStyle", paperStyle.name)
        root.put("customBgColorHex", customBgColorHex)
        root.put("bgImagePath", bgImagePath)
        root.put("defaultTextColorHex", defaultTextColorHex)
        root.put("baseFontSizeSp", baseFontSizeSp.toDouble())
        root.put("updatedAt", updatedAt)

        val spansArr = JSONArray()
        spans.forEach { sp ->
            if (!sp.isEmptyFormatting && sp.end > sp.start) {
                spansArr.put(
                    JSONObject().apply {
                        put("start", sp.start)
                        put("end", sp.end)
                        put("bold", sp.bold)
                        put("italic", sp.italic)
                        put("underline", sp.underline)
                        put("strikethrough", sp.strikethrough)
                        put("headingLevel", sp.headingLevel)
                        put("fontSizeScale", sp.fontSizeScale.toDouble())
                        put("textColorHex", sp.textColorHex)
                        put("highlightColorHex", sp.highlightColorHex)
                        if (!sp.linkUrl.isNullOrBlank()) put("linkUrl", sp.linkUrl)
                    }
                )
            }
        }
        root.put("spans", spansArr)

        val checkArr = JSONArray()
        checklist.forEach { c ->
            checkArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("text", c.text)
                    put("isDone", c.isDone)
                }
            )
        }
        root.put("checklist", checkArr)

        val attArr = JSONArray()
        attachments.forEach { a ->
            attArr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("type", a.type.name)
                    put("filePath", a.filePath)
                    put("metaPath", a.metaPath)
                    put("caption", a.caption)
                }
            )
        }
        root.put("attachments", attArr)

        val linkArr = JSONArray()
        links.forEach { l ->
            linkArr.put(
                JSONObject().apply {
                    put("id", l.id)
                    put("label", l.label)
                    put("url", l.url)
                }
            )
        }
        root.put("links", linkArr)
        return root
    }

    companion object {
        fun fromJson(jsonString: String): BlockNoteRichDocument? {
            if (jsonString.isBlank()) return null
            return runCatching {
                val root = JSONObject(jsonString)
                val spans = mutableListOf<BlockNoteRichSpan>()
                val spansArr = root.optJSONArray("spans")
                if (spansArr != null) {
                    for (i in 0 until spansArr.length()) {
                        val o = spansArr.getJSONObject(i)
                        spans.add(
                            BlockNoteRichSpan(
                                start = o.optInt("start", 0),
                                end = o.optInt("end", 0),
                                bold = o.optBoolean("bold", false),
                                italic = o.optBoolean("italic", false),
                                underline = o.optBoolean("underline", false),
                                strikethrough = o.optBoolean("strikethrough", false),
                                headingLevel = o.optInt("headingLevel", 0),
                                fontSizeScale = o.optDouble("fontSizeScale", 1.0).toFloat(),
                                textColorHex = o.optLong("textColorHex", 0L),
                                highlightColorHex = o.optLong("highlightColorHex", 0L),
                                linkUrl = o.optString("linkUrl", "").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
                val checklist = mutableListOf<ChecklistItem>()
                val checkArr = root.optJSONArray("checklist")
                if (checkArr != null) {
                    for (i in 0 until checkArr.length()) {
                        val o = checkArr.getJSONObject(i)
                        checklist.add(
                            ChecklistItem(
                                id = o.optString("id", UUID.randomUUID().toString()),
                                text = o.optString("text", ""),
                                isDone = o.optBoolean("isDone", false)
                            )
                        )
                    }
                }
                val attachments = mutableListOf<BlockNoteAttachment>()
                val attArr = root.optJSONArray("attachments")
                if (attArr != null) {
                    for (i in 0 until attArr.length()) {
                        val o = attArr.getJSONObject(i)
                        val type = runCatching {
                            BlockNoteAttachmentType.valueOf(o.optString("type", "IMAGE"))
                        }.getOrDefault(BlockNoteAttachmentType.IMAGE)
                        attachments.add(
                            BlockNoteAttachment(
                                id = o.optString("id", UUID.randomUUID().toString()),
                                type = type,
                                filePath = o.optString("filePath", ""),
                                metaPath = o.optString("metaPath", ""),
                                caption = o.optString("caption", "")
                            )
                        )
                    }
                }
                val links = mutableListOf<BlockNoteHyperlink>()
                val linkArr = root.optJSONArray("links")
                if (linkArr != null) {
                    for (i in 0 until linkArr.length()) {
                        val o = linkArr.getJSONObject(i)
                        links.add(
                            BlockNoteHyperlink(
                                id = o.optString("id", UUID.randomUUID().toString()),
                                label = o.optString("label", ""),
                                url = o.optString("url", "")
                            )
                        )
                    }
                }
                BlockNoteRichDocument(
                    noteId = root.optLong("noteId", 0L),
                    bodyText = root.optString("bodyText", ""),
                    spans = spans,
                    alignment = runCatching {
                        BlockNoteAlignment.valueOf(root.optString("alignment", "START"))
                    }.getOrDefault(BlockNoteAlignment.START),
                    paperStyle = runCatching {
                        BlockNotePaperStyle.valueOf(root.optString("paperStyle", "SOLID"))
                    }.getOrDefault(BlockNotePaperStyle.SOLID),
                    customBgColorHex = root.optLong("customBgColorHex", 0L),
                    bgImagePath = root.optString("bgImagePath", ""),
                    defaultTextColorHex = root.optLong("defaultTextColorHex", 0L),
                    baseFontSizeSp = root.optDouble("baseFontSizeSp", 15.0).toFloat(),
                    checklist = checklist,
                    attachments = attachments,
                    links = links,
                    updatedAt = root.optLong("updatedAt", System.currentTimeMillis())
                )
            }.getOrNull()
        }
    }
}

enum class DrawTool {
    PEN,
    PENCIL,
    HIGHLIGHTER,
    ERASER
}

data class DrawPoint(val x: Float, val y: Float)

data class DrawStroke(
    val points: List<DrawPoint>,
    val colorHex: Long,
    val strokeWidth: Float,
    val tool: DrawTool,
    val alpha: Float = 1f
)

data class DrawingDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Sketch",
    val backgroundColorHex: Long = 0xFFFFFFFF,
    val strokes: List<DrawStroke> = emptyList(),
    val pngPath: String = "",
    val jsonPath: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("title", title)
        obj.put("backgroundColorHex", backgroundColorHex)
        obj.put("pngPath", pngPath)
        obj.put("jsonPath", jsonPath)
        obj.put("updatedAt", updatedAt)
        val arr = JSONArray()
        strokes.forEach { st ->
            val ptsArr = JSONArray()
            st.points.forEach { pt ->
                ptsArr.put(JSONObject().apply {
                    put("x", pt.x.toDouble())
                    put("y", pt.y.toDouble())
                })
            }
            arr.put(JSONObject().apply {
                put("colorHex", st.colorHex)
                put("strokeWidth", st.strokeWidth.toDouble())
                put("tool", st.tool.name)
                put("alpha", st.alpha.toDouble())
                put("points", ptsArr)
            })
        }
        obj.put("strokes", arr)
        return obj
    }

    companion object {
        fun fromJson(json: String): DrawingDocument? {
            if (json.isBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                val strokes = mutableListOf<DrawStroke>()
                val arr = obj.optJSONArray("strokes") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val sObj = arr.getJSONObject(i)
                    val pts = mutableListOf<DrawPoint>()
                    val ptsArr = sObj.optJSONArray("points") ?: JSONArray()
                    for (j in 0 until ptsArr.length()) {
                        val p = ptsArr.getJSONObject(j)
                        pts.add(DrawPoint(p.optDouble("x", 0.0).toFloat(), p.optDouble("y", 0.0).toFloat()))
                    }
                    strokes.add(
                        DrawStroke(
                            points = pts,
                            colorHex = sObj.optLong("colorHex", 0xFF0F172A),
                            strokeWidth = sObj.optDouble("strokeWidth", 6.0).toFloat(),
                            tool = runCatching {
                                DrawTool.valueOf(sObj.optString("tool", "PEN"))
                            }.getOrDefault(DrawTool.PEN),
                            alpha = sObj.optDouble("alpha", 1.0).toFloat()
                        )
                    )
                }
                DrawingDocument(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "Sketch"),
                    backgroundColorHex = obj.optLong("backgroundColorHex", 0xFFFFFFFF),
                    strokes = strokes,
                    pngPath = obj.optString("pngPath", ""),
                    jsonPath = obj.optString("jsonPath", ""),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            }.getOrNull()
        }
    }
}

enum class MindMapNodeShape(val displayName: String) {
    ROUNDED("Rounded"),
    PILL("Pill"),
    BOX("Box"),
    DIAMOND("Diamond")
}

data class MindMapNode(
    val id: String = UUID.randomUUID().toString(),
    val parentId: String? = null,
    val text: String,
    val x: Float,
    val y: Float,
    val colorHex: Long = 0xFF2563EB,
    val shape: MindMapNodeShape = MindMapNodeShape.ROUNDED
)

data class MindMapDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Central Idea",
    val nodes: List<MindMapNode> = listOf(
        MindMapNode(
            id = "root",
            parentId = null,
            text = "Central Topic",
            x = 360f,
            y = 320f,
            colorHex = 0xFF2563EB,
            shape = MindMapNodeShape.PILL
        )
    ),
    val useCurvedConnectors: Boolean = true,
    val filePath: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun addChildNode(
        parentId: String,
        text: String,
        colorHex: Long? = null,
        shape: MindMapNodeShape = MindMapNodeShape.ROUNDED
    ): MindMapDocument {
        val parent = nodes.firstOrNull { it.id == parentId } ?: return this
        val siblings = nodes.count { it.parentId == parentId }
        val angle = (siblings * 0.72) - 0.9
        val dx = if (parent.parentId == null && siblings % 2 == 1) -210f else 210f
        val dy = ((siblings / 2) * 110f) - 55f + (kotlin.math.sin(angle).toFloat() * 40f)
        val palette = listOf(0xFF0284C7L, 0xFF7C3AEDL, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFF0D9488L)
        val nextColor = colorHex ?: palette[(nodes.size) % palette.size]
        val newNode = MindMapNode(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            text = text.ifBlank { "Subtopic ${siblings + 1}" },
            x = (parent.x + dx).coerceIn(40f, 1800f),
            y = (parent.y + dy).coerceIn(40f, 1800f),
            colorHex = nextColor,
            shape = shape
        )
        return copy(nodes = nodes + newNode, updatedAt = System.currentTimeMillis())
    }

    fun moveNode(nodeId: String, dx: Float, dy: Float): MindMapDocument {
        return copy(
            nodes = nodes.map {
                if (it.id == nodeId) it.copy(x = (it.x + dx).coerceIn(20f, 2200f), y = (it.y + dy).coerceIn(20f, 2200f))
                else it
            },
            updatedAt = System.currentTimeMillis()
        )
    }

    fun updateNode(
        nodeId: String,
        text: String? = null,
        colorHex: Long? = null,
        shape: MindMapNodeShape? = null
    ): MindMapDocument {
        return copy(
            nodes = nodes.map { node ->
                if (node.id == nodeId) {
                    node.copy(
                        text = text ?: node.text,
                        colorHex = colorHex ?: node.colorHex,
                        shape = shape ?: node.shape
                    )
                } else node
            },
            title = if (nodeId == "root" && !text.isNullOrBlank()) text else title,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun deleteNodeAndDescendants(nodeId: String): MindMapDocument {
        val target = nodes.firstOrNull { it.id == nodeId } ?: return this
        if (target.parentId == null) return this // never delete root
        val toRemove = mutableSetOf(nodeId)
        var added = true
        while (added) {
            added = false
            nodes.forEach { n ->
                if (n.parentId != null && n.parentId in toRemove && toRemove.add(n.id)) {
                    added = true
                }
            }
        }
        return copy(
            nodes = nodes.filterNot { it.id in toRemove },
            updatedAt = System.currentTimeMillis()
        )
    }

    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("title", title)
        obj.put("useCurvedConnectors", useCurvedConnectors)
        obj.put("filePath", filePath)
        obj.put("updatedAt", updatedAt)
        val arr = JSONArray()
        nodes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                if (n.parentId != null) put("parentId", n.parentId)
                put("text", n.text)
                put("x", n.x.toDouble())
                put("y", n.y.toDouble())
                put("colorHex", n.colorHex)
                put("shape", n.shape.name)
            })
        }
        obj.put("nodes", arr)
        return obj
    }

    companion object {
        fun fromJson(json: String): MindMapDocument? {
            if (json.isBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                val nodes = mutableListOf<MindMapNode>()
                val arr = obj.optJSONArray("nodes") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    nodes.add(
                        MindMapNode(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            parentId = o.optString("parentId", "").takeIf { it.isNotBlank() },
                            text = o.optString("text", "Topic"),
                            x = o.optDouble("x", 300.0).toFloat(),
                            y = o.optDouble("y", 250.0).toFloat(),
                            colorHex = o.optLong("colorHex", 0xFF2563EB),
                            shape = runCatching {
                                MindMapNodeShape.valueOf(o.optString("shape", "ROUNDED"))
                            }.getOrDefault(MindMapNodeShape.ROUNDED)
                        )
                    )
                }
                if (nodes.isEmpty()) return null
                MindMapDocument(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "Mind Map"),
                    nodes = nodes,
                    useCurvedConnectors = obj.optBoolean("useCurvedConnectors", true),
                    filePath = obj.optString("filePath", ""),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            }.getOrNull()
        }
    }
}

enum class BlockNoteAiAction {
    GENERATE_TEXT,
    REWRITE_CONTENT,
    CORRECT_GRAMMAR,
    SUMMARIZE_NOTE,
    EXPAND_CONTENT
}

interface BlockNoteAiWritingService {
    fun isAvailable(): Boolean
    suspend fun performAction(
        action: BlockNoteAiAction,
        inputText: String,
        promptHint: String = ""
    ): Result<String>
}

object BlockNoteAiWritingRegistry {
    @Volatile
    var activeService: BlockNoteAiWritingService? = null
}
