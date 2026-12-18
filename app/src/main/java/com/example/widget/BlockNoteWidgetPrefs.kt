package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import com.example.data.model.TasksWidgetSizeClass

enum class BlockNoteWidgetDisplayMode {
    RECENT,
    PINNED,
    SELECTED
}

data class BlockNoteWidgetConfig(
    val displayMode: BlockNoteWidgetDisplayMode = BlockNoteWidgetDisplayMode.RECENT,
    val selectedNoteIds: Set<Long> = emptySet(),
    val compactDensity: Boolean = false
)

object BlockNoteWidgetPrefs {

    private const val PREFS_NAME = "linkup_blocknote_widget_prefs"
    private const val KEY_DEFAULT_MODE = "default_display_mode"
    private const val KEY_DEFAULT_SELECTED_IDS = "default_selected_note_ids"
    private const val KEY_DEFAULT_COMPACT = "default_compact_density"
    private const val KEY_WIDGET_MODE_PREFIX = "widget_display_mode_"
    private const val KEY_WIDGET_SELECTED_IDS_PREFIX = "widget_selected_note_ids_"
    private const val KEY_WIDGET_COMPACT_PREFIX = "widget_compact_density_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfig(
        context: Context,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    ): BlockNoteWidgetConfig {
        val sp = prefs(context)
        val defaultModeRaw = sp.getString(KEY_DEFAULT_MODE, BlockNoteWidgetDisplayMode.RECENT.name)
        val defaultMode = runCatching {
            BlockNoteWidgetDisplayMode.valueOf(defaultModeRaw ?: BlockNoteWidgetDisplayMode.RECENT.name)
        }.getOrDefault(BlockNoteWidgetDisplayMode.RECENT)
        val defaultIds = parseIdSet(sp.getStringSet(KEY_DEFAULT_SELECTED_IDS, emptySet()).orEmpty())
        val defaultCompact = sp.getBoolean(KEY_DEFAULT_COMPACT, false)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return BlockNoteWidgetConfig(
                displayMode = defaultMode,
                selectedNoteIds = defaultIds,
                compactDensity = defaultCompact
            )
        }

        val modeKey = "$KEY_WIDGET_MODE_PREFIX$appWidgetId"
        val idsKey = "$KEY_WIDGET_SELECTED_IDS_PREFIX$appWidgetId"
        val compactKey = "$KEY_WIDGET_COMPACT_PREFIX$appWidgetId"

        val mode = if (sp.contains(modeKey)) {
            val raw = sp.getString(modeKey, defaultMode.name)
            runCatching { BlockNoteWidgetDisplayMode.valueOf(raw ?: defaultMode.name) }
                .getOrDefault(defaultMode)
        } else {
            defaultMode
        }

        val ids = if (sp.contains(idsKey)) {
            parseIdSet(sp.getStringSet(idsKey, emptySet()).orEmpty())
        } else {
            defaultIds
        }

        val compact = if (sp.contains(compactKey)) {
            sp.getBoolean(compactKey, defaultCompact)
        } else {
            defaultCompact
        }

        return BlockNoteWidgetConfig(
            displayMode = mode,
            selectedNoteIds = ids,
            compactDensity = compact
        )
    }

    fun setGlobalConfig(
        context: Context,
        displayMode: BlockNoteWidgetDisplayMode,
        selectedNoteIds: Set<Long> = emptySet(),
        compactDensity: Boolean = false
    ) {
        val stringSet = selectedNoteIds.map { it.toString() }.toSet()
        prefs(context).edit()
            .putString(KEY_DEFAULT_MODE, displayMode.name)
            .putStringSet(KEY_DEFAULT_SELECTED_IDS, stringSet)
            .putBoolean(KEY_DEFAULT_COMPACT, compactDensity)
            .apply()
    }

    fun setWidgetConfig(
        context: Context,
        appWidgetId: Int,
        displayMode: BlockNoteWidgetDisplayMode,
        selectedNoteIds: Set<Long>,
        compactDensity: Boolean
    ) {
        val stringSet = selectedNoteIds.map { it.toString() }.toSet()
        val editor = prefs(context).edit()
            .putString(KEY_DEFAULT_MODE, displayMode.name)
            .putStringSet(KEY_DEFAULT_SELECTED_IDS, stringSet)
            .putBoolean(KEY_DEFAULT_COMPACT, compactDensity)
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            editor
                .putString("$KEY_WIDGET_MODE_PREFIX$appWidgetId", displayMode.name)
                .putStringSet("$KEY_WIDGET_SELECTED_IDS_PREFIX$appWidgetId", stringSet)
                .putBoolean("$KEY_WIDGET_COMPACT_PREFIX$appWidgetId", compactDensity)
        }
        editor.apply()
    }

    fun clearWidgetConfig(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs(context).edit()
            .remove("$KEY_WIDGET_MODE_PREFIX$appWidgetId")
            .remove("$KEY_WIDGET_SELECTED_IDS_PREFIX$appWidgetId")
            .remove("$KEY_WIDGET_COMPACT_PREFIX$appWidgetId")
            .apply()
    }

    fun classifySize(options: Bundle?): TasksWidgetSizeClass {
        if (options == null) return TasksWidgetSizeClass.MEDIUM
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        if (minWidth <= 0 && minHeight <= 0) return TasksWidgetSizeClass.MEDIUM
        return when {
            (minWidth in 1 until 190) || (minHeight in 1 until 140) -> TasksWidgetSizeClass.SMALL
            minHeight >= 240 && (minWidth == 0 || minWidth >= 210) -> TasksWidgetSizeClass.LARGE
            else -> TasksWidgetSizeClass.MEDIUM
        }
    }

    private fun parseIdSet(raw: Set<String>): Set<Long> {
        return raw.mapNotNull { it.toLongOrNull() }.filter { it > 0L }.toSet()
    }
}
