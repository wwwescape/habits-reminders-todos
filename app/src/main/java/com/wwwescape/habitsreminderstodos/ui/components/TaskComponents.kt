package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.util.dueText
import java.time.LocalDate

/** The colors a list can have, as ARGB. */
val ListColors = listOf(
    0xFF2A7FFF, 0xFF00A39A, 0xFF2E9E44, 0xFF8BB800, 0xFFF2B200, 0xFFFF8A00,
    0xFFE5484D, 0xFFE2457C, 0xFFA855F7, 0xFF6E56CF, 0xFF7C6F64, 0xFF5B6B7F,
).map { it.toInt() }

@Composable
fun ListDot(color: Color, size: Dp = 10.dp) {
    Box(modifier = Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Priority.color(): Color? = when (this) {
    Priority.NONE -> null
    Priority.LOW -> Color(0xFF2A7FFF)
    Priority.MEDIUM -> Color(0xFFF2A900)
    Priority.HIGH -> MaterialTheme.colorScheme.error
}

fun Priority.labelRes(): Int = when (this) {
    Priority.NONE -> R.string.priority_none
    Priority.LOW -> R.string.priority_low
    Priority.MEDIUM -> R.string.priority_medium
    Priority.HIGH -> R.string.priority_high
}

/** Open before closed; then dated before undated, by date and time; then by priority. */
val TaskOrder: Comparator<Task> = compareBy<Task> { it.state != TaskState.OPEN }
    .thenBy { it.dueDate == null }
    .thenBy { it.dueDate }
    .thenBy { it.dueMinute ?: Int.MAX_VALUE }
    .thenByDescending { it.priority.ordinal }
    .thenBy { it.createdAt }

/** Whether the task's current instance is past due at [now] (date before today, or due today
 * at a time already gone). */
fun Task.isOverdue(today: LocalDate, nowMinute: Int): Boolean {
    if (state != TaskState.OPEN) return false
    val date = dueDate ?: return false
    return date < today || (date == today && dueMinute != null && dueMinute < nowMinute)
}

/**
 * A task in a list: tick it off, or tap it to edit. [list] shows which list it's in, where that
 * isn't obvious. A [projected] row is a future instance of a repeating task: shown, not ticked.
 */
@Composable
fun TaskRow(
    task: Task,
    subtasks: List<Subtask>,
    list: TaskList?,
    overdue: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    projected: Boolean = false,
    projectedDate: LocalDate? = null,
) {
    val context = LocalContext.current
    val closed = task.state != TaskState.OPEN
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp)) {
            if (projected) {
                Spacer(Modifier.width(16.dp))
            } else {
                Checkbox(checked = closed, onCheckedChange = onCheckedChange)
            }
            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (closed) TextDecoration.LineThrough else null,
                    color = if (closed || projected) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val due = (if (projectedDate != null) task.copy(dueDate = projectedDate) else task).let { dueText(context, it) }
                val done = subtasks.count { it.done }
                val details = listOfNotNull(
                    due,
                    list?.name,
                    if (subtasks.isNotEmpty()) stringResource(R.string.subtask_progress, done, subtasks.size) else null,
                )
                if (details.isNotEmpty() || task.recurrence.repeats || task.reminderOffsets.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        list?.let { ListDot(Color(it.color), 8.dp) }
                        if (details.isNotEmpty()) {
                            Text(
                                details.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (task.recurrence.repeats) {
                            Icon(Icons.Rounded.Repeat, contentDescription = stringResource(R.string.cd_repeats), modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (task.reminderOffsets.isNotEmpty() && !closed) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = stringResource(R.string.cd_has_reminders), modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            task.priority.color()?.let {
                Icon(Icons.Rounded.Flag, contentDescription = stringResource(task.priority.labelRes()), tint = it, modifier = Modifier.size(18.dp))
            }
        }
    }
}
