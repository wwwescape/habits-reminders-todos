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
    /** A task among today's commitments. */
    val committed: Boolean = false,
) {
    val type: SourceType get() = occurrence.sourceType
    val id: Long get() = occurrence.id

    /** The day a habit reminder is for. */
    val date: LocalDate get() = Instant.ofEpochMilli(occurrence.remindAt).atZone(ZoneId.systemDefault()).toLocalDate()

    val canSnooze: Boolean get() = snoozesLeft == null || snoozesLeft > 0

    /** A focus session on it just ended: the ring asks "Done?". */
    val afterFocus: Boolean get() = occurrence.focusedMillis > 0
}

/** Works out how each ring behaves from the item it's for and the settings. Pure. */
object RingingRules {

    /** A task's own level always wins. Otherwise a task committed for today rings at its list's
     * level, and anything else stays at the quieter uncommitted level. */
    fun taskNag(task: Task, list: TaskList?, settings: AppSettings, committed: Boolean): NagLevel =
        task.nagLevel ?: if (committed) list?.defaultNag ?: settings.reminders.defaultNag else settings.reminders.uncommittedNag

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

    /** This many rings in a row without any answer means nobody is near the phone. */
    private const val UNATTENDED_AFTER = 10
    private const val UNATTENDED_MINUTES = 30

    /** From here a reminder still comes back, but every half hour and without looping its sound:
     * ringing on and on in an empty room only drains the battery. */
    fun isUnattended(attempt: Int): Boolean = attempt > UNATTENDED_AFTER

    /** Minutes until an unanswered ring comes back, or null if it doesn't. With escalation,
     * each ignored ring comes back sooner. [attempt] counts this ring. With [maxRings] set, the
     * ring after the last one only quiets it (see [isCapped]), so an alarm whose follow-ups are
     * off still gets that quiet ring instead of looping on in an empty room. */
    fun followUpMinutes(nag: NagLevel, base: Int?, attempt: Int, escalate: Boolean, maxRings: Int = 0): Int? {
        val regular = regularFollowUp(nag, base, attempt, escalate)
        if (!isCapped(nag, attempt + 1, maxRings)) return regular
        return regular ?: if (nag.isAlarm) QUIET_AFTER_MINUTES else null
    }

    /** After [maxRings] rings (0: no limit) a reminder stops nagging and waits on Today under
     * "Needs an answer". Relentless ones keep their own rules. */
    fun isCapped(nag: NagLevel, attempt: Int, maxRings: Int): Boolean =
        maxRings > 0 && nag != NagLevel.RELENTLESS && attempt > maxRings

    /** How long the last capped alarm loops before it goes quiet, when follow-ups are off. */
    private const val QUIET_AFTER_MINUTES = 10

    private fun regularFollowUp(nag: NagLevel, base: Int?, attempt: Int, escalate: Boolean): Int? {
        val start = when (nag) {
            NagLevel.GENTLE -> return null
            NagLevel.RELENTLESS -> base ?: 5
            else -> base ?: return null
        }
        if (isUnattended(attempt)) return maxOf(start, UNATTENDED_MINUTES)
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
        committed: Set<Long> = emptySet(),
    ): List<RingingItem> = occurrences.mapNotNull { occurrence ->
        when (occurrence.sourceType) {
            SourceType.TASK -> {
                val task = tasks[occurrence.sourceId] ?: return@mapNotNull null
                val list = lists[task.listId]
                val isCommitted = task.id in committed
                val base = escalated(taskNag(task, list, settings, isCommitted), occurrence.attempt, settings)
                // A focus session you started always ends out loud.
                val nag = if (occurrence.focusedMillis > 0 && !base.isAlarm) NagLevel.ALARM else base
                RingingItem(
                    occurrence = occurrence,
                    nag = nag,
                    challenge = challenge(task.challenge, task.challengeKey, nag, settings, isHabit = false),
                    snoozesLeft = snoozesLeft(nag, occurrence, settings),
                    task = task,
                    list = list,
                    committed = isCommitted,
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
