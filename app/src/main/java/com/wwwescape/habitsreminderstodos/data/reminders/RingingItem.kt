package com.wwwescape.habitsreminderstodos.data.reminders

import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Occurrence
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A ringing reminder with what it's for: a task (with its list), a habit (with its history), or
 * the morning plan or evening review. [snoozesLeft] is null when snoozing is unlimited.
 */
data class RingingItem(
    val occurrence: Occurrence,
    val nag: NagLevel,
    val challenge: Challenge,
    val snoozesLeft: Int?,
    val task: Task? = null,
    val list: TaskList? = null,
    val habit: Habit? = null,
    val history: HabitHistory? = null,
) {
    val type: SourceType get() = occurrence.sourceType
    val id: Long get() = occurrence.id

    /** The day a habit reminder is for. */
    val date: LocalDate get() = Instant.ofEpochMilli(occurrence.remindAt).atZone(ZoneId.systemDefault()).toLocalDate()

    val canSnooze: Boolean get() = snoozesLeft == null || snoozesLeft > 0
}

/** Works out how each ring behaves from the item it's for and the settings. Pure. */
object RingingRules {

    fun taskNag(task: Task, list: TaskList?, settings: AppSettings): NagLevel =
        task.nagLevel ?: list?.defaultNag ?: settings.reminders.defaultNag

    fun habitNag(habit: Habit, settings: AppSettings): NagLevel = habit.nagLevel ?: settings.reminders.habitNag

    /** Ignored persistent reminders turn into alarms after three rings, when escalation is on. */
    fun escalated(nag: NagLevel, attempt: Int, settings: AppSettings): NagLevel =
        if (settings.reminders.escalate && nag == NagLevel.PERSISTENT && attempt >= 3) NagLevel.ALARM else nag

    /** The challenge Done asks for; one that can't be met here falls back to holding. */
    fun challenge(chosen: Challenge?, key: String, nag: NagLevel, settings: AppSettings, isHabit: Boolean): Challenge {
        val c = chosen ?: if (nag == NagLevel.RELENTLESS) settings.reminders.defaultChallenge else Challenge.NONE
        return when {
            c.needsKey && key.isBlank() -> Challenge.HOLD
            c == Challenge.CHECKLIST && isHabit -> Challenge.HOLD
            else -> c
        }
    }

    /** Minutes until an unanswered ring comes back, or null if it doesn't. With escalation,
     * each ignored ring comes back sooner. [attempt] counts this ring. */
    fun followUpMinutes(nag: NagLevel, base: Int?, attempt: Int, escalate: Boolean): Int? {
        val start = when (nag) {
            NagLevel.GENTLE -> return null
            NagLevel.RELENTLESS -> base ?: 5
            else -> base ?: return null
        }
        if (!escalate || attempt <= 1) return start
        val floor = if (nag == NagLevel.RELENTLESS) 1 else 2
        return (start shr (attempt - 1).coerceAtMost(8)).coerceAtLeast(floor)
    }

    /** How long a snooze lasts: relentless ones halve each time (10 → 5 → 2). */
    fun snoozeMinutes(nag: NagLevel, base: Int, snoozesUsed: Int): Int =
        if (nag == NagLevel.RELENTLESS) (base shr snoozesUsed.coerceAtMost(8)).coerceAtLeast(1) else base

    /** Snoozes left, or null for unlimited (only relentless reminders have a budget). */
    fun snoozesLeft(nag: NagLevel, occurrence: Occurrence, settings: AppSettings): Int? =
        if (nag == NagLevel.RELENTLESS) (settings.reminders.snoozeBudget - occurrence.snoozesUsed).coerceAtLeast(0) else null

    /** Builds the items for [occurrences], dropping any whose item is gone. */
    fun resolve(
        occurrences: List<Occurrence>,
        tasks: Map<Long, Task>,
        lists: Map<Long, TaskList>,
        habits: Map<Long, Habit>,
        entries: List<HabitEntry>,
        pauses: List<HabitPause>,
        settings: AppSettings,
    ): List<RingingItem> = occurrences.mapNotNull { occurrence ->
        when (occurrence.sourceType) {
            SourceType.TASK -> {
                val task = tasks[occurrence.sourceId] ?: return@mapNotNull null
                val list = lists[task.listId]
                val nag = escalated(taskNag(task, list, settings), occurrence.attempt, settings)
                RingingItem(
                    occurrence = occurrence,
                    nag = nag,
                    challenge = challenge(task.challenge, task.challengeKey, nag, settings, isHabit = false),
                    snoozesLeft = snoozesLeft(nag, occurrence, settings),
                    task = task,
                    list = list,
                )
            }
            SourceType.HABIT -> {
                val habit = habits[occurrence.sourceId] ?: return@mapNotNull null
                val nag = escalated(habitNag(habit, settings), occurrence.attempt, settings)
                RingingItem(
                    occurrence = occurrence,
                    nag = nag,
                    challenge = challenge(habit.challenge, habit.challengeKey, nag, settings, isHabit = true),
                    snoozesLeft = snoozesLeft(nag, occurrence, settings),
                    habit = habit,
                    history = HabitHistory(habit, entries.filter { it.habitId == habit.id }, pauses.filter { it.habitId == habit.id }, settings.weekStart.day),
                )
            }
            SourceType.PLAN, SourceType.REVIEW -> RingingItem(
                occurrence = occurrence,
                nag = NagLevel.ALARM,
                challenge = Challenge.NONE,
                snoozesLeft = null,
            )
        }
    }
}
