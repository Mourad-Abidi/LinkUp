package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.VaultManager
import com.example.data.model.Note
import com.example.data.model.TasksWidgetSizeClass
import com.example.util.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object BlockNoteWidgetUpdater {

    const val ACTION_OPEN_BLOCK_NOTE_FROM_WIDGET = "com.example.widget.ACTION_OPEN_BLOCK_NOTE_FROM_WIDGET"
    const val ACTION_CREATE_BLOCK_NOTE_FROM_WIDGET = "com.example.widget.ACTION_CREATE_BLOCK_NOTE_FROM_WIDGET"
    const val ACTION_BLOCK_NOTE_WIDGET_ITEM_CLICK = "com.example.widget.ACTION_BLOCK_NOTE_WIDGET_ITEM_CLICK"
    const val ACTION_BLOCK_NOTE_WIDGET_REFRESH = "com.example.widget.ACTION_BLOCK_NOTE_WIDGET_REFRESH"

    const val EXTRA_OPEN_BLOCK_NOTE_PAGE = "extra_open_block_note_page"
    const val EXTRA_BLOCK_NOTE_ID = "extra_block_note_id"
    const val EXTRA_BLOCK_NOTE_CREATE_NEW = "extra_block_note_create_new"
    const val EXTRA_APPWIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID

    private const val REQ_OPEN_BLOCK_NOTE_BASE = 71_000
    private const val REQ_CREATE_BLOCK_NOTE = 72_000
    private const val REQ_ITEM_TEMPLATE_BASE = 73_000
    private const val REQ_REFRESH_BASE = 74_000

    private val widgetUpdateLock = Any()

    fun getActiveWidgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return intArrayOf()
        return runCatching {
            manager.getAppWidgetIds(
                ComponentName(context.applicationContext, BlockNoteWidgetProvider::class.java)
            )
        }.getOrDefault(intArrayOf())
    }

    fun filterNotesForWidget(
        allNotes: List<Note>,
        config: BlockNoteWidgetConfig
    ): List<Note> {
        val active = allNotes
            .filter { !it.isTrashed && !it.isArchived }
            .sortedWith(
                compareByDescending<Note> { it.isPinned }
                    .thenByDescending { it.timestamp }
            )
        return when (config.displayMode) {
            BlockNoteWidgetDisplayMode.RECENT -> active
            BlockNoteWidgetDisplayMode.PINNED -> active.filter { it.isPinned }
            BlockNoteWidgetDisplayMode.SELECTED -> {
                if (config.selectedNoteIds.isEmpty()) {
                    active
                } else {
                    val selected = active.filter { it.id in config.selectedNoteIds }
                    selected
                }
            }
        }
    }

    fun createOpenBlockNoteIntent(
        context: Context,
        noteId: Long = -1L,
        createNew: Boolean = false
    ): Intent {
        return Intent(context.applicationContext, MainActivity::class.java).apply {
            action = if (createNew) {
                ACTION_CREATE_BLOCK_NOTE_FROM_WIDGET
            } else {
                ACTION_OPEN_BLOCK_NOTE_FROM_WIDGET
            }
            data = Uri.parse(
                when {
                    createNew -> "linkup://blocknote/widget/new"
                    noteId > 0L -> "linkup://blocknote/widget/$noteId"
                    else -> "linkup://blocknote/widget/home"
                }
            )
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_BLOCK_NOTE_PAGE, true)
            if (noteId > 0L) {
                putExtra(EXTRA_BLOCK_NOTE_ID, noteId)
            }
            if (createNew) {
                putExtra(EXTRA_BLOCK_NOTE_CREATE_NEW, true)
            }
        }
    }

    fun createOpenBlockNotePendingIntent(
        context: Context,
        noteId: Long = -1L,
        createNew: Boolean = false
    ): PendingIntent {
        val reqCode = when {
            createNew -> REQ_CREATE_BLOCK_NOTE
            noteId > 0L -> REQ_OPEN_BLOCK_NOTE_BASE + 1 + ((noteId and 0x0FFFL).toInt())
            else -> REQ_OPEN_BLOCK_NOTE_BASE
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            reqCode,
            createOpenBlockNoteIntent(context, noteId, createNew),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createRefreshPendingIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val safeWidgetId = if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) 0 else appWidgetId
        val intent = Intent(context.applicationContext, BlockNoteWidgetProvider::class.java).apply {
            action = ACTION_BLOCK_NOTE_WIDGET_REFRESH
            data = Uri.parse("linkup://blocknote_widget/refresh/$appWidgetId")
            putExtra(EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQ_REFRESH_BASE + (safeWidgetId and 0x0FFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createItemClickTemplatePendingIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, BlockNoteWidgetProvider::class.java).apply {
            action = ACTION_BLOCK_NOTE_WIDGET_ITEM_CLICK
            putExtra(EXTRA_APPWIDGET_ID, appWidgetId)
        }
        val reqCode = REQ_ITEM_TEMPLATE_BASE + (appWidgetId and 0x0FFF)
        return PendingIntent.getBroadcast(
            context.applicationContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    @Volatile
    private var pendingRefreshJob: kotlinx.coroutines.Job? = null

    fun cancelPendingRefreshForTesting() {
        pendingRefreshJob?.cancel()
        pendingRefreshJob = null
    }

    fun refreshAllWidgetsAsync(context: Context) {
        val appContext = context.applicationContext
        if (getActiveWidgetIds(appContext).isEmpty()) return
        pendingRefreshJob?.cancel()
        pendingRefreshJob = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { updateAllWidgetsSync(appContext) }
        }
    }

    fun buildRemoteViews(
        context: Context,
        notes: List<Note>,
        options: Bundle? = null,
        config: BlockNoteWidgetConfig = BlockNoteWidgetPrefs.getConfig(context),
        isPremiumActive: Boolean = VaultManager(context.applicationContext).isPremiumActive(),
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    ): RemoteViews {
        val appContext = context.applicationContext
        val locCtx = LocaleHelper.withPersistedLocale(appContext)
        val views = RemoteViews(appContext.packageName, R.layout.widget_linkup_blocknote)
        val tokens = LinkUpWidgetTheme.resolve(appContext)

        views.setImageViewBitmap(
            R.id.blocknote_widget_bg_image,
            LinkUpWidgetTheme.getOrCreateGlassBitmap(
                tokens = tokens,
                variant = "blocknote_root",
                widthPx = 440,
                heightPx = 520,
                cornerRadiusPx = 30f
            )
        )
        views.setTextColor(R.id.blocknote_widget_title, tokens.textPrimary)
        views.setTextColor(R.id.blocknote_widget_subtitle, tokens.textSecondary)
        views.setTextColor(R.id.blocknote_widget_count_badge, tokens.badgeTextColor)
        views.setTextColor(R.id.blocknote_widget_empty_title, tokens.textPrimary)
        views.setTextColor(R.id.blocknote_widget_empty_subtitle, tokens.textSecondary)
        views.setTextColor(R.id.blocknote_widget_footer_hint, tokens.accentColor)
        views.setInt(R.id.blocknote_widget_divider, "setBackgroundColor", tokens.dividerColor)
        views.setInt(R.id.blocknote_widget_refresh_button, "setColorFilter", tokens.iconTintColor)

        val sizeClass = BlockNoteWidgetPrefs.classifySize(options)
        val filteredNotes = filterNotesForWidget(notes, config)

        views.setTextViewText(R.id.blocknote_widget_title, locCtx.getString(R.string.tool_block_note))
        val modeSubtitle = when (config.displayMode) {
            BlockNoteWidgetDisplayMode.RECENT -> locCtx.getString(R.string.blocknote_widget_mode_recent)
            BlockNoteWidgetDisplayMode.PINNED -> locCtx.getString(R.string.blocknote_widget_mode_pinned)
            BlockNoteWidgetDisplayMode.SELECTED -> locCtx.getString(R.string.blocknote_widget_mode_selected)
        }
        views.setTextViewText(R.id.blocknote_widget_subtitle, modeSubtitle)
        views.setViewVisibility(
            R.id.blocknote_widget_subtitle,
            if (sizeClass == TasksWidgetSizeClass.SMALL) View.GONE else View.VISIBLE
        )

        val badgeText = if (filteredNotes.isEmpty()) {
            locCtx.getString(R.string.blocknote_widget_zero_notes)
        } else {
            locCtx.getString(R.string.blocknote_widget_note_count, filteredNotes.size)
        }
        views.setTextViewText(R.id.blocknote_widget_count_badge, badgeText)

        val openHomePi = createOpenBlockNotePendingIntent(appContext)
        val createNewPi = createOpenBlockNotePendingIntent(appContext, createNew = true)
        val openSubPi = TasksWidgetUpdater.createOpenSubscriptionPendingIntent(appContext)

        val headerClickPi = if (isPremiumActive) openHomePi else openSubPi
        val actionAddPi = if (isPremiumActive) createNewPi else openSubPi

        views.setOnClickPendingIntent(R.id.blocknote_widget_header_row, headerClickPi)
        views.setOnClickPendingIntent(R.id.blocknote_widget_brand_logo, headerClickPi)
        views.setOnClickPendingIntent(R.id.blocknote_widget_title, headerClickPi)
        views.setOnClickPendingIntent(R.id.blocknote_widget_footer_hint, headerClickPi)
        views.setOnClickPendingIntent(R.id.blocknote_widget_add_button, actionAddPi)
        views.setImageViewResource(
            R.id.blocknote_widget_add_button,
            if (isPremiumActive) R.drawable.ic_widget_add_plus else R.drawable.ic_widget_lock
        )
        views.setOnClickPendingIntent(
            R.id.blocknote_widget_refresh_button,
            createRefreshPendingIntent(appContext, appWidgetId)
        )

        if (isPremiumActive) {
            views.setViewVisibility(R.id.blocknote_widget_locked_banner, View.GONE)
        } else {
            views.setViewVisibility(R.id.blocknote_widget_locked_banner, View.VISIBLE)
            views.setTextViewText(
                R.id.blocknote_widget_locked_text,
                locCtx.getString(R.string.tasks_widget_locked_banner)
            )
            views.setOnClickPendingIntent(R.id.blocknote_widget_locked_banner, openSubPi)
        }

        val adapterIntent = Intent(appContext, BlockNoteWidgetRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse("linkup://blocknote_widget/adapter/$appWidgetId")
        }
        views.setRemoteAdapter(R.id.blocknote_widget_listview, adapterIntent)
        views.setViewVisibility(
            R.id.blocknote_widget_listview,
            if (filteredNotes.isEmpty()) View.GONE else View.VISIBLE
        )
        views.setViewVisibility(
            R.id.blocknote_widget_empty_state,
            if (filteredNotes.isEmpty()) View.VISIBLE else View.GONE
        )
        views.setPendingIntentTemplate(
            R.id.blocknote_widget_listview,
            createItemClickTemplatePendingIntent(appContext, appWidgetId)
        )

        views.setTextViewText(R.id.blocknote_widget_empty_title, locCtx.getString(R.string.blocknote_widget_empty_title))
        views.setTextViewText(R.id.blocknote_widget_empty_subtitle, locCtx.getString(R.string.blocknote_widget_empty_subtitle))
        views.setOnClickPendingIntent(R.id.blocknote_widget_empty_state, actionAddPi)

        if (sizeClass == TasksWidgetSizeClass.SMALL) {
            views.setViewVisibility(R.id.blocknote_widget_footer_hint, View.GONE)
        } else {
            views.setViewVisibility(R.id.blocknote_widget_footer_hint, View.VISIBLE)
            val footerText = if (!isPremiumActive) {
                locCtx.getString(R.string.tasks_widget_locked_banner)
            } else if (filteredNotes.isNotEmpty()) {
                "${filteredNotes.size} • ${locCtx.getString(R.string.blocknote_widget_open_hint)}"
            } else {
                locCtx.getString(R.string.blocknote_widget_open_hint)
            }
            views.setTextViewText(R.id.blocknote_widget_footer_hint, footerText)
        }

        return views
    }

    suspend fun updateAllWidgetsSync(
        context: Context,
        appWidgetManager: AppWidgetManager? = null,
        appWidgetIds: IntArray? = null
    ) {
        val appContext = context.applicationContext
        val manager = appWidgetManager ?: AppWidgetManager.getInstance(appContext) ?: return
        val ids = appWidgetIds ?: getActiveWidgetIds(appContext)
        if (ids.isEmpty()) return

        val notes = runCatching {
            AppDatabase.getDatabase(appContext).noteDao().getAllNotesRawSync()
        }.getOrDefault(emptyList())
        val isPremiumActive = VaultManager(appContext).isPremiumActive()

        for (widgetId in ids) {
            val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
            val config = BlockNoteWidgetPrefs.getConfig(appContext, widgetId)
            val views = buildRemoteViews(
                context = appContext,
                notes = notes,
                options = options,
                config = config,
                isPremiumActive = isPremiumActive,
                appWidgetId = widgetId
            )
            synchronized(widgetUpdateLock) {
                runCatching {
                    manager.updateAppWidget(widgetId, views)
                    manager.notifyAppWidgetViewDataChanged(widgetId, R.id.blocknote_widget_listview)
                }.onFailure { err ->
                    android.util.Log.e("BlockNoteWidgetUpdater", "Failed updating widget $widgetId", err)
                }
            }
        }
    }
}
