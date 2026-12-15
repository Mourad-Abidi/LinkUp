package com.example.tasks

import android.content.Context
import com.example.data.model.TaskNotificationSound

data class TaskNotificationSettings(
    val normalReminderSound: TaskNotificationSound = TaskNotificationSound.AURORA_PING,
    val importantTaskSound: TaskNotificationSound = TaskNotificationSound.NEON_PULSE,
    val completionSound: TaskNotificationSound = TaskNotificationSound.GOLDEN_BELL,
    val overdueAlertSound: TaskNotificationSound = TaskNotificationSound.PRIORITY_ALERT,
    val vibrationEnabled: Boolean = true,
    val completionSoundEnabled: Boolean = true,
    val overdueAlertsEnabled: Boolean = true,
    val priorityEscalationEnabled: Boolean = true,
    val reminderLeadMinutes: Int = 0
)

object TaskNotificationPrefs {

    private const val PREFS_NAME = "linkup_task_notification_prefs"
    private const val KEY_NORMAL_SOUND = "normal_reminder_sound"
    private const val KEY_IMPORTANT_SOUND = "important_task_sound"
    private const val KEY_COMPLETION_SOUND = "completion_sound"
    private const val KEY_OVERDUE_SOUND = "overdue_alert_sound"
    private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
    private const val KEY_COMPLETION_SOUND_ENABLED = "completion_sound_enabled"
    private const val KEY_OVERDUE_ALERTS_ENABLED = "overdue_alerts_enabled"
    private const val KEY_PRIORITY_ESCALATION_ENABLED = "priority_escalation_enabled"
    private const val KEY_REMINDER_LEAD_MINUTES = "reminder_lead_minutes"

    val VALID_LEAD_MINUTES = listOf(0, 5, 15, 30, 60)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSettings(context: Context): TaskNotificationSettings {
        val sp = prefs(context)
        val lead = sp.getInt(KEY_REMINDER_LEAD_MINUTES, 0)
        return TaskNotificationSettings(
            normalReminderSound = TaskNotificationSound.fromIdOrDefault(
                sp.getString(KEY_NORMAL_SOUND, null),
                TaskNotificationSound.AURORA_PING
            ),
            importantTaskSound = TaskNotificationSound.fromIdOrDefault(
                sp.getString(KEY_IMPORTANT_SOUND, null),
                TaskNotificationSound.NEON_PULSE
            ),
            completionSound = TaskNotificationSound.fromIdOrDefault(
                sp.getString(KEY_COMPLETION_SOUND, null),
                TaskNotificationSound.GOLDEN_BELL
            ),
            overdueAlertSound = TaskNotificationSound.fromIdOrDefault(
                sp.getString(KEY_OVERDUE_SOUND, null),
                TaskNotificationSound.PRIORITY_ALERT
            ),
            vibrationEnabled = sp.getBoolean(KEY_VIBRATION_ENABLED, true),
            completionSoundEnabled = sp.getBoolean(KEY_COMPLETION_SOUND_ENABLED, true),
            overdueAlertsEnabled = sp.getBoolean(KEY_OVERDUE_ALERTS_ENABLED, true),
            priorityEscalationEnabled = sp.getBoolean(KEY_PRIORITY_ESCALATION_ENABLED, true),
            reminderLeadMinutes = if (lead in VALID_LEAD_MINUTES) lead else 0
        )
    }

    fun updateSettings(context: Context, settings: TaskNotificationSettings) {
        prefs(context).edit()
            .putString(KEY_NORMAL_SOUND, settings.normalReminderSound.id)
            .putString(KEY_IMPORTANT_SOUND, settings.importantTaskSound.id)
            .putString(KEY_COMPLETION_SOUND, settings.completionSound.id)
            .putString(KEY_OVERDUE_SOUND, settings.overdueAlertSound.id)
            .putBoolean(KEY_VIBRATION_ENABLED, settings.vibrationEnabled)
            .putBoolean(KEY_COMPLETION_SOUND_ENABLED, settings.completionSoundEnabled)
            .putBoolean(KEY_OVERDUE_ALERTS_ENABLED, settings.overdueAlertsEnabled)
            .putBoolean(KEY_PRIORITY_ESCALATION_ENABLED, settings.priorityEscalationEnabled)
            .putInt(KEY_REMINDER_LEAD_MINUTES, settings.reminderLeadMinutes.coerceIn(0, 60))
            .apply()
    }

    fun resetToDefaults(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
