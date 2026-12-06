package com.wwwescape.habitsreminderstodos.ui.screens.upcoming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.TaskOrder
import com.wwwescape.habitsreminderstodos.ui.components.TaskRow
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.util.dayText
import java.time.LocalDate

/** How far ahead Upcoming looks. */
private const val DAYS_AHEAD = 30L

/** A task on a day ahead: its current instance, or a later instance of a repeating task. */
private data class Entry(val task: Task, val date: LocalDate, val projected: Boolean)

/** The next 30 days, day by day, including the later instances of repeating tasks. */
@Composable
fun UpcomingScreen(
    viewModel: TasksViewModel,
    onOpenTask: (Long) -> Unit,
    onNewTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val subtasks by viewModel.subtasks.collectAsStateWithLifecycle()
    val today = rememberNow().toLocalDate()
    val until = today.plusDays(DAYS_AHEAD)
    val listById = remember(lists) { lists.orEmpty().associateBy { it.id } }

    val entries = remember(tasks, today) {
        tasks.orEmpty()
            .filter { it.state == TaskState.OPEN && it.dueDate != null }
            .flatMap { task ->
                val due = task.dueDate!!
                val current = if (due > today && due <= until) listOf(Entry(task, due, projected = false)) else emptyList()
                val later = task.recurrence.between(maxOf(due, today), until).map { Entry(task, it, projected = true) }
                current + later
            }
            .groupBy { it.date }
            .toSortedMap()
            .mapValues { (_, day) -> day.sortedWith(compareBy(TaskOrder) { it.task }) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (tasks != null && entries.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(R.string.empty_upcoming_title),
                            body = stringResource(R.string.empty_upcoming_body),
                            icon = Icons.Rounded.CalendarMonth,
                        )
                    }
                }
                entries.forEach { (date, sorted) ->
                    item(key = "day-$date") { SectionLabel(dayText(context, date, today)) }
                    items(sorted, key = { "${it.date}-${it.task.id}" }) { entry ->
                        TaskRow(
                            task = entry.task,
                            subtasks = if (entry.projected) emptyList() else subtasks[entry.task.id].orEmpty(),
                            list = listById[entry.task.listId],
                            overdue = false,
                            onCheckedChange = { viewModel.setDone(entry.task, it) },
                            onClick = { onOpenTask(entry.task.id) },
                            projected = entry.projected,
                            projectedDate = entry.date.takeIf { entry.projected },
                        )
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewTask,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_new_task)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}
