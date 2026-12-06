package com.wwwescape.habitsreminderstodos.ui.alarm

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.PutOffChip
import com.wwwescape.habitsreminderstodos.ui.components.RescheduleDialog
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

    /** Let a task go, skip a repeating task's instance or a habit's day. */
    fun drop(item: RingingItem)

    /** An avoid habit slipped. */
    fun slip(item: RingingItem)
    fun acknowledge(item: RingingItem)
    fun reschedule(item: RingingItem, at: LocalDateTime)

    /** "Start": a focus session of [minutes], then it rings again to ask "Done?". Also "Keep
     * going", which extends a session. */
    fun focus(item: RingingItem, minutes: Int)

    /** "Stop here": end a focus session without finishing. */
    fun stopFocus(item: RingingItem)

    /** "Shrink it": note [step] as the first step and start on it for [minutes]. */
    fun shrink(item: RingingItem, step: String, minutes: Int)
    fun toggleSubtask(subtask: Subtask, done: Boolean)

    /** Open the task to split it into steps. */
    fun breakDown(item: RingingItem)

    /** Open the morning plan or evening review. */
    fun openRoutine(item: RingingItem)
}

/** From this many put-offs on, "Not now" asks for a real decision first. */
private const val DECIDE_AFTER = 2

/** How long "Shrink it" starts the first step for. */
private const val SHRINK_MINUTES = 5

/**
 * One ringing reminder and its answers. A task asks to be **started**: Start is the one big
 * button, with Done already, Not now and Let it go beside it. Once a focus session ends it asks
 * "Done?" instead. A task put off again and again asks for a decision (shrink it, do two
 * minutes, pick a real time, or let it go) before it can be put off once more. A habit: check
 * in (or +1), Later, Skip, or for an avoid habit, I slipped. The morning plan and evening review
 * open their own screen. Shared by the full-screen alarm and Today.
 */
@Composable
fun RingingCard(
    item: RingingItem,
    subtasks: List<Subtask>,
    morningMinute: Int,
    startMinutes: Int,
    focusMinutes: Int,
    actions: RingingActions,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val context = LocalContext.current
    val task = item.task
    val habit = item.habit
    var rescheduling by remember { mutableStateOf(false) }
    var deciding by remember { mutableStateOf(false) }
    var shrinking by remember { mutableStateOf(false) }
    var confirmingSkip by remember { mutableStateOf(false) }
    var challenging by remember { mutableStateOf(false) }
    val repeats = task?.recurrence?.repeats == true || habit != null
    val title = ringingTitle(context, item)
    val putOff = task?.rescheduleCount ?: 0

    fun done() {
        if (item.challenge == Challenge.NONE) actions.done(item, null) else challenging = true
    }

    fun notNow() {
        if (task != null && putOff >= DECIDE_AFTER) deciding = true else rescheduling = true
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(if (large) 24.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (item.list?.color ?: habit?.color)?.let { ListDot(Color(it)) }
                val header = listOfNotNull(
                    stringResource(R.string.ringing_committed).takeIf { item.committed },
                    ringingDetail(context, item),
                    task?.recurrence?.takeIf { it.repeats }?.let { recurrenceText(context, it) },
                ).joinToString(" · ")
                Text(header, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                PutOffChip(putOff)
            }
            Text(
                title,
                style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            val notes = task?.notes ?: habit?.notes
            if (!notes.isNullOrBlank()) Text(notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            if (item.afterFocus) {
                val minutes = (item.occurrence.focusedMillis / 60_000L).toInt().coerceAtLeast(1)
                Text(
                    pluralStringResource(R.plurals.focus_put_in, minutes, minutes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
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

            Spacer(Modifier.height(4.dp))
            AnimatedContent(
                targetState = deciding,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "answers",
            ) { decide ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when {
                        decide -> DecisionAnswers(
                            putOff = putOff,
                            startMinutes = startMinutes,
                            onShrink = { shrinking = true },
                            onStart = { actions.focus(item, startMinutes) },
                            onPickTime = {
                                deciding = false
                                rescheduling = true
                            },
                            onLetGo = { actions.drop(item) },
                            onBack = { deciding = false },
                        )
                        item.type == SourceType.PLAN || item.type == SourceType.REVIEW -> {
                            PrimaryButton(Icons.Rounded.PlayArrow, stringResource(R.string.action_start), large) { actions.openRoutine(item) }
                            SecondaryRow(stringResource(R.string.action_later) to { rescheduling = true })
                        }
                        task != null && item.occurrence.isAdvanceNotice -> {
                            PrimaryButton(Icons.Rounded.Check, stringResource(R.string.action_got_it), large) { actions.acknowledge(item) }
                            SecondaryRow(stringResource(R.string.action_start_minutes, startMinutes) to { actions.focus(item, startMinutes) })
                        }
                        task != null && item.afterFocus -> {
                            PrimaryButton(Icons.Rounded.Check, stringResource(R.string.action_done), large, ::done)
                            SecondaryRow(
                                stringResource(R.string.action_keep_going, focusMinutes) to { actions.focus(item, focusMinutes) },
                                stringResource(R.string.action_stop_here) to { actions.stopFocus(item) },
                                stringResource(R.string.action_not_now) to ::notNow,
                            )
                        }
                        task != null -> {
                            PrimaryButton(Icons.Rounded.PlayArrow, stringResource(R.string.action_start_minutes, startMinutes), large) {
                                actions.focus(item, startMinutes)
                            }
                            SecondaryRow(
                                stringResource(R.string.action_done_already) to ::done,
                                stringResource(R.string.action_not_now) to ::notNow,
                                stringResource(if (repeats) R.string.action_skip else R.string.action_let_go) to { actions.drop(item) },
                            )
                        }
                        habit?.type == HabitType.AVOID -> {
                            PrimaryButton(Icons.Rounded.Check, stringResource(R.string.action_still_clean), large, ::done)
                            SecondaryRow(
                                stringResource(R.string.action_slipped) to { actions.slip(item) },
                                stringResource(R.string.action_later) to { rescheduling = true },
                            )
                        }
                        habit?.type == HabitType.MEASURABLE -> {
                            PrimaryButton(Icons.Rounded.Add, stringResource(R.string.action_plus_one), large) { actions.checkIn(item, 1.0) }
                            SecondaryRow(
                                stringResource(R.string.action_done) to ::done,
                                stringResource(R.string.action_later) to { rescheduling = true },
                                stringResource(R.string.action_skip) to { confirmingSkip = true },
                            )
                        }
                        else -> {
                            PrimaryButton(Icons.Rounded.Check, stringResource(R.string.action_done), large, ::done)
                            SecondaryRow(
                                stringResource(R.string.action_later) to { rescheduling = true },
                                stringResource(R.string.action_skip) to { confirmingSkip = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (rescheduling) {
        RescheduleDialog(
            morningMinute = morningMinute,
            rescheduleCount = putOff,
            onDismiss = { rescheduling = false },
            onPick = {
                rescheduling = false
                deciding = false
                actions.reschedule(item, it)
            },
        )
    }
    if (shrinking) {
        ShrinkDialog(
            title = title,
            onDismiss = { shrinking = false },
            onConfirm = { step ->
                shrinking = false
                deciding = false
                actions.shrink(item, step, SHRINK_MINUTES)
            },
        )
    }
    if (confirmingSkip) {
        // Only habits ask: skipping uses the month's skip allowance.
        AlertDialog(
            onDismissRequest = { confirmingSkip = false },
            title = { Text(stringResource(R.string.skip_confirm_title)) },
            text = { Text(stringResource(R.string.skip_habit_confirm_body, title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingSkip = false
                    actions.drop(item)
                }) { Text(stringResource(R.string.action_skip)) }
            },
            dismissButton = { TextButton(onClick = { confirmingSkip = false }) { Text(stringResource(R.string.action_cancel)) } },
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

/** Put off once too often: what now? Every way out is a real decision. */
@Composable
private fun DecisionAnswers(
    putOff: Int,
    startMinutes: Int,
    onShrink: () -> Unit,
    onStart: () -> Unit,
    onPickTime: () -> Unit,
    onLetGo: () -> Unit,
    onBack: () -> Unit,
) {
    Text(
        pluralStringResource(R.plurals.decide_title, putOff, putOff),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(stringResource(R.string.decide_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    DecisionButton(Icons.Rounded.ContentCut, stringResource(R.string.decide_shrink), onShrink)
    DecisionButton(Icons.Rounded.PlayArrow, stringResource(R.string.decide_start, startMinutes), onStart)
    DecisionButton(Icons.Rounded.Schedule, stringResource(R.string.decide_pick_time), onPickTime)
    SecondaryRow(
        stringResource(R.string.action_let_go) to onLetGo,
        stringResource(R.string.action_back) to onBack,
    )
}

@Composable
private fun DecisionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f), maxLines = 1)
    }
}

/** The one obvious next step: big and filled. */
@Composable
private fun PrimaryButton(icon: ImageVector, label: String, large: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().height(if (large) 64.dp else 52.dp),
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Everything else, quiet: text buttons sharing the row. */
@Composable
private fun SecondaryRow(vararg answers: Pair<String, () -> Unit>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        answers.forEach { (label, onClick) ->
            TextButton(onClick = onClick, modifier = Modifier.weight(1f)) { Text(label, maxLines = 1) }
        }
    }
}

/** "Shrink it": the first step, small enough to start in five minutes. */
@Composable
private fun ShrinkDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var step by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
        title = { Text(stringResource(R.string.shrink_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.shrink_body, title), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = step,
                    onValueChange = { step = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.shrink_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(step) }, enabled = step.isNotBlank()) {
                Text(stringResource(R.string.shrink_start, SHRINK_MINUTES))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
