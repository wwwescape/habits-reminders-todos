package com.wwwescape.habitsreminderstodos.data

import android.content.Context
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitGroup
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.OccurrenceState
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import java.time.LocalDate

/** Every change to habits and their days goes through here, so their reminders always follow. */
object HabitRepository {

    private fun db(context: Context) = AppDatabase.get(context)

    /** Saves [habit] (and its triggers, if given) and returns its id. Its reminders start afresh. */
    suspend fun saveHabit(context: Context, habit: Habit, triggers: List<ItemTrigger>? = null): Long {
        val dao = db(context).habits()
        val saved = habit.copy(remindFrom = System.currentTimeMillis())
        val id = if (saved.id == 0L) {
            dao.insert(saved.copy(sortOrder = dao.maxSortOrder() + 1))
        } else {
            saved.id.also { dao.update(saved) }
        }
        if (triggers != null) {
            db(context).triggers().deleteFor(SourceType.HABIT, id)
            triggers.forEach { db(context).triggers().insert(it.copy(id = 0, sourceType = SourceType.HABIT, sourceId = id)) }
        }
        db(context).occurrences().getOpenFor(SourceType.HABIT, id)
            .filter { it.state == OccurrenceState.SCHEDULED && !it.adHoc }
            .forEach { db(context).occurrences().delete(it) }
        Reminders.sync(context)
        return id
    }

    suspend fun deleteHabit(context: Context, habitId: Long) {
        val db = db(context)
        val habit = db.habits().get(habitId) ?: return
        db.occurrences().deleteAllFor(SourceType.HABIT, habitId)
        db.events().deleteFor(SourceType.HABIT, habitId)
        db.triggers().deleteFor(SourceType.HABIT, habitId)
        db.habits().delete(habit)
        Reminders.sync(context)
    }

    /** Archived habits keep their history but stop reminding and leave the main list. */
    suspend fun setArchived(context: Context, habitId: Long, archived: Boolean) {
        val dao = db(context).habits()
        val habit = dao.get(habitId) ?: return
        dao.update(habit.copy(archived = archived, remindFrom = System.currentTimeMillis()))
        Reminders.sync(context)
    }

    /**
     * Checks in for [date]: [amount] more towards a measurable habit, or (null) the whole
     * target — done. Once the day is done its reminders stop, and any habit stacked after this
     * one is rung after its delay. [occurrenceId] is the ring it was answered from, if any.
     */
    suspend fun checkIn(context: Context, habitId: Long, date: LocalDate, amount: Double?, occurrenceId: Long? = null) {
        val db = db(context)
        val habit = db.habits().get(habitId) ?: return
        val existing = db.habits().getEntry(habitId, date)
        val value = when {
            habit.type == HabitType.AVOID -> 0.0
            amount == null -> maxOf(habit.target, existing?.value ?: 0.0)
            else -> ((existing?.takeIf { it.status != EntryStatus.SKIPPED }?.value ?: 0.0) + amount).coerceAtLeast(0.0)
        }
        val done = habit.type == HabitType.AVOID || value >= habit.target
        db.habits().putEntry(
            HabitEntry(habitId = habitId, date = date, value = value, status = if (done) EntryStatus.DONE else EntryStatus.PARTIAL, note = existing?.note.orEmpty()),
        )
        db.events().insert(
            ItemEvent(sourceType = SourceType.HABIT, sourceId = habitId, occurrenceId = occurrenceId, action = EventAction.CHECKED_IN, detail = "$date:$value"),
        )
        if (done) {
            Reminders.closeFor(context, SourceType.HABIT, habitId, date, OccurrenceState.DONE)
            if (date == LocalDate.now()) stackAfter(context, habit)
        } else if (occurrenceId != null) {
            Reminders.answer(context, occurrenceId)
        }
        Reminders.sync(context)
    }

    /** Rings the habits stacked after [habit], each after its own delay. */
    private suspend fun stackAfter(context: Context, habit: Habit) {
        val settings = SettingsRepository.current(context)
        val now = System.currentTimeMillis()
        db(context).habits().getActive().filter { it.stackAfterHabitId == habit.id }.forEach { next ->
            val history = HabitHistory(next, db(context).habits().getEntries(next.id), db(context).habits().getPauses(next.id), settings.weekStart.day)
            if (history.needsReminder(LocalDate.now())) {
                Reminders.ringHabitAt(context, next.id, now + next.stackDelayMinutes.coerceAtLeast(0) * 60_000L)
            }
        }
    }

    /** Sets a day outright, from the calendar (filling in a past day, or correcting one). */
    suspend fun setDay(context: Context, habitId: Long, date: LocalDate, value: Double, status: EntryStatus) {
        val db = db(context)
        db.habits().putEntry(HabitEntry(habitId = habitId, date = date, value = value, status = status))
        if (status != EntryStatus.PARTIAL) Reminders.closeFor(context, SourceType.HABIT, habitId, date, OccurrenceState.DONE)
        Reminders.sync(context)
    }

    /** Clears a day back to nothing logged. */
    suspend fun clearDay(context: Context, habitId: Long, date: LocalDate) {
        db(context).habits().deleteEntry(habitId, date)
        Reminders.sync(context)
    }

    /** Skips [date]: within the month's allowance it doesn't count as missed. */
    suspend fun skip(context: Context, habitId: Long, date: LocalDate) {
        val db = db(context)
        db.habits().putEntry(HabitEntry(habitId = habitId, date = date, value = 0.0, status = EntryStatus.SKIPPED))
        db.events().insert(ItemEvent(sourceType = SourceType.HABIT, sourceId = habitId, action = EventAction.SKIPPED, detail = date.toString()))
        Reminders.closeFor(context, SourceType.HABIT, habitId, date, OccurrenceState.DROPPED)
        Reminders.sync(context)
    }

    /** Logs a slip for an avoid habit, which resets its days-clean count. */
    suspend fun slip(context: Context, habitId: Long, date: LocalDate) {
        val db = db(context)
        db.habits().putEntry(HabitEntry(habitId = habitId, date = date, value = 0.0, status = EntryStatus.SLIP))
        db.events().insert(ItemEvent(sourceType = SourceType.HABIT, sourceId = habitId, action = EventAction.SLIPPED, detail = date.toString()))
        Reminders.closeFor(context, SourceType.HABIT, habitId, date, OccurrenceState.DONE)
        Reminders.sync(context)
    }

    suspend fun addPause(context: Context, habitId: Long, from: LocalDate, to: LocalDate) {
        db(context).habits().insertPause(HabitPause(habitId = habitId, fromDate = minOf(from, to), toDate = maxOf(from, to)))
        Reminders.sync(context)
    }

    suspend fun removePause(context: Context, pause: HabitPause) {
        db(context).habits().deletePause(pause)
        Reminders.sync(context)
    }

    suspend fun saveGroup(context: Context, group: HabitGroup): Long {
        val dao = db(context).habits()
        return if (group.id == 0L) dao.insertGroup(group.copy(sortOrder = dao.maxGroupSortOrder() + 1)) else group.id.also { dao.updateGroup(group) }
    }

    /** Deletes a group; its habits stay, ungrouped. */
    suspend fun deleteGroup(context: Context, group: HabitGroup) {
        val dao = db(context).habits()
        dao.ungroup(group.id)
        dao.deleteGroup(group)
    }
}
