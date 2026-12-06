package com.wwwescape.habitsreminderstodos.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.MainActivity
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.HabitRepository
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.habits.DayState
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.ui.navigation.Destination
import com.wwwescape.habitsreminderstodos.ui.quickadd.QuickAddActivity
import com.wwwescape.habitsreminderstodos.util.formatAmount
import com.wwwescape.habitsreminderstodos.util.formatMinute
import java.time.LocalDate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Keeps the home-screen widgets in step with the data. */
object Widgets {
    suspend fun refresh(context: Context) {
        TodayWidget().updateAll(context)
        HabitsWidget().updateAll(context)
    }
}

private val TaskIdKey = ActionParameters.Key<Long>("taskId")
private val HabitIdKey = ActionParameters.Key<Long>("habitId")

private fun openApp(context: Context, route: String? = null): Intent =
    if (route == null) Intent(context, MainActivity::class.java) else MainActivity.routeIntent(context, route)

@Composable
private fun WidgetFrame(title: String, context: Context, content: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                title,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openApp(context))),
            )
            Image(
                provider = ImageProvider(R.drawable.ic_widget_add),
                contentDescription = context.getString(R.string.action_new_task),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(28.dp).clickable(actionStartActivity(QuickAddActivity.intent(context))),
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        content()
    }
}

// Today's tasks.

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tasksFlow = AppDatabase.get(context).tasks().observeAll().distinctUntilChanged()
        // Loaded first, so the widget isn't sent out empty and then again with its list.
        val loaded = tasksFlow.first()
        provideContent {
            val tasks by remember { tasksFlow }.collectAsState(initial = loaded)
            val today = LocalDate.now()
            val due = tasks
                .filter { it.state == TaskState.OPEN && it.dueDate != null && it.dueDate <= today }
                .sortedWith(compareBy({ it.dueDate }, { it.dueMinute ?: Int.MAX_VALUE }, { -it.priority.ordinal }))
            GlanceTheme {
                WidgetFrame(context.getString(R.string.widget_today_title), context) {
                    if (due.isEmpty()) {
                        Text(context.getString(R.string.widget_today_empty), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp))
                    } else {
                        LazyColumn {
                            items(due, itemId = { it.id }) { task ->
                                val overdue = task.dueDate!! < today
                                val time = task.dueMinute?.let { formatMinute(context, it) }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    CheckBox(
                                        checked = false,
                                        onCheckedChange = actionRunCallback<CompleteTaskAction>(actionParametersOf(TaskIdKey to task.id)),
                                    )
                                    Column(
                                        modifier = GlanceModifier.defaultWeight()
                                            .clickable(actionStartActivity(openApp(context, Destination.taskEditor(taskId = task.id)))),
                                    ) {
                                        Text(task.title, maxLines = 2, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                                        val detail = listOfNotNull(if (overdue) context.getString(R.string.section_overdue) else null, time).joinToString(" · ")
                                        if (detail.isNotEmpty()) {
                                            Text(
                                                detail,
                                                style = TextStyle(
                                                    color = if (overdue) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                                                    fontSize = 12.sp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TaskRepository.complete(context, id)
    }
}

// Today's habits.

class HabitsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.get(context)
        val habitsFlow = combine(
            db.habits().observeAll().distinctUntilChanged(),
            db.habits().observeEntries().distinctUntilChanged(),
            db.habits().observePauses().distinctUntilChanged(),
            SettingsRepository.settingsFlow(context),
        ) { habits, entries, pauses, settings ->
            val entriesBy = entries.groupBy { it.habitId }
            val pausesBy = pauses.groupBy { it.habitId }
            habits.filter { !it.archived }.map { HabitHistory(it, entriesBy[it.id].orEmpty(), pausesBy[it.id].orEmpty(), settings.weekStart.day) }
        }
        val loaded = habitsFlow.first()
        provideContent {
            val histories by remember { habitsFlow }.collectAsState(initial = loaded)
            val today = LocalDate.now()
            val due = histories.filter { it.isScheduled(today) && !it.isPaused(today) }
            GlanceTheme {
                WidgetFrame(context.getString(R.string.title_habits), context) {
                    if (due.isEmpty()) {
                        Text(context.getString(R.string.widget_habits_empty), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp))
                    } else {
                        LazyColumn {
                            items(due, itemId = { it.habit.id }) { history ->
                                val habit = history.habit
                                val state = history.dayState(today, today)
                                val done = state == DayState.DONE || state == DayState.SKIPPED || state == DayState.CLEAN
                                val color = Color(habit.color)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)
                                        .clickable(actionRunCallback<HabitTapAction>(actionParametersOf(HabitIdKey to habit.id))),
                                ) {
                                    Box(
                                        modifier = GlanceModifier.size(22.dp).cornerRadius(11.dp)
                                            .background(if (done) ColorProvider(color) else GlanceTheme.colors.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (done) {
                                            Image(
                                                provider = ImageProvider(R.drawable.ic_widget_check),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                                                modifier = GlanceModifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Spacer(GlanceModifier.width(10.dp))
                                    Text(habit.label, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp), modifier = GlanceModifier.defaultWeight())
                                    if (habit.type == HabitType.MEASURABLE) {
                                        Text(
                                            "${formatAmount(history.value(today))}/${formatAmount(habit.target)}",
                                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class HabitsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsWidget()
}

/** One tap: a yes/no habit is done (or undone), a measurable one gets +1. Avoid habits open. */
class HabitTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HabitIdKey] ?: return
        val db = AppDatabase.get(context)
        val habit = db.habits().get(id) ?: return
        val today = LocalDate.now()
        val entry = db.habits().getEntry(id, today)
        when {
            habit.type == HabitType.AVOID ->
                context.startActivity(openApp(context, Destination.habitDetail(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            habit.type == HabitType.MEASURABLE -> HabitRepository.checkIn(context, id, today, 1.0)
            entry != null && (entry.status == EntryStatus.DONE || entry.status == EntryStatus.SKIPPED) -> HabitRepository.clearDay(context, id, today)
            else -> HabitRepository.checkIn(context, id, today, null)
        }
    }
}
