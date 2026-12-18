package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.VaultManager
import com.example.data.model.Note
import com.example.util.LocaleHelper
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BlockNoteWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return BlockNoteWidgetRemoteViewsFactory(applicationContext, intent)
    }
}

class BlockNoteWidgetRemoteViewsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {

    private val appWidgetId: Int = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID
    )

    @Volatile
    private var items: List<Note> = emptyList()

    @Volatile
    private var isPremiumActive: Boolean = true

    @Volatile
    private var compactDensity: Boolean = false

    override fun onCreate() {
        loadNotesSync()
    }

    override fun onDataSetChanged() {
        loadNotesSync()
    }

    fun loadNotesSync() {
        val appCtx = context.applicationContext
        val config = BlockNoteWidgetPrefs.getConfig(appCtx, appWidgetId)
        compactDensity = config.compactDensity
        isPremiumActive = runCatching { VaultManager(appCtx).isPremiumActive() }.getOrDefault(false)
        items = runCatching {
            runBlocking {
                val all = AppDatabase.getDatabase(appCtx).noteDao().getAllNotesRawSync()
                BlockNoteWidgetUpdater.filterNotesForWidget(all, config)
            }
        }.getOrDefault(emptyList())
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    fun getItemsSnapshot(): List<Note> = items

    override fun getViewAt(position: Int): RemoteViews? {
        val note = items.getOrNull(position) ?: return null
        val appCtx = context.applicationContext
        val locCtx = LocaleHelper.withPersistedLocale(appCtx)
        val locale = LocaleHelper.toLocale(LocaleHelper.getPersistedLanguageTag(appCtx))
        val rv = RemoteViews(appCtx.packageName, R.layout.widget_linkup_blocknote_item)
        val tokens = LinkUpWidgetTheme.resolve(appCtx)

        rv.setImageViewBitmap(
            R.id.blocknote_widget_item_bg,
            LinkUpWidgetTheme.getOrCreateGlassBitmap(
                tokens = tokens,
                variant = "blocknote_row",
                widthPx = 420,
                heightPx = 76,
                cornerRadiusPx = 16f,
                useSurfaceColors = true
            )
        )

        val displayTitle = note.title.ifBlank { "Untitled Note" }
        rv.setTextViewText(R.id.blocknote_widget_item_title, displayTitle)
        rv.setTextColor(
            R.id.blocknote_widget_item_title,
            if (!isPremiumActive) tokens.textCompleted else tokens.textPrimary
        )

        val showLockIcon = note.isLocked || !isPremiumActive
        rv.setViewVisibility(
            R.id.blocknote_widget_item_lock_icon,
            if (showLockIcon) View.VISIBLE else View.GONE
        )

        val previewText = when {
            !isPremiumActive -> locCtx.getString(R.string.blocknote_widget_expired_preview)
            note.isLocked -> locCtx.getString(R.string.blocknote_widget_locked_preview)
            note.content.isNotBlank() -> note.content.replace('\n', ' ').trim().take(80)
            else -> note.notebookName
        }
        rv.setTextViewText(R.id.blocknote_widget_item_preview, previewText)
        rv.setTextColor(R.id.blocknote_widget_item_preview, tokens.textSecondary)

        val dateLabel = SimpleDateFormat("MMM d", locale).format(Date(note.timestamp))
        val badge = buildString {
            if (note.isPinned) append("Pinned • ")
            append(dateLabel)
        }
        rv.setTextViewText(R.id.blocknote_widget_item_badge, badge)
        rv.setTextColor(R.id.blocknote_widget_item_badge, tokens.textMuted)

        if (compactDensity) {
            val horizPx = (8 * appCtx.resources.displayMetrics.density).toInt()
            val vertPx = (3 * appCtx.resources.displayMetrics.density).toInt()
            rv.setViewPadding(R.id.blocknote_widget_item_row, horizPx, vertPx, horizPx, vertPx)
        }

        val openFillIn = Intent().apply {
            putExtra(BlockNoteWidgetUpdater.EXTRA_BLOCK_NOTE_ID, note.id)
        }
        rv.setOnClickFillInIntent(R.id.blocknote_widget_item_row, openFillIn)

        return rv
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
