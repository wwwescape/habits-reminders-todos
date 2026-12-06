package com.wwwescape.habitsreminderstodos.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.RescheduleDialog
import com.wwwescape.habitsreminderstodos.ui.components.RescheduleFriction
import com.wwwescape.habitsreminderstodos.util.challengeLabelRes
import com.wwwescape.habitsreminderstodos.util.recurrenceText
import com.wwwescape.habitsreminderstodos.util.ringingDetail
import com.wwwescape.habitsreminderstodos.util.ringingTitle
import java.time.LocalDateTime

/** What a ringing reminder can be answered with. */
interface RingingActions {
    /** Done (a habit: checked in in full). [proof] is a photo's path, for a photo challenge. */
    fun done(item: RingingItem, proof: String?)

    /** A measurable habit: [amount] more. */
    fun checkIn(item: RingingItem, amount: Double)

    /** Drop a task, skip a repeating task's instance or a habit's day. */
    fun drop(item: RingingItem)

    /** An avoid habit slipped. */
    fun slip(item: RingingItem)
    fun acknowledge(item: RingingItem)
    fun reschedule(item: RingingItem, at: LocalDateTime)

    /** "Start now": ring again after [minutes] to ask "Done?". */
    fun focus(item: RingingItem, minutes: Int)
    fun toggleSubtask(subtask: Subtask, done: Boolean)

    /** Open the task to split it into steps. */
    fun breakDown(item: RingingItem)

    /** Open the morning plan or evening review. */
    fun openRoutine(item: RingingItem)
}

/**
 * One ringing reminder and its answers. A task: Done, Later (to a picked time), Drop, and Start
 * now. A habit: check in (or +1), Later, Skip, or for an avoid habit, I slipped. The morning
 * plan and evening review open their own screen. Shared by the full-screen alarm and Today.
 */
@Composable
fun RingingCard(
    item: RingingItem,
    subtasks: List<Subtask>,
    morningMinute: Int,
    focusMinutes: Int,
    actions: RingingActions,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val context = LocalContext.current
    val task = item.task
    val habit = item.habit
    var rescheduling by remember { mutableStateOf(false) }
    var confirmingDrop by remember { mutableStateOf(false) }
    var challenging by remember { mutableStateOf(false) }
    val repeats = task?.recurrence?.repeats == true || habit != null
    val title = ringingTitle(context, item)

    fun done() {
        if (item.challenge == Challenge.NONE) actions.done(item, null) else challenging = true
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (item.list?.color ?: habit?.color)?.let { ListDot(Color(it)) }
                val header = listOfNotNull(
                    ringingDetail(context, item),
                    task?.recurrence?.takeIf { it.repeats }?.let { recurrenceText(context, it) },
                ).joinToString(" · ")
                Text(header, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(title, style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge)
            val notes = task?.notes ?: habit?.notes
            if (!notes.isNullOrBlank()) Text(notes, style = MaterialTheme.typography.bodyLarge)
            subtasks.forEach { subtask ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = subtask.done, onCheckedChange = { actions.toggleSubtask(subtask, it) })
                    Text(subtask.title, style = MaterialTheme.typography.bodyLarge)
                }
            }
            // Streak on the line.
            val history = item.history
            if (habit != null && history != null && habit.type != HabitType.AVOID) {
                val streak = history.streak(item.date)
                if (streak.current > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            context.resources.getQuantityString(R.plurals.streak_on_line, streak.current, streak.current),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
            if (item.occurrence.isAdvanceNotice) {
                Text(stringResource(R.string.ringing_advance_notice), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.challenge != Challenge.NONE) {
                Text(
                    stringResource(R.string.challenge_needed, stringResource(challengeLabelRes(item.challenge))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (item.type) {
                SourceType.PLAN, SourceType.REVIEW -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { actions.openRoutine(item) }, modifier = Modifier.weight(1f)) {
                        ButtonContent(Icons.Rounded.PlayArrow, stringResource(R.string.action_start))
                    }
                    FilledTonalButton(onClick = { rescheduling = true }, modifier = Modifier.weight(1f)) {
                        ButtonContent(Icons.Rounded.Schedule, stringResource(R.string.action_later))
                    }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        if (habit?.type == HabitType.MEASURABLE) {
                            FilledTonalButton(onClick = { actions.checkIn(item, 1.0) }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.Add, stringResource(R.string.action_plus_one))
                            }
                        }
                        Button(onClick = ::done, modifier = Modifier.weight(1f)) {
                            ButtonContent(
                                Icons.Rounded.Check,
                                stringResource(if (habit?.type == HabitType.AVOID) R.string.action_still_clean else R.string.action_done),
                            )
                        }
                        if (habit?.type != HabitType.MEASURABLE) {
                            FilledTonalButton(onClick = { rescheduling = true }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.Schedule, stringResource(R.string.action_later))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.occurrence.isAdvanceNotice) {
                            OutlinedButton(onClick = { actions.acknowledge(item) }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.ThumbUp, stringResource(R.string.action_got_it))
                            }
                        }
                        if (task != null) {
                            OutlinedButton(onClick = { actions.focus(item, focusMinutes) }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.Timer, stringResource(R.string.action_start_minutes, focusMinutes))
                            }
                        }
                        if (habit?.type == HabitType.MEASURABLE) {
                            OutlinedButton(onClick = { rescheduling = true }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.Schedule, stringResource(R.string.action_later))
                            }
                        }
                        if (habit?.type == HabitType.AVOID) {
                            OutlinedButton(onClick = { actions.slip(item) }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.DoNotDisturbOn, stringResource(R.string.action_slipped))
                            }
                        } else {
                            OutlinedButton(onClick = { confirmingDrop = true }, modifier = Modifier.weight(1f)) {
                                ButtonContent(Icons.Rounded.DoNotDisturbOn, stringResource(if (repeats) R.string.action_skip else R.string.action_drop))
                            }
                        }
                    }
                }
            }
        }
    }

    if (rescheduling) {
        RescheduleDialog(
            morningMinute = morningMinute,
            rescheduleCount = task?.rescheduleCount ?: 0,
            onDismiss = { rescheduling = false },
            onPick = {
                rescheduling = false
                actions.reschedule(item, it)
            },
            friction = if (task == null) null else RescheduleFriction(
                onFiveMinutes = {
                    rescheduling = false
                    actions.focus(item, 5)
                },
                onBreakDown = {
                    rescheduling = false
                    actions.breakDown(item)
                },
                onDrop = {
                    rescheduling = false
                    confirmingDrop = true
                },
            ),
        )
    }
    if (confirmingDrop) {
        val skip = repeats
        AlertDialog(
            onDismissRequest = { confirmingDrop = false },
            title = { Text(stringResource(if (skip) R.string.skip_confirm_title else R.string.drop_confirm_title)) },
            text = {
                val body = when {
                    habit != null -> stringResource(R.string.skip_habit_confirm_body, title)
                    skip -> stringResource(R.string.skip_confirm_body, title)
                    else -> stringResource(R.string.drop_confirm_body, title)
                }
                Text(body, textAlign = TextAlign.Start)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDrop = false
                    actions.drop(item)
                }) { Text(stringResource(if (skip) R.string.action_skip else R.string.action_drop)) }
            },
            dismissButton = { TextButton(onClick = { confirmingDrop = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (challenging) {
        ChallengeDialog(
            challenge = item.challenge,
            title = title,
            subtasks = subtasks,
            expectedKey = task?.challengeKey ?: habit?.challengeKey.orEmpty(),
            onToggleSubtask = actions::toggleSubtask,
            onPassed = { proof ->
                challenging = false
                actions.done(item, proof)
            },
            onDismiss = { challenging = false },
        )
    }
}

@Composable
private fun ButtonContent(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null)
    Text(label, modifier = Modifier.padding(start = 6.dp), maxLines = 1)
}
