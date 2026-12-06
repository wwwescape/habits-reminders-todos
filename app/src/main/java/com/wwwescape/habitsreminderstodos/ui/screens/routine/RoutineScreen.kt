package com.wwwescape.habitsreminderstodos.ui.screens.routine

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.habits.DayState
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.CommitmentNumber
import com.wwwescape.habitsreminderstodos.ui.components.DateDialog
import com.wwwescape.habitsreminderstodos.ui.components.EditorScaffold
import com.wwwescape.habitsreminderstodos.ui.components.FieldHint
import com.wwwescape.habitsreminderstodos.ui.components.HabitCheckButton
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.PutOffChip
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.TimeDialog
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.ui.components.suggestedCommitMinute
import com.wwwescape.habitsreminderstodos.util.dueText
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.habitProgressText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private sealed interface RoutineDialog {
    /** Commit to a task (or change a commitment's time). */
    data class Commit(val task: Task) : RoutineDialog
    data class Move(val task: Task) : RoutineDialog
}

/** Rows shown in a candidate section before "Show more". */
private const val SECTION_PREVIEW = 5

/**
 * The morning plan or evening review.
 *
 * The plan is where the day gets decided: pick at most a few tasks (today's three) and give each
 * a time. Only those ring as alarms; everything else stays quiet. The review closes the day off:
 * finish, move or let go what's left, and check off today's habits. Finishing answers the ring
 * that opened it.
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
    val ringing by viewModel.ringing.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<RoutineDialog?>(null) }
    val now = rememberNow()
    val today = now.toLocalDate()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()

    EditorScaffold(
        actionLabel = stringResource(if (plan) R.string.action_start_day else R.string.action_finish),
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
        if (plan) {
            PlanContent(viewModel, today, onOpenTask, onCommit = { dialog = RoutineDialog.Commit(it) })
        } else {
            ReviewContent(viewModel, today, onOpenTask, onMove = { dialog = RoutineDialog.Move(it) })
        }
    }

    when (val d = dialog) {
        is RoutineDialog.Commit -> TimeDialog(
            initialMinute = suggestedCommitMinute(tasks.orEmpty().firstOrNull { it.id == d.task.id } ?: d.task, now),
            onDismiss = { dialog = null },
            onConfirm = { minute ->
                dialog = null
                viewModel.commit(d.task, today, minute)
            },
        )
        is RoutineDialog.Move -> DateDialog(initial = today.plusDays(1), onDismiss = { dialog = null }, onConfirm = { date ->
            dialog = null
            viewModel.moveTask(d.task, date, d.task.dueMinute)
        })
        null -> Unit
    }
}

@Composable
private fun PlanContent(
    viewModel: TasksViewModel,
    today: LocalDate,
    onOpenTask: (Long) -> Unit,
    onCommit: (Task) -> Unit,
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val commitments by viewModel.commitments.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val listById = lists.orEmpty().associateBy { it.id }
    val taskById = tasks.orEmpty().associateBy { it.id }
    val cap = settings.routine.dailyCommitments
    val todays = commitments[today].orEmpty()
    val picked = todays.mapNotNull { c -> taskById[c.taskId]?.let { c to it } }
    val pickedIds = picked.map { it.second.id }.toSet()
    val full = picked.size >= cap

    val open = tasks.orEmpty().filter { it.state == TaskState.OPEN && it.id !in pickedIds }
    val due = open.filter { it.dueDate != null && it.dueDate <= today }
        .sortedWith(compareBy<Task>({ it.dueDate }, { it.dueMinute ?: Int.MAX_VALUE }))
    val soon = open.filter { it.dueDate != null && it.dueDate > today && it.dueDate <= today.plusDays(7) }
        .sortedWith(compareBy<Task>({ it.dueDate }, { it.dueMinute ?: Int.MAX_VALUE }))
    val undated = open.filter { it.dueDate == null }.sortedByDescending { it.createdAt }

    Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.headlineMedium)
    FieldHint(pluralStringResource(R.plurals.plan_intro, cap, cap))

    // Today's three.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.animateContentSize()) {
        SectionLabel(stringResource(R.string.plan_picked, picked.size, cap))
        picked.forEachIndexed { index, (commitment, task) ->
            CommittedCard(
                number = index + 1,
                task = task,
                done = commitment.outcome != null,
                list = listById[task.listId],
                onOpen = { onOpenTask(task.id) },
                onChangeTime = { onCommit(task) },
                onRemove = { viewModel.uncommit(task, today) },
            )
        }
        repeat((cap - picked.size).coerceAtLeast(0)) { i ->
            EmptySlot(number = picked.size + i + 1)
        }
    }

    // The deck: one card at a time. Swiped-past cards stay away for this plan.
    var passed by rememberSaveable { mutableStateOf(longArrayOf()) }
    var asList by rememberSaveable { mutableStateOf(false) }
    val deck = (due + soon + undated).filter { it.id !in passed }
    if (!full && !asList && deck.isNotEmpty()) {
        val now = rememberNow()
        PlanDeck(
            tasks = deck,
            listById = listById,
            today = today,
            slotsLeft = cap - picked.size,
            onToday = { task ->
                passed += task.id
                viewModel.commit(task, today, suggestedCommitMinute(task, now))
            },
            onNotToday = { task ->
                passed += task.id
                // Due already: it moves to tomorrow, so it isn't overdue tonight.
                if (task.dueDate != null && task.dueDate <= today) viewModel.moveTask(task, today.plusDays(1), task.dueMinute)
            },
            onLetGo = { task ->
                passed += task.id
                viewModel.dropTask(task)
            },
            onOpen = { onOpenTask(it.id) },
        )
    }
    if (!full && deck.isNotEmpty()) {
        TextButton(onClick = { asList = !asList }) {
            Text(stringResource(if (asList) R.string.deck_show_cards else R.string.deck_show_list))
        }
    }
    if (asList || full || deck.isEmpty()) {
        CandidateSection(stringResource(R.string.plan_section_due), due, listById, today, full, onOpenTask, onCommit, viewModel)
        CandidateSection(stringResource(R.string.plan_section_soon), soon, listById, today, full, onOpenTask, onCommit, viewModel)
        CandidateSection(stringResource(R.string.plan_section_undated), undated, listById, today, full, onOpenTask, onCommit, viewModel)
    }
    if (due.isEmpty() && soon.isEmpty() && undated.isEmpty() && picked.isEmpty()) {
        Text(stringResource(R.string.routine_no_tasks), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (full) {
        Text(
            pluralStringResource(R.plurals.plan_full, cap, cap),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommittedCard(
    number: Int,
    task: Task,
    done: Boolean,
    list: TaskList?,
    onOpen: () -> Unit,
    onChangeTime: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
            CommitmentNumber(number, done = done)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list?.let { ListDot(Color(it.color), size = 8.dp) }
                    PutOffChip(task.rescheduleCount)
                }
            }
            AssistChip(
                onClick = onChangeTime,
                enabled = !done,
                label = { Text(task.dueMinute?.let { formatMinute(context, it) } ?: "–") },
                leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
            )
            IconButton(onClick = onRemove, enabled = !done) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_remove))
            }
        }
    }
}

@Composable
private fun EmptySlot(number: Int) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            CommitmentNumber(number)
            Text(
                stringResource(R.string.plan_slot_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun CandidateSection(
    title: String,
    tasks: List<Task>,
    listById: Map<Long, TaskList>,
    today: LocalDate,
    full: Boolean,
    onOpenTask: (Long) -> Unit,
    onCommit: (Task) -> Unit,
    viewModel: TasksViewModel,
) {
    if (tasks.isEmpty()) return
    val context = LocalContext.current
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val shown = if (expanded) tasks else tasks.take(SECTION_PREVIEW)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.animateContentSize()) {
        SectionLabel(title)
        shown.forEach { task ->
            CandidateRow(
                task = task,
                color = listById[task.listId]?.color?.let { Color(it) },
                detail = dueText(context, task, today),
                canCommit = !full,
                onOpen = { onOpenTask(task.id) },
                onCommit = { onCommit(task) },
                onTomorrow = { viewModel.moveTask(task, today.plusDays(1), task.dueMinute) },
                onLetGo = { viewModel.dropTask(task) },
            )
        }
        if (tasks.size > SECTION_PREVIEW) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    if (expanded) stringResource(R.string.action_show_less)
                    else stringResource(R.string.action_show_more, tasks.size - SECTION_PREVIEW),
                )
            }
        }
    }
}

@Composable
private fun CandidateRow(
    task: Task,
    color: Color?,
    detail: String?,
    canCommit: Boolean,
    onOpen: () -> Unit,
    onCommit: () -> Unit,
    onTomorrow: () -> Unit,
    onLetGo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    color?.let { ListDot(it, size = 8.dp) }
                    Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    PutOffChip(task.rescheduleCount)
                }
            }
            FilledTonalIconButton(onClick = onCommit, enabled = canCommit) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.action_commit))
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_tomorrow)) }, onClick = {
                        menu = false
                        onTomorrow()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_let_go)) }, onClick = {
                        menu = false
                        onLetGo()
                    })
                }
            }
        }
    }
}

@Composable
private fun ReviewContent(
    viewModel: TasksViewModel,
    today: LocalDate,
    onOpenTask: (Long) -> Unit,
    onMove: (Task) -> Unit,
) {
    val context = LocalContext.current
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val listById = lists.orEmpty().associateBy { it.id }

    val open = tasks.orEmpty().filter { it.state == TaskState.OPEN && it.dueDate != null && it.dueDate <= today }
        .sortedWith(compareBy<Task>({ it.dueDate }, { it.dueMinute ?: Int.MAX_VALUE }))
    val doneToday = tasks.orEmpty().count { task ->
        task.state == TaskState.DONE && task.completedAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } == today
    }
    val dayHabits = habits.orEmpty().filter { habit ->
        !habit.archived && histories[habit.id]?.let { it.isScheduled(today) && !it.isPaused(today) } == true
    }
    val habitsLeft = dayHabits.count { histories[it.id]?.needsReminder(today) == true }

    Text(stringResource(R.string.review_title), style = MaterialTheme.typography.headlineMedium)
    FieldHint(stringResource(R.string.review_intro))
    Text(
        pluralStringResource(R.plurals.review_done_count, doneToday, doneToday),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.section_tasks_to_decide))
        if (open.isEmpty()) {
            Text(stringResource(R.string.routine_no_tasks), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        open.forEach { task ->
            ReviewTaskCard(
                task = task,
                color = listById[task.listId]?.color?.let { Color(it) },
                detail = dueText(context, task, today),
                onOpen = { onOpenTask(task.id) },
                onDone = { viewModel.setDone(task, true) },
                onTomorrow = { viewModel.moveTask(task, today.plusDays(1), task.dueMinute) },
                onMove = { onMove(task) },
                onLetGo = { viewModel.dropTask(task) },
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

@Composable
private fun ReviewTaskCard(
    task: Task,
    color: Color?,
    detail: String?,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onTomorrow: () -> Unit,
    onMove: () -> Unit,
    onLetGo: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                color?.let { ListDot(it) }
                Text(task.title, style = MaterialTheme.typography.bodyLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                PutOffChip(task.rescheduleCount)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = onDone) { Text(stringResource(R.string.action_done)) }
                TextButton(onClick = onTomorrow) { Text(stringResource(R.string.action_tomorrow)) }
                TextButton(onClick = onMove) { Text(stringResource(R.string.action_move)) }
                TextButton(onClick = onLetGo) { Text(stringResource(R.string.action_let_go)) }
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
            Text(habit.label, style = MaterialTheme.typography.bodyLarge)
            Text(habitProgressText(context, habit, history, today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (habit.type != HabitType.AVOID && (state == DayState.PENDING || state == DayState.PARTIAL || state == DayState.OPTIONAL)) {
            TextButton(onClick = { viewModel.skipHabit(habit, today) }) { Text(stringResource(R.string.action_skip)) }
        }
    }
}
