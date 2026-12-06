package com.wwwescape.habitsreminderstodos.ui.screens.insights

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.util.dayText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What happened, newest first: done, dropped, snoozed, moved, and any proof photos. */
@Composable
fun HistoryScreen(viewModel: TasksViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val events by remember { AppDatabase.get(context).events().observeRecent(500) }.collectAsState(initial = null)
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val taskNames = remember(tasks) { tasks.orEmpty().associate { it.id to it.title } }
    val habitNames = remember(habits) { habits.orEmpty().associate { it.id to it.name } }
    val zone = ZoneId.systemDefault()
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }

    val shown = remember(events) { events.orEmpty().filter { it.action in ShownActions } }
    val byDay = remember(shown, zone) { shown.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() } }

    ReadableWidth {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            if (events != null && shown.isEmpty()) {
                item {
                    EmptyStateNotice(
                        title = stringResource(R.string.empty_history_title),
                        body = stringResource(R.string.empty_history_body),
                        icon = Icons.Rounded.History,
                    )
                }
            }
            byDay.forEach { (day, dayEvents) ->
                item(key = "day-$day") { SectionLabel(dayText(context, day)) }
                items(dayEvents, key = { "event-${it.id}" }) { event ->
                    val name = when (event.sourceType) {
                        SourceType.TASK -> taskNames[event.sourceId] ?: stringResource(R.string.history_deleted_item)
                        SourceType.HABIT -> habitNames[event.sourceId] ?: stringResource(R.string.history_deleted_item)
                        SourceType.PLAN -> stringResource(R.string.plan_title)
                        SourceType.REVIEW -> stringResource(R.string.review_title)
                    }
                    EventRow(
                        event = event,
                        name = name,
                        time = Instant.ofEpochMilli(event.at).atZone(zone).toLocalTime().format(timeFormat),
                    )
                }
            }
        }
    }
}

private val ShownActions = setOf(
    EventAction.DONE, EventAction.DROPPED, EventAction.SNOOZED, EventAction.RESCHEDULED, EventAction.CHECKED_IN,
    EventAction.SKIPPED, EventAction.SLIPPED, EventAction.FOCUS, EventAction.TRIGGERED, EventAction.PLANNED,
    EventAction.REVIEWED, EventAction.PROOF, EventAction.REOPENED,
)

fun eventLabelRes(action: EventAction): Int = when (action) {
    EventAction.DONE -> R.string.event_done
    EventAction.DROPPED -> R.string.event_dropped
    EventAction.SNOOZED -> R.string.event_snoozed
    EventAction.RESCHEDULED -> R.string.event_rescheduled
    EventAction.CLOSED -> R.string.event_closed
    EventAction.ACKNOWLEDGED -> R.string.event_acknowledged
    EventAction.REOPENED -> R.string.event_reopened
    EventAction.CHECKED_IN -> R.string.event_checked_in
    EventAction.SKIPPED -> R.string.event_skipped
    EventAction.SLIPPED -> R.string.event_slipped
    EventAction.FOCUS -> R.string.event_focus
    EventAction.TRIGGERED -> R.string.event_triggered
    EventAction.PLANNED -> R.string.event_planned
    EventAction.REVIEWED -> R.string.event_reviewed
    EventAction.PROOF -> R.string.event_proof
}

@Composable
private fun EventRow(event: ItemEvent, name: String, time: String) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(eventLabelRes(event.action)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (event.action == EventAction.PROOF && event.detail.isNotBlank()) {
            val file = File(event.detail)
            val thumb by produceState<ImageBitmap?>(null, event.detail) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                        BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
                    }.getOrNull()
                }
            }
            thumb?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.cd_proof_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            runCatching {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                )
                            }
                        },
                )
            }
        }
    }
}
