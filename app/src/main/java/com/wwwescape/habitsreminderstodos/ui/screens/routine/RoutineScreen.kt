package com.wwwescape.habitsreminderstodos.ui.screens.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.habits.DayState
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.DateDialog
import com.wwwescape.habitsreminderstodos.ui.components.EditorScaffold
import com.wwwescape.habitsreminderstodos.ui.components.FieldHint
import com.wwwescape.habitsreminderstodos.ui.components.HabitCheckButton
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.TimeDialog
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.util.dueText
import com.wwwescape.habitsreminderstodos.util.habitProgressText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private sealed interface RoutineDialog {
    data class Time(val task: Task) : RoutineDialog
    data class Move(val task: Task) : RoutineDialog
}

/**
 * The morning plan or evening review. Every open task for today (and overdue) gets a decision:
 * keep it (at a time), move it, or drop it; each of today's habits is done or skipped. Nothing
 * is left vague. Finishing answers the ring that opened it.
 */
@Composable
fun RoutineScreen(
    plan: Boolean,
    occurrenceId: Long,
    viewModel: TasksViewModel,
    onOpenTask: (Long) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val ringing by viewModel.ringing.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val listById = lists.orEmpty().associateBy { it.id }
    val today = rememberNow().toLocalDate()
    var dialog by remember { mutableStateOf<RoutineDialog?>(null) }

    val open = tasks.orEmpty().filter { it.state == TaskState.OPEN && it.dueDate != null && it.dueDate <= today }
        .sortedWith(compareBy<Task>({ it.dueDate }, { it.dueMinute ?: Int.MAX_VALUE }))
    val doneToday = tasks.orEmpty().count { task ->
        task.state == TaskState.DONE && task.completedAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } == today
    }
    val dayHabits = habits.orEmpty().filter { habit ->
        !habit.archived && histories[habit.id]?.let { it.isScheduled(today) && !it.isPaused(today) } == true
    }
    val habitsLeft = dayHabits.count { histories[it.id]?.needsReminder(today) == true }

    EditorScaffold(
        actionLabel = stringResource(R.string.action_finish),
        actionEnabled = true,
        onAction = {
            val kind = if (plan) SourceType.PLAN else SourceType.REVIEW
            val ids = buildList {
                if (occurrenceId != 0L) add(occurrenceId)
                addAll(ringing.filter { it.type == kind }.map { it.id })
            }.distinct()
            scope.launch {
                ids.forEach { Reminders.done(context.applicationContext, it) }
                onFinished()
            }
        },
        modifier = modifier,
    ) {
        Text(
            stringResource(if (plan) R.string.plan_title else R.string.review_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        FieldHint(stringResource(if (plan) R.string.plan_intro else R.string.review_intro))
        if (!plan) {
            Text(
                pluralStringResource(R.plurals.review_done_count, doneToday, doneToday),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(stringResource(R.string.section_tasks_to_decide))
            if (open.isEmpty()) {
                Text(stringResource(R.string.routine_no_tasks), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            open.forEach { task ->
                RoutineTaskCard(
                    task = task,
                    color = listById[task.listId]?.color?.let { Color(it) },
                    detail = dueText(context, task, today),
                    plan = plan,
                    onOpen = { onOpenTask(task.id) },
                    onKeep = { dialog = RoutineDialog.Time(task) },
                    onDone = { viewModel.setDone(task, true) },
                    onTomorrow = { viewModel.moveTask(task, today.plusDays(1), task.dueMinute) },
                    onMove = { dialog = RoutineDialog.Move(task) },
                    onDrop = { viewModel.dropTask(task) },
                )
            }
        }

        if (dayHabits.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.title_habits))
                if (habitsLeft == 0) Text(stringResource(R.string.routine_habits_all_done), color = MaterialTheme.colorScheme.primary)
                dayHabits.forEach { habit -> RoutineHabitRow(habit, viewModel, today) }
            }
        }
    }

    when (val d = dialog) {
        is RoutineDialog.Time -> TimeDialog(initialMinute = d.task.dueMinute ?: (java.time.LocalTime.now().hour + 1).coerceAtMost(23) * 60, onDismiss = { dialog = null }, onConfirm = { minute ->
            dialog = null
            viewModel.moveTask(d.task, today, minute)
        })
        is RoutineDialog.Move -> DateDialog(initial = today.plusDays(1), onDismiss = { dialog = null }, onConfirm = { date ->
            dialog = null
            viewModel.moveTask(d.task, date, d.task.dueMinute)
        })
        null -> Unit
    }
}

@Composable
private fun RoutineTaskCard(
    task: Task,
    color: Color?,
    detail: String?,
    plan: Boolean,
    onOpen: () -> Unit,
    onKeep: () -> Unit,
    onDone: () -> Unit,
    onTomorrow: () -> Unit,
    onMove: () -> Unit,
    onDrop: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                color?.let { ListDot(it) }
                Text(task.title, style = MaterialTheme.typography.bodyLarge)
            }
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (plan) {
                    OutlinedButton(onClick = onKeep) { Text(stringResource(R.string.action_keep_at)) }
                } else {
                    OutlinedButton(onClick = onDone) { Text(stringResource(R.string.action_done)) }
                    TextButton(onClick = onTomorrow) { Text(stringResource(R.string.action_tomorrow)) }
                }
                TextButton(onClick = onMove) { Text(stringResource(R.string.action_move)) }
                TextButton(onClick = onDrop) { Text(stringResource(R.string.action_drop), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun RoutineHabitRow(habit: Habit, viewModel: TasksViewModel, today: LocalDate) {
    val context = LocalContext.current
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val history = histories[habit.id] ?: return
    val state = history.dayState(today, today)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        HabitCheckButton(habit, history, today, onTap = { viewModel.tapHabit(habit, today, history) })
        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
            Text(habit.name, style = MaterialTheme.typography.bodyLarge)
            Text(habitProgressText(context, habit, history, today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (habit.type != HabitType.AVOID && (state == DayState.PENDING || state == DayState.PARTIAL || state == DayState.OPTIONAL)) {
            TextButton(onClick = { viewModel.skipHabit(habit, today) }) { Text(stringResource(R.string.action_skip)) }
        }
    }
}
