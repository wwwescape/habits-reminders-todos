package com.wwwescape.habitsreminderstodos.data.insights

import com.wwwescape.habitsreminderstodos.data.db.CommitOutcome
import com.wwwescape.habitsreminderstodos.data.db.Commitment
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.habits.Streak
import com.wwwescape.habitsreminderstodos.data.habits.StreakUnit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Where the day's done things cluster. */
enum class DayPart { MORNING, AFTERNOON, EVENING, NIGHT }

/** The week in a few numbers, for the recap card. */
data class WeekRecap(
    val finished: Int,
    val putOff: Int,
    val letGo: Int,
    val bestPart: DayPart?,
    /** The open task put off most, if any was put off at least twice. */
    val mostPutOff: Task?,
)

/** Progress worth seeing: the commitment streak, the weekly recap and streak milestones. Pure,
 * so it's unit-tested. */
object Progress {

    /**
     * Days in a row on which everything committed got settled with at least one done: finishing
     * your plan. Letting something go doesn't break it (the honest exit stays free), a planned
     * day left unfinished does, and a day with no plan doesn't count either way. Today counts
     * once it's finished; until then the streak runs to yesterday.
     */
    fun commitmentStreak(byDay: Map<LocalDate, List<Commitment>>, today: LocalDate): Int {
        var streak = 0
        val planned = byDay.keys.filter { it <= today }.sortedDescending()
        for (day in planned) {
            val list = byDay[day].orEmpty()
            if (list.isEmpty()) continue
            val finished = list.all { it.outcome != null } && list.any { it.outcome == CommitOutcome.DONE }
            when {
                finished -> streak++
                day == today -> continue
                else -> break
            }
        }
        return streak
    }

    /** Whether [day] is a finished plan: all settled, at least one done. */
    fun dayFinished(commitments: List<Commitment>): Boolean =
        commitments.isNotEmpty() && commitments.all { it.outcome != null } && commitments.any { it.outcome == CommitOutcome.DONE }

    /** The recap shows on the last day of the week and the first of the next. */
    fun showsRecap(today: LocalDate, weekStart: DayOfWeek): Boolean =
        today.dayOfWeek == weekStart || today.dayOfWeek == weekStart.minus(1)

    /** The seven days up to [today]: what got finished, put off and let go, and when. */
    fun weekRecap(events: List<ItemEvent>, tasks: List<Task>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): WeekRecap {
        val from = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val week = events.filter { it.sourceType == SourceType.TASK && it.at >= from }
        val done = week.filter { it.action == EventAction.DONE }
        val parts = done.groupingBy { dayPart(Instant.ofEpochMilli(it.at).atZone(zone).hour) }.eachCount()
        val best = parts.maxByOrNull { it.value }?.key?.takeIf { done.size >= 3 }
        val mostPutOff = tasks.filter { it.state == TaskState.OPEN && it.rescheduleCount >= 2 }.maxByOrNull { it.rescheduleCount }
        return WeekRecap(
            finished = done.size,
            putOff = week.count { it.action == EventAction.RESCHEDULED || it.action == EventAction.SNOOZED },
            letGo = week.count { it.action == EventAction.DROPPED },
            bestPart = best,
            mostPutOff = mostPutOff,
        )
    }

    fun dayPart(hour: Int): DayPart = when (hour) {
        in 5..11 -> DayPart.MORNING
        in 12..16 -> DayPart.AFTERNOON
        in 17..21 -> DayPart.EVENING
        else -> DayPart.NIGHT
    }

    private val milestones = mapOf(
        StreakUnit.DAYS to listOf(7, 30, 100, 365),
        StreakUnit.WEEKS to listOf(4, 12, 26, 52),
        StreakUnit.MONTHS to listOf(3, 6, 12),
    )

    /** The milestone a streak just reached going from [before] to [after], or null. */
    fun milestoneReached(before: Streak?, after: Streak): Int? {
        if (before == null || before.unit != after.unit || after.current <= before.current) return null
        return milestones[after.unit].orEmpty().lastOrNull { before.current < it && after.current >= it }
    }
}
