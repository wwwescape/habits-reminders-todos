package com.wwwescape.habitsreminderstodos.data

import android.content.Context
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.CommitOutcome
import com.wwwescape.habitsreminderstodos.data.db.Commitment
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.Occurrence
import com.wwwescape.habitsreminderstodos.data.db.OccurrenceState
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.data.reminders.RingingRules
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Every change to lists and tasks goes through here, so their reminders always follow. */
object TaskRepository {

    private fun db(context: Context) = AppDatabase.get(context)

    /** Everything ringing (sounding, or closed and waiting for an answer), with its item. */
    fun observeRinging(context: Context): Flow<List<RingingItem>> {
        val db = db(context)
        val items = combine(
            db.occurrences().observeRinging().distinctUntilChanged(),
            db.tasks().observeAll().distinctUntilChanged(),
            db.lists().observeAll().distinctUntilChanged(),
            db.habits().observeAll().distinctUntilChanged(),
            SettingsRepository.settingsFlow(context),
        ) { occurrences, tasks, lists, habits, settings -> RingingInputs(occurrences, tasks, lists, habits, settings) }
        val commitments = db.commitments().observeSince(LocalDate.now().minusDays(1)).distinctUntilChanged()
        return combine(items, db.habits().observeEntries().distinctUntilChanged(), db.habits().observePauses().distinctUntilChanged(), commitments) { inputs, entries, pauses, commits ->
            val today = LocalDate.now()
            RingingRules.resolve(
                inputs.occurrences,
                inputs.tasks.associateBy { it.id },
                inputs.lists.associateBy { it.id },
                inputs.habits.associateBy { it.id },
                entries,
                pauses,
                inputs.settings,
                commits.filter { it.date == today && it.outcome == null }.map { it.taskId }.toSet(),
            )
        }
    }

    // Today's commitments.

    /** Commits to [taskId] for [date] at [minute]: it's due then and rings as an alarm. */
    suspend fun commit(context: Context, taskId: Long, date: LocalDate, minute: Int) {
        val db = db(context)
        val task = db.tasks().get(taskId) ?: return
        db.tasks().update(task.copy(dueDate = date, dueMinute = minute, remindFrom = System.currentTimeMillis()))
        val existing = db.commitments().get(date, taskId)
        db.commitments().upsert(
            existing?.copy(outcome = null) ?: Commitment(date = date, taskId = taskId, sortOrder = db.commitments().getFor(date).size),
        )
        db.occurrences().deleteOpenFor(SourceType.TASK, taskId)
        Reminders.sync(context)
    }

    /** Takes [taskId] off [date]'s commitments; it goes back to ringing gently. */
    suspend fun uncommit(context: Context, taskId: Long, date: LocalDate) {
        val db = db(context)
        db.commitments().delete(date, taskId)
        db.occurrences().getOpenFor(SourceType.TASK, taskId).filter { it.state == OccurrenceState.SCHEDULED && it.focusUntil == null }
            .forEach { db.occurrences().delete(it) }
        Reminders.sync(context)
    }

    /** "Shrink it": puts [step], the task's first small step, at the top of its checklist. */
    suspend fun shrink(context: Context, taskId: Long, step: String) {
        if (step.isBlank()) return
        val db = db(context)
        val existing = db.subtasks().getForTask(taskId)
        db.subtasks().replaceForTask(taskId, listOf(Subtask(taskId = taskId, title = step.trim())) + existing)
    }

    private suspend fun settleCommitment(context: Context, taskId: Long, outcome: CommitOutcome?) {
        val dao = db(context).commitments()
        val today = LocalDate.now()
        dao.get(today, taskId)?.let { dao.upsert(it.copy(outcome = outcome)) }
    }

    private class RingingInputs(
        val occurrences: List<Occurrence>,
        val tasks: List<Task>,
        val lists: List<TaskList>,
        val habits: List<Habit>,
        val settings: AppSettings,
    )

    /** Saves [task] with its checklist and returns its id. Saving starts its reminders afresh:
     * anything pending for it is dropped and set up again from the saved task. */
    suspend fun saveTask(context: Context, task: Task, subtasks: List<Subtask>, triggers: List<ItemTrigger>? = null): Long {
        val db = db(context)
        val due = task.dueDate?.let { if (task.recurrence.repeats) task.recurrence.firstOnOrAfter(it) else it }
        val saved = task.copy(dueDate = due, remindFrom = System.currentTimeMillis())
        val id = if (saved.id == 0L) db.tasks().insert(saved) else saved.id.also { db.tasks().update(saved) }
        db.subtasks().replaceForTask(id, subtasks.filter { it.title.isNotBlank() })
        if (triggers != null) {
            db.triggers().deleteFor(SourceType.TASK, id)
            triggers.forEach { db.triggers().insert(it.copy(id = 0, sourceType = SourceType.TASK, sourceId = id)) }
        }
        db.occurrences().deleteOpenFor(SourceType.TASK, id)
        Reminders.sync(context)
        return id
    }

    suspend fun deleteTask(context: Context, taskId: Long) {
        val db = db(context)
        val task = db.tasks().get(taskId) ?: return
        db.occurrences().deleteAllFor(SourceType.TASK, taskId)
        db.events().deleteFor(SourceType.TASK, taskId)
        db.triggers().deleteFor(SourceType.TASK, taskId)
        db.tasks().delete(task)
        Reminders.sync(context)
    }

    /**
     * Marks the task's current instance done. A repeating task moves on to its next instance
     * (with its checklist unticked); any other task is closed. [occurrenceId] is the reminder
     * it was answered from, if any.
     */
    suspend fun complete(context: Context, taskId: Long, occurrenceId: Long? = null) =
        finishInstance(context, taskId, occurrenceId, EventAction.DONE, TaskState.DONE, OccurrenceState.DONE)

    /** Drops the task, or for a repeating task skips this instance. */
    suspend fun drop(context: Context, taskId: Long, occurrenceId: Long? = null) =
        finishInstance(context, taskId, occurrenceId, EventAction.DROPPED, TaskState.DROPPED, OccurrenceState.DROPPED)

    private suspend fun finishInstance(
        context: Context,
        taskId: Long,
        occurrenceId: Long?,
        action: EventAction,
        closedState: TaskState,
        occurrenceState: OccurrenceState,
    ) {
        val db = db(context)
        val task = db.tasks().get(taskId) ?: return
        if (task.state != TaskState.OPEN) return
        val now = System.currentTimeMillis()
        db.events().insert(
            ItemEvent(sourceType = SourceType.TASK, sourceId = taskId, occurrenceId = occurrenceId, at = now, action = action, detail = task.dueDate?.toString().orEmpty()),
        )
        settleCommitment(context, taskId, if (action == EventAction.DONE) CommitOutcome.DONE else CommitOutcome.LET_GO)
        val next = task.dueDate?.let { task.recurrence.next(it, LocalDate.now()) }
        if (next != null) {
            db.tasks().update(task.copy(dueDate = next, remindFrom = now))
            db.subtasks().resetForTask(taskId)
        } else {
            db.tasks().update(task.copy(state = closedState, completedAt = now))
        }
        db.occurrences().getOpenFor(SourceType.TASK, taskId).forEach {
            db.occurrences().update(it.copy(state = occurrenceState, nextRingAt = null, sounding = false))
        }
        Reminders.sync(context)
    }

    /** Undo for a tick or a let-go: puts [before] back as it was, checklist and all. Reminders
     * already past don't ring again. */
    suspend fun restore(context: Context, before: Task, subtasks: List<Subtask>) {
        val db = db(context)
        db.tasks().get(before.id) ?: return
        db.tasks().update(before.copy(remindFrom = System.currentTimeMillis()))
        db.subtasks().replaceForTask(before.id, subtasks)
        db.events().insert(ItemEvent(sourceType = SourceType.TASK, sourceId = before.id, action = EventAction.REOPENED))
        settleCommitment(context, before.id, null)
        Reminders.sync(context)
    }

    /** Puts a done or dropped task back on the list. Reminders already past don't ring again. */
    suspend fun reopen(context: Context, taskId: Long) {
        val db = db(context)
        val task = db.tasks().get(taskId) ?: return
        if (task.state == TaskState.OPEN) return
        db.tasks().update(task.copy(state = TaskState.OPEN, completedAt = null, remindFrom = System.currentTimeMillis()))
        db.events().insert(ItemEvent(sourceType = SourceType.TASK, sourceId = taskId, action = EventAction.REOPENED))
        settleCommitment(context, taskId, null)
        Reminders.sync(context)
    }

    /** Adds steps to a task's checklist ("Break it down"). */
    suspend fun addSubtasks(context: Context, taskId: Long, titles: List<String>) {
        val db = db(context)
        val existing = db.subtasks().getForTask(taskId)
        db.subtasks().replaceForTask(taskId, existing + titles.filter { it.isNotBlank() }.map { Subtask(taskId = taskId, title = it.trim()) })
    }

    /** Moves a task to [date] (and [minute], if given), from the morning plan or evening review. */
    suspend fun moveTask(context: Context, taskId: Long, date: LocalDate, minute: Int?) {
        val db = db(context)
        val task = db.tasks().get(taskId) ?: return
        db.tasks().update(task.copy(dueDate = date, dueMinute = minute ?: task.dueMinute, remindFrom = System.currentTimeMillis()))
        db.occurrences().deleteOpenFor(SourceType.TASK, taskId)
        db.events().insert(ItemEvent(sourceType = SourceType.TASK, sourceId = taskId, action = EventAction.RESCHEDULED, detail = date.toString()))
        Reminders.sync(context)
    }

    suspend fun setSubtaskDone(context: Context, subtaskId: Long, done: Boolean) {
        db(context).subtasks().setDone(subtaskId, done)
    }

    suspend fun saveList(context: Context, list: TaskList): Long {
        val dao = db(context).lists()
        return if (list.id == 0L) {
            dao.insert(list.copy(sortOrder = dao.maxSortOrder() + 1))
        } else {
            dao.update(list)
            // A new default nag level changes how this list's reminders ring.
            Reminders.sync(context)
            list.id
        }
    }

    /** Deletes a list and every task in it. The Inbox stays. */
    suspend fun deleteList(context: Context, listId: Long) {
        if (listId == AppDatabase.INBOX_ID) return
        val db = db(context)
        val list = db.lists().get(listId) ?: return
        db.tasks().getForList(listId).forEach {
            db.occurrences().deleteAllFor(SourceType.TASK, it.id)
            db.events().deleteFor(SourceType.TASK, it.id)
            db.triggers().deleteFor(SourceType.TASK, it.id)
        }
        db.lists().delete(list)
        Reminders.sync(context)
    }
}
