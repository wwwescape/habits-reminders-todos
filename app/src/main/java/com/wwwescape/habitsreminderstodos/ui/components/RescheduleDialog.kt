package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.util.dateTimeText
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The quick picks for putting a reminder off, all to real times: never a vague "later". */
fun reschedulePicks(now: LocalDateTime, morningMinute: Int): List<LocalDateTime> {
    val base = now.truncatedTo(ChronoUnit.MINUTES)
    val evening = now.toLocalDate().atTime(19, 0)
    val tomorrowMorning = now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(morningMinute.toLong())
    val nextMonday = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay().plusMinutes(morningMinute.toLong())
    return listOfNotNull(
        base.plusHours(1),
        base.plusHours(3),
        evening.takeIf { it > base.plusHours(3) },
        tomorrowMorning,
        nextMonday.takeIf { it.toLocalDate() != tomorrowMorning.toLocalDate() },
    )
}

/** The way out offered from the third reschedule on: do five minutes now, split it up, or let
 * it go. */
class RescheduleFriction(val onFiveMinutes: () -> Unit, val onBreakDown: () -> Unit, val onDrop: () -> Unit)

/**
 * Picks when to be reminded again: a quick pick, or any date and time. [rescheduleCount] is how
 * often this task has been put off already; from the third time it says so.
 */
@Composable
fun RescheduleDialog(
    morningMinute: Int,
    rescheduleCount: Int,
    onDismiss: () -> Unit,
    onPick: (LocalDateTime) -> Unit,
    friction: RescheduleFriction? = null,
) {
    val context = LocalContext.current
    val picks = remember { reschedulePicks(LocalDateTime.now(), morningMinute) }
    var customDate by remember { mutableStateOf<LocalDate?>(null) }
    var pickingDate by remember { mutableStateOf(false) }

    when {
        pickingDate -> DateDialog(
            initial = LocalDate.now(),
            onDismiss = { pickingDate = false },
            onConfirm = {
                pickingDate = false
                customDate = it
            },
        )
        customDate != null -> TimeDialog(
            initialMinute = morningMinute,
            onDismiss = { customDate = null },
            onConfirm = { minute ->
                val at = customDate!!.atStartOfDay().plusMinutes(minute.toLong())
                customDate = null
                onPick(at)
            },
        )
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.reschedule_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rescheduleCount >= 2) {
                        Text(
                            context.resources.getQuantityString(R.plurals.reschedule_count, rescheduleCount, rescheduleCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (friction != null) {
                            FilledTonalButton(onClick = friction.onFiveMinutes, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.friction_five_minutes))
                            }
                            FilledTonalButton(onClick = friction.onBreakDown, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.friction_break_down))
                            }
                            FilledTonalButton(onClick = friction.onDrop, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.action_drop))
                            }
                            HorizontalDivider()
                        }
                    }
                    picks.forEach { at ->
                        OutlinedButton(onClick = { onPick(at) }, modifier = Modifier.fillMaxWidth()) {
                            Text(dateTimeText(context, at))
                        }
                    }
                    OutlinedButton(onClick = { pickingDate = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.EditCalendar, contentDescription = null)
                        Text(stringResource(R.string.reschedule_pick), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
