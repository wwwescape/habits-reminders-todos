package com.wwwescape.habitsreminderstodos.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Occurrence
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import kotlinx.coroutines.delay

/**
 * A focus session running: a big countdown ring, the task, and its next step. Done finishes it;
 * Keep going adds time; Stop here ends it without finishing. Closing the screen leaves the
 * timer running in its notification. The screen stays on while it shows, so it redraws only once
 * a second, with no animation in between.
 */
@Composable
fun FocusContent(
    occurrence: Occurrence,
    title: String,
    subtasks: List<Subtask>,
    keepGoingMinutes: Int,
    onDone: () -> Unit,
    onKeepGoing: () -> Unit,
    onStop: () -> Unit,
    onToggleSubtask: (Subtask, Boolean) -> Unit,
    onMinimize: () -> Unit,
) {
    val until = occurrence.focusUntil ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(until, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                if (now >= until) break
                // Wakes as the shown second changes.
                delay((until - now - 1) % 1000 + 1)
            }
        }
    }
    // The session's length as first seen; Keep going starts a fresh ring.
    val length = remember(until) { (until - System.currentTimeMillis()).coerceAtLeast(1) }
    val left = (until - now).coerceAtLeast(0)
    val fraction = (left.toFloat() / length).coerceIn(0f, 1f)
    val compact = LocalConfiguration.current.screenHeightDp < 640
    val ringSize = if (compact) 200.dp else 260.dp

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Text(
                    stringResource(R.string.focus_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onMinimize) {
                    Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.action_minimize))
                }
            }
            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
                CircularProgressIndicator(
                    progress = { fraction },
                    strokeWidth = 14.dp,
                    strokeCap = StrokeCap.Round,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(ringSize),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val seconds = (left + 999) / 1000
                    Text(
                        "%d:%02d".format(seconds / 60, seconds % 60),
                        style = (if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge)
                            .copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(stringResource(R.string.focus_left), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp),
            )
            val next = subtasks.firstOrNull { !it.done }
            if (next != null) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.focus_next_step), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = false, onCheckedChange = { onToggleSubtask(next, true) })
                    Text(next.title, style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.weight(1f))
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            ) {
                Button(onClick = onDone, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onKeepGoing, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_keep_going, keepGoingMinutes), maxLines = 1)
                    }
                    TextButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_stop_here), maxLines = 1)
                    }
                }
            }
        }
    }
}
