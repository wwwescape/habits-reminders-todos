package com.wwwescape.habitsreminderstodos.ui.screens.habits

import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.util.currentLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.habits.DayState
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.DateDialog
import com.wwwescape.habitsreminderstodos.ui.components.FormSection
import com.wwwescape.habitsreminderstodos.ui.components.HabitHeatmap
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.dayStateLabelRes
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.ui.components.weekDays
import com.wwwescape.habitsreminderstodos.util.formatAmount
import com.wwwescape.habitsreminderstodos.util.formatDate
import com.wwwescape.habitsreminderstodos.util.formatShortDate
import com.wwwescape.habitsreminderstodos.util.habitProgressText
import com.wwwescape.habitsreminderstodos.util.streakText
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

/** One habit: its streak and rates, the calendar to fill in or correct, its weekdays and pauses. */
@Composable
fun HabitDetailScreen(
    habitId: Long,
    viewModel: TasksViewModel,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val habit = habits?.find { it.id == habitId } ?: return
    val history = histories[habitId] ?: return
    val context = LocalContext.current
    val today = rememberNow().toLocalDate()
    val color = Color(habit.color)
    var openDay by remember { mutableStateOf<LocalDate?>(null) }
    var pausing by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(habit.label, style = MaterialTheme.typography.headlineSmall)
                        if (habit.notes.isNotBlank()) {
                            Text(habit.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(habitProgressText(context, habit, history, today), style = MaterialTheme.typography.bodyMedium, color = color)
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.title_edit_habit)) }
                }

                StatsRow(habit, history, today)

                FormSection(stringResource(R.string.section_calendar)) {
                    HabitHeatmap(
                        history = history,
                        today = today,
                        weekStart = settings.weekStart.day,
                        color = color,
                        onDayClick = { openDay = it },
                    )
                    Text(stringResource(R.string.hint_tap_day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (!habit.frequency.isQuota && habit.type != HabitType.AVOID) {
                    val rates = history.weekdayRates(today)
                    if (rates.values.any { it != null }) {
                        FormSection(stringResource(R.string.section_by_weekday)) {
                            weekDays(settings.weekStart.day).forEach { day ->
                                val rate = rates[day]
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(day.getDisplayName(TextStyle.SHORT, currentLocale()), modifier = Modifier.width(48.dp))
                                    LinearProgressIndicator(
                                        progress = { (rate ?: 0.0).toFloat() },
                                        color = color,
                                        modifier = Modifier.weight(1f).height(8.dp),
                                    )
                                    Text(rate?.let { "${(it * 100).roundToInt()}%" } ?: "–", modifier = Modifier.width(44.dp))
                                }
                            }
                        }
                    }
                }

                FormSection(stringResource(R.string.section_pauses)) {
                    val pauses = history.pauses.sortedByDescending { it.fromDate }
                    if (pauses.isEmpty()) {
                        Text(stringResource(R.string.pauses_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    pauses.forEach { pause ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.pause_range, formatShortDate(pause.fromDate), formatShortDate(pause.toDate)),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { viewModel.removePause(pause) }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_pause))
                            }
                        }
                    }
                    OutlinedButton(onClick = { pausing = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text(stringResource(R.string.action_add_pause), modifier = Modifier.padding(start = 8.dp))
                    }
                    Text(stringResource(R.string.hint_pauses), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                val recent = viewModel.entriesFor(history).take(30)
                if (recent.isNotEmpty()) {
                    FormSection(stringResource(R.string.section_recent)) {
                        recent.forEach { entry ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(formatDate(entry.date), modifier = Modifier.weight(1f))
                                Text(
                                    when {
                                        habit.type == HabitType.MEASURABLE && entry.status != EntryStatus.SKIPPED -> "${formatAmount(entry.value)} ${habit.unit}".trim()
                                        else -> stringResource(entryLabel(entry.status))
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    openDay?.let { date ->
        DayDialog(
            habit = habit,
            history = history,
            date = date,
            today = today,
            onDismiss = { openDay = null },
            onDone = { amount ->
                openDay = null
                val target = habit.target
                viewModel.setHabitDay(habit, date, amount, if (amount >= target) EntryStatus.DONE else EntryStatus.PARTIAL)
            },
            onSkip = { openDay = null; viewModel.skipHabit(habit, date) },
            onSlip = { openDay = null; viewModel.slipHabit(habit, date) },
            onClear = { openDay = null; viewModel.clearHabitDay(habit, date) },
        )
    }

    if (pausing) PauseDialog(today = today, onDismiss = { pausing = false }, onConfirm = { from, to ->
        pausing = false
        viewModel.addPause(habit, from, to)
    })
}

private fun entryLabel(status: EntryStatus): Int = when (status) {
    EntryStatus.DONE -> R.string.day_done
    EntryStatus.PARTIAL -> R.string.day_partial
    EntryStatus.SKIPPED -> R.string.day_skipped
    EntryStatus.SLIP -> R.string.day_slip
}

/** Streak, best streak, and the success rate over 30, 90 and 365 days. */
@Composable
private fun StatsRow(habit: Habit, history: HabitHistory, today: LocalDate) {
    val context = LocalContext.current
    val streak = remember(history, today) { history.streak(today) }
    val rates = remember(history, today) {
        listOf(30L, 90L, 365L).map { days -> days to history.successRate(today, maxOf(habit.startDate, today.minusDays(days - 1))) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatCard(
            label = stringResource(if (habit.type == HabitType.AVOID) R.string.stat_clean else R.string.stat_streak),
            value = streakText(context, history, today),
            modifier = Modifier.weight(1f),
        )
        StatCard(label = stringResource(R.string.stat_best), value = streak.best.toString(), modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        rates.forEach { (days, rate) ->
            StatCard(
                label = stringResource(R.string.stat_rate_days, days.toInt()),
                value = rate?.let { "${(it * 100).roundToInt()}%" } ?: "–",
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (habit.type == HabitType.MEASURABLE) {
        StatCard(label = stringResource(R.string.stat_total), value = "${formatAmount(history.total())} ${habit.unit}".trim(), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One day of a habit: mark it done (or an amount), skipped, slipped, or clear it. */
@Composable
private fun DayDialog(
    habit: Habit,
    history: HabitHistory,
    date: LocalDate,
    today: LocalDate,
    onDismiss: () -> Unit,
    onDone: (Double) -> Unit,
    onSkip: () -> Unit,
    onSlip: () -> Unit,
    onClear: () -> Unit,
) {
    val state = history.dayState(date, today)
    var amount by remember { mutableStateOf(formatAmount(history.value(date).takeIf { it > 0 } ?: habit.target)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(formatDate(date)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(dayStateLabelRes(state)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (habit.type == HabitType.MEASURABLE) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(7) },
                        label = { Text(habit.unit.ifBlank { stringResource(R.string.field_amount) }) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (habit.type == HabitType.AVOID) {
                        OutlinedButton(onClick = onSlip) { Text(stringResource(R.string.action_slipped)) }
                    } else {
                        OutlinedButton(onClick = onSkip) { Text(stringResource(R.string.action_skip)) }
                    }
                    if (state != DayState.NOT_DUE && history.entries[date] != null) {
                        TextButton(onClick = onClear) { Text(stringResource(R.string.action_clear)) }
                    }
                }
            }
        },
        confirmButton = {
            if (habit.type != HabitType.AVOID) {
                TextButton(
                    enabled = habit.type != HabitType.MEASURABLE || (amount.toDoubleOrNull() ?: 0.0) > 0,
                    onClick = { onDone(if (habit.type == HabitType.MEASURABLE) amount.toDouble() else 1.0) },
                ) { Text(stringResource(R.string.action_done)) }
            } else {
                TextButton(onClick = onClear) { Text(stringResource(R.string.action_still_clean)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A pause: pick its first and last day. */
@Composable
private fun PauseDialog(today: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate, LocalDate) -> Unit) {
    var from by remember { mutableStateOf<LocalDate?>(null) }
    if (from == null) {
        DateDialog(initial = today, onDismiss = onDismiss, onConfirm = { from = it })
    } else {
        val start = from!!
        DateDialog(initial = start.plusDays(6), onDismiss = onDismiss, onConfirm = { to ->
            onConfirm(minOf(start, to), maxOf(start, to))
        })
    }
}
