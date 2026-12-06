package com.wwwescape.habitsreminderstodos.data.habits

import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** How one day looks for a habit. */
enum class DayState {
    /** Before the habit started, or not one of its days. */
    NOT_DUE,

    /** A quota habit's day with nothing logged: neither counts nor misses. */
    OPTIONAL,

    PAUSED,
    DONE,

    /** An avoid habit's day without a slip. */
    CLEAN,
    PARTIAL,
    SKIPPED,
    SLIP,
    MISSED,

    /** Today, still to do. */
    PENDING,

    /** After today. */
    FUTURE,
}

/** A streak or success-rate step: a day, or a week or month for quota habits. */
enum class StepResult { SUCCESS, NEUTRAL, FAIL, PENDING }

data class Step(val start: LocalDate, val result: StepResult)

/** What a streak counts. */
enum class StreakUnit { DAYS, WEEKS, MONTHS }

data class Streak(val current: Int, val best: Int, val unit: StreakUnit)

/** Everything a habit's screens and reminders need to know about it. */
class HabitHistory(
    val habit: Habit,
    entries: Collection<HabitEntry>,
    val pauses: List<HabitPause> = emptyList(),
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
) {
    val entries: Map<LocalDate, HabitEntry> = entries.filter { it.habitId == habit.id || habit.id == 0L }.associateBy { it.date }

    private val frequency get() = habit.frequency

    fun isPaused(date: LocalDate): Boolean = pauses.any { date in it }

    /** A fixed-schedule habit's day (always true for quota habits, which can be done any day). */
    fun isScheduled(date: LocalDate): Boolean {
        if (date < habit.startDate) return false
        return when (frequency.kind) {
            FrequencyKind.DAILY, FrequencyKind.TIMES_PER_WEEK, FrequencyKind.TIMES_PER_MONTH -> true
            FrequencyKind.WEEKDAYS -> frequency.hasWeekday(date.dayOfWeek)
            FrequencyKind.EVERY_N_DAYS -> ChronoUnit.DAYS.between(habit.startDate, date) % frequency.n.coerceAtLeast(1) == 0L
        }
    }

    fun isDone(entry: HabitEntry?): Boolean = entry != null && when (habit.type) {
        HabitType.MEASURABLE -> entry.status == EntryStatus.DONE || entry.value >= habit.target
        HabitType.AVOID -> entry.status != EntryStatus.SLIP
        HabitType.YES_NO -> entry.status == EntryStatus.DONE
    }

    /** The amount logged on [date]. */
    fun value(date: LocalDate): Double = entries[date]?.value ?: 0.0

    fun periodStart(date: LocalDate): LocalDate = when (frequency.kind) {
        FrequencyKind.TIMES_PER_MONTH -> date.withDayOfMonth(1)
        else -> date.with(TemporalAdjusters.previousOrSame(weekStart))
    }

    private fun periodEnd(start: LocalDate): LocalDate = when (frequency.kind) {
        FrequencyKind.TIMES_PER_MONTH -> start.plusMonths(1).minusDays(1)
        else -> start.plusDays(6)
    }

    /** Skips beyond the month's allowance count as missed; the earliest skips use it up first. */
    fun isAllowedSkip(date: LocalDate): Boolean {
        val monthSkips = entries.values
            .filter { it.status == EntryStatus.SKIPPED && it.date.year == date.year && it.date.month == date.month }
            .map { it.date }
            .sorted()
        return monthSkips.indexOf(date).let { it in 0 until habit.skipsPerMonth }
    }

    /** Done (or validly skipped) days in the quota period containing [date], leaving out [except]. */
    fun doneInPeriod(date: LocalDate, except: LocalDate? = null): Int {
        val start = periodStart(date)
        val end = periodEnd(start)
        return entries.values.count { e ->
            e.date in start..end && e.date != except &&
                (isDone(e) || (e.status == EntryStatus.SKIPPED && isAllowedSkip(e.date)))
        }
    }

    fun dayState(date: LocalDate, today: LocalDate): DayState {
        if (date < habit.startDate) return DayState.NOT_DUE
        if (date > today) return if (isScheduled(date)) DayState.FUTURE else DayState.NOT_DUE
        if (isPaused(date)) return DayState.PAUSED
        val entry = entries[date]
        if (habit.type == HabitType.AVOID) {
            return if (entry?.status == EntryStatus.SLIP) DayState.SLIP else DayState.CLEAN
        }
        if (isDone(entry)) return DayState.DONE
        if (entry?.status == EntryStatus.SKIPPED) return if (isAllowedSkip(date)) DayState.SKIPPED else DayState.MISSED
        if (!isScheduled(date)) return DayState.NOT_DUE
        if (frequency.isQuota) return if (entry != null && entry.value > 0) DayState.PARTIAL else DayState.OPTIONAL
        return when {
            entry != null && entry.value > 0 -> if (date == today) DayState.PARTIAL else DayState.MISSED
            date == today -> DayState.PENDING
            else -> DayState.MISSED
        }
    }

    /** Whether reminders should still ring on [date]: due, and not yet done or skipped. */
    fun needsReminder(date: LocalDate): Boolean {
        if (habit.archived || date < habit.startDate || isPaused(date)) return false
        val entry = entries[date]
        if (entry != null && (isDone(entry) || entry.status == EntryStatus.SKIPPED || entry.status == EntryStatus.SLIP)) return false
        if (!isScheduled(date)) return false
        if (frequency.isQuota) return doneInPeriod(date) < frequency.n
        return true
    }

    /** Streak and success-rate steps from the start date (or [from]) to [today]. */
    fun steps(today: LocalDate, from: LocalDate = habit.startDate): List<Step> {
        val begin = maxOf(from, habit.startDate)
        if (begin > today) return emptyList()
        return if (frequency.isQuota) {
            generateSequence(periodStart(begin)) { periodStart(periodEnd(it).plusDays(1)) }
                .takeWhile { it <= today }
                .map { start ->
                    val end = periodEnd(start)
                    val result = when {
                        allPaused(start, minOf(end, today)) -> StepResult.NEUTRAL
                        doneInPeriod(start) >= frequency.n -> StepResult.SUCCESS
                        end >= today -> StepResult.PENDING
                        else -> StepResult.FAIL
                    }
                    Step(start, result)
                }
                .toList()
        } else {
            generateSequence(begin) { it.plusDays(1) }
                .takeWhile { it <= today }
                .map { date ->
                    val result = when (dayState(date, today)) {
                        DayState.DONE, DayState.CLEAN -> StepResult.SUCCESS
                        DayState.PENDING, DayState.PARTIAL -> if (date == today) StepResult.PENDING else StepResult.FAIL
                        DayState.MISSED, DayState.SLIP -> StepResult.FAIL
                        else -> StepResult.NEUTRAL
                    }
                    Step(date, result)
                }
                .toList()
        }
    }

    private fun allPaused(from: LocalDate, to: LocalDate): Boolean =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.all(::isPaused)

    @Volatile private var lastStreak: Pair<LocalDate, Streak>? = null

    /** Walks every day since the start, so the answer is kept for the next time a row is drawn. */
    fun streak(today: LocalDate): Streak =
        lastStreak?.takeIf { it.first == today }?.second ?: countStreak(today).also { lastStreak = today to it }

    private fun countStreak(today: LocalDate): Streak {
        val steps = steps(today)
        var current = 0
        for (step in steps.asReversed()) {
            when (step.result) {
                StepResult.SUCCESS -> current++
                StepResult.FAIL -> break
                else -> Unit
            }
        }
        var best = 0
        var run = 0
        steps.forEach { step ->
            when (step.result) {
                StepResult.SUCCESS -> {
                    run++
                    best = maxOf(best, run)
                }
                StepResult.FAIL -> run = 0
                else -> Unit
            }
        }
        val unit = when (frequency.kind) {
            FrequencyKind.TIMES_PER_WEEK -> StreakUnit.WEEKS
            FrequencyKind.TIMES_PER_MONTH -> StreakUnit.MONTHS
            else -> StreakUnit.DAYS
        }
        return Streak(current, maxOf(best, current), unit)
    }

    /** Share of counted steps that succeeded, 0–1, or null if none counted yet. */
    fun successRate(today: LocalDate, from: LocalDate): Double? {
        val counted = steps(today, from).filter { it.result == StepResult.SUCCESS || it.result == StepResult.FAIL }
        if (counted.isEmpty()) return null
        return counted.count { it.result == StepResult.SUCCESS }.toDouble() / counted.size
    }

    /** Success rate per weekday, for day-based habits: "you miss Fridays". */
    fun weekdayRates(today: LocalDate): Map<DayOfWeek, Double?> {
        val steps = if (frequency.isQuota) emptyList() else steps(today)
        return DayOfWeek.entries.associateWith { day ->
            val counted = steps.filter { it.start.dayOfWeek == day && (it.result == StepResult.SUCCESS || it.result == StepResult.FAIL) }
            if (counted.isEmpty()) null else counted.count { it.result == StepResult.SUCCESS }.toDouble() / counted.size
        }
    }

    /** Days since the last slip (or since the start), for avoid habits. */
    fun daysClean(today: LocalDate): Long {
        val lastSlip = entries.values.filter { it.status == EntryStatus.SLIP && it.date <= today }.maxOfOrNull { it.date }
        return ChronoUnit.DAYS.between(lastSlip ?: habit.startDate.minusDays(1), today).coerceAtLeast(0)
    }

    /** The total logged, for measurable habits. */
    fun total(): Double = entries.values.sumOf { it.value }

    companion object {
        /** The earliest entry [needsReminder] can look at for [today] or later: the week's, and the
         * rest of that month's, for its skip allowance. */
        fun reminderEntriesFrom(today: LocalDate): LocalDate = today.minusDays(6).withDayOfMonth(1)
    }
}
