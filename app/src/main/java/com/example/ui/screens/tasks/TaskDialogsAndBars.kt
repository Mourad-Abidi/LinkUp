package com.example.ui.screens.tasks

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.DailyTaskStats
import com.example.data.model.TaskDateTimeHelper
import com.example.data.model.TaskItem
import com.example.data.model.TaskNotificationSound
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRepeatRule
import com.example.share.util.ShareSoundManager
import com.example.tasks.TaskNotificationHelper
import com.example.tasks.TaskNotificationPrefs
import com.example.tasks.TaskNotificationSettings
import com.example.tasks.TaskReminderScheduler
import com.example.tasks.TaskSoundPlayer
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

@Composable
fun TaskDateNavigatorBar(
    selectedDate: LocalDate,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
    isDark: Boolean,
    brandBlue: Color,
    titleColor: Color,
    subtextColor: Color,
    borderColor: Color,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToToday: () -> Unit,
    tagPrefix: String = "tasks",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTodaySelected = selectedDate == today
    var cumulativeDrag by remember { mutableFloatStateOf(0f) }

    val pillBg = if (isDark) Color(0xFF0F2038).copy(alpha = 0.92f) else Color(0xFFF1F5F9)
    val formattedLabel = remember(selectedDate, today, locale) {
        TaskDateTimeHelper.formatSelectedDateLabel(context, selectedDate, today, locale)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(pillBg)
            .border(0.9.dp, borderColor, RoundedCornerShape(14.dp))
            .pointerInput(selectedDate) {
                detectHorizontalDragGestures(
                    onDragStart = { cumulativeDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> cumulativeDrag += dragAmount },
                    onDragEnd = {
                        if (cumulativeDrag <= -64f) {
                            onNextDay()
                        } else if (cumulativeDrag >= 64f) {
                            onPreviousDay()
                        }
                        cumulativeDrag = 0f
                    }
                )
            }
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("${tagPrefix}_date_navigator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = {
                ShareSoundManager.playClick()
                onPreviousDay()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("${tagPrefix}_date_prev_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.tasks_nav_prev_day_desc),
                tint = titleColor,
                modifier = Modifier.size(22.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    ShareSoundManager.playClick()
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            onSelectDate(LocalDate.of(year, month + 1, dayOfMonth))
                        },
                        selectedDate.year,
                        selectedDate.monthValue - 1,
                        selectedDate.dayOfMonth
                    ).show()
                }
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag("${tagPrefix}_date_calendar_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = stringResource(R.string.tasks_nav_pick_date_desc),
                tint = brandBlue,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formattedLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("${tagPrefix}_selected_date_label")
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isTodaySelected) brandBlue.copy(alpha = 0.16f)
                        else brandBlue
                    )
                    .clickable {
                        ShareSoundManager.playClick()
                        onJumpToToday()
                    }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("${tagPrefix}_date_today_btn"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Today,
                        contentDescription = null,
                        tint = if (isTodaySelected) brandBlue else Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = stringResource(R.string.tasks_nav_today_btn),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTodaySelected) brandBlue else Color.White
                    )
                }
            }

            IconButton(
                onClick = {
                    ShareSoundManager.playClick()
                    onNextDay()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${tagPrefix}_date_next_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.tasks_nav_next_day_desc),
                    tint = titleColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun TaskDetailDialog(
    task: TaskItem,
    nowMillis: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault(),
    onDismiss: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onMoveToDate: (TaskItem, LocalDate) -> Unit,
    onDelete: (TaskItem) -> Unit
) {
    val context = LocalContext.current
    val brandBlue = Color(0xFF0284C7)
    val emerald = Color(0xFF10B981)
    val amber = Color(0xFFF59E0B)
    val dangerRed = Color(0xFFEF4444)
    val isOverdue = TaskDateTimeHelper.isOverdue(task, nowMillis)
    val priorityColor = when (task.priority) {
        TaskPriority.HIGH -> dangerRed
        TaskPriority.MEDIUM -> amber
        TaskPriority.LOW -> emerald
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(min = 280.dp, max = 520.dp)
                .testTag("task_detail_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tasks_details_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(priorityColor.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = stringResource(task.priority.labelRes),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = priorityColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        task.isCompleted -> emerald.copy(alpha = 0.16f)
                                        isOverdue -> dangerRed.copy(alpha = 0.16f)
                                        else -> brandBlue.copy(alpha = 0.16f)
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = when {
                                    task.isCompleted -> stringResource(R.string.tasks_status_completed)
                                    isOverdue -> stringResource(R.string.tasks_status_overdue)
                                    else -> stringResource(R.string.tasks_status_pending)
                                },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    task.isCompleted -> emerald
                                    isOverdue -> dangerRed
                                    else -> brandBlue
                                }
                            )
                        }
                    }
                }

                Text(
                    text = task.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (isOverdue) dangerRed else brandBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = TaskDateTimeHelper.formatDueSummary(context, task, nowMillis, locale),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isOverdue) dangerRed else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (task.repeatRule != TaskRepeatRule.NONE) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = null,
                                tint = brandBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = TaskDateTimeHelper.formatRepeatLabel(context, task),
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (task.reminderEnabled) {
                        val sound = TaskNotificationSound.fromId(task.customSoundId)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = brandBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (sound != null) {
                                    "${stringResource(R.string.tasks_reminder_active_desc)} • ${stringResource(sound.labelRes)}"
                                } else {
                                    stringResource(R.string.tasks_reminder_active_desc)
                                },
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.tasks_notes_label),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = task.description.ifBlank { stringResource(R.string.tasks_no_notes) },
                        fontSize = 13.5.sp,
                        color = if (task.description.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onToggleComplete(task)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("task_detail_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (task.isCompleted) Icons.Default.CheckBoxOutlineBlank else Icons.Default.CheckBox,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (task.isCompleted) {
                                stringResource(R.string.explore_mark_task_incomplete)
                            } else {
                                stringResource(R.string.explore_mark_task_complete)
                            },
                            fontSize = 12.sp
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val currentDueDate = TaskDateTimeHelper.localDateOf(task.dueAtMillis)
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    onMoveToDate(task, LocalDate.of(year, month + 1, dayOfMonth))
                                    onDismiss()
                                },
                                currentDueDate.year,
                                currentDueDate.monthValue - 1,
                                currentDueDate.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier.testTag("task_detail_move_date_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DriveFileMove,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.tasks_move_date_btn), fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            onEdit(task)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = brandBlue),
                        modifier = Modifier.testTag("task_detail_edit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.tasks_edit_btn), fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onDelete(task)
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = dangerRed),
                        modifier = Modifier.testTag("task_detail_delete_btn")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.tasks_delete_task))
                    }

                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
fun DailyTaskStatsDialog(
    stats: DailyTaskStats,
    locale: Locale = Locale.getDefault(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val brandBlue = Color(0xFF0284C7)
    val emerald = Color(0xFF10B981)
    val amber = Color(0xFFF59E0B)
    val dangerRed = Color(0xFFEF4444)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(min = 280.dp, max = 460.dp)
                .testTag("daily_task_stats_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.tasks_daily_stats_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = TaskDateTimeHelper.formatSelectedDateLabel(context, stats.date, LocalDate.now(), locale),
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tasks_stats_completion_rate),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${stats.completionPercent}%",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = emerald
                    )
                }

                LinearProgressIndicator(
                    progress = { stats.completionProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = emerald
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMiniTile(
                        label = stringResource(R.string.tasks_stats_total_for_day),
                        value = "${stats.totalCount}",
                        tint = brandBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        label = stringResource(R.string.tasks_stats_completed_for_day),
                        value = "${stats.completedCount}",
                        tint = emerald,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        label = stringResource(R.string.tasks_stats_remaining_for_day),
                        value = "${stats.remainingCount}",
                        tint = amber,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (stats.overdueCount > 0) {
                    Text(
                        text = "${stringResource(R.string.tasks_stats_overdue_count)}: ${stats.overdueCount}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = dangerRed
                    )
                }

                Text(
                    text = stringResource(R.string.tasks_stats_priority_breakdown),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMiniTile(
                        label = stringResource(TaskPriority.HIGH.labelRes),
                        value = "${stats.highPriorityRemaining}",
                        tint = dangerRed,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        label = stringResource(TaskPriority.MEDIUM.labelRes),
                        value = "${stats.mediumPriorityRemaining}",
                        tint = amber,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        label = stringResource(TaskPriority.LOW.labelRes),
                        value = "${stats.lowPriorityRemaining}",
                        tint = emerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = brandBlue)
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = tint
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CompletedTasksDialog(
    selectedDate: LocalDate,
    completedTasks: List<TaskItem>,
    locale: Locale = Locale.getDefault(),
    onDismiss: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onOpenTask: (TaskItem) -> Unit
) {
    val context = LocalContext.current
    val emerald = Color(0xFF10B981)
    val brandBlue = Color(0xFF0284C7)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(min = 280.dp, max = 500.dp)
                .heightIn(max = 520.dp)
                .testTag("completed_tasks_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = emerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.tasks_completed_view_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = TaskDateTimeHelper.formatSelectedDateLabel(context, selectedDate, LocalDate.now(), locale),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (completedTasks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tasks_completed_empty_day),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(completedTasks, key = { it.id }) { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .clickable {
                                        onDismiss()
                                        onOpenTask(task)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleComplete(task) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckBox,
                                        contentDescription = stringResource(R.string.explore_mark_task_incomplete),
                                        tint = emerald
                                    )
                                }
                                Text(
                                    text = task.title,
                                    fontSize = 13.5.sp,
                                    textDecoration = TextDecoration.LineThrough,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = brandBlue)
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
fun TaskNotificationSettingsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brandBlue = Color(0xFF0284C7)
    var settings by remember { mutableStateOf(TaskNotificationPrefs.getSettings(context)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(min = 280.dp, max = 520.dp)
                .heightIn(max = 640.dp)
                .testTag("task_notification_settings_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = brandBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.tasks_notif_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SoundCategoryPicker(
                        label = stringResource(R.string.tasks_notif_sound_normal),
                        selected = settings.normalReminderSound,
                        tagPrefix = "sound_normal",
                        brandBlue = brandBlue,
                        onSelect = { settings = settings.copy(normalReminderSound = it) },
                        onPreview = { TaskSoundPlayer.playSound(context, it) }
                    )

                    SoundCategoryPicker(
                        label = stringResource(R.string.tasks_notif_sound_important),
                        selected = settings.importantTaskSound,
                        tagPrefix = "sound_important",
                        brandBlue = brandBlue,
                        onSelect = { settings = settings.copy(importantTaskSound = it) },
                        onPreview = { TaskSoundPlayer.playSound(context, it) }
                    )

                    SoundCategoryPicker(
                        label = stringResource(R.string.tasks_notif_sound_completion),
                        selected = settings.completionSound,
                        tagPrefix = "sound_completion",
                        brandBlue = brandBlue,
                        onSelect = { settings = settings.copy(completionSound = it) },
                        onPreview = { TaskSoundPlayer.playSound(context, it) }
                    )

                    SoundCategoryPicker(
                        label = stringResource(R.string.tasks_notif_sound_overdue),
                        selected = settings.overdueAlertSound,
                        tagPrefix = "sound_overdue",
                        brandBlue = brandBlue,
                        onSelect = { settings = settings.copy(overdueAlertSound = it) },
                        onPreview = { TaskSoundPlayer.playSound(context, it) }
                    )

                    HorizontalDivider()

                    Text(
                        text = stringResource(R.string.tasks_notif_lead_time),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskNotificationPrefs.VALID_LEAD_MINUTES.forEach { mins ->
                            FilterChip(
                                selected = settings.reminderLeadMinutes == mins,
                                onClick = { settings = settings.copy(reminderLeadMinutes = mins) },
                                label = {
                                    Text(
                                        text = if (mins == 0) {
                                            stringResource(R.string.tasks_notif_lead_exact)
                                        } else {
                                            stringResource(R.string.tasks_notif_lead_min_fmt, mins)
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = brandBlue,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("notif_lead_$mins")
                            )
                        }
                    }

                    NotifToggleRow(
                        label = stringResource(R.string.tasks_notif_vibration),
                        checked = settings.vibrationEnabled,
                        testTag = "notif_vibration_switch",
                        onCheckedChange = { settings = settings.copy(vibrationEnabled = it) }
                    )
                    NotifToggleRow(
                        label = stringResource(R.string.tasks_notif_completion_toggle),
                        checked = settings.completionSoundEnabled,
                        testTag = "notif_completion_sound_switch",
                        onCheckedChange = { settings = settings.copy(completionSoundEnabled = it) }
                    )
                    NotifToggleRow(
                        label = stringResource(R.string.tasks_notif_overdue_toggle),
                        checked = settings.overdueAlertsEnabled,
                        testTag = "notif_overdue_alerts_switch",
                        onCheckedChange = { settings = settings.copy(overdueAlertsEnabled = it) }
                    )
                    NotifToggleRow(
                        label = stringResource(R.string.tasks_notif_escalation_toggle),
                        checked = settings.priorityEscalationEnabled,
                        testTag = "notif_escalation_switch",
                        onCheckedChange = { settings = settings.copy(priorityEscalationEnabled = it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            TaskNotificationPrefs.updateSettings(context, settings)
                            TaskNotificationHelper.ensureChannel(
                                context = context,
                                sound = settings.normalReminderSound,
                                vibrationEnabled = settings.vibrationEnabled,
                                isOverdue = false
                            )
                            TaskNotificationHelper.ensureChannel(
                                context = context,
                                sound = settings.importantTaskSound,
                                vibrationEnabled = settings.vibrationEnabled,
                                isOverdue = false
                            )
                            TaskNotificationHelper.ensureChannel(
                                context = context,
                                sound = settings.overdueAlertSound,
                                vibrationEnabled = settings.vibrationEnabled,
                                isOverdue = true
                            )
                            scope.launch {
                                TaskReminderScheduler.rescheduleAllPendingReminders(context)
                            }
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = brandBlue),
                        modifier = Modifier.testTag("task_notif_settings_save")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundCategoryPicker(
    label: String,
    selected: TaskNotificationSound,
    tagPrefix: String,
    brandBlue: Color,
    onSelect: (TaskNotificationSound) -> Unit,
    onPreview: (TaskNotificationSound) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            if (selected != TaskNotificationSound.SILENT) {
                IconButton(
                    onClick = { onPreview(selected) },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("${tagPrefix}_preview")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.tasks_notif_preview_desc),
                        tint = brandBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TaskNotificationSound.entries.forEach { sound ->
                FilterChip(
                    selected = selected == sound,
                    onClick = {
                        onSelect(sound)
                        if (sound != TaskNotificationSound.SILENT) {
                            onPreview(sound)
                        }
                    },
                    label = { Text(stringResource(sound.labelRes), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = brandBlue,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_${sound.id}")
                )
            }
        }
    }
}

@Composable
private fun NotifToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
