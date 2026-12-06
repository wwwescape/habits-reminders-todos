package com.wwwescape.habitsreminderstodos.ui.screens.task

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.ChallengeSetup
import com.wwwescape.habitsreminderstodos.ui.components.DateDialog
import com.wwwescape.habitsreminderstodos.ui.components.TriggerEditor
import com.wwwescape.habitsreminderstodos.ui.components.EditorScaffold
import com.wwwescape.habitsreminderstodos.ui.components.FieldHint
import com.wwwescape.habitsreminderstodos.ui.components.FormSection
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.NagLevelChips
import com.wwwescape.habitsreminderstodos.ui.components.TimeDialog
import com.wwwescape.habitsreminderstodos.ui.components.color
import com.wwwescape.habitsreminderstodos.ui.components.labelRes
import com.wwwescape.habitsreminderstodos.util.dayText
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.offsetText
import com.wwwescape.habitsreminderstodos.util.recurrenceText
import java.time.LocalDate

/** Reminder choices, in minutes before the due time. */
private val OffsetChoices = listOf(0, 5, 15, 30, 60, 120, 1440, 2880, 10080)

private enum class EditorDialog { DATE, TIME, REPEAT, DELETE }

/** Creates or edits a task: what, where, when, how it reminds, and its checklist. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    taskId: Long,
    listId: Long,
    dueEpochDay: Long,
    text: String,
    tasksViewModel: TasksViewModel,
    onDone: () -> Unit,
    onManagePlaces: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TaskEditorViewModel = viewModel(),
) {
    LaunchedEffect(taskId, listId, dueEpochDay, text) { viewModel.load(taskId, listId, dueEpochDay, text) }
    if (!viewModel.loaded) return
    val context = LocalContext.current
    val draft = viewModel.draft
    val lists by tasksViewModel.lists.collectAsStateWithLifecycle()
    val settings by tasksViewModel.settings.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<EditorDialog?>(null) }
    var newStep by remember { mutableStateOf("") }
    val titleFocus = remember { FocusRequester() }
    val places by remember { AppDatabase.get(context).triggers().observePlaces() }.collectAsState(initial = emptyList())
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
            viewModel.addAttachment(name, uri.toString(), context.contentResolver.getType(uri).orEmpty())
        }
    }
    LaunchedEffect(Unit) { if (draft.id == 0L) titleFocus.requestFocus() }

    EditorScaffold(
        actionLabel = stringResource(R.string.action_save),
        actionEnabled = draft.canSave,
        onAction = { viewModel.save(onDone) },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = draft.title,
            onValueChange = { value -> viewModel.update { it.copy(title = value) } },
            label = { Text(stringResource(R.string.field_title)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
        )
        OutlinedTextField(
            value = draft.notes,
            onValueChange = { value -> viewModel.update { it.copy(notes = value) } },
            label = { Text(stringResource(R.string.field_notes)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        FormSection(stringResource(R.string.section_when)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val today = LocalDate.now()
                listOf(today, today.plusDays(1)).forEach { date ->
                    FilterChip(
                        selected = draft.dueDate == date,
                        onClick = { viewModel.setDueDate(if (draft.dueDate == date) null else date) },
                        label = { Text(dayText(context, date, today)) },
                    )
                }
                val other = draft.dueDate?.takeIf { it != today && it != today.plusDays(1) }
                FilterChip(
                    selected = other != null,
                    onClick = { dialog = EditorDialog.DATE },
                    leadingIcon = { Icon(Icons.Rounded.CalendarToday, contentDescription = null) },
                    label = { Text(other?.let { dayText(context, it, today) } ?: stringResource(R.string.action_pick_date)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (draft.dueMinute != null) {
                    InputChip(
                        selected = true,
                        onClick = { dialog = EditorDialog.TIME },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        label = { Text(formatMinute(context, draft.dueMinute)) },
                    )
                    TextButton(onClick = { viewModel.setDueMinute(null) }) { Text(stringResource(R.string.action_any_time)) }
                } else {
                    AssistChip(
                        onClick = { dialog = EditorDialog.TIME },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        label = { Text(stringResource(R.string.action_add_time)) },
                    )
                }
            }
            if (draft.dueDate == null) FieldHint(stringResource(R.string.hint_no_date))
        }

        FormSection(stringResource(R.string.section_reminders)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OffsetChoices.forEach { offset ->
                    FilterChip(
                        selected = offset in draft.reminderOffsets,
                        onClick = { viewModel.toggleOffset(offset) },
                        label = { Text(offsetText(context, offset)) },
                    )
                }
            }
            FieldHint(
                if (draft.dueMinute == null && draft.reminderOffsets.isNotEmpty()) {
                    stringResource(R.string.hint_reminder_any_time, formatMinute(context, settings.reminders.defaultReminderMinute))
                } else {
                    stringResource(R.string.hint_reminders)
                },
            )
            Text(stringResource(R.string.field_nag), style = MaterialTheme.typography.labelLarge)
            NagLevelChips(selected = draft.nagLevel, onSelect = { level -> viewModel.update { it.copy(nagLevel = level) } }, allowDefault = true)
            Text(stringResource(R.string.field_challenge), style = MaterialTheme.typography.labelLarge)
            ChallengeSetup(
                challenge = draft.challenge,
                key = draft.challengeKey,
                onChallenge = { c -> viewModel.update { it.copy(challenge = c) } },
                onKey = { k -> viewModel.update { it.copy(challengeKey = k) } },
                allowChecklist = true,
            )
            Text(stringResource(R.string.field_triggers), style = MaterialTheme.typography.labelLarge)
            TriggerEditor(
                triggers = draft.triggers,
                places = places,
                onChange = { value -> viewModel.update { it.copy(triggers = value) } },
                onManagePlaces = onManagePlaces,
            )
        }

        FormSection(stringResource(R.string.field_repeat)) {
            OutlinedButton(onClick = { dialog = EditorDialog.REPEAT }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Repeat, contentDescription = null)
                Text(recurrenceText(context, draft.recurrence), modifier = Modifier.padding(start = 8.dp))
            }
        }

        FormSection(stringResource(R.string.section_list_priority)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lists.orEmpty().forEach { list ->
                    FilterChip(
                        selected = draft.listId == list.id,
                        onClick = { viewModel.update { it.copy(listId = list.id) } },
                        leadingIcon = { ListDot(Color(list.color)) },
                        label = { Text(list.name) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { priority ->
                    val tint = priority.color()
                    FilterChip(
                        selected = draft.priority == priority,
                        onClick = { viewModel.update { it.copy(priority = priority) } },
                        leadingIcon = if (tint != null) ({ ListDot(tint) }) else null,
                        label = { Text(stringResource(priority.labelRes())) },
                    )
                }
            }
        }

        FormSection(stringResource(R.string.section_checklist)) {
            draft.steps.forEach { step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = step.done, onCheckedChange = { done -> viewModel.updateStep(step.key) { it.copy(done = done) } })
                    OutlinedTextField(
                        value = step.title,
                        onValueChange = { value -> viewModel.updateStep(step.key) { it.copy(title = value) } },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.removeStep(step.key) }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_step))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newStep,
                    onValueChange = { newStep = it },
                    placeholder = { Text(stringResource(R.string.field_new_step)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        viewModel.addStep(newStep)
                        newStep = ""
                    }),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = newStep.isNotBlank(),
                    onClick = {
                        viewModel.addStep(newStep)
                        newStep = ""
                    },
                ) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_step)) }
            }
        }

        FormSection(stringResource(R.string.section_attachments)) {
            draft.attachments.forEach { attachment ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW)
                                        .setDataAndType(Uri.parse(attachment.uri), attachment.mimeType.ifBlank { "*/*" })
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null)
                        Text(attachment.name, maxLines = 1, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    }
                    IconButton(onClick = { viewModel.removeAttachment(attachment) }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_attachment, attachment.name))
                    }
                }
            }
            OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text(stringResource(R.string.action_attach_file), modifier = Modifier.padding(start = 8.dp))
            }
        }

        if (draft.id != 0L) {
            TextButton(onClick = { dialog = EditorDialog.DELETE }) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.action_delete_task), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    val dismiss = { dialog = null }
    when (dialog) {
        EditorDialog.DATE -> DateDialog(
            initial = draft.dueDate ?: LocalDate.now(),
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setDueDate(it)
            },
        )
        EditorDialog.TIME -> TimeDialog(
            initialMinute = draft.dueMinute ?: settings.reminders.defaultReminderMinute,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setDueMinute(it)
            },
        )
        EditorDialog.REPEAT -> RepeatDialog(
            initial = draft.recurrence,
            due = draft.dueDate ?: LocalDate.now(),
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setRecurrence(it)
            },
        )
        EditorDialog.DELETE -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.delete_task_title)) },
            text = { Text(stringResource(R.string.delete_task_body, draft.title)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    viewModel.delete(onDone)
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        null -> Unit
    }
}
