package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import com.example.data.model.TasksWidgetSizeClass
import java.time.LocalDate

data class TasksWidgetConfig(
    val taskCount: Int = TasksWidgetPrefs.DEFAULT_TASK_COUNT,
    val showProgressBar: Boolean = TasksWidgetPrefs.DEFAULT_SHOW_PROGRESS_BAR,
    val compactDensity: Boolean = TasksWidgetPrefs.DEFAULT_COMPACT_DENSITY
)

object TasksWidgetPrefs {

    private const val PREFS_NAME = "linkup_tasks_widget_prefs"
    private const val KEY_DEFAULT_TASK_COUNT = "default_task_count"
    private const val KEY_DEFAULT_SHOW_PROGRESS = "default_show_progress"
    private const val KEY_DEFAULT_COMPACT_DENSITY = "default_compact_density"
    private const val KEY_WIDGET_TASK_COUNT_PREFIX = "widget_task_count_"
    private const val KEY_WIDGET_SHOW_PROGRESS_PREFIX = "widget_show_progress_"
    private const val KEY_WIDGET_COMPACT_DENSITY_PREFIX = "widget_compact_density_"
    private const val KEY_WIDGET_SELECTED_DATE_PREFIX = "widget_selected_date_epoch_"
    private const val KEY_DEFAULT_SELECTED_DATE = "default_selected_date_epoch"

    const val MIN_TASK_COUNT = 3
    const val MAX_TASK_COUNT = 5
    const val DEFAULT_TASK_COUNT = 4
    const val DEFAULT_SHOW_PROGRESS_BAR = true
    const val DEFAULT_COMPACT_DENSITY = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfig(context: Context, appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID): TasksWidgetConfig {
        val sp = prefs(context)
        val defaultCount = sp.getInt(KEY_DEFAULT_TASK_COUNT, DEFAULT_TASK_COUNT)
            .coerceIn(MIN_TASK_COUNT, MAX_TASK_COUNT)
        val defaultShowProgress = sp.getBoolean(KEY_DEFAULT_SHOW_PROGRESS, DEFAULT_SHOW_PROGRESS_BAR)
        val defaultCompact = sp.getBoolean(KEY_DEFAULT_COMPACT_DENSITY, DEFAULT_COMPACT_DENSITY)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return TasksWidgetConfig(
                taskCount = defaultCount,
                showProgressBar = defaultShowProgress,
                compactDensity = defaultCompact
            )
        }

        val countKey = "$KEY_WIDGET_TASK_COUNT_PREFIX$appWidgetId"
        val progressKey = "$KEY_WIDGET_SHOW_PROGRESS_PREFIX$appWidgetId"
        val compactKey = "$KEY_WIDGET_COMPACT_DENSITY_PREFIX$appWidgetId"
        val taskCount = if (sp.contains(countKey)) {
            sp.getInt(countKey, defaultCount).coerceIn(MIN_TASK_COUNT, MAX_TASK_COUNT)
        } else {
            defaultCount
        }
        val showProgress = if (sp.contains(progressKey)) {
            sp.getBoolean(progressKey, defaultShowProgress)
        } else {
            defaultShowProgress
        }
        val compactDensity = if (sp.contains(compactKey)) {
            sp.getBoolean(compactKey, defaultCompact)
        } else {
            defaultCompact
        }
        return TasksWidgetConfig(
            taskCount = taskCount,
            showProgressBar = showProgress,
            compactDensity = compactDensity
        )
    }

    fun getSelectedDate(
        context: Context,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    ): LocalDate {
        val sp = prefs(context)
        val key = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            "$KEY_WIDGET_SELECTED_DATE_PREFIX$appWidgetId"
        } else {
            KEY_DEFAULT_SELECTED_DATE
        }
        return if (sp.contains(key)) {
            val epochDay = sp.getLong(key, LocalDate.now().toEpochDay())
            runCatching { LocalDate.ofEpochDay(epochDay) }.getOrElse { LocalDate.now() }
        } else {
            LocalDate.now()
        }
    }

    fun setSelectedDate(
        context: Context,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        date: LocalDate
    ) {
        val epochDay = date.toEpochDay()
        val editor = prefs(context).edit()
            .putLong(KEY_DEFAULT_SELECTED_DATE, epochDay)
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            editor.putLong("$KEY_WIDGET_SELECTED_DATE_PREFIX$appWidgetId", epochDay)
        }
        editor.apply()
    }

    fun shiftSelectedDate(
        context: Context,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        deltaDays: Long
    ): LocalDate {
        val next = getSelectedDate(context, appWidgetId).plusDays(deltaDays)
        setSelectedDate(context, appWidgetId, next)
        return next
    }

    fun setGlobalConfig(
        context: Context,
        taskCount: Int,
        showProgressBar: Boolean,
        compactDensity: Boolean = DEFAULT_COMPACT_DENSITY
    ) {
        val clampedCount = taskCount.coerceIn(MIN_TASK_COUNT, MAX_TASK_COUNT)
        prefs(context).edit()
            .putInt(KEY_DEFAULT_TASK_COUNT, clampedCount)
            .putBoolean(KEY_DEFAULT_SHOW_PROGRESS, showProgressBar)
            .putBoolean(KEY_DEFAULT_COMPACT_DENSITY, compactDensity)
            .apply()
    }

    fun setWidgetConfig(
        context: Context,
        appWidgetId: Int,
        taskCount: Int,
        showProgressBar: Boolean,
        compactDensity: Boolean = DEFAULT_COMPACT_DENSITY
    ) {
        val clampedCount = taskCount.coerceIn(MIN_TASK_COUNT, MAX_TASK_COUNT)
        val editor = prefs(context).edit()
            .putInt(KEY_DEFAULT_TASK_COUNT, clampedCount)
            .putBoolean(KEY_DEFAULT_SHOW_PROGRESS, showProgressBar)
            .putBoolean(KEY_DEFAULT_COMPACT_DENSITY, compactDensity)
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            editor
                .putInt("$KEY_WIDGET_TASK_COUNT_PREFIX$appWidgetId", clampedCount)
                .putBoolean("$KEY_WIDGET_SHOW_PROGRESS_PREFIX$appWidgetId", showProgressBar)
                .putBoolean("$KEY_WIDGET_COMPACT_DENSITY_PREFIX$appWidgetId", compactDensity)
        }
        editor.apply()
    }

    fun clearWidgetConfig(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs(context).edit()
            .remove("$KEY_WIDGET_TASK_COUNT_PREFIX$appWidgetId")
            .remove("$KEY_WIDGET_SHOW_PROGRESS_PREFIX$appWidgetId")
            .remove("$KEY_WIDGET_COMPACT_DENSITY_PREFIX$appWidgetId")
            .remove("$KEY_WIDGET_SELECTED_DATE_PREFIX$appWidgetId")
            .apply()
    }

    fun classifySize(options: Bundle?): TasksWidgetSizeClass {
        if (options == null) return TasksWidgetSizeClass.MEDIUM
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        if (minWidth <= 0 && minHeight <= 0) {
            return TasksWidgetSizeClass.MEDIUM
        }
        return when {
            (minWidth in 1 until 190) || (minHeight in 1 until 140) -> TasksWidgetSizeClass.SMALL
            minHeight >= 240 && (minWidth == 0 || minWidth >= 210) -> TasksWidgetSizeClass.LARGE
            else -> TasksWidgetSizeClass.MEDIUM
        }
    }

    fun effectiveRowCount(
        sizeClass: TasksWidgetSizeClass,
        configuredCount: Int
    ): Int {
        val clamped = configuredCount.coerceIn(MIN_TASK_COUNT, MAX_TASK_COUNT)
        return when (sizeClass) {
            TasksWidgetSizeClass.SMALL -> clamped.coerceAtMost(3)
            TasksWidgetSizeClass.MEDIUM -> clamped.coerceAtMost(4)
            TasksWidgetSizeClass.LARGE -> clamped
        }
    }
}
