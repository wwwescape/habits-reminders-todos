package com.wwwescape.habitsreminderstodos.ui.screens.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.TaskOrder
import com.wwwescape.habitsreminderstodos.ui.components.TaskRow
import com.wwwescape.habitsreminderstodos.ui.components.isOverdue
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.util.nagLabelRes

/** One list: its open tasks in order, and the finished ones tucked away below. */
@Composable
fun ListDetailScreen(
    listId: Long,
    viewModel: TasksViewModel,
    onOpenTask: (Long) -> Unit,
    onNewTask: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val subtasks by viewModel.subtasks.collectAsStateWithLifecycle()
    val list = lists?.find { it.id == listId } ?: return
    val now = rememberNow()
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var showClosed by rememberSaveable { mutableStateOf(false) }

    val inList = tasks.orEmpty().filter { it.listId == listId }
    val open = inList.filter { it.state == TaskState.OPEN }.sortedWith(TaskOrder)
    val closed = inList.filter { it.state != TaskState.OPEN }.sortedByDescending { it.completedAt }

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        ListDot(Color(list.color), 12.dp)
                        Text(
                            stringResource(R.string.list_reminders_ring, stringResource(nagLabelRes(list.defaultNag))),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { editing = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.title_edit_list))
                        }
                        if (list.id != AppDatabase.INBOX_ID) {
                            IconButton(onClick = { deleting = true }) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete_list))
                            }
                        }
                    }
                }
                if (tasks != null && open.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(R.string.empty_list_title),
                            body = stringResource(R.string.empty_list_body),
                            icon = Icons.Rounded.Checklist,
                        )
                    }
                }
                items(open, key = { it.id }) { task ->
                    TaskRow(
                        task = task,
                        subtasks = subtasks[task.id].orEmpty(),
                        list = null,
                        overdue = task.isOverdue(now.toLocalDate(), now.hour * 60 + now.minute),
                        onCheckedChange = { viewModel.setDone(task, it) },
                        onClick = { onOpenTask(task.id) },
                    )
                }
                if (closed.isNotEmpty()) {
                    item(key = "closed-toggle") {
                        TextButton(onClick = { showClosed = !showClosed }) {
                            Text(
                                stringResource(if (showClosed) R.string.hide_closed else R.string.show_closed, closed.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (showClosed) {
                        items(closed, key = { "closed-${it.id}" }) { task ->
                            TaskRow(
                                task = task,
                                subtasks = subtasks[task.id].orEmpty(),
                                list = null,
                                overdue = false,
                                onCheckedChange = { viewModel.setDone(task, it) },
                                onClick = { onOpenTask(task.id) },
                            )
                        }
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

    if (editing) {
        ListDialog(
            initial = list,
            onDismiss = { editing = false },
            onSave = {
                editing = false
                viewModel.saveList(it)
            },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_list_title, list.name)) },
            text = { Text(pluralStringResource(R.plurals.delete_list_body, inList.size, inList.size)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    viewModel.deleteList(list.id)
                    onDeleted()
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
