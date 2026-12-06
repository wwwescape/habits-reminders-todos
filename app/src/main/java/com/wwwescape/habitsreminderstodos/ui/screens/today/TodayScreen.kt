package com.wwwescape.habitsreminderstodos.ui.screens.today

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import com.wwwescape.habitsreminderstodos.data.insights.DayPart
import com.wwwescape.habitsreminderstodos.data.insights.Progress
import com.wwwescape.habitsreminderstodos.data.insights.WeekRecap
import com.wwwescape.habitsreminderstodos.ui.components.rememberCountUp
import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.CommitOutcome
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.alarm.RingingCard
import com.wwwescape.habitsreminderstodos.ui.components.CommitmentNumber
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.HabitStrip
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.PermissionPrompts
import com.wwwescape.habitsreminderstodos.ui.components.ProgressRing
import com.wwwescape.habitsreminderstodos.ui.components.PutOffChip
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.TaskOrder
import com.wwwescape.habitsreminderstodos.ui.components.TaskRow
import com.wwwescape.habitsreminderstodos.ui.components.isOverdue
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.util.currentLocale
import com.wwwescape.habitsreminderstodos.util.formatMinute
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** "Also today" rows shown before "Show more". */
private const val ALSO_PREVIEW = 5

/**
 * Today, built around the day's commitments: a header with the day's progress, today's three as
 * large cards that lead with Start, then anything else ringing, the day's habits, and everything
 * else due ("Also today"), kept compact. With nothing committed yet, a card asks to plan the day.
 * The date strip steps through the days around today.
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
    val commitments by viewModel.commitments.collectAsStateWithLifecycle()
    val streak by viewModel.commitmentStreak.collectAsStateWithLifecycle()
    val recap by viewModel.recap.collectAsStateWithLifecycle()
    val now = rememberNow()
    val today = now.toLocalDate()
    val nowMinute = now.hour * 60 + now.minute
    val listById = remember(lists) { lists.orEmpty().associateBy { it.id } }
    val taskById = remember(tasks) { tasks.orEmpty().associateBy { it.id } }
    val openTasks = remember(tasks) { tasks.orEmpty().filter { it.state == TaskState.OPEN } }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var showAllAlso by rememberSaveable { mutableStateOf(false) }
    var offset by rememberSaveable { mutableStateOf(0L) }
    val date = today.plusDays(offset)
    val isToday = offset == 0L
    val actions = remember(viewModel) {
        viewModel.actions(
            onBreakDown = { item -> item.task?.let { onOpenTask(it.id) } },
            onOpenRoutine = { item -> onOpenRoutine(item.type == SourceType.PLAN, item.id) },
        )
    }

    // Today's three.
    val committed = if (isToday) commitments[today].orEmpty().mapNotNull { c -> taskById[c.taskId]?.let { c to it } } else emptyList()
    val committedIds = committed.map { it.second.id }.toSet()
    val committedDone = committed.count { it.first.outcome == CommitOutcome.DONE }
    val ringingTaskIds = ringing.mapNotNull { it.task?.id }.toSet()
    // A committed task that's ringing is answered from its own card.
    val otherRinging = ringing.filter { it.task?.id !in committedIds }

    val open = openTasks.filter { it.id !in ringingTaskIds && it.id !in committedIds }
    val overdue = if (isToday) open.filter { it.isOverdue(today, nowMinute) }.sortedWith(TaskOrder) else emptyList()
    val due = open.filter { it.dueDate == date && !(isToday && it.isOverdue(today, nowMinute)) }.sortedWith(TaskOrder)
    val repeating = remember(openTasks, date, today) {
        if (date > today) {
            openTasks.filter { task ->
                val dueDate = task.dueDate
                dueDate != null && dueDate < date && date in task.recurrence.between(dueDate, date)
            }
        } else {
            emptyList()
        }
    }
    // Closed tasks pile up over the months, so they're only gone through when something changed.
    val closedOnDay = remember(tasks, date) {
        val zone = ZoneId.systemDefault()
        val day = date.atStartOfDay(zone).toInstant().toEpochMilli() until date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        tasks.orEmpty().filter { task -> task.state != TaskState.OPEN && task.completedAt?.let { it in day } == true }
    }
    val doneOnDay = closedOnDay.filter { it.id !in committedIds }
    val dayHabits = if (date <= today) {
        habits.orEmpty().filter { habit ->
            !habit.archived && histories[habit.id]?.let { it.isScheduled(date) && !it.isPaused(date) } == true
        }
    } else {
        emptyList()
    }
    val also = overdue.map { it to true } + due.map { it to false }
    val alsoShown = if (showAllAlso) also else also.take(ALSO_PREVIEW)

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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") {
                    DayHeader(date = date, isToday = isToday, done = committedDone, total = committed.size, streak = streak)
                }
                item(key = "dates") { DateStrip(today = today, selected = date, onSelect = { offset = java.time.temporal.ChronoUnit.DAYS.between(today, it) }) }
                if (isToday) item(key = "permissions") { PermissionPrompts() }

                if (isToday) {
                    if (committed.isEmpty()) {
                        item(key = "pick-three") {
                            PlanCard(count = settings.routine.dailyCommitments, onPlan = { onOpenRoutine(true, 0) })
                        }
                    } else {
                        item(key = "three-label") {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SectionLabel(stringResource(R.string.section_todays_plan))
                                }
                                TextButton(onClick = { onOpenRoutine(true, 0) }) {
                                    Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.action_edit_plan), modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                        itemsIndexed(committed, key = { _, (c, _) -> "commit-${c.taskId}" }) { index, (commitment, task) ->
                            CommitmentCard(
                                number = index + 1,
                                task = task,
                                outcome = commitment.outcome,
                                list = listById[task.listId],
                                subtasks = subtasks[task.id].orEmpty(),
                                ringing = task.id in ringingTaskIds,
                                startMinutes = settings.reminders.startMinutes,
                                onOpen = { onOpenTask(task.id) },
                                onStart = { viewModel.start(task) },
                                onDone = { viewModel.setDone(task, true) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }

                val weekRecap = recap
                val recapAway = settings.feel.recapDismissedOn >= today.toEpochDay() - 1
                if (isToday && weekRecap != null && !recapAway && Progress.showsRecap(today, settings.weekStart.day) &&
                    weekRecap.finished + weekRecap.putOff + weekRecap.letGo > 0
                ) {
                    item(key = "recap") {
                        RecapCard(
                            recap = weekRecap,
                            onShrink = { task -> onOpenTask(task.id) },
                            onDismiss = viewModel::dismissRecap,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (isToday && otherRinging.isNotEmpty()) {
                    item(key = "ringing-label") { SectionLabel(stringResource(R.string.section_needs_answer)) }
                    items(otherRinging, key = { "ringing-${it.occurrence.id}" }) { item ->
                        RingingCard(
                            item = item,
                            subtasks = item.task?.let { subtasks[it.id] }.orEmpty(),
                            morningMinute = settings.reminders.defaultReminderMinute,
                            startMinutes = settings.reminders.startMinutes,
                            focusMinutes = settings.reminders.focusMinutes,
                            actions = actions,
                            modifier = Modifier.animateItem(),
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
                if (also.isNotEmpty() || repeating.isNotEmpty()) {
                    item(key = "also-label") {
                        SectionLabel(if (isToday) stringResource(R.string.section_also_today) else dayTitle(date))
                    }
                    items(alsoShown, key = { (task, _) -> "also-${task.id}" }) { (task, late) ->
                        TaskItem(task, overdueRow = late)
                    }
                    if (also.size > ALSO_PREVIEW) {
                        item(key = "also-more") {
                            TextButton(onClick = { showAllAlso = !showAllAlso }) {
                                Text(
                                    if (showAllAlso) stringResource(R.string.action_show_less)
                                    else stringResource(R.string.action_show_more, also.size - ALSO_PREVIEW),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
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
                val nothing = also.isEmpty() && repeating.isEmpty() && committed.isEmpty() && (!isToday || otherRinging.isEmpty())
                if (tasks != null && nothing && !isToday) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(R.string.empty_day_title),
                            body = stringResource(R.string.empty_day_body),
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

/** The day, large, with its progress ring once anything is committed. */
@Composable
private fun DayHeader(date: LocalDate, isToday: Boolean, done: Int, total: Int, streak: Int) {
    val locale = currentLocale()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (isToday) stringResource(R.string.today_short) else date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMd"), locale)),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (isToday && total > 0) {
                Text(
                    when {
                        done == total -> stringResource(R.string.today_all_done)
                        else -> pluralStringResource(R.plurals.today_left, total - done, total - done)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isToday && streak > 1) StreakChip(streak, modifier = Modifier.padding(top = 6.dp))
        }
        if (isToday && total > 0) ProgressRing(done = done, total = total)
    }
}

/** Nothing committed yet: one clear next step, plan the day. */
@Composable
private fun PlanCard(count: Int, onPlan: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                pluralStringResource(R.plurals.pick_few_title, count, count),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                stringResource(R.string.pick_few_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onPlan, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.plan_title))
            }
        }
    }
}

/** One of today's three: its number and time, the title large, and Start as the next step. */
@Composable
private fun CommitmentCard(
    number: Int,
    task: Task,
    outcome: CommitOutcome?,
    list: TaskList?,
    subtasks: List<Subtask>,
    ringing: Boolean,
    startMinutes: Int,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settled = outcome != null
    val container by animateColorAsState(
        if (settled) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "commitment",
    )
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = container),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CommitmentNumber(number, done = outcome == CommitOutcome.DONE, size = 28.dp)
                task.dueMinute?.let {
                    Text(formatMinute(context, it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                list?.let { ListDot(Color(it.color), size = 8.dp) }
                if (ringing && !settled) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                if (!settled) PutOffChip(task.rescheduleCount)
                if (outcome == CommitOutcome.LET_GO) {
                    Text(stringResource(R.string.commitment_let_go), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                task.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (settled) TextDecoration.LineThrough else null,
                color = if (settled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (subtasks.isNotEmpty() && !settled) {
                val next = subtasks.firstOrNull { !it.done }
                Text(
                    next?.let { stringResource(R.string.commitment_next_step, it.title) }
                        ?: stringResource(R.string.commitment_steps_done),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!settled) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onStart, shape = MaterialTheme.shapes.large, modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_start_minutes, startMinutes))
                    }
                    FilledTonalIconButton(
                        // The celebration host gives the haptic, with the burst.
                        onClick = onDone,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.action_done_already))
                    }
                }
            }
        }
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

/** Days in a row of finishing the plan, small, under the date. */
@Composable
private fun StreakChip(streak: Int, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)) {
            Icon(
                Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(
                pluralStringResource(R.plurals.commitment_streak_short, streak, streak),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** At the turn of the week: what got done, put off and let go, the best time of day, and the
 * task put off most, with a nudge to shrink it. */
@Composable
private fun RecapCard(recap: WeekRecap, onShrink: (Task) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        val onContainer = MaterialTheme.colorScheme.onSecondaryContainer
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.recap_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_dismiss), tint = onContainer)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                RecapNumber(rememberCountUp(recap.finished.toLong()).toInt(), stringResource(R.string.recap_finished), Modifier.weight(1f))
                RecapNumber(rememberCountUp(recap.putOff.toLong()).toInt(), stringResource(R.string.recap_put_off), Modifier.weight(1f))
                RecapNumber(rememberCountUp(recap.letGo.toLong()).toInt(), stringResource(R.string.recap_let_go), Modifier.weight(1f))
            }
            recap.bestPart?.let { part ->
                Text(
                    stringResource(R.string.recap_best_part, stringResource(dayPartRes(part))),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onContainer,
                )
            }
            recap.mostPutOff?.let { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.recap_most_put_off, task.rescheduleCount, task.title, task.rescheduleCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = { onShrink(task) }) { Text(stringResource(R.string.recap_shrink_it)) }
                }
            }
        }
    }
}

@Composable
private fun RecapNumber(value: Int, label: String, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun dayPartRes(part: DayPart): Int = when (part) {
    DayPart.MORNING -> R.string.day_part_morning
    DayPart.AFTERNOON -> R.string.day_part_afternoon
    DayPart.EVENING -> R.string.day_part_evening
    DayPart.NIGHT -> R.string.day_part_night
}
