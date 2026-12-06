package com.wwwescape.habitsreminderstodos.ui.screens.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.HabitGroup
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.ColorSwatch
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.HabitRow
import com.wwwescape.habitsreminderstodos.ui.components.ListColors
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow

/** All habits, by group, each with today's state, the last week, and a check button. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    viewModel: TasksViewModel,
    onOpenHabit: (Long) -> Unit,
    onNewHabit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val groups by viewModel.habitGroups.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val today = rememberNow().toLocalDate()
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<HabitGroup?>(null) }

    val active = habits.orEmpty().filter { !it.archived }
    val archived = habits.orEmpty().filter { it.archived }
    val groupById = groups.associateBy { it.id }
    val sections = active.groupBy { it.groupId?.takeIf { id -> id in groupById } }
        .toSortedMap(compareBy<Long?> { id -> id?.let { groupById[it]?.sortOrder } ?: Int.MAX_VALUE }.thenBy { it ?: Long.MAX_VALUE })

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (active.isNotEmpty()) {
                    item(key = "view") {
                        // Week or grid: how much history each card shows.
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(
                                    selected = !settings.feel.habitGrid,
                                    onClick = { viewModel.setHabitGrid(false) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    icon = {},
                                    label = { Text(stringResource(R.string.habits_view_week)) },
                                )
                                SegmentedButton(
                                    selected = settings.feel.habitGrid,
                                    onClick = { viewModel.setHabitGrid(true) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    icon = {},
                                    label = { Text(stringResource(R.string.habits_view_grid)) },
                                )
                            }
                        }
                    }
                }
                if (habits != null && active.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(R.string.empty_habits_title),
                            body = stringResource(R.string.empty_habits_body),
                            icon = Icons.Rounded.Repeat,
                        )
                    }
                }
                sections.forEach { (groupId, inGroup) ->
                    val group = groupId?.let { groupById[it] }
                    if (sections.size > 1 || group != null) {
                        item(key = "group-$groupId") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                group?.let { ListDot(Color(it.color)) }
                                Box(modifier = Modifier.padding(start = if (group != null) 8.dp else 0.dp).weight(1f)) {
                                    SectionLabel(group?.name ?: stringResource(R.string.habits_ungrouped))
                                }
                                if (group != null) {
                                    IconButton(onClick = { editingGroup = group }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.title_edit_group))
                                    }
                                }
                            }
                        }
                    }
                    items(inGroup, key = { "habit-${it.id}" }) { habit ->
                        HabitRow(
                            habit = habit,
                            history = histories[habit.id],
                            today = today,
                            weekStart = settings.weekStart.day,
                            onTap = { viewModel.tapHabit(habit, today, histories[habit.id]) },
                            onOpen = { onOpenHabit(habit.id) },
                            grid = settings.feel.habitGrid,
                        )
                    }
                }
                item(key = "groups") {
                    TextButton(onClick = { editingGroup = HabitGroup(name = "", color = ListColors[groups.size % ListColors.size]) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text(stringResource(R.string.action_new_group), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (archived.isNotEmpty()) {
                    item(key = "archived-toggle") {
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Text(
                                stringResource(if (showArchived) R.string.hide_archived else R.string.show_archived, archived.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (showArchived) {
                        items(archived, key = { "archived-${it.id}" }) { habit ->
                            HabitRow(
                                habit = habit,
                                history = histories[habit.id],
                                today = today,
                                weekStart = settings.weekStart.day,
                                onTap = { onOpenHabit(habit.id) },
                                onOpen = { onOpenHabit(habit.id) },
                                tapToLog = false,
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewHabit,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_new_habit)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editingGroup?.let { group ->
        GroupDialog(
            initial = group,
            onDismiss = { editingGroup = null },
            onSave = {
                editingGroup = null
                viewModel.saveGroup(it)
            },
            onDelete = if (group.id != 0L) {
                {
                    editingGroup = null
                    viewModel.deleteGroup(group)
                }
            } else {
                null
            },
        )
    }
}

/** A habit group's name and color. Deleting a group keeps its habits, ungrouped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupDialog(initial: HabitGroup, onDismiss: () -> Unit, onSave: (HabitGroup) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(initial.name) }
    var color by remember { mutableStateOf(initial.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.title_new_group else R.string.title_edit_group)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_group_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ListColors.forEach { option -> ColorSwatch(Color(option), option == color, onClick = { color = option }) }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.padding(start = 4.dp))
                        Text(stringResource(R.string.action_delete_group), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name.trim(), color = color)) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
