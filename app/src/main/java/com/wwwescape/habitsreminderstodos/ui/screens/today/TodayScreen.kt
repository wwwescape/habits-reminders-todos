package com.wwwescape.habitsreminderstodos.ui.screens.today

import com.wwwescape.habitsreminderstodos.util.currentLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.alarm.RingingCard
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.HabitStrip
import com.wwwescape.habitsreminderstodos.ui.components.PermissionPrompts
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.TaskOrder
import com.wwwescape.habitsreminderstodos.ui.components.TaskRow
import com.wwwescape.habitsreminderstodos.ui.components.isOverdue
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

/**
 * Today: anything ringing and waiting for an answer first, then today's habits, what's overdue,
 * and what's due today by time. Done today is tucked away at the bottom. The date strip steps
 * through the days around today.
 */
@Composable
fun TodayScreen(
    viewModel: TasksViewModel,
    onOpenTask: (Long) -> Unit,
    onNewTask: (LocalDate) -> Unit,
    onOpenRoutine: (plan: Boolean, occurrenceId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val subtasks by viewModel.subtasks.collectAsStateWithLifecycle()
    val ringing by viewModel.ringing.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val now = rememberNow()
    val today = now.toLocalDate()
    val nowMinute = now.hour * 60 + now.minute
    val listById = lists.orEmpty().associateBy { it.id }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var offset by rememberSaveable { mutableStateOf(0L) }
    val date = today.plusDays(offset)
    val isToday = offset == 0L
    val actions = remember(viewModel) {
        viewModel.actions(
            onBreakDown = { item -> item.task?.let { onOpenTask(it.id) } },
            onOpenRoutine = { item -> onOpenRoutine(item.type == SourceType.PLAN, item.id) },
        )
    }

    val ringingIds = ringing.mapNotNull { it.task?.id }.toSet()
    val open = tasks.orEmpty().filter { it.state == TaskState.OPEN && it.id !in ringingIds }
    val overdue = if (isToday) open.filter { it.isOverdue(today, nowMinute) }.sortedWith(TaskOrder) else emptyList()
    val due = open.filter { it.dueDate == date && !(isToday && it.isOverdue(today, nowMinute)) }.sortedWith(TaskOrder)
    val repeating = if (date > today) {
        tasks.orEmpty().filter { task ->
            val due = task.dueDate
            task.state == TaskState.OPEN && due != null && due < date && date in task.recurrence.between(due, date)
        }
    } else {
        emptyList()
    }
    val doneOnDay = tasks.orEmpty().filter { task ->
        task.state != TaskState.OPEN && task.completedAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } == date
    }
    val dayHabits = if (date <= today) {
        habits.orEmpty().filter { habit ->
            !habit.archived && histories[habit.id]?.let { it.isScheduled(date) && !it.isPaused(date) } == true
        }
    } else {
        emptyList()
    }

    @Composable
    fun TaskItem(task: Task, overdueRow: Boolean) = TaskRow(
        task = task,
        subtasks = subtasks[task.id].orEmpty(),
        list = listById[task.listId],
        overdue = overdueRow,
        onCheckedChange = { viewModel.setDone(task, it) },
        onClick = { onOpenTask(task.id) },
    )

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "dates") { DateStrip(today = today, selected = date, onSelect = { offset = java.time.temporal.ChronoUnit.DAYS.between(today, it) }) }
                if (isToday) item(key = "permissions") { PermissionPrompts() }
                if (isToday && ringing.isNotEmpty()) {
                    item(key = "ringing-label") { SectionLabel(stringResource(R.string.section_needs_answer)) }
                    items(ringing, key = { "ringing-${it.occurrence.id}" }) { item ->
                        RingingCard(
                            item = item,
                            subtasks = item.task?.let { subtasks[it.id] }.orEmpty(),
                            morningMinute = settings.reminders.defaultReminderMinute,
                            focusMinutes = settings.reminders.focusMinutes,
                            actions = actions,
                        )
                    }
                }
                if (dayHabits.isNotEmpty()) {
                    item(key = "habits-label") { SectionLabel(stringResource(R.string.title_habits)) }
                    item(key = "habits") {
                        HabitStrip(
                            habits = dayHabits,
                            histories = histories,
                            date = date,
                            onTap = { habit -> viewModel.tapHabit(habit, date, histories[habit.id]) },
                        )
                    }
                }
                if (overdue.isNotEmpty()) {
                    item(key = "overdue-label") { SectionLabel(stringResource(R.string.section_overdue)) }
                    items(overdue, key = { "overdue-${it.id}" }) { TaskItem(it, overdueRow = true) }
                }
                if (due.isNotEmpty() || repeating.isNotEmpty()) {
                    item(key = "today-label") { SectionLabel(if (isToday) stringResource(R.string.section_today) else dayTitle(date)) }
                    items(due, key = { "due-${it.id}" }) { TaskItem(it, overdueRow = false) }
                    items(repeating, key = { "repeat-${it.id}" }) { task ->
                        TaskRow(
                            task = task,
                            subtasks = emptyList(),
                            list = listById[task.listId],
                            overdue = false,
                            onCheckedChange = {},
                            onClick = { onOpenTask(task.id) },
                            projected = true,
                            projectedDate = date,
                        )
                    }
                }
                val nothing = due.isEmpty() && repeating.isEmpty() && overdue.isEmpty() && (!isToday || ringing.isEmpty())
                if (tasks != null && nothing) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(if (isToday) R.string.empty_today_title else R.string.empty_day_title),
                            body = stringResource(if (isToday) R.string.empty_today_body else R.string.empty_day_body),
                            icon = Icons.Rounded.EventAvailable,
                        )
                    }
                }
                if (doneOnDay.isNotEmpty()) {
                    item(key = "done-toggle") {
                        TextButton(onClick = { showDone = !showDone }) {
                            Text(
                                stringResource(if (showDone) R.string.hide_done_today else R.string.show_done_today, doneOnDay.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (showDone) items(doneOnDay, key = { "done-${it.id}" }) { TaskItem(it, overdueRow = false) }
                }
                if (isToday) {
                    item(key = "routines") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onOpenRoutine(true, 0) }) {
                                Icon(Icons.Rounded.WbSunny, contentDescription = null)
                                Text(stringResource(R.string.action_plan_day), modifier = Modifier.padding(start = 8.dp))
                            }
                            TextButton(onClick = { onOpenRoutine(false, 0) }) {
                                Icon(Icons.Rounded.NightsStay, contentDescription = null)
                                Text(stringResource(R.string.action_review_day), modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onNewTask(date) },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_new_task)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun dayTitle(date: LocalDate): String {
    val context = LocalContext.current
    return com.wwwescape.habitsreminderstodos.util.dayText(context, date)
}

/** Three days back to a week ahead, one chip per day. */
@Composable
private fun DateStrip(today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val days = remember(today) { (-3L..7L).map { today.plusDays(it) } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 1)
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        items(days, key = { it.toEpochDay() }) { day ->
            FilterChip(
                selected = day == selected,
                onClick = { onSelect(day) },
                label = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(
                            if (day == today) stringResource(R.string.today_short) else day.dayOfWeek.getDisplayName(TextStyle.SHORT, currentLocale()),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                },
            )
        }
    }
}
