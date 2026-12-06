package com.wwwescape.habitsreminderstodos.ui.screens.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.ui.TasksViewModel
import com.wwwescape.habitsreminderstodos.ui.components.FormSection
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.ui.screens.habits.StatCard
import com.wwwescape.habitsreminderstodos.util.formatShortDate
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private const val WEEKS = 8

/** How it's going: tasks done per week, what got dropped or pushed back, and each habit's rate. */
@Composable
fun StatsScreen(viewModel: TasksViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val today = rememberNow().toLocalDate()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weekStart = settings.weekStart.day
    val firstWeek = today.with(TemporalAdjusters.previousOrSame(weekStart)).minusWeeks((WEEKS - 1).toLong())
    val zone = ZoneId.systemDefault()
    val since = firstWeek.atStartOfDay(zone).toInstant().toEpochMilli()
    val events by remember(since) { AppDatabase.get(context).events().observeSince(since) }.collectAsState(initial = emptyList())
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val histories by viewModel.histories.collectAsStateWithLifecycle()

    val taskEvents = events.filter { it.sourceType == SourceType.TASK }
    val weekly = IntArray(WEEKS)
    taskEvents.filter { it.action == EventAction.DONE }.forEach { event ->
        val day = Instant.ofEpochMilli(event.at).atZone(zone).toLocalDate()
        val index = java.time.temporal.ChronoUnit.WEEKS.between(firstWeek, day).toInt()
        if (index in 0 until WEEKS) weekly[index]++
    }
    val dropped = taskEvents.count { it.action == EventAction.DROPPED }
    val moved = taskEvents.count { it.action == EventAction.RESCHEDULED || it.action == EventAction.SNOOZED }
    val done = weekly.sum()

    ReadableWidth {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard(stringResource(R.string.stat_done_weeks, WEEKS), done.toString(), Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_dropped), dropped.toString(), Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_pushed_back), moved.toString(), Modifier.weight(1f))
            }

            FormSection(stringResource(R.string.section_done_per_week)) {
                val barColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                val max = (weekly.maxOrNull() ?: 0).coerceAtLeast(1)
                val description = stringResource(R.string.cd_weekly_chart, weekly.joinToString(", "))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .semantics { contentDescription = description },
                ) {
                    val gap = 8.dp.toPx()
                    val barWidth = (size.width - gap * (WEEKS - 1)) / WEEKS
                    weekly.forEachIndexed { i, count ->
                        val x = i * (barWidth + gap)
                        drawRoundRect(trackColor, Offset(x, 0f), Size(barWidth, size.height), CornerRadius(6.dp.toPx()))
                        val h = size.height * count / max
                        if (h > 0) {
                            drawRoundRect(barColor, Offset(x, size.height - h), Size(barWidth, h), CornerRadius(6.dp.toPx()))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(formatShortDate(firstWeek), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.this_week), style = MaterialTheme.typography.labelSmall)
                }
            }

            val active = habits.orEmpty().filter { !it.archived }
            if (active.isNotEmpty()) {
                FormSection(stringResource(R.string.section_habit_rates)) {
                    active.forEach { habit ->
                        val history = histories[habit.id] ?: return@forEach
                        val rate = history.successRate(today, maxOf(habit.startDate, today.minusDays(29)))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(habit.name, modifier = Modifier.weight(1f), maxLines = 1)
                            LinearProgressIndicator(
                                progress = { (rate ?: 0.0).toFloat() },
                                color = Color(habit.color),
                                modifier = Modifier.width(96.dp).height(8.dp),
                            )
                            Text(rate?.let { "${(it * 100).roundToInt()}%" } ?: "–", modifier = Modifier.width(44.dp))
                        }
                    }
                    Text(stringResource(R.string.hint_habit_rates), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
