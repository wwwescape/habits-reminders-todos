package com.wwwescape.habitsreminderstodos.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.HabitRepository
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Commitment
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitGroup
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.ui.alarm.AlarmActivity
import com.wwwescape.habitsreminderstodos.ui.alarm.EngineActions
import com.wwwescape.habitsreminderstodos.ui.alarm.RingingActions
import com.wwwescape.habitsreminderstodos.ui.components.Celebration
import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.data.habits.Streak
import com.wwwescape.habitsreminderstodos.data.habits.StreakUnit
import com.wwwescape.habitsreminderstodos.data.insights.Progress
import com.wwwescape.habitsreminderstodos.data.insights.WeekRecap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** A change that can be taken back from the snackbar, instead of being confirmed first. */
class UndoEvent(val message: String, val undo: () -> Unit)

/** Lists, tasks, habits and what's ringing, for the main screens, and the changes they make. */
class TasksViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private val app get() = getApplication<Application>()

    val lists: StateFlow<List<TaskList>?> = db.lists().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tasks: StateFlow<List<Task>?> = db.tasks().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val subtasks: StateFlow<Map<Long, List<Subtask>>> = db.subtasks().observeAll()
        .distinctUntilChanged()
        .map { all -> all.groupBy { it.taskId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val ringing: StateFlow<List<RingingItem>> = TaskRepository.observeRinging(application)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = SettingsRepository.settingsFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** Commitments from the last week on, by day. */
    val commitments: StateFlow<Map<LocalDate, List<Commitment>>> = db.commitments().observeSince(LocalDate.now().minusDays(7))
        .distinctUntilChanged()
        .map { all -> all.groupBy { it.date } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val habits: StateFlow<List<Habit>?> = db.habits().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val habitGroups: StateFlow<List<HabitGroup>> = db.habits().observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Each habit's history: its entries and pauses, ready for streaks and day states. Built off
     * the main thread, with today's streaks already counted, so the lists only have to draw. */
    val histories: StateFlow<Map<Long, HabitHistory>> = combine(
        db.habits().observeAll().distinctUntilChanged(),
        db.habits().observeEntries().distinctUntilChanged(),
        db.habits().observePauses().distinctUntilChanged(),
        SettingsRepository.settingsFlow(application).map { it.weekStart.day }.distinctUntilChanged(),
    ) { habits, entries, pauses, weekStart ->
        val today = LocalDate.now()
        val entriesBy = entries.groupBy { it.habitId }
        val pausesBy = pauses.groupBy { it.habitId }
        habits.associate {
            it.id to HabitHistory(it, entriesBy[it.id].orEmpty(), pausesBy[it.id].orEmpty(), weekStart).apply { streak(today) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _celebrations = MutableSharedFlow<Celebration>(extraBufferCapacity = 4)

    /** Bursts, the plan-done moment and streak milestones, drawn by the app's celebration host. */
    val celebrations: SharedFlow<Celebration> = _celebrations

    /** Commitments from about a year back, for the commitment streak. */
    private val commitmentHistory = db.commitments().observeSince(LocalDate.now().minusDays(400))
        .distinctUntilChanged()
        .map { all -> all.groupBy { it.date } }
        .flowOn(Dispatchers.Default)

    /** Days in a row of finishing your plan. */
    val commitmentStreak: StateFlow<Int> = commitmentHistory
        .map { Progress.commitmentStreak(it, LocalDate.now()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** The last seven days, for the recap card at the turn of the week. */
    val recap: StateFlow<WeekRecap?> = combine(
        db.events().observeSince(LocalDate.now().minusDays(7).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()),
        db.tasks().observeAll(),
    ) { events, tasks -> Progress.weekRecap(events, tasks, LocalDate.now()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Streak milestones: compares each habit's streak with the last one seen, so a check-in
        // from anywhere (here, the alarm, the widget) that reaches 7, 30, 100 days is noticed while
        // the app is open. Each is celebrated once a session.
        viewModelScope.launch {
            var last: Map<Long, Streak>? = null
            val celebrated = mutableSetOf<Pair<Long, Int>>()
            histories.collect { all ->
                if (all.isEmpty()) return@collect
                val today = LocalDate.now()
                val now = all.mapValues { it.value.streak(today) }
                val before = last
                last = now
                if (before == null) return@collect
                now.forEach { (id, streak) ->
                    val reached = Progress.milestoneReached(before[id], streak) ?: return@forEach
                    if (celebrated.add(id to reached)) {
                        val habit = all[id]?.habit ?: return@forEach
                        val unitRes = when (streak.unit) {
                            StreakUnit.DAYS -> R.plurals.milestone_days
                            StreakUnit.WEEKS -> R.plurals.milestone_weeks
                            StreakUnit.MONTHS -> R.plurals.milestone_months
                        }
                        _celebrations.tryEmit(Celebration.Milestone(habit.label, reached, unitRes))
                    }
                }
            }
        }
    }

    private val _undo = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 1)

    /** "Done: Call mum · Undo", shown by the app's snackbar. */
    val undo: SharedFlow<UndoEvent> = _undo

    private fun offerUndo(messageRes: Int, name: String, undo: suspend () -> Unit) {
        _undo.tryEmit(UndoEvent(app.getString(messageRes, name)) { launch(undo) })
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    /** The reminder answers, for cards shown in the app. */
    fun actions(onBreakDown: (RingingItem) -> Unit, onOpenRoutine: (RingingItem) -> Unit): RingingActions =
        EngineActions(app, viewModelScope, onBreakDown, onOpenRoutine, onFocused = { app.startActivity(AlarmActivity.intent(app)) })

    /** Ticking a task completes it (a repeating one moves on); unticking reopens it. */
    fun setDone(task: Task, done: Boolean) = launch {
        if (done) {
            _celebrations.tryEmit(Celebration.Burst(lists.value?.find { it.id == task.listId }?.color))
            finishWithUndo(task, R.string.undo_done) { TaskRepository.complete(app, task.id) }
            celebrateIfPlanDone(task.id)
        } else {
            TaskRepository.reopen(app, task.id)
        }
    }

    fun dropTask(task: Task) = launch {
        finishWithUndo(task, R.string.undo_let_go) { TaskRepository.drop(app, task.id) }
        celebrateIfPlanDone(task.id)
    }

    /** The task settled the last of today's plan: the big moment, with the streak it makes. */
    private suspend fun celebrateIfPlanDone(taskId: Long) {
        val today = LocalDate.now()
        val todays = db.commitments().getFor(today)
        if (todays.none { it.taskId == taskId } || !Progress.dayFinished(todays)) return
        val history = db.commitments().getSince(today.minusDays(400)).groupBy { it.date }
        _celebrations.tryEmit(Celebration.DayDone(Progress.commitmentStreak(history, today)))
    }

    fun setHabitGrid(grid: Boolean) = launch { SettingsRepository.setHabitGrid(app, grid) }
    fun dismissRecap() = launch { SettingsRepository.dismissRecap(app, LocalDate.now().toEpochDay()) }

    /** Ticks or lets go of [task], keeping what it was so the snackbar's Undo can put it back
     * (a repeating task's date included). */
    private suspend fun finishWithUndo(task: Task, messageRes: Int, finish: suspend () -> Unit) {
        val before = db.tasks().get(task.id) ?: return
        val steps = db.subtasks().getForTask(task.id)
        finish()
        offerUndo(messageRes, before.title) { TaskRepository.restore(app, before, steps) }
    }

    fun commit(task: Task, date: LocalDate, minute: Int) = launch { TaskRepository.commit(app, task.id, date, minute) }
    fun uncommit(task: Task, date: LocalDate) = launch { TaskRepository.uncommit(app, task.id, date) }

    /** Starts a short focus session on [task] now and opens the focus screen. */
    fun start(task: Task, minutes: Int = settings.value.reminders.startMinutes) = launch {
        Reminders.start(app, task.id, minutes)
        app.startActivity(AlarmActivity.intent(app))
    }
    fun moveTask(task: Task, date: LocalDate, minute: Int?) = launch { TaskRepository.moveTask(app, task.id, date, minute) }

    fun saveList(list: TaskList) = launch { TaskRepository.saveList(app, list) }
    fun deleteList(listId: Long) = launch { TaskRepository.deleteList(app, listId) }
    fun toggleSubtask(subtask: Subtask, done: Boolean) = launch { TaskRepository.setSubtaskDone(app, subtask.id, done) }

    // Habits.

    /** One tap on a habit: a yes/no habit is done (or undone), a measurable one gets +1. */
    fun tapHabit(habit: Habit, date: LocalDate, history: HabitHistory?) = launch {
        val entry = history?.entries?.get(date)
        val clearing = habit.type != com.wwwescape.habitsreminderstodos.data.db.HabitType.MEASURABLE && entry != null &&
            (entry.status == EntryStatus.DONE || entry.status == EntryStatus.SKIPPED || entry.status == EntryStatus.SLIP)
        if (!clearing) _celebrations.tryEmit(Celebration.Burst(habit.color))
        when {
            habit.type == com.wwwescape.habitsreminderstodos.data.db.HabitType.MEASURABLE -> HabitRepository.checkIn(app, habit.id, date, 1.0)
            clearing -> HabitRepository.clearDay(app, habit.id, date)
            else -> HabitRepository.checkIn(app, habit.id, date, null)
        }
        offerUndo(
            if (clearing) R.string.undo_cleared else R.string.undo_logged,
            habit.name,
        ) {
            if (entry == null) {
                HabitRepository.clearDay(app, habit.id, date)
            } else {
                HabitRepository.setDay(app, habit.id, date, entry.value, entry.status)
            }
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
