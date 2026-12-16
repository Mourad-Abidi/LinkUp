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
import com.example.data.local.TaskRepository
import com.example.data.local.VaultManager
import com.example.data.model.TaskCategoryTab
import com.example.data.model.TaskDateTimeHelper
import com.example.data.model.TaskItem
import com.example.data.model.TasksWidgetSizeClass
import com.example.tasks.TaskQuickAddActivity
import com.example.util.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

object TasksWidgetUpdater {

    const val ACTION_OPEN_TASKS_FROM_WIDGET = "com.example.widget.ACTION_OPEN_TASKS_FROM_WIDGET"
    const val ACTION_TOGGLE_TASK_FROM_WIDGET = "com.example.widget.ACTION_TOGGLE_TASK_FROM_WIDGET"
    const val ACTION_WIDGET_ITEM_CLICK = "com.example.widget.ACTION_WIDGET_ITEM_CLICK"
    const val ACTION_WIDGET_PREV_DATE = "com.example.widget.ACTION_WIDGET_PREV_DATE"
    const val ACTION_WIDGET_NEXT_DATE = "com.example.widget.ACTION_WIDGET_NEXT_DATE"
    const val ACTION_WIDGET_TODAY_DATE = "com.example.widget.ACTION_WIDGET_TODAY_DATE"
    const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_WIDGET_REFRESH"
    const val ACTION_OPEN_SUBSCRIPTION_FROM_WIDGET = "com.example.widget.ACTION_OPEN_SUBSCRIPTION_FROM_WIDGET"

    const val EXTRA_OPEN_TASKS_PAGE = "extra_open_tasks_page"
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_CATEGORY = "extra_task_category"
    const val EXTRA_OPEN_SUBSCRIPTION_PAGE = "extra_open_subscription_page"
    const val EXTRA_ITEM_ACTION = "extra_item_action"
    const val EXTRA_APPWIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID
    const val EXTRA_PRESELECTED_DATE_EPOCH_DAY = "extra_preselected_date_epoch_day"

    const val ITEM_ACTION_TOGGLE = "toggle"
    const val ITEM_ACTION_OPEN = "open"

    private const val REQ_OPEN_TASKS_BASE = 61_000
    private const val REQ_QUICK_ADD = 62_000
    private const val REQ_TOGGLE_TASK_BASE = 63_000
    private const val REQ_OPEN_SUBSCRIPTION = 64_000
    private const val REQ_ITEM_TEMPLATE_BASE = 65_000
    private const val REQ_DATE_NAV_BASE = 66_000
    private const val REQ_REFRESH_BASE = 67_000
    private val widgetUpdateLock = Any()

    fun getActiveWidgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return intArrayOf()
        return runCatching {
            manager.getAppWidgetIds(ComponentName(context.applicationContext, TasksWidgetProvider::class.java))
        }.getOrDefault(intArrayOf())
    }

    fun createOpenTasksIntent(
        context: Context,
        taskId: Long = -1L,
        category: TaskCategoryTab? = null
    ): Intent {
        return Intent(context.applicationContext, MainActivity::class.java).apply {
            action = ACTION_OPEN_TASKS_FROM_WIDGET
            data = Uri.parse(
                when {
                    taskId > 0L -> "linkup://tasks/widget/$taskId"
                    category != null -> "linkup://tasks/widget/category/${category.name.lowercase()}"
                    else -> "linkup://tasks/widget/all"
                }
            )
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TASKS_PAGE, true)
            if (taskId > 0L) {
                putExtra(EXTRA_TASK_ID, taskId)
            }
            if (category != null) {
                putExtra(EXTRA_TASK_CATEGORY, category.name)
            }
        }
    }

    fun createOpenTasksPendingIntent(
        context: Context,
        taskId: Long = -1L,
        category: TaskCategoryTab? = null
    ): PendingIntent {
        val reqCode = when {
            taskId > 0L -> REQ_OPEN_TASKS_BASE + 1 + ((taskId and 0x0FFFL).toInt())
            category != null -> REQ_OPEN_TASKS_BASE + 5_000 + category.ordinal
            else -> REQ_OPEN_TASKS_BASE
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            reqCode,
            createOpenTasksIntent(context, taskId, category),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createOpenSubscriptionIntent(context: Context): Intent {
        return Intent(context.applicationContext, MainActivity::class.java).apply {
            action = ACTION_OPEN_SUBSCRIPTION_FROM_WIDGET
            data = Uri.parse("linkup://subscription/widget")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_SUBSCRIPTION_PAGE, true)
        }
    }

    fun createOpenSubscriptionPendingIntent(context: Context): PendingIntent {
        return PendingIntent.getActivity(
            context.applicationContext,
            REQ_OPEN_SUBSCRIPTION,
            createOpenSubscriptionIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createQuickAddIntent(
        context: Context,
        selectedDateEpochDay: Long? = null
    ): Intent {
        return Intent(context.applicationContext, TaskQuickAddActivity::class.java).apply {
            action = TaskQuickAddActivity.ACTION_QUICK_ADD_FROM_WIDGET
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (selectedDateEpochDay != null) {
                putExtra(EXTRA_PRESELECTED_DATE_EPOCH_DAY, selectedDateEpochDay)
            }
        }
    }

    fun createQuickAddPendingIntent(
        context: Context,
        selectedDateEpochDay: Long? = null
    ): PendingIntent {
        return PendingIntent.getActivity(
            context.applicationContext,
            REQ_QUICK_ADD,
            createQuickAddIntent(context, selectedDateEpochDay),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createToggleTaskIntent(context: Context, taskId: Long): Intent {
        return Intent(context.applicationContext, TasksWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_TASK_FROM_WIDGET
            data = Uri.parse("linkup://tasks_widget/toggle/$taskId")
            putExtra(EXTRA_TASK_ID, taskId)
        }
    }

    fun createToggleTaskPendingIntent(context: Context, taskId: Long): PendingIntent {
        val reqCode = REQ_TOGGLE_TASK_BASE + ((taskId and 0x3FFFL).toInt())
        return PendingIntent.getBroadcast(
            context.applicationContext,
            reqCode,
            createToggleTaskIntent(context, taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createWidgetActionPendingIntent(
        context: Context,
        action: String,
        appWidgetId: Int,
        reqCode: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, TasksWidgetProvider::class.java).apply {
            this.action = action
            data = Uri.parse("linkup://tasks_widget/action/$action/$appWidgetId")
            putExtra(EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createItemClickTemplatePendingIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, TasksWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_ITEM_CLICK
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

    fun refreshAllWidgetsAsync(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { updateAllWidgetsSync(appContext) }
        }
    }

    fun buildRemoteViews(
        context: Context,
        tasks: List<TaskItem>,
        nowMillis: Long = System.currentTimeMillis(),
        options: Bundle? = null,
        config: TasksWidgetConfig = TasksWidgetPrefs.getConfig(context),
        isPremiumActive: Boolean = VaultManager(context.applicationContext).isPremiumActive(),
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    ): RemoteViews {
        val appContext = context.applicationContext
        val locCtx = LocaleHelper.withPersistedLocale(appContext)
        val locale = LocaleHelper.toLocale(LocaleHelper.getPersistedLanguageTag(appContext))
        val views = RemoteViews(appContext.packageName, R.layout.widget_linkup_tasks)
        val tokens = LinkUpWidgetTheme.resolve(appContext)

        views.setImageViewBitmap(
            R.id.tasks_widget_bg_image,
            LinkUpWidgetTheme.getOrCreateGlassBitmap(
                tokens = tokens,
                variant = "tasks_root",
                widthPx = 440,
                heightPx = 560,
                cornerRadiusPx = 30f
            )
        )
        views.setTextColor(R.id.tasks_widget_title, tokens.textPrimary)
        views.setTextColor(R.id.tasks_widget_date, tokens.textSecondary)
        views.setTextColor(R.id.tasks_widget_selected_date_label, tokens.textPrimary)
        views.setTextColor(R.id.tasks_widget_pending_badge, tokens.badgeTextColor)
        views.setTextColor(R.id.tasks_widget_today_btn, tokens.accentColor)
        views.setTextColor(R.id.tasks_widget_progress_percent, tokens.accentColor)
        views.setTextColor(R.id.tasks_widget_progress_counts, tokens.textSecondary)
        views.setTextColor(R.id.tasks_widget_empty_title, tokens.textPrimary)
        views.setTextColor(R.id.tasks_widget_empty_subtitle, tokens.textSecondary)
        views.setTextColor(R.id.tasks_widget_footer_hint, tokens.accentColor)
        views.setInt(R.id.tasks_widget_divider, "setBackgroundColor", tokens.dividerColor)
        views.setInt(R.id.tasks_widget_prev_date_btn, "setColorFilter", tokens.iconTintColor)
        views.setInt(R.id.tasks_widget_next_date_btn, "setColorFilter", tokens.iconTintColor)
        views.setInt(R.id.tasks_widget_refresh_button, "setColorFilter", tokens.iconTintColor)

        val sizeClass = TasksWidgetPrefs.classifySize(options)
        val selectedDate = TasksWidgetPrefs.getSelectedDate(appContext, appWidgetId)
        val todayDate = TaskDateTimeHelper.localDateOf(nowMillis)
        val dayTasks = TaskDateTimeHelper.selectTasksForDate(tasks, selectedDate)
        val dayStats = TaskDateTimeHelper.summarizeForDate(tasks, selectedDate, nowMillis)
        val globalSummary = TaskDateTimeHelper.summarize(tasks, nowMillis)

        views.setTextViewText(R.id.tasks_widget_title, locCtx.getString(R.string.tasks_title))
        views.setTextViewText(
            R.id.tasks_widget_date,
            TaskDateTimeHelper.formatTodayHeader(nowMillis, locale)
        )
        views.setViewVisibility(
            R.id.tasks_widget_date,
            if (sizeClass == TasksWidgetSizeClass.SMALL) View.GONE else View.VISIBLE
        )

        views.setTextViewText(
            R.id.tasks_widget_selected_date_label,
            TaskDateTimeHelper.formatSelectedDateShort(locCtx, selectedDate, todayDate, locale)
        )
        views.setTextViewText(
            R.id.tasks_widget_today_btn,
            locCtx.getString(R.string.tasks_nav_today_btn)
        )
        views.setViewVisibility(
            R.id.tasks_widget_today_btn,
            if (selectedDate == todayDate) View.GONE else View.VISIBLE
        )

        val badgeText = when {
            dayStats.remainingCount > 0 -> locCtx.getString(R.string.explore_tasks_pending, dayStats.remainingCount)
            dayStats.totalCount > 0 -> locCtx.getString(R.string.tasks_widget_all_done)
            else -> locCtx.getString(R.string.tasks_widget_zero_pending)
        }
        views.setTextViewText(R.id.tasks_widget_pending_badge, badgeText)

        // Optional Progress Bar
        if (config.showProgressBar) {
            views.setViewVisibility(R.id.tasks_widget_progress_container, View.VISIBLE)
            views.setProgressBar(
                R.id.tasks_widget_progress_bar,
                100,
                dayStats.completionPercent,
                false
            )
            views.setTextViewText(
                R.id.tasks_widget_progress_percent,
                "${dayStats.completionPercent}%"
            )
            if (sizeClass == TasksWidgetSizeClass.SMALL) {
                views.setViewVisibility(R.id.tasks_widget_progress_counts, View.GONE)
            } else {
                views.setViewVisibility(R.id.tasks_widget_progress_counts, View.VISIBLE)
                views.setTextViewText(
                    R.id.tasks_widget_progress_counts,
                    locCtx.getString(
                        R.string.tasks_widget_done_left,
                        dayStats.completedCount,
                        dayStats.remainingCount
                    )
                )
            }
        } else {
            views.setViewVisibility(R.id.tasks_widget_progress_container, View.GONE)
        }

        val openTasksPi = createOpenTasksPendingIntent(appContext)
        val openSubPi = createOpenSubscriptionPendingIntent(appContext)
        val quickAddPi = createQuickAddPendingIntent(appContext, selectedDate.toEpochDay())

        val headerClickPi = if (isPremiumActive) openTasksPi else openSubPi
        val actionAddPi = if (isPremiumActive) quickAddPi else openSubPi

        views.setOnClickPendingIntent(R.id.tasks_widget_header_row, headerClickPi)
        views.setOnClickPendingIntent(R.id.tasks_widget_brand_logo, headerClickPi)
        views.setOnClickPendingIntent(R.id.tasks_widget_title, headerClickPi)
        views.setOnClickPendingIntent(R.id.tasks_widget_progress_container, headerClickPi)
        views.setOnClickPendingIntent(R.id.tasks_widget_footer_hint, headerClickPi)
        views.setOnClickPendingIntent(R.id.tasks_widget_add_button, actionAddPi)
        views.setImageViewResource(
            R.id.tasks_widget_add_button,
            if (isPremiumActive) R.drawable.ic_widget_add_plus else R.drawable.ic_widget_lock
        )

        val safeWidgetId = if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) 0 else appWidgetId
        views.setOnClickPendingIntent(
            R.id.tasks_widget_prev_date_btn,
            createWidgetActionPendingIntent(
                appContext,
                ACTION_WIDGET_PREV_DATE,
                appWidgetId,
                REQ_DATE_NAV_BASE + (safeWidgetId * 4)
            )
        )
        views.setOnClickPendingIntent(
            R.id.tasks_widget_next_date_btn,
            createWidgetActionPendingIntent(
                appContext,
                ACTION_WIDGET_NEXT_DATE,
                appWidgetId,
                REQ_DATE_NAV_BASE + (safeWidgetId * 4) + 1
            )
        )
        views.setOnClickPendingIntent(
            R.id.tasks_widget_today_btn,
            createWidgetActionPendingIntent(
                appContext,
                ACTION_WIDGET_TODAY_DATE,
                appWidgetId,
                REQ_DATE_NAV_BASE + (safeWidgetId * 4) + 2
            )
        )
        views.setOnClickPendingIntent(
            R.id.tasks_widget_refresh_button,
            createWidgetActionPendingIntent(
                appContext,
                ACTION_WIDGET_REFRESH,
                appWidgetId,
                REQ_REFRESH_BASE + (safeWidgetId and 0x0FFF)
            )
        )

        if (isPremiumActive) {
            views.setViewVisibility(R.id.tasks_widget_locked_banner, View.GONE)
        } else {
            views.setViewVisibility(R.id.tasks_widget_locked_banner, View.VISIBLE)
            views.setTextViewText(
                R.id.tasks_widget_locked_text,
                locCtx.getString(R.string.tasks_widget_locked_banner)
            )
            views.setOnClickPendingIntent(R.id.tasks_widget_locked_banner, openSubPi)
        }

        // Scrollable RemoteViews ListView + Empty State
        val adapterIntent = Intent(appContext, TasksWidgetRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse("linkup://tasks_widget/adapter/$appWidgetId")
        }
        views.setRemoteAdapter(R.id.tasks_widget_listview, adapterIntent)
        views.setViewVisibility(
            R.id.tasks_widget_listview,
            if (dayTasks.isEmpty()) View.GONE else View.VISIBLE
        )
        views.setViewVisibility(
            R.id.tasks_widget_empty_state,
            if (dayTasks.isEmpty()) View.VISIBLE else View.GONE
        )
        views.setPendingIntentTemplate(
            R.id.tasks_widget_listview,
            createItemClickTemplatePendingIntent(appContext, appWidgetId)
        )

        views.setTextViewText(R.id.tasks_widget_empty_title, locCtx.getString(R.string.tasks_empty_for_date))
        views.setTextViewText(R.id.tasks_widget_empty_subtitle, locCtx.getString(R.string.tasks_widget_empty_subtitle))
        views.setOnClickPendingIntent(R.id.tasks_widget_empty_state, actionAddPi)

        if (sizeClass == TasksWidgetSizeClass.SMALL) {
            views.setViewVisibility(R.id.tasks_widget_footer_hint, View.GONE)
        } else {
            views.setViewVisibility(R.id.tasks_widget_footer_hint, View.VISIBLE)
            val footerText = when {
                !isPremiumActive -> locCtx.getString(R.string.tasks_widget_locked_banner)
                dayTasks.isNotEmpty() -> "${dayTasks.size} • ${locCtx.getString(R.string.tasks_widget_open_tasks_hint)}"
                sizeClass == TasksWidgetSizeClass.LARGE && globalSummary.upcomingCount > 0 ->
                    locCtx.getString(R.string.tasks_widget_upcoming_open, globalSummary.upcomingCount)
                else -> locCtx.getString(R.string.tasks_widget_open_tasks_hint)
            }
            views.setTextViewText(R.id.tasks_widget_footer_hint, footerText)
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

        val tasks = TaskRepository.getInstance(appContext).getAllTasksSync()
        val isPremiumActive = VaultManager(appContext).isPremiumActive()
        val nowMillis = System.currentTimeMillis()
        for (widgetId in ids) {
            val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
            val config = TasksWidgetPrefs.getConfig(appContext, widgetId)
            val views = buildRemoteViews(
                context = appContext,
                tasks = tasks,
                nowMillis = nowMillis,
                options = options,
                config = config,
                isPremiumActive = isPremiumActive,
                appWidgetId = widgetId
            )
            synchronized(widgetUpdateLock) {
                runCatching {
                    manager.updateAppWidget(widgetId, views)
                    manager.notifyAppWidgetViewDataChanged(widgetId, R.id.tasks_widget_listview)
                }.onFailure { err ->
                    android.util.Log.e("TasksWidgetUpdater", "Failed updating widget $widgetId", err)
                }
            }
        }
    }
}
