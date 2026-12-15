package com.example.data.model

import android.content.Context
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.example.R
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

enum class TaskPriority(val label: String, @StringRes val labelRes: Int, val sortWeight: Int) {
    LOW("Low", R.string.tasks_priority_low, 1),
    MEDIUM("Medium", R.string.tasks_priority_medium, 2),
    HIGH("High", R.string.tasks_priority_high, 3);

    companion object {
        fun fromRaw(raw: String?): TaskPriority {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
        }
    }
}

enum class TaskRepeatRule(val label: String, @StringRes val labelRes: Int) {
    NONE("No repeat", R.string.tasks_repeat_none),
    DAILY("Daily", R.string.tasks_repeat_daily),
    WEEKLY("Weekly", R.string.tasks_repeat_weekly),
    MONTHLY("Monthly", R.string.tasks_repeat_monthly),
    CUSTOM("Custom", R.string.tasks_repeat_custom);

    companion object {
        fun fromRaw(raw: String?): TaskRepeatRule {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
        }
    }
}

enum class TaskNotificationSound(
    val id: String,
    @StringRes val labelRes: Int,
    @RawRes val rawResId: Int
) {
    AURORA_PING("aurora_ping", R.string.tasks_notif_sound_aurora, R.raw.aurora_ping),
    NEON_PULSE("neon_pulse", R.string.tasks_notif_sound_neon, R.raw.neon_pulse),
    GOLDEN_BELL("golden_bell", R.string.tasks_notif_sound_golden, R.raw.golden_bell),
    PRIORITY_ALERT("priority_alert", R.string.tasks_notif_sound_priority, R.raw.priority_alert),
    SILENT("silent", R.string.tasks_notif_sound_silent, 0);

    companion object {
        fun fromId(raw: String?): TaskNotificationSound? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
        }

        fun fromIdOrDefault(raw: String?, fallback: TaskNotificationSound): TaskNotificationSound {
            return fromId(raw) ?: fallback
        }
    }
}

enum class TaskCategoryTab(val label: String, @StringRes val labelRes: Int) {
    ALL("All Tasks", R.string.tasks_tab_all),
    TODAY("Today", R.string.tasks_tab_today),
    UPCOMING("Upcoming", R.string.tasks_tab_upcoming),
    COMPLETED("Completed", R.string.tasks_tab_completed)
}

data class TaskItem(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val dueAtMillis: Long,
    val hasDueTime: Boolean = true,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val reminderEnabled: Boolean = false,
    val reminderAtMillis: Long? = null,
    val lastNotifiedTriggerMillis: Long? = null,
    val repeatRule: TaskRepeatRule = TaskRepeatRule.NONE,
    val repeatIntervalDays: Int = 1,
    val customSoundId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class TasksWidgetSizeClass {
    SMALL,
    MEDIUM,
    LARGE
}

data class DailyTaskStats(
    val date: LocalDate,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val remainingCount: Int = 0,
    val overdueCount: Int = 0,
    val completionProgress: Float = 0f,
    val completionPercent: Int = 0,
    val highPriorityRemaining: Int = 0,
    val mediumPriorityRemaining: Int = 0,
    val lowPriorityRemaining: Int = 0,
    val isAllDone: Boolean = false
)

data class TaskSummaryStats(
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val completedCount: Int = 0,
    val overdueCount: Int = 0,
    val completionProgress: Float = 0f,
    val nextUpcomingTask: TaskItem? = null,
    val todayTotalCount: Int = 0,
    val todayCompletedCount: Int = 0,
    val todayRemainingCount: Int = 0,
    val dailyCompletionProgress: Float = 0f,
    val dailyCompletionPercent: Int = 0,
    val upcomingCount: Int = 0
)

object TaskDateTimeHelper {

    private val canonicalTaskComparator = Comparator<TaskItem> { a, b ->
        // 1. Incomplete tasks ALWAYS above completed tasks
        if (a.isCompleted != b.isCompleted) {
            return@Comparator if (a.isCompleted) 1 else -1
        }
        if (!a.isCompleted) {
            // 2. Incomplete: Priority DESC (HIGH -> MEDIUM -> LOW)
            val priorityCmp = b.priority.sortWeight.compareTo(a.priority.sortWeight)
            if (priorityCmp != 0) return@Comparator priorityCmp
            // 3. Timed tasks before Anytime tasks
            if (a.hasDueTime != b.hasDueTime) {
                return@Comparator if (a.hasDueTime) -1 else 1
            }
            // 4. Scheduled due timestamp ASC
            val dueCmp = a.dueAtMillis.compareTo(b.dueAtMillis)
            if (dueCmp != 0) return@Comparator dueCmp
            // 5. Original creation order tie-breaker
            val createdCmp = a.createdAtMillis.compareTo(b.createdAtMillis)
            if (createdCmp != 0) return@Comparator createdCmp
            a.id.compareTo(b.id)
        } else {
            // Completed: Most recently completed FIRST (reverse completion order)
            val aDone = a.completedAtMillis ?: a.updatedAtMillis
            val bDone = b.completedAtMillis ?: b.updatedAtMillis
            val doneCmp = bDone.compareTo(aDone)
            if (doneCmp != 0) return@Comparator doneCmp
            val updatedCmp = b.updatedAtMillis.compareTo(a.updatedAtMillis)
            if (updatedCmp != 0) return@Comparator updatedCmp
            b.id.compareTo(a.id)
        }
    }

    /**
     * Canonical organization shared identically across TasksScreen, Explore widget,
     * and Android Home-Screen widget.
     */
    fun organizeTasks(tasks: List<TaskItem>): List<TaskItem> {
        if (tasks.size <= 1) return tasks
        return tasks.sortedWith(canonicalTaskComparator)
    }

    fun selectTasksForDate(
        tasks: List<TaskItem>,
        selectedDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        return organizeTasks(
            tasks.filter { localDateOf(it.dueAtMillis, zoneId) == selectedDate }
        )
    }

    fun summarizeForDate(
        tasks: List<TaskItem>,
        selectedDate: LocalDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyTaskStats {
        val dayTasks = tasks.filter { localDateOf(it.dueAtMillis, zoneId) == selectedDate }
        val total = dayTasks.size
        val completed = dayTasks.count { it.isCompleted }
        val remainingTasks = dayTasks.filter { !it.isCompleted }
        val remaining = remainingTasks.size
        val overdue = remainingTasks.count { isOverdue(it, nowMillis, zoneId) }
        val progress = if (total > 0) completed.toFloat() / total.toFloat() else 0f
        val percent = (progress * 100f).toInt().coerceIn(0, 100)
        return DailyTaskStats(
            date = selectedDate,
            totalCount = total,
            completedCount = completed,
            remainingCount = remaining,
            overdueCount = overdue,
            completionProgress = progress,
            completionPercent = percent,
            highPriorityRemaining = remainingTasks.count { it.priority == TaskPriority.HIGH },
            mediumPriorityRemaining = remainingTasks.count { it.priority == TaskPriority.MEDIUM },
            lowPriorityRemaining = remainingTasks.count { it.priority == TaskPriority.LOW },
            isAllDone = total > 0 && remaining == 0
        )
    }

    fun moveTaskDueToDate(
        task: TaskItem,
        targetDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TaskItem {
        val currentZoned = Instant.ofEpochMilli(task.dueAtMillis).atZone(zoneId)
        val newDueMillis = ZonedDateTime.of(
            targetDate,
            if (task.hasDueTime) currentZoned.toLocalTime() else LocalTime.of(23, 59),
            zoneId
        ).toInstant().toEpochMilli()
        val delta = newDueMillis - task.dueAtMillis
        val newReminder = if (task.reminderEnabled) {
            val base = task.reminderAtMillis ?: task.dueAtMillis
            base + delta
        } else {
            null
        }
        return task.copy(
            dueAtMillis = newDueMillis,
            reminderAtMillis = newReminder
        )
    }

    fun localDateOf(
        millis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }

    fun defaultDueAtMillisForDate(
        date: LocalDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = localDateOf(nowMillis, zoneId)
        return if (date == today) {
            defaultDueAtMillisForToday(nowMillis, zoneId)
        } else {
            combineLocalDateAndTime(date, 9, 0, zoneId)
        }
    }

    fun defaultDueAtMillisForToday(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val candidate = now.plusHours(1).withSecond(0).withNano(0)
        return if (candidate.toLocalDate() == now.toLocalDate()) {
            candidate.toInstant().toEpochMilli()
        } else {
            now.toLocalDate().atTime(23, 59).atZone(zoneId).toInstant().toEpochMilli()
        }
    }

    fun combineLocalDateAndTime(
        date: LocalDate,
        hour: Int,
        minute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return ZonedDateTime.of(date, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)), zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun isToday(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        return localDateOf(task.dueAtMillis, zoneId) == localDateOf(nowMillis, zoneId)
    }

    fun isOverdue(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (task.isCompleted) return false
        return if (task.hasDueTime) {
            task.dueAtMillis < nowMillis
        } else {
            localDateOf(task.dueAtMillis, zoneId).isBefore(localDateOf(nowMillis, zoneId))
        }
    }

    fun isUpcoming(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (task.isCompleted) return false
        val today = localDateOf(nowMillis, zoneId)
        val dueDate = localDateOf(task.dueAtMillis, zoneId)
        return dueDate.isAfter(today) || (dueDate == today && !isOverdue(task, nowMillis, zoneId))
    }

    fun filterByCategory(
        tasks: List<TaskItem>,
        category: TaskCategoryTab,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        val filtered = when (category) {
            TaskCategoryTab.ALL -> tasks
            TaskCategoryTab.TODAY -> tasks.filter { isToday(it, nowMillis, zoneId) }
            TaskCategoryTab.UPCOMING -> tasks.filter { isUpcoming(it, nowMillis, zoneId) }
            TaskCategoryTab.COMPLETED -> tasks.filter { it.isCompleted }
        }
        return organizeTasks(filtered)
    }

    fun sortTasks(
        tasks: List<TaskItem>,
        @Suppress("UNUSED_PARAMETER") nowMillis: Long = System.currentTimeMillis(),
        @Suppress("UNUSED_PARAMETER") zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        return organizeTasks(tasks)
    }

    fun selectTodayDashboardTasks(
        tasks: List<TaskItem>,
        maxItems: Int = Int.MAX_VALUE,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        val organized = organizeTasks(
            tasks.filter { isToday(it, nowMillis, zoneId) || isOverdue(it, nowMillis, zoneId) }
        )
        return if (maxItems == Int.MAX_VALUE) organized else organized.take(maxItems.coerceAtLeast(1))
    }

    fun selectUpcomingPreviewTasks(
        tasks: List<TaskItem>,
        maxItems: Int = 2,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        val today = localDateOf(nowMillis, zoneId)
        return tasks.filter {
            !it.isCompleted && localDateOf(it.dueAtMillis, zoneId).isAfter(today)
        }.sortedWith(
            compareBy<TaskItem>(
                { it.dueAtMillis },
                { -it.priority.sortWeight },
                { it.id }
            )
        ).take(maxItems.coerceAtLeast(1))
    }

    fun summarize(
        tasks: List<TaskItem>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TaskSummaryStats {
        val total = tasks.size
        val completed = tasks.count { it.isCompleted }
        val pendingList = tasks.filter { !it.isCompleted }
        val overdue = pendingList.count { isOverdue(it, nowMillis, zoneId) }
        val progress = if (total > 0) completed.toFloat() / total.toFloat() else 0f

        val todayTasks = tasks.filter { isToday(it, nowMillis, zoneId) }
        val todayTotal = todayTasks.size
        val todayCompleted = todayTasks.count { it.isCompleted }
        val todayRemaining = todayTotal - todayCompleted
        val dailyProgress = when {
            todayTotal > 0 -> todayCompleted.toFloat() / todayTotal.toFloat()
            total > 0 -> progress
            else -> 0f
        }
        val dailyPercent = (dailyProgress * 100f).toInt().coerceIn(0, 100)
        val upcomingCount = tasks.count { isUpcoming(it, nowMillis, zoneId) }

        val upcomingFuture = pendingList
            .filter { !isOverdue(it, nowMillis, zoneId) }
            .minWithOrNull(compareBy<TaskItem>({ it.dueAtMillis }, { -it.priority.sortWeight }))
        val nextTask = upcomingFuture ?: pendingList.minWithOrNull(
            compareBy<TaskItem>({ it.dueAtMillis }, { -it.priority.sortWeight })
        )
        return TaskSummaryStats(
            totalCount = total,
            pendingCount = pendingList.size,
            completedCount = completed,
            overdueCount = overdue,
            completionProgress = progress,
            nextUpcomingTask = nextTask,
            todayTotalCount = todayTotal,
            todayCompletedCount = todayCompleted,
            todayRemainingCount = todayRemaining,
            dailyCompletionProgress = dailyProgress,
            dailyCompletionPercent = dailyPercent,
            upcomingCount = upcomingCount
        )
    }

    fun selectWidgetDisplayTasks(
        tasks: List<TaskItem>,
        selectedDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        return selectTasksForDate(tasks, selectedDate, zoneId)
    }

    fun selectWidgetDisplayTasks(
        tasks: List<TaskItem>,
        @Suppress("UNUSED_PARAMETER") maxItems: Int = Int.MAX_VALUE,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        val today = localDateOf(nowMillis, zoneId)
        val todayList = selectTasksForDate(tasks, today, zoneId)
        return if (maxItems == Int.MAX_VALUE) todayList else todayList.take(maxItems.coerceAtLeast(1))
    }

    fun nextOccurrenceMillis(
        baseMillis: Long,
        repeatRule: TaskRepeatRule,
        repeatIntervalDays: Int = 1,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (repeatRule == TaskRepeatRule.NONE) return null
        val zoned = Instant.ofEpochMilli(baseMillis).atZone(zoneId)
        val next = when (repeatRule) {
            TaskRepeatRule.DAILY -> zoned.plusDays(1)
            TaskRepeatRule.WEEKLY -> zoned.plusWeeks(1)
            TaskRepeatRule.MONTHLY -> zoned.plusMonths(1)
            TaskRepeatRule.CUSTOM -> zoned.plusDays(repeatIntervalDays.coerceAtLeast(1).toLong())
            TaskRepeatRule.NONE -> return null
        }
        return next.toInstant().toEpochMilli()
    }

    fun buildNextRecurringTask(
        completedTask: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TaskItem? {
        val nextDue = nextOccurrenceMillis(
            baseMillis = completedTask.dueAtMillis,
            repeatRule = completedTask.repeatRule,
            repeatIntervalDays = completedTask.repeatIntervalDays,
            zoneId = zoneId
        ) ?: return null
        val delta = nextDue - completedTask.dueAtMillis
        val nextReminder = if (completedTask.reminderEnabled) {
            val baseReminder = completedTask.reminderAtMillis ?: completedTask.dueAtMillis
            baseReminder + delta
        } else {
            null
        }
        return completedTask.copy(
            id = 0L,
            dueAtMillis = nextDue,
            isCompleted = false,
            completedAtMillis = null,
            reminderAtMillis = nextReminder,
            lastNotifiedTriggerMillis = null,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    fun formatSelectedDateLabel(
        context: Context,
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
        locale: Locale = Locale.getDefault()
    ): String {
        val fullDate = date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale))
        return when (date) {
            today -> "${context.getString(R.string.tasks_date_today)} • $fullDate"
            today.plusDays(1) -> "${context.getString(R.string.tasks_date_tomorrow)} • $fullDate"
            today.minusDays(1) -> "${context.getString(R.string.tasks_date_yesterday)} • $fullDate"
            else -> fullDate
        }
    }

    fun formatSelectedDateShort(
        context: Context,
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
        locale: Locale = Locale.getDefault()
    ): String {
        val shortDate = date.format(DateTimeFormatter.ofPattern("MMM d", locale))
        return when (date) {
            today -> "${context.getString(R.string.tasks_date_today)} • $shortDate"
            today.plusDays(1) -> "${context.getString(R.string.tasks_date_tomorrow)} • $shortDate"
            today.minusDays(1) -> "${context.getString(R.string.tasks_date_yesterday)} • $shortDate"
            else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
        }
    }

    fun formatRepeatLabel(context: Context, task: TaskItem): String {
        return if (task.repeatRule == TaskRepeatRule.CUSTOM) {
            context.getString(R.string.tasks_repeat_custom_every_fmt, task.repeatIntervalDays.coerceAtLeast(1))
        } else {
            context.getString(task.repeatRule.labelRes)
        }
    }

    fun formatDueSummary(
        context: Context,
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val today = localDateOf(nowMillis, zoneId)
        val dueDate = localDateOf(task.dueAtMillis, zoneId)
        val datePart = when (dueDate) {
            today -> context.getString(R.string.tasks_date_today)
            today.plusDays(1) -> context.getString(R.string.tasks_date_tomorrow)
            today.minusDays(1) -> context.getString(R.string.tasks_date_yesterday)
            else -> SimpleDateFormat("EEE, MMM d", locale).format(Date(task.dueAtMillis))
        }
        return if (task.hasDueTime) {
            val timePart = SimpleDateFormat("h:mm a", locale).format(Date(task.dueAtMillis))
            "$datePart • $timePart"
        } else {
            datePart
        }
    }

    fun formatDueSummary(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val today = localDateOf(nowMillis, zoneId)
        val dueDate = localDateOf(task.dueAtMillis, zoneId)
        val datePart = when (dueDate) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> SimpleDateFormat("EEE, MMM d", locale).format(Date(task.dueAtMillis))
        }
        return if (task.hasDueTime) {
            val timePart = SimpleDateFormat("h:mm a", locale).format(Date(task.dueAtMillis))
            "$datePart • $timePart"
        } else {
            datePart
        }
    }

    fun formatTimeOnly(
        context: Context,
        task: TaskItem,
        locale: Locale = Locale.getDefault()
    ): String {
        return if (task.hasDueTime) {
            SimpleDateFormat("h:mm a", locale).format(Date(task.dueAtMillis))
        } else {
            context.getString(R.string.tasks_time_anytime)
        }
    }

    fun formatTimeOnly(
        task: TaskItem,
        locale: Locale = Locale.getDefault()
    ): String {
        return if (task.hasDueTime) {
            SimpleDateFormat("h:mm a", locale).format(Date(task.dueAtMillis))
        } else {
            "Anytime"
        }
    }

    fun formatTodayHeader(
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault()
    ): String {
        return SimpleDateFormat("EEEE, MMM d", locale).format(Date(nowMillis))
    }
}
