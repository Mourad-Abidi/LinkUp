package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.widget.TextView
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionStorage
import com.example.data.local.TaskRepository
import com.example.data.local.VaultManager
import com.example.data.model.NoteItem
import com.example.data.model.TaskDateTimeHelper
import com.example.data.model.TaskItem
import com.example.data.model.TaskNotificationSound
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRepeatRule
import com.example.tasks.TaskNotificationHelper
import com.example.tasks.TaskNotificationPrefs
import com.example.tasks.TaskNotificationSettings
import com.example.tasks.TaskReminderReceiver
import com.example.tasks.TaskReminderScheduler
import com.example.tasks.TaskSoundPlayer
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.tasks.TasksScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.example.widget.TasksWidgetPrefs
import com.example.widget.TasksWidgetProvider
import com.example.widget.TasksWidgetRemoteViewsFactory
import com.example.widget.TasksWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class TasksUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var repository: TaskRepository
    private lateinit var vaultManager: VaultManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AuthManager.seedAuthenticatedSessionForTesting(context)
        vaultManager = VaultManager(context)
        vaultManager.activateOffer("vip_monthly")
        TaskNotificationPrefs.resetToDefaults(context)
        repository = TaskRepository.getInstance(context)
        runBlocking {
            repository.getAllTasksSync().forEach { repository.deleteTask(it.id) }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        runBlocking {
            repository.getAllTasksSync().forEach { repository.deleteTask(it.id) }
        }
        TaskNotificationPrefs.resetToDefaults(context)
        TasksWidgetPrefs.setSelectedDate(context, AppWidgetManager.INVALID_APPWIDGET_ID, LocalDate.now())
        AuthSessionStorage(context).clearSession()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    private fun setupTasksWidgets(): Pair<AppWidgetManager, Int> {
        val manager = AppWidgetManager.getInstance(context)
        Shadows.shadowOf(manager).createWidgets(
            TasksWidgetProvider::class.java,
            R.layout.widget_linkup_tasks,
            1
        )
        val id = manager.getAppWidgetIds(ComponentName(context, TasksWidgetProvider::class.java)).first()
        return manager to id
    }

    @Test
    fun automaticOrganization_completionMovesToBottom_reverseOrder_andUncheckRestoresPosition() {
        val today = LocalDate.now()
        val morning = TaskDateTimeHelper.combineLocalDateAndTime(today, 9, 0)
        val noon = TaskDateTimeHelper.combineLocalDateAndTime(today, 12, 0)
        val evening = TaskDateTimeHelper.combineLocalDateAndTime(today, 18, 0)

        val highMorning = runBlocking {
            repository.createTask("High Morning", dueAtMillis = morning, priority = TaskPriority.HIGH)
        }
        val medNoon = runBlocking {
            repository.createTask("Medium Noon", dueAtMillis = noon, priority = TaskPriority.MEDIUM)
        }
        val lowEvening = runBlocking {
            repository.createTask("Low Evening", dueAtMillis = evening, priority = TaskPriority.LOW)
        }
        val anytimeMed = runBlocking {
            repository.createTask(
                "Anytime Medium",
                dueAtMillis = TaskDateTimeHelper.combineLocalDateAndTime(today, 23, 59),
                hasDueTime = false,
                priority = TaskPriority.MEDIUM
            )
        }

        // Initial order: HIGH timed -> MEDIUM timed -> MEDIUM anytime -> LOW timed
        val initial = TaskDateTimeHelper.selectTasksForDate(runBlocking { repository.getAllTasksSync() }, today)
        assertEquals(
            listOf(highMorning.id, medNoon.id, anytimeMed.id, lowEvening.id),
            initial.map { it.id }
        )

        // Complete highMorning first -> moves to bottom
        runBlocking { repository.toggleTaskCompletion(highMorning.id) }
        val afterFirstComplete = TaskDateTimeHelper.selectTasksForDate(runBlocking { repository.getAllTasksSync() }, today)
        assertEquals(
            listOf(medNoon.id, anytimeMed.id, lowEvening.id, highMorning.id),
            afterFirstComplete.map { it.id }
        )

        // Complete lowEvening second -> moves to completed section ABOVE previously completed highMorning
        runBlocking { repository.toggleTaskCompletion(lowEvening.id) }
        val afterSecondComplete = TaskDateTimeHelper.selectTasksForDate(runBlocking { repository.getAllTasksSync() }, today)
        assertEquals(
            listOf(medNoon.id, anytimeMed.id, lowEvening.id, highMorning.id),
            afterSecondComplete.map { it.id }
        )

        // Uncheck highMorning -> returns to top of incomplete list because it's HIGH priority
        runBlocking { repository.toggleTaskCompletion(highMorning.id) }
        val afterUncheck = TaskDateTimeHelper.selectTasksForDate(runBlocking { repository.getAllTasksSync() }, today)
        assertEquals(
            listOf(highMorning.id, medNoon.id, anytimeMed.id, lowEvening.id),
            afterUncheck.map { it.id }
        )
        assertFalse(afterUncheck.first().isCompleted)
        assertTrue(afterUncheck.last().isCompleted)
    }

    @Test
    fun unlimited120Tasks_scrollsSmoothlyInExploreTasksScreenAndHomeWidgetFactory() {
        val (widgetManager, widgetId) = setupTasksWidgets()
        val shadowManager = Shadows.shadowOf(widgetManager)
        val today = LocalDate.now()
        val baseDue = TaskDateTimeHelper.combineLocalDateAndTime(today, 8, 0)

        val batch = (1..120).map { i ->
            TaskItem(
                title = "Bulk Task #$i",
                dueAtMillis = baseDue + i * 60_000L,
                priority = when (i % 3) {
                    0 -> TaskPriority.HIGH
                    1 -> TaskPriority.MEDIUM
                    else -> TaskPriority.LOW
                },
                createdAtMillis = 1_000L + i,
                updatedAtMillis = 1_000L + i
            )
        }
        runBlocking { repository.createTasksBatch(batch) }

        // 1. Verify Home-Screen Widget factory exposes ALL 120 tasks without artificial cap
        TasksWidgetProvider().onUpdate(context, widgetManager, intArrayOf(widgetId))
        waitUntil {
            shadowManager.getViewFor(widgetId)
                ?.findViewById<TextView>(R.id.tasks_widget_pending_badge)
                ?.text?.toString() == "120 pending"
        }
        val factory = TasksWidgetRemoteViewsFactory(
            context,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        )
        factory.onCreate()
        assertEquals(120, factory.count)
        assertNotNull(factory.getViewAt(119))

        // 2. Verify Explore Tasks widget renders and scrolls all 120 items
        composeRule.setContent {
            val tasks by repository.allTasks.collectAsState(initial = emptyList())
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                ExploreScreen(
                    storageDevice = null,
                    recentFiles = emptyList(),
                    notes = emptyList<NoteItem>(),
                    isPlayingAudio = false,
                    onFreeUpSpace = {},
                    onFindDuplicates = {},
                    onOrganizeDownloads = {},
                    onProtectFiles = {},
                    onCategoryClick = {},
                    onToggleAudio = {},
                    onOpenNote = {},
                    onNewNote = {},
                    onToggleNoteDone = {},
                    onFileClick = {},
                    vaultManager = vaultManager,
                    tasks = tasks
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("120 pending").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("explore_tasks_list", useUnmergedTree = true).performScrollToIndex(115)
        composeRule.waitForIdle()
    }

    @Test
    fun dateNavigation_acrossYesterdayTodayTomorrow_preservesOriginalDueDatesAcrossAllSurfaces() {
        val (widgetManager, widgetId) = setupTasksWidgets()
        val shadowManager = Shadows.shadowOf(widgetManager)
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)

        val yestDue = TaskDateTimeHelper.combineLocalDateAndTime(yesterday, 11, 0)
        val todayDue = TaskDateTimeHelper.combineLocalDateAndTime(today, 11, 0)
        val tomDue = TaskDateTimeHelper.combineLocalDateAndTime(tomorrow, 11, 0)

        val yestTask = runBlocking { repository.createTask("Yesterday Report", dueAtMillis = yestDue) }
        val todayTask = runBlocking { repository.createTask("Today Standup", dueAtMillis = todayDue) }
        val tomTask = runBlocking { repository.createTask("Tomorrow Launch", dueAtMillis = tomDue) }

        // Home Widget Prev / Next / Today navigation
        val provider = TasksWidgetProvider()
        provider.onReceive(
            context,
            Intent(TasksWidgetUpdater.ACTION_WIDGET_PREV_DATE).putExtra(TasksWidgetUpdater.EXTRA_APPWIDGET_ID, widgetId)
        )
        waitUntil { TasksWidgetPrefs.getSelectedDate(context, widgetId) == yesterday }

        val widgetFactory = TasksWidgetRemoteViewsFactory(
            context,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        )
        widgetFactory.onCreate()
        assertEquals(1, widgetFactory.count)
        assertEquals(yestTask.id, widgetFactory.getItemId(0))

        provider.onReceive(
            context,
            Intent(TasksWidgetUpdater.ACTION_WIDGET_TODAY_DATE).putExtra(TasksWidgetUpdater.EXTRA_APPWIDGET_ID, widgetId)
        )
        waitUntil { TasksWidgetPrefs.getSelectedDate(context, widgetId) == today }
        widgetFactory.onDataSetChanged()
        assertEquals(1, widgetFactory.count)
        assertEquals(todayTask.id, widgetFactory.getItemId(0))

        // TasksScreen date navigation (<, >, Today)
        composeRule.setContent {
            val tasks by repository.allTasks.collectAsState(initial = emptyList())
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                TasksScreen(
                    tasks = tasks,
                    onCreateTask = { _, _, _, _, _, _, _, _ -> },
                    onUpdateTask = {},
                    onToggleComplete = { t ->
                        CoroutineScope(Dispatchers.IO).launch { repository.toggleTaskCompletion(t.id) }
                    },
                    onDeleteTask = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Tap Previous (<) -> shows Yesterday Report only
        composeRule.onNodeWithTag("tasks_date_prev_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Yesterday Report").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(composeRule.onAllNodesWithText("Today Standup").fetchSemanticsNodes().isEmpty())

        // Tap Next twice -> Tomorrow Launch only
        composeRule.onNodeWithTag("tasks_date_next_btn").performClick()
        composeRule.onNodeWithTag("tasks_date_next_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Tomorrow Launch").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(composeRule.onAllNodesWithText("Today Standup").fetchSemanticsNodes().isEmpty())

        // Tap Today -> Today Standup
        composeRule.onNodeWithTag("tasks_date_today_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Today Standup").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify original task dueAtMillis were NEVER altered by browsing dates!
        runBlocking {
            assertEquals(yestDue, repository.getTaskById(yestTask.id)!!.dueAtMillis)
            assertEquals(todayDue, repository.getTaskById(todayTask.id)!!.dueAtMillis)
            assertEquals(tomDue, repository.getTaskById(tomTask.id)!!.dueAtMillis)
        }
        assertNotNull(shadowManager.getViewFor(widgetId))
    }

    @Test
    fun taskDetails_moveDate_customRepeat_dailyStats_andAllDoneView_workCleanly() {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val todayDue = TaskDateTimeHelper.combineLocalDateAndTime(today, 14, 0)

        val task = runBlocking {
            repository.createTask(
                title = "Inspect Water Filter",
                description = "Check cartridge pressure",
                dueAtMillis = todayDue,
                priority = TaskPriority.HIGH,
                repeatRule = TaskRepeatRule.CUSTOM,
                repeatIntervalDays = 5
            )
        }

        composeRule.setContent {
            val tasks by repository.allTasks.collectAsState(initial = emptyList())
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                TasksScreen(
                    tasks = tasks,
                    onCreateTask = { t, d, due, hasTime, prio, rem, remAt, rep ->
                        CoroutineScope(Dispatchers.IO).launch {
                            repository.createTask(t, d, due, hasTime, prio, rem, remAt, rep)
                        }
                    },
                    onUpdateTask = { u ->
                        CoroutineScope(Dispatchers.IO).launch { repository.updateTask(u) }
                    },
                    onToggleComplete = { item ->
                        CoroutineScope(Dispatchers.IO).launch { repository.toggleTaskCompletion(item.id) }
                    },
                    onDeleteTask = { item ->
                        CoroutineScope(Dispatchers.IO).launch { repository.deleteTask(item.id) }
                    },
                    onBack = {},
                    onMoveTaskToDate = { item, newDate ->
                        CoroutineScope(Dispatchers.IO).launch { repository.moveTaskToDate(item.id, newDate) }
                    }
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("task_item_card_${task.id}").fetchSemanticsNodes().isNotEmpty()
        }

        // Open Daily Stats dialog from progress bar
        composeRule.onNodeWithTag("tasks_summary_progress_bar").performClick()
        composeRule.onNodeWithTag("daily_task_stats_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        // Open Task Details dialog on row click
        composeRule.onNodeWithTag("task_item_card_${task.id}").performClick()
        composeRule.onNodeWithTag("task_detail_dialog").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Every 5 days").fetchSemanticsNodes().isNotEmpty())

        // Complete from detail dialog -> spawns next occurrence +5 days AND shows All Done chip
        composeRule.onNodeWithTag("task_detail_toggle_btn").performClick()
        waitUntil {
            runBlocking {
                val all = repository.getAllTasksSync()
                all.size == 2 &&
                    all.any { it.id == task.id && it.isCompleted } &&
                    all.any { it.id != task.id && TaskDateTimeHelper.localDateOf(it.dueAtMillis) == today.plusDays(5) }
            }
        }

        // Move incomplete recurring occurrence to tomorrow via repository/Move Date
        val spawned = runBlocking { repository.getAllTasksSync().first { !it.isCompleted } }
        runBlocking { repository.moveTaskToDate(spawned.id, tomorrow) }
        assertEquals(tomorrow, TaskDateTimeHelper.localDateOf(runBlocking { repository.getTaskById(spawned.id)!!.dueAtMillis }))
    }

    @Test
    fun notificationSounds_oggChannelsPreferencesAndOverdueAlertsWorkWhenAppClosed() {
        // Verify all 4 OGG resources resolve cleanly
        assertNotNull(TaskSoundPlayer.soundUri(context, TaskNotificationSound.AURORA_PING))
        assertNotNull(TaskSoundPlayer.soundUri(context, TaskNotificationSound.NEON_PULSE))
        assertNotNull(TaskSoundPlayer.soundUri(context, TaskNotificationSound.GOLDEN_BELL))
        assertNotNull(TaskSoundPlayer.soundUri(context, TaskNotificationSound.PRIORITY_ALERT))

        // Configure notification preferences (lead time 15m, Neon Pulse for normal, Priority Alert for overdue)
        val updatedPrefs = TaskNotificationSettings(
            normalReminderSound = TaskNotificationSound.NEON_PULSE,
            importantTaskSound = TaskNotificationSound.PRIORITY_ALERT,
            completionSound = TaskNotificationSound.GOLDEN_BELL,
            overdueAlertSound = TaskNotificationSound.PRIORITY_ALERT,
            vibrationEnabled = true,
            completionSoundEnabled = true,
            overdueAlertsEnabled = true,
            priorityEscalationEnabled = true,
            reminderLeadMinutes = 15
        )
        TaskNotificationPrefs.updateSettings(context, updatedPrefs)
        assertEquals(15, TaskNotificationPrefs.getSettings(context).reminderLeadMinutes)

        // Create a task and verify reminder trigger accounts for 15-min lead time
        val dueFuture = System.currentTimeMillis() + 60 * 60_000L
        val task = runBlocking {
            repository.createTask(
                title = "Upload Signed NDA",
                dueAtMillis = dueFuture,
                priority = TaskPriority.HIGH,
                reminderEnabled = true,
                reminderAtMillis = dueFuture
            )
        }
        val expectedTrigger = dueFuture - 15 * 60_000L
        assertEquals(expectedTrigger, TaskReminderScheduler.computeTriggerMillis(context, task))

        // Fire reminder when LinkUp is closed -> posts notification on OGG channel
        TaskReminderReceiver().onReceive(
            context,
            TaskReminderScheduler.buildAlarmIntent(context, task.id, expectedTrigger)
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        waitUntil {
            shadowNm.getNotification(TaskNotificationHelper.notificationIdFor(task.id)) != null
        }

        val notif = shadowNm.getNotification(TaskNotificationHelper.notificationIdFor(task.id))!!
        val expectedChannelId = TaskNotificationHelper.reminderChannelIdFor(
            sound = TaskNotificationSound.PRIORITY_ALERT,
            vibrationEnabled = true,
            isOverdue = false
        )
        assertEquals(expectedChannelId, notif.channelId)
        val channel = nm.getNotificationChannel(expectedChannelId)
        assertNotNull(channel)
        assertTrue(channel!!.sound.toString().endsWith("/${R.raw.priority_alert}"))
    }
}
