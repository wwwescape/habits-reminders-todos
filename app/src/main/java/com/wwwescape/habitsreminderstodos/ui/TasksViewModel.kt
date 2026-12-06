package com.wwwescape.habitsreminderstodos.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.habitsreminderstodos.data.HabitRepository
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitGroup
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.ui.alarm.EngineActions
import com.wwwescape.habitsreminderstodos.ui.alarm.RingingActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Lists, tasks, habits and what's ringing, for the main screens, and the changes they make. */
class TasksViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private val app get() = getApplication<Application>()

    val lists: StateFlow<List<TaskList>?> = db.lists().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tasks: StateFlow<List<Task>?> = db.tasks().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val subtasks: StateFlow<Map<Long, List<Subtask>>> = db.subtasks().observeAll()
        .map { all -> all.groupBy { it.taskId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val ringing: StateFlow<List<RingingItem>> = TaskRepository.observeRinging(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = SettingsRepository.settingsFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val habits: StateFlow<List<Habit>?> = db.habits().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val habitGroups: StateFlow<List<HabitGroup>> = db.habits().observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Each habit's history: its entries and pauses, ready for streaks and day states. */
    val histories: StateFlow<Map<Long, HabitHistory>> = combine(
        db.habits().observeAll(),
        db.habits().observeEntries(),
        db.habits().observePauses(),
        SettingsRepository.settingsFlow(application),
    ) { habits, entries, pauses, settings ->
        val entriesBy = entries.groupBy { it.habitId }
        val pausesBy = pauses.groupBy { it.habitId }
        habits.associate { it.id to HabitHistory(it, entriesBy[it.id].orEmpty(), pausesBy[it.id].orEmpty(), settings.weekStart.day) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    /** The reminder answers, for cards shown in the app. */
    fun actions(onBreakDown: (RingingItem) -> Unit, onOpenRoutine: (RingingItem) -> Unit): RingingActions =
        EngineActions(app, viewModelScope, onBreakDown, onOpenRoutine)

    /** Ticking a task completes it (a repeating one moves on); unticking reopens it. */
    fun setDone(task: Task, done: Boolean) = launch {
        if (done) TaskRepository.complete(app, task.id) else TaskRepository.reopen(app, task.id)
    }

    fun dropTask(task: Task) = launch { TaskRepository.drop(app, task.id) }
    fun moveTask(task: Task, date: LocalDate, minute: Int?) = launch { TaskRepository.moveTask(app, task.id, date, minute) }

    fun saveList(list: TaskList) = launch { TaskRepository.saveList(app, list) }
    fun deleteList(listId: Long) = launch { TaskRepository.deleteList(app, listId) }
    fun toggleSubtask(subtask: Subtask, done: Boolean) = launch { TaskRepository.setSubtaskDone(app, subtask.id, done) }

    // Habits.

    /** One tap on a habit: a yes/no habit is done (or undone), a measurable one gets +1. */
    fun tapHabit(habit: Habit, date: LocalDate, history: HabitHistory?) = launch {
        val entry = history?.entries?.get(date)
        when {
            habit.type == com.wwwescape.habitsreminderstodos.data.db.HabitType.MEASURABLE -> HabitRepository.checkIn(app, habit.id, date, 1.0)
            entry != null && (entry.status == EntryStatus.DONE || entry.status == EntryStatus.SKIPPED || entry.status == EntryStatus.SLIP) ->
                HabitRepository.clearDay(app, habit.id, date)
            else -> HabitRepository.checkIn(app, habit.id, date, null)
        }
    }

    fun checkIn(habit: Habit, date: LocalDate, amount: Double?) = launch { HabitRepository.checkIn(app, habit.id, date, amount) }
    fun setHabitDay(habit: Habit, date: LocalDate, value: Double, status: EntryStatus) = launch { HabitRepository.setDay(app, habit.id, date, value, status) }
    fun clearHabitDay(habit: Habit, date: LocalDate) = launch { HabitRepository.clearDay(app, habit.id, date) }
    fun skipHabit(habit: Habit, date: LocalDate) = launch { HabitRepository.skip(app, habit.id, date) }
    fun slipHabit(habit: Habit, date: LocalDate) = launch { HabitRepository.slip(app, habit.id, date) }
    fun setArchived(habit: Habit, archived: Boolean) = launch { HabitRepository.setArchived(app, habit.id, archived) }
    fun deleteHabit(habit: Habit) = launch { HabitRepository.deleteHabit(app, habit.id) }
    fun addPause(habit: Habit, from: LocalDate, to: LocalDate) = launch { HabitRepository.addPause(app, habit.id, from, to) }
    fun removePause(pause: HabitPause) = launch { HabitRepository.removePause(app, pause) }
    fun saveGroup(group: HabitGroup) = launch { HabitRepository.saveGroup(app, group) }
    fun deleteGroup(group: HabitGroup) = launch { HabitRepository.deleteGroup(app, group) }

    /** For the habit detail: one habit's entries as they change. */
    fun entriesFor(history: HabitHistory?): List<HabitEntry> = history?.entries?.values?.sortedByDescending { it.date }.orEmpty()
}
