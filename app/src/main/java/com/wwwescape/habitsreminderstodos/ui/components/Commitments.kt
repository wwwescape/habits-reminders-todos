package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Task
import java.time.LocalDateTime

/** The time a commitment starts out at: the task's own time today if still ahead, otherwise the
 * next full hour (no later than 23:00). */
fun suggestedCommitMinute(task: Task, now: LocalDateTime): Int {
    val nowMinute = now.hour * 60 + now.minute
    val own = task.dueMinute?.takeIf { task.dueDate == now.toLocalDate() && it > nowMinute }
    return own ?: ((now.hour + 1).coerceAtMost(23) * 60)
}

/** A commitment's number, in a filled circle: 1, 2, 3. */
@Composable
fun CommitmentNumber(number: Int, done: Boolean = false, size: Dp = 32.dp) {
    val container = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val content = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).background(container, CircleShape),
    ) {
        Text(number.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = content)
    }
}

/** "Put off 3×": shown once a task has been put off at least once. */
@Composable
fun PutOffChip(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val strong = count >= 3
    Surface(
        shape = CircleShape,
        color = if (strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Icon(
                Icons.Rounded.History,
                contentDescription = null,
                tint = if (strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Text(
                pluralStringResource(R.plurals.put_off_count, count, count),
                style = MaterialTheme.typography.labelSmall,
                color = if (strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** The day's progress as a ring that fills with a spring, "2 / 3" inside. */
@Composable
fun ProgressRing(done: Int, total: Int, modifier: Modifier = Modifier, size: Dp = 72.dp, track: Color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    val target = if (total == 0) 0f else done.toFloat() / total
    val progress by animateFloatAsState(target, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow), label = "progress")
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        CircularProgressIndicator(
            progress = { progress },
            strokeWidth = 7.dp,
            trackColor = track,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.size(size),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$done/$total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
