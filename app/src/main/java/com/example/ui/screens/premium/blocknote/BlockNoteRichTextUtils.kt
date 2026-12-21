package com.example.ui.screens.premium.blocknote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

data class EditorHistorySnapshot(
    val bodyText: String,
    val spans: List<BlockNoteRichSpan>,
    val selectionStart: Int,
    val selectionEnd: Int
)

class BlockNoteRichVisualTransformation(
    private val document: BlockNoteRichDocument,
    private val defaultTextColor: Color,
    private val linkColor: Color
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = if (document.bodyText == text.text) {
            document.toAnnotatedString(defaultTextColor = defaultTextColor, linkColor = linkColor)
        } else {
            document.copy(bodyText = text.text)
                .toAnnotatedString(defaultTextColor = defaultTextColor, linkColor = linkColor)
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

object BlockNoteRichTextEngine {

    /**
     * Adjusts rich formatting span boundaries accurately when plain text is edited
     * so existing formatting remains anchored to the right characters/words.
     */
    fun reconcileSpansOnTextEdit(
        oldText: String,
        newText: String,
        oldSpans: List<BlockNoteRichSpan>
    ): List<BlockNoteRichSpan> {
        if (oldText == newText || oldSpans.isEmpty()) {
            return normalizeSpans(oldSpans, newText.length)
        }
        val oldLen = oldText.length
        val newLen = newText.length
        var prefix = 0
        val minLen = min(oldLen, newLen)
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var oldSuffix = oldLen
        var newSuffix = newLen
        while (oldSuffix > prefix && newSuffix > prefix && oldText[oldSuffix - 1] == newText[newSuffix - 1]) {
            oldSuffix--
            newSuffix--
        }

        val deletedCount = oldSuffix - prefix
        val insertedCount = newSuffix - prefix
        val delta = insertedCount - deletedCount

        val adjusted = oldSpans.mapNotNull { span ->
            val s = span.start.coerceIn(0, oldLen)
            val e = span.end.coerceIn(0, oldLen)
            if (s >= e) return@mapNotNull null

            val newStart = when {
                e <= prefix -> s
                s >= oldSuffix -> s + delta
                s <= prefix -> s
                else -> prefix
            }
            val newEnd = when {
                e <= prefix -> e
                e >= oldSuffix -> e + delta
                e <= prefix + deletedCount -> prefix
                else -> prefix + insertedCount
            }

            val clampedStart = newStart.coerceIn(0, newLen)
            val clampedEnd = newEnd.coerceIn(0, newLen)
            if (clampedStart >= clampedEnd || span.isEmptyFormatting) {
                null
            } else {
                span.copy(start = clampedStart, end = clampedEnd)
            }
        }
        return normalizeSpans(adjusted, newLen)
    }

    /**
     * Applies or toggles formatting attributes on the active selection range `[selStart, selEnd)`.
     */
    fun applySpanTransformation(
        textLength: Int,
        selection: TextRange,
        existingSpans: List<BlockNoteRichSpan>,
        transform: (BlockNoteRichSpan) -> BlockNoteRichSpan
    ): List<BlockNoteRichSpan> {
        if (textLength <= 0) return emptyList()
        val selStart = min(selection.start, selection.end).coerceIn(0, textLength)
        val selEnd = max(selection.start, selection.end).coerceIn(0, textLength)
        if (selStart == selEnd) return existingSpans

        // Split all spans around selStart and selEnd so each interval aligns cleanly
        val splitPoints = sortedSetOf(0, selStart, selEnd, textLength)
        existingSpans.forEach { sp ->
            val s = sp.start.coerceIn(0, textLength)
            val e = sp.end.coerceIn(0, textLength)
            if (s < e) {
                splitPoints.add(s)
                splitPoints.add(e)
            }
        }

        val pts = splitPoints.toList()
        val result = mutableListOf<BlockNoteRichSpan>()

        for (i in 0 until pts.size - 1) {
            val segStart = pts[i]
            val segEnd = pts[i + 1]
            if (segStart >= segEnd) continue

            val mergedBase = existingSpans
                .filter { it.start <= segStart && it.end >= segEnd }
                .fold(BlockNoteRichSpan(start = segStart, end = segEnd)) { acc, item ->
                    acc.copy(
                        bold = acc.bold || item.bold,
                        italic = acc.italic || item.italic,
                        underline = acc.underline || item.underline,
                        strikethrough = acc.strikethrough || item.strikethrough,
                        headingLevel = if (item.headingLevel != 0) item.headingLevel else acc.headingLevel,
                        fontSizeScale = if (item.fontSizeScale != 1.0f) item.fontSizeScale else acc.fontSizeScale,
                        textColorHex = if (item.textColorHex != 0L) item.textColorHex else acc.textColorHex,
                        highlightColorHex = if (item.highlightColorHex != 0L) item.highlightColorHex else acc.highlightColorHex,
                        linkUrl = item.linkUrl ?: acc.linkUrl
                    )
                }

            val updated = if (segStart >= selStart && segEnd <= selEnd) {
                transform(mergedBase)
            } else {
                mergedBase
            }

            if (!updated.isEmptyFormatting) {
                result.add(updated.copy(start = segStart, end = segEnd))
            }
        }

        return normalizeSpans(result, textLength)
    }

    fun isSelectionUniformly(
        selection: TextRange,
        textLength: Int,
        spans: List<BlockNoteRichSpan>,
        predicate: (BlockNoteRichSpan) -> Boolean
    ): Boolean {
        val s = min(selection.start, selection.end).coerceIn(0, textLength)
        val e = max(selection.start, selection.end).coerceIn(0, textLength)
        if (s >= e) return false
        var cursor = s
        val covering = spans
            .filter { it.end > s && it.start < e && predicate(it) }
            .sortedBy { it.start }
        for (sp in covering) {
            if (sp.start > cursor) return false
            cursor = max(cursor, sp.end)
            if (cursor >= e) return true
        }
        return cursor >= e
    }

    fun toggleBold(doc: BlockNoteRichDocument, selection: TextRange): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val turnOff = isSelectionUniformly(range, doc.bodyText.length, doc.spans) { it.bold }
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(bold = !turnOff)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun toggleItalic(doc: BlockNoteRichDocument, selection: TextRange): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val turnOff = isSelectionUniformly(range, doc.bodyText.length, doc.spans) { it.italic }
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(italic = !turnOff)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun toggleUnderline(doc: BlockNoteRichDocument, selection: TextRange): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val turnOff = isSelectionUniformly(range, doc.bodyText.length, doc.spans) { it.underline }
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(underline = !turnOff)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun toggleStrikethrough(doc: BlockNoteRichDocument, selection: TextRange): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val turnOff = isSelectionUniformly(range, doc.bodyText.length, doc.spans) { it.strikethrough }
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(strikethrough = !turnOff)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun applyHeading(doc: BlockNoteRichDocument, selection: TextRange, headingLevel: Int): BlockNoteRichDocument {
        val range = resolveLineRange(doc.bodyText, selection)
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(headingLevel = headingLevel)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun applyFontSizeScale(doc: BlockNoteRichDocument, selection: TextRange, scale: Float): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(fontSizeScale = scale.coerceIn(0.75f, 2.0f))
        }
        return doc.copy(spans = updatedSpans)
    }

    fun applyTextColor(doc: BlockNoteRichDocument, selection: TextRange, colorHex: Long): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(textColorHex = colorHex)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun applyHighlightColor(doc: BlockNoteRichDocument, selection: TextRange, colorHex: Long): BlockNoteRichDocument {
        val range = resolveEffectiveRange(doc.bodyText, selection)
        val updatedSpans = applySpanTransformation(doc.bodyText.length, range, doc.spans) {
            it.copy(highlightColorHex = colorHex)
        }
        return doc.copy(spans = updatedSpans)
    }

    fun insertHyperlinkIntoDocument(
        doc: BlockNoteRichDocument,
        textField: TextFieldValue,
        label: String,
        url: String
    ): Pair<BlockNoteRichDocument, TextFieldValue> {
        val cleanUrl = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            url.trim()
        } else {
            "https://${url.trim()}"
        }
        val cleanLabel = label.ifBlank { cleanUrl }
        val selStart = min(textField.selection.start, textField.selection.end).coerceIn(0, textField.text.length)
        val selEnd = max(textField.selection.start, textField.selection.end).coerceIn(0, textField.text.length)

        val newBody = buildString {
            append(textField.text.substring(0, selStart))
            append(cleanLabel)
            append(textField.text.substring(selEnd))
        }
        val shiftedSpans = reconcileSpansOnTextEdit(textField.text, newBody, doc.spans)
        val linkEnd = selStart + cleanLabel.length
        val withLinkSpan = applySpanTransformation(
            newBody.length,
            TextRange(selStart, linkEnd),
            shiftedSpans
        ) { it.copy(underline = true, linkUrl = cleanUrl) }

        val updatedLinks = (doc.links + BlockNoteHyperlink(label = cleanLabel, url = cleanUrl))
            .distinctBy { "${it.label}|${it.url}" }

        return doc.copy(
            bodyText = newBody,
            spans = withLinkSpan,
            links = updatedLinks
        ) to TextFieldValue(text = newBody, selection = TextRange(linkEnd))
    }

    fun insertListPrefixAtLine(
        textField: TextFieldValue,
        doc: BlockNoteRichDocument,
        numbered: Boolean
    ): Pair<BlockNoteRichDocument, TextFieldValue> {
        val text = textField.text
        val cursor = textField.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0))
            .let { if (it < 0 || cursor == 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val currentLine = text.substring(lineStart, lineEnd)

        val bulletPrefix = "• "
        val numberRegex = Regex("^\\d+\\.\\s+")

        val (newLine, cursorDelta) = when {
            !numbered && currentLine.startsWith(bulletPrefix) -> {
                currentLine.removePrefix(bulletPrefix) to -bulletPrefix.length
            }
            !numbered -> {
                val stripped = currentLine.replaceFirst(numberRegex, "")
                (bulletPrefix + stripped) to (bulletPrefix.length - (currentLine.length - stripped.length))
            }
            numbered && numberRegex.containsMatchIn(currentLine) -> {
                val stripped = currentLine.replaceFirst(numberRegex, "")
                stripped to -(currentLine.length - stripped.length)
            }
            else -> {
                val prevLineEnd = (lineStart - 1).coerceAtLeast(0)
                val prevLineStart = if (lineStart <= 1) 0 else text.lastIndexOf('\n', prevLineEnd - 1).let { if (it < 0) 0 else it + 1 }
                val prevLine = if (lineStart > 0) text.substring(prevLineStart, prevLineEnd) else ""
                val prevNum = numberRegex.find(prevLine)?.value?.trim()?.removeSuffix(".")?.toIntOrNull()
                val nextNum = (prevNum ?: 0) + 1
                val prefix = "$nextNum. "
                val stripped = currentLine.removePrefix(bulletPrefix)
                (prefix + stripped) to (prefix.length - (currentLine.length - stripped.length))
            }
        }

        val updatedText = text.substring(0, lineStart) + newLine + text.substring(lineEnd)
        val newCursor = (cursor + cursorDelta).coerceIn(0, updatedText.length)
        val updatedSpans = reconcileSpansOnTextEdit(text, updatedText, doc.spans)
        return doc.copy(bodyText = updatedText, spans = updatedSpans) to
            TextFieldValue(text = updatedText, selection = TextRange(newCursor))
    }

    /**
     * Continues bullet ("• ") or numbered ("N. ") lists automatically when pressing Enter.
     */
    fun handleEnterContinuation(
        previousText: String,
        newValue: TextFieldValue
    ): TextFieldValue? {
        if (newValue.text.length != previousText.length + 1) return null
        val cursor = newValue.selection.start
        if (cursor <= 0 || cursor > newValue.text.length) return null
        if (newValue.text[cursor - 1] != '\n') return null

        val prevNewline = newValue.text.lastIndexOf('\n', (cursor - 2).coerceAtLeast(0))
        val prevLineStart = if (prevNewline < 0 || cursor - 1 == 0) 0 else prevNewline + 1
        val prevLine = newValue.text.substring(prevLineStart, cursor - 1)

        val bullet = "• "
        if (prevLine == bullet.trimEnd() || prevLine == bullet) {
            // Double Enter terminates empty bullet
            val stripped = newValue.text.removeRange(prevLineStart, cursor)
            return TextFieldValue(stripped, TextRange(prevLineStart.coerceIn(0, stripped.length)))
        }
        if (prevLine.startsWith(bullet)) {
            val out = newValue.text.substring(0, cursor) + bullet + newValue.text.substring(cursor)
            return TextFieldValue(out, TextRange(cursor + bullet.length))
        }

        val numMatch = Regex("^(\\d+)\\.\\s+(.*)$").find(prevLine)
        if (numMatch != null) {
            val num = numMatch.groupValues[1].toIntOrNull() ?: 1
            val content = numMatch.groupValues[2]
            if (content.isBlank()) {
                val stripped = newValue.text.removeRange(prevLineStart, cursor)
                return TextFieldValue(stripped, TextRange(prevLineStart.coerceIn(0, stripped.length)))
            }
            val nextPrefix = "${num + 1}. "
            val out = newValue.text.substring(0, cursor) + nextPrefix + newValue.text.substring(cursor)
            return TextFieldValue(out, TextRange(cursor + nextPrefix.length))
        }

        return null
    }

    /**
     * When user has no range selected, expand to the word around the cursor (or entire text if cursor at end of single word)
     * so formatting buttons work naturally even without manually dragging selection handles.
     */
    private fun resolveEffectiveRange(text: String, selection: TextRange): TextRange {
        if (text.isEmpty()) return TextRange.Zero
        val s = min(selection.start, selection.end).coerceIn(0, text.length)
        val e = max(selection.start, selection.end).coerceIn(0, text.length)
        if (s < e) return TextRange(s, e)

        // Expand around cursor to current word, or fallback to current line
        var wordStart = s
        while (wordStart > 0 && !text[wordStart - 1].isWhitespace()) {
            wordStart--
        }
        var wordEnd = s
        while (wordEnd < text.length && !text[wordEnd].isWhitespace()) {
            wordEnd++
        }
        return if (wordStart < wordEnd) TextRange(wordStart, wordEnd) else resolveLineRange(text, selection)
    }

    private fun resolveLineRange(text: String, selection: TextRange): TextRange {
        if (text.isEmpty()) return TextRange.Zero
        val s = min(selection.start, selection.end).coerceIn(0, text.length)
        val e = max(selection.start, selection.end).coerceIn(0, text.length)
        if (s < e) return TextRange(s, e)
        val lineStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0))
            .let { if (it < 0 || s == 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', s).let { if (it < 0) text.length else it }
        return if (lineStart < lineEnd) TextRange(lineStart, lineEnd) else TextRange(0, text.length)
    }

    private fun normalizeSpans(spans: List<BlockNoteRichSpan>, maxLen: Int): List<BlockNoteRichSpan> {
        val sorted = spans
            .mapNotNull { sp ->
                val s = sp.start.coerceIn(0, maxLen)
                val e = sp.end.coerceIn(0, maxLen)
                if (s >= e || sp.isEmptyFormatting) null else sp.copy(start = s, end = e)
            }
            .sortedWith(compareBy({ it.start }, { it.end }))

        if (sorted.size <= 1) return sorted
        val merged = mutableListOf<BlockNoteRichSpan>()
        for (item in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.end == item.start &&
                prev.copy(start = 0, end = 0) == item.copy(start = 0, end = 0)
            ) {
                merged[merged.lastIndex] = prev.copy(end = item.end)
            } else {
                merged.add(item)
            }
        }
        return merged
    }
}

@Composable
fun PaperPatternOverlay(
    paperStyle: BlockNotePaperStyle,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    if (!paperStyle.isPatterned) return
    val lineColor = if (isDark) Color(0x1E94A3B8) else Color(0x2264748B)
    Canvas(modifier = modifier.fillMaxSize()) {
        val step = 28.dp.toPx()
        when (paperStyle) {
            BlockNotePaperStyle.LINED -> {
                var y = step
                while (y < size.height) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                    y += step
                }
            }
            BlockNotePaperStyle.GRID -> {
                var y = step
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 0.8.dp.toPx())
                    y += step
                }
                var x = step
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 0.8.dp.toPx())
                    x += step
                }
            }
            BlockNotePaperStyle.DOTTED -> {
                var y = step
                while (y < size.height) {
                    var x = step * 0.7f
                    while (x < size.width) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.35f),
                            radius = 1.4.dp.toPx(),
                            center = Offset(x, y)
                        )
                        x += step
                    }
                    y += step
                }
            }
            else -> Unit
        }
    }
}
