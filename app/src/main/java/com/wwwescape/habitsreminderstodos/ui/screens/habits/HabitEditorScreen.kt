package com.wwwescape.habitsreminderstodos.ui.screens.habits

import com.wwwescape.habitsreminderstodos.util.currentLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.habits.FrequencyKind
import com.wwwescape.habitsreminderstodos.data.habits.HabitFrequency
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.ChallengeSetup
import com.wwwescape.habitsreminderstodos.ui.components.ColorSwatch
import com.wwwescape.habitsreminderstodos.ui.components.DateDialog
import com.wwwescape.habitsreminderstodos.ui.components.EditorScaffold
import com.wwwescape.habitsreminderstodos.ui.components.FieldHint
import com.wwwescape.habitsreminderstodos.ui.components.EmojiChooser
import com.wwwescape.habitsreminderstodos.ui.components.FormSection
import com.wwwescape.habitsreminderstodos.ui.components.ListColors
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.NagLevelChips
import com.wwwescape.habitsreminderstodos.ui.components.TimeDialog
import com.wwwescape.habitsreminderstodos.ui.components.TriggerEditor
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.ui.components.rememberWeekStart
import com.wwwescape.habitsreminderstodos.ui.components.weekDays
import com.wwwescape.habitsreminderstodos.util.dayText
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.offsetText
import java.time.LocalDate
import java.time.format.TextStyle

/** Reminder choices, in minutes before each time. All within the day: a habit repeats too often
 * for "a day before". */
private val HabitOffsetChoices = listOf(0, 5, 10, 15, 20, 30, 45, 60, 120, 180)

private enum class HabitDialog { TIME, START, DELETE }

/** Creates or edits a habit: what it is, when and how often, how it reminds, and how it's
 * grouped. When and Reminders work as they do for a task. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(
    habitId: Long,
    tasksViewModel: TasksViewModel,
    onDone: () -> Unit,
    onDeleted: () -> Unit,
    onManagePlaces: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HabitEditorViewModel = viewModel(),
) {
    LaunchedEffect(habitId) { viewModel.load(habitId) }
    if (!viewModel.loaded) return
    val context = LocalContext.current
    val habit = viewModel.habit
    val habits by tasksViewModel.habits.collectAsStateWithLifecycle()
    val groups by tasksViewModel.habitGroups.collectAsStateWithLifecycle()
    val places by remember { AppDatabase.get(context).triggers().observePlaces() }.collectAsState(initial = emptyList())
    val weekStart = rememberWeekStart()
    val today = rememberNow().toLocalDate()
    var dialog by remember { mutableStateOf<HabitDialog?>(null) }

    EditorScaffold(
        actionLabel = stringResource(R.string.action_save),
        actionEnabled = viewModel.canSave,
        onAction = { viewModel.save(onDone) },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = habit.name,
            onValueChange = viewModel::setName,
            label = { Text(stringResource(R.string.field_habit_name)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = habit.notes,
            onValueChange = { value -> viewModel.update { it.copy(notes = value) } },
            label = { Text(stringResource(R.string.field_notes)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        FormSection(stringResource(R.string.section_habit_type)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    HabitType.YES_NO to R.string.habit_type_yes_no,
                    HabitType.MEASURABLE to R.string.habit_type_measurable,
                    HabitType.AVOID to R.string.habit_type_avoid,
                ).forEach { (type, label) ->
                    FilterChip(selected = habit.type == type, onClick = { viewModel.setType(type) }, label = { Text(stringResource(label)) })
                }
            }
            FieldHint(
                stringResource(
                    when (habit.type) {
                        HabitType.YES_NO -> R.string.habit_type_yes_no_hint
                        HabitType.MEASURABLE -> R.string.habit_type_measurable_hint
                        HabitType.AVOID -> R.string.habit_type_avoid_hint
                    },
                ),
            )
            if (habit.type == HabitType.MEASURABLE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = viewModel.targetText,
                        onValueChange = viewModel::setTarget,
                        label = { Text(stringResource(R.string.field_target)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = habit.unit,
                        onValueChange = { value -> viewModel.update { it.copy(unit = value) } },
                        label = { Text(stringResource(R.string.field_unit)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        FormSection(stringResource(R.string.section_when)) {
            val freq = habit.frequency
            fun setFreq(f: HabitFrequency) = viewModel.update { it.copy(frequency = f) }
            Text(stringResource(R.string.field_days), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = freq.isEveryDay,
                    onClick = { setFreq(HabitFrequency()) },
                    label = { Text(stringResource(R.string.freq_daily)) },
                )
                weekDays(weekStart).forEach { day ->
                    FilterChip(
                        selected = freq.kind == FrequencyKind.WEEKDAYS && !freq.isEveryDay && freq.hasWeekday(day),
                        onClick = { setFreq(freq.toggleDay(day)) },
                        label = { Text(day.getDisplayName(TextStyle.SHORT, currentLocale())) },
                    )
                }
            }
            Text(stringResource(R.string.field_flexible), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(FrequencyKind.TIMES_PER_WEEK, R.string.freq_per_week, 3),
                    Triple(FrequencyKind.TIMES_PER_MONTH, R.string.freq_per_month, 10),
                    Triple(FrequencyKind.EVERY_N_DAYS, R.string.freq_every_n, 2),
                ).forEach { (kind, label, initial) ->
                    FilterChip(
                        selected = freq.kind == kind,
                        onClick = { if (freq.kind != kind) setFreq(HabitFrequency(kind, n = initial)) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            val most = when (freq.kind) {
                FrequencyKind.TIMES_PER_WEEK -> 7
                FrequencyKind.TIMES_PER_MONTH -> 31
                FrequencyKind.EVERY_N_DAYS -> 30
                FrequencyKind.DAILY, FrequencyKind.WEEKDAYS -> null
            }
            if (most != null) {
                Stepper(
                    label = stringResource(
                        when (freq.kind) {
                            FrequencyKind.TIMES_PER_WEEK -> R.string.freq_times_week
                            FrequencyKind.TIMES_PER_MONTH -> R.string.freq_times_month
                            else -> R.string.freq_days_apart
                        },
                        freq.n,
                    ),
                    onLess = { setFreq(freq.copy(n = (freq.n - 1).coerceAtLeast(1))) },
                    onMore = { setFreq(freq.copy(n = (freq.n + 1).coerceAtMost(most))) },
                )
            }
            Text(stringResource(R.string.field_times), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                habit.reminderMinutes.forEach { minute ->
                    InputChip(
                        selected = true,
                        onClick = { viewModel.removeTime(minute) },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_time)) },
                        label = { Text(formatMinute(context, minute)) },
                    )
                }
                AssistChip(
                    onClick = { dialog = HabitDialog.TIME },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    label = { Text(stringResource(R.string.action_add_time)) },
                )
            }
            if (habit.reminderMinutes.isEmpty()) FieldHint(stringResource(R.string.hint_habit_any_time))
            Text(stringResource(R.string.field_starts), style = MaterialTheme.typography.labelLarge)
            StartChips(
                start = habit.startDate,
                savedStart = viewModel.savedStart,
                today = today,
                onSelect = { date -> viewModel.update { it.copy(startDate = date) } },
                onPickDate = { dialog = HabitDialog.START },
            )
        }

        FormSection(stringResource(R.string.section_reminders)) {
            if (habit.reminderMinutes.isEmpty()) {
                FieldHint(stringResource(R.string.hint_habit_needs_time))
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitOffsetChoices.forEach { offset ->
                        FilterChip(
                            selected = offset in habit.reminderOffsets,
                            onClick = { viewModel.toggleOffset(offset) },
                            label = { Text(if (offset == 0) stringResource(R.string.reminder_at_time) else offsetText(context, offset)) },
                        )
                    }
                }
                FieldHint(stringResource(R.string.hint_habit_reminders))
            }
            Text(stringResource(R.string.field_nag), style = MaterialTheme.typography.labelLarge)
            NagLevelChips(
                selected = habit.nagLevel,
                onSelect = { level -> viewModel.update { it.copy(nagLevel = level) } },
                allowDefault = true,
                defaultLabel = R.string.nag_habit_default,
                defaultDescription = R.string.nag_habit_default_description,
            )
            Text(stringResource(R.string.field_challenge), style = MaterialTheme.typography.labelLarge)
            ChallengeSetup(
                challenge = habit.challenge,
                key = habit.challengeKey,
                onChallenge = { c -> viewModel.update { it.copy(challenge = c) } },
                onKey = { k -> viewModel.update { it.copy(challengeKey = k) } },
                allowChecklist = false,
            )
            Text(stringResource(R.string.field_triggers), style = MaterialTheme.typography.labelLarge)
            TriggerEditor(triggers = viewModel.triggers, places = places, onChange = viewModel::updateTriggers, onManagePlaces = onManagePlaces)
        }

        FormSection(stringResource(R.string.section_skips_stacking)) {
            Stepper(
                label = context.resources.getQuantityString(R.plurals.skips_per_month, habit.skipsPerMonth, habit.skipsPerMonth),
                onLess = { viewModel.update { it.copy(skipsPerMonth = (it.skipsPerMonth - 1).coerceAtLeast(0)) } },
                onMore = { viewModel.update { it.copy(skipsPerMonth = (it.skipsPerMonth + 1).coerceAtMost(10)) } },
            )
            FieldHint(stringResource(R.string.hint_skips))
            val others = habits.orEmpty().filter { it.id != habit.id && !it.archived }
            if (others.isNotEmpty()) {
                Text(stringResource(R.string.field_stack_after), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = habit.stackAfterHabitId == null,
                        onClick = { viewModel.update { it.copy(stackAfterHabitId = null) } },
                        label = { Text(stringResource(R.string.stack_none)) },
                    )
                    others.forEach { other ->
                        FilterChip(
                            selected = habit.stackAfterHabitId == other.id,
                            onClick = { viewModel.update { it.copy(stackAfterHabitId = other.id) } },
                            leadingIcon = { ListDot(Color(other.color)) },
                            label = { Text(other.name) },
                        )
                    }
                }
                if (habit.stackAfterHabitId != null) {
                    Stepper(
                        label = context.resources.getQuantityString(R.plurals.stack_delay, habit.stackDelayMinutes, habit.stackDelayMinutes),
                        onLess = { viewModel.update { it.copy(stackDelayMinutes = (it.stackDelayMinutes - 5).coerceAtLeast(0)) } },
                        onMore = { viewModel.update { it.copy(stackDelayMinutes = (it.stackDelayMinutes + 5).coerceAtMost(240)) } },
                    )
                }
            }
        }

        FormSection(stringResource(R.string.section_habit_emoji)) {
            EmojiChooser(selected = habit.emoji, color = Color(habit.color), onSelect = viewModel::setEmoji)
        }

        FormSection(stringResource(R.string.section_group_color)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = habit.groupId == null,
                    onClick = { viewModel.update { it.copy(groupId = null) } },
                    label = { Text(stringResource(R.string.habits_ungrouped)) },
                )
                groups.forEach { group ->
                    FilterChip(
                        selected = habit.groupId == group.id,
                        onClick = { viewModel.update { it.copy(groupId = group.id) } },
                        leadingIcon = { ListDot(Color(group.color)) },
                        label = { Text(group.name) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ListColors.forEach { option ->
                    ColorSwatch(Color(option), option == habit.color, onClick = { viewModel.update { it.copy(color = option) } })
                }
            }
        }

        if (habit.id != 0L) {
            TextButton(onClick = { tasksViewModel.setArchived(habit, !habit.archived); onDone() }) {
                Icon(if (habit.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, contentDescription = null)
                Text(stringResource(if (habit.archived) R.string.action_unarchive else R.string.action_archive), modifier = Modifier.padding(start = 8.dp))
            }
            TextButton(onClick = { dialog = HabitDialog.DELETE }) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.action_delete_habit), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    val dismiss = { dialog = null }
    when (dialog) {
        HabitDialog.TIME -> TimeDialog(initialMinute = 9 * 60, onDismiss = dismiss, onConfirm = {
            dialog = null
            viewModel.addTime(it)
        })
        HabitDialog.START -> DateDialog(
            initial = maxOf(habit.startDate, today.plusDays(1)),
            onDismiss = dismiss,
            onConfirm = { date ->
                dialog = null
                viewModel.update { it.copy(startDate = date) }
            },
            earliest = today.plusDays(1),
        )
        HabitDialog.DELETE -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.delete_habit_title)) },
            text = { Text(stringResource(R.string.delete_habit_body, habit.name)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    viewModel.delete(onDeleted)
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        null -> Unit
    }
}

/** When the habit starts: today, tomorrow, or a later date. A habit that started earlier also
 * offers its own start date, so it can be kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartChips(
    start: LocalDate,
    savedStart: LocalDate?,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onPickDate: () -> Unit,
) {
    val context = LocalContext.current
    val tomorrow = today.plusDays(1)
    val started = savedStart?.takeIf { it < today }
    val picked = start > tomorrow
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        started?.let { date ->
            FilterChip(selected = start == date, onClick = { onSelect(date) }, label = { Text(dayText(context, date, today)) })
        }
        FilterChip(selected = start == today, onClick = { onSelect(today) }, label = { Text(stringResource(R.string.today)) })
        FilterChip(selected = start == tomorrow, onClick = { onSelect(tomorrow) }, label = { Text(stringResource(R.string.tomorrow)) })
        FilterChip(
            selected = picked,
            onClick = onPickDate,
            leadingIcon = { Icon(Icons.Rounded.CalendarToday, contentDescription = null) },
            label = { Text(if (picked) dayText(context, start, today) else stringResource(R.string.action_pick_date)) },
        )
    }
    if (started != null && start > started) FieldHint(stringResource(R.string.hint_start_moved))
}

@Composable
fun Stepper(label: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onLess) { Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_less)) }
        IconButton(onClick = onMore) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_more)) }
    }
}
