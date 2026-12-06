package com.wwwescape.habitsreminderstodos.ui.screens.task

import com.wwwescape.habitsreminderstodos.util.currentLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import com.wwwescape.habitsreminderstodos.data.schedule.RepeatKind
import com.wwwescape.habitsreminderstodos.ui.components.rememberWeekStart
import com.wwwescape.habitsreminderstodos.ui.components.weekDays
import com.wwwescape.habitsreminderstodos.util.recurrenceText
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Picks how a task repeats. Monthly choices follow the due date: "on day 12" or "on the second
 * Tuesday", from [due].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatDialog(initial: Recurrence, due: LocalDate, onDismiss: () -> Unit, onConfirm: (Recurrence) -> Unit) {
    val context = LocalContext.current
    val dueNth = ((due.dayOfMonth - 1) / 7 + 1).coerceAtMost(4)
    var recurrence by remember {
        mutableStateOf(
            if (initial.repeats) initial
            else Recurrence(kind = RepeatKind.DAILY, weekdays = Recurrence.weekdayMask(listOf(due.dayOfWeek))),
        )
    }
    var none by remember { mutableStateOf(!initial.repeats) }
    val weekStart = rememberWeekStart()

    fun choose(kind: RepeatKind) {
        none = false
        recurrence = when (kind) {
            RepeatKind.WEEKLY -> recurrence.copy(kind = kind, weekdays = recurrence.weekdays.takeIf { it != 0 } ?: Recurrence.weekdayMask(listOf(due.dayOfWeek)))
            RepeatKind.MONTHLY_DAY -> recurrence.copy(kind = kind, monthDay = due.dayOfMonth)
            RepeatKind.MONTHLY_WEEKDAY -> recurrence.copy(kind = kind, nth = dueNth, weekday = due.dayOfWeek.value)
            else -> recurrence.copy(kind = kind)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.field_repeat)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KindRow(stringResource(R.string.repeat_none), selected = none) { none = true }
                listOf(
                    RepeatKind.DAILY to R.string.repeat_kind_daily,
                    RepeatKind.WEEKLY to R.string.repeat_kind_weekly,
                    RepeatKind.MONTHLY_DAY to R.string.repeat_kind_monthly_day,
                    RepeatKind.MONTHLY_WEEKDAY to R.string.repeat_kind_monthly_weekday,
                    RepeatKind.YEARLY to R.string.repeat_kind_yearly,
                    RepeatKind.AFTER_COMPLETION to R.string.repeat_kind_after_done,
                ).forEach { (kind, label) ->
                    KindRow(stringResource(label), selected = !none && recurrence.kind == kind) { choose(kind) }
                }
                if (!none) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.repeat_interval), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { recurrence = recurrence.copy(interval = (recurrence.interval - 1).coerceAtLeast(1)) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_less))
                        }
                        Text(recurrence.interval.toString(), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { recurrence = recurrence.copy(interval = (recurrence.interval + 1).coerceAtMost(99)) }) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_more))
                        }
                    }
                    when (recurrence.kind) {
                        RepeatKind.WEEKLY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            weekDays(weekStart).forEach { day ->
                                val on = recurrence.hasWeekday(day)
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        val bit = 1 shl (day.value - 1)
                                        val mask = if (on) recurrence.weekdays and bit.inv() else recurrence.weekdays or bit
                                        if (mask != 0) recurrence = recurrence.copy(weekdays = mask)
                                    },
                                    label = { Text(day.getDisplayName(TextStyle.SHORT, currentLocale())) },
                                )
                            }
                        }
                        RepeatKind.MONTHLY_DAY -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = recurrence.monthDay < 1,
                                onCheckedChange = { recurrence = recurrence.copy(monthDay = if (it) -1 else due.dayOfMonth) },
                            )
                            Text(stringResource(R.string.repeat_use_last_day))
                        }
                        RepeatKind.MONTHLY_WEEKDAY -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = recurrence.nth < 1,
                                onCheckedChange = { recurrence = recurrence.copy(nth = if (it) -1 else dueNth) },
                            )
                            Text(stringResource(R.string.repeat_use_last_weekday, due.dayOfWeek.getDisplayName(TextStyle.FULL, currentLocale())))
                        }
                        else -> Unit
                    }
                    Text(
                        recurrenceText(context, recurrence),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(if (none) Recurrence.NONE else recurrence) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun KindRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
    }
}
