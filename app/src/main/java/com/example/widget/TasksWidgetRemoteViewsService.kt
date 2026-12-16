package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.TaskRepository
import com.example.data.local.VaultManager
import com.example.data.model.TaskDateTimeHelper
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.util.LocaleHelper
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

class TasksWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TasksWidgetRemoteViewsFactory(applicationContext, intent)
    }
}

class TasksWidgetRemoteViewsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {

    private val appWidgetId: Int = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID
    )

    @Volatile
    private var items: List<TaskItem> = emptyList()

    @Volatile
    private var isPremiumActive: Boolean = true

    @Volatile
    private var compactDensity: Boolean = false

    @Volatile
    private var selectedDate: LocalDate = LocalDate.now()

    override fun onCreate() {
        loadTasksSync()
    }

    override fun onDataSetChanged() {
        loadTasksSync()
    }

    private fun loadTasksSync() {
        val appCtx = context.applicationContext
        selectedDate = TasksWidgetPrefs.getSelectedDate(appCtx, appWidgetId)
        compactDensity = TasksWidgetPrefs.getConfig(appCtx, appWidgetId).compactDensity
        isPremiumActive = runCatching { VaultManager(appCtx).isPremiumActive() }.getOrDefault(false)
        items = runCatching {
            runBlocking {
                val allTasks = TaskRepository.getInstance(appCtx).getAllTasksSync()
                TaskDateTimeHelper.selectTasksForDate(allTasks, selectedDate)
            }
        }.getOrDefault(emptyList())
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        val task = items.getOrNull(position) ?: return null
        val appCtx = context.applicationContext
        val locCtx = LocaleHelper.withPersistedLocale(appCtx)
        val locale = LocaleHelper.toLocale(LocaleHelper.getPersistedLanguageTag(appCtx))
        val nowMillis = System.currentTimeMillis()
        val isOverdue = TaskDateTimeHelper.isOverdue(task, nowMillis)

        val rv = RemoteViews(appCtx.packageName, R.layout.widget_linkup_tasks_item)
        val tokens = LinkUpWidgetTheme.resolve(appCtx)
        rv.setImageViewBitmap(
            R.id.tasks_widget_item_bg,
            LinkUpWidgetTheme.getOrCreateGlassBitmap(
                tokens = tokens,
                variant = "task_row",
                widthPx = 420,
                heightPx = 68,
                cornerRadiusPx = 16f,
                useSurfaceColors = true
            )
        )
        val primaryColor = tokens.textPrimary
        val completedColor = tokens.textCompleted
        val secondaryColor = tokens.textSecondary
        val overdueColor = tokens.statusAlertColor

        rv.setTextViewText(R.id.tasks_widget_item_title, task.title)
        rv.setTextColor(
            R.id.tasks_widget_item_title,
            if (task.isCompleted || !isPremiumActive) completedColor else primaryColor
        )
        rv.setInt(
            R.id.tasks_widget_item_title,
            "setPaintFlags",
            if (task.isCompleted) {
                Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
            } else {
                Paint.ANTI_ALIAS_FLAG
            }
        )

        val timeLabel = TaskDateTimeHelper.formatTimeOnly(locCtx, task, locale)
        val displayTime = if (isOverdue) {
            locCtx.getString(R.string.explore_overdue_time, timeLabel)
        } else {
            timeLabel
        }
        rv.setTextViewText(R.id.tasks_widget_item_time, displayTime)
        rv.setTextColor(
            R.id.tasks_widget_item_time,
            if (isOverdue && !task.isCompleted) overdueColor else secondaryColor
        )

        rv.setImageViewResource(
            R.id.tasks_widget_item_checkbox,
            if (task.isCompleted) R.drawable.ic_widget_task_checked else R.drawable.ic_widget_task_unchecked
        )
        rv.setInt(
            R.id.tasks_widget_item_checkbox,
            "setImageAlpha",
            if (isPremiumActive) 255 else 100
        )

        rv.setImageViewResource(
            R.id.tasks_widget_item_priority,
            when (task.priority) {
                TaskPriority.HIGH -> R.drawable.ic_widget_priority_high
                TaskPriority.MEDIUM -> R.drawable.ic_widget_priority_medium
                TaskPriority.LOW -> R.drawable.ic_widget_priority_low
            }
        )

        if (compactDensity) {
            val horizPx = (8 * appCtx.resources.displayMetrics.density).toInt()
            val vertPx = (2 * appCtx.resources.displayMetrics.density).toInt()
            rv.setViewPadding(R.id.tasks_widget_item_row, horizPx, vertPx, horizPx, vertPx)
        }

        val toggleFillIn = Intent().apply {
            putExtra(TasksWidgetUpdater.EXTRA_TASK_ID, task.id)
            putExtra(TasksWidgetUpdater.EXTRA_ITEM_ACTION, TasksWidgetUpdater.ITEM_ACTION_TOGGLE)
        }
        rv.setOnClickFillInIntent(R.id.tasks_widget_item_checkbox, toggleFillIn)

        val openFillIn = Intent().apply {
            putExtra(TasksWidgetUpdater.EXTRA_TASK_ID, task.id)
            putExtra(TasksWidgetUpdater.EXTRA_ITEM_ACTION, TasksWidgetUpdater.ITEM_ACTION_OPEN)
        }
        rv.setOnClickFillInIntent(R.id.tasks_widget_item_row, openFillIn)

        return rv
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long {
        return items.getOrNull(position)?.id ?: position.toLong()
    }

    override fun hasStableIds(): Boolean = true
}
