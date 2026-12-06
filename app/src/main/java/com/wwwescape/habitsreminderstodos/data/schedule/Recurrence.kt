package com.wwwescape.habitsreminderstodos.data.schedule

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class RepeatKind {
    NONE,

    /** Every [Recurrence.interval] days. */
    DAILY,

    /** On [Recurrence.weekdays], every [Recurrence.interval] weeks. */
    WEEKLY,

    /** On day [Recurrence.monthDay] (or the last day, -1) every [Recurrence.interval] months. */
    MONTHLY_DAY,

    /** On the [Recurrence.nth] [Recurrence.weekday] (or the last, -1) every [Recurrence.interval] months. */
    MONTHLY_WEEKDAY,

    /** On the same date every [Recurrence.interval] years. */
    YEARLY,

    /** [Recurrence.interval] days after the task was last done. */
    AFTER_COMPLETION,
}

/**
 * How a task repeats. Pure rules, no Android, so they're unit-tested. A repeating task keeps one
 * row whose due date moves on to [next] each time an instance is done or skipped.
 */
data class Recurrence(
    val kind: RepeatKind = RepeatKind.NONE,
    val interval: Int = 1,
    /** WEEKLY: bit (day.value - 1) for each day, Monday = bit 0. */
    val weekdays: Int = 0,
    /** MONTHLY_DAY: 1–31, or -1 for the last day of the month. */
    val monthDay: Int = 1,
    /** MONTHLY_WEEKDAY: 1–4, or -1 for the last. */
    val nth: Int = 1,
    /** MONTHLY_WEEKDAY: [DayOfWeek.getValue], 1 = Monday. */
    val weekday: Int = 1,
) {
    val repeats: Boolean get() = kind != RepeatKind.NONE
    private val step: Int get() = interval.coerceAtLeast(1)

    fun hasWeekday(day: DayOfWeek): Boolean = weekdays and (1 shl (day.value - 1)) != 0

    /** The first date on or after [date] that the rule lands on: where a new repeating task's
     * first instance goes, if the chosen due date isn't one of its days. */
    fun firstOnOrAfter(date: LocalDate): LocalDate = when (kind) {
        RepeatKind.WEEKLY -> if (weekdays == 0) date else (0L until 7L).map { date.plusDays(it) }.first { hasWeekday(it.dayOfWeek) }
        RepeatKind.MONTHLY_DAY -> {
            val inMonth = dayInMonth(date.withDayOfMonth(1))
            if (inMonth >= date) inMonth else dayInMonth(date.withDayOfMonth(1).plusMonths(1))
        }
        RepeatKind.MONTHLY_WEEKDAY -> {
            val inMonth = weekdayInMonth(date.withDayOfMonth(1))
            if (inMonth >= date) inMonth else weekdayInMonth(date.withDayOfMonth(1).plusMonths(1))
        }
        else -> date
    }

    /**
     * The next instance after one due [due], done (or skipped) on [completedOn]. A fixed schedule
     * never lands in the past: a task done late moves on to its first date from [completedOn] on.
     * Null if it doesn't repeat.
     */
    fun next(due: LocalDate, completedOn: LocalDate): LocalDate? {
        if (kind == RepeatKind.NONE) return null
        if (kind == RepeatKind.AFTER_COMPLETION) return completedOn.plusDays(step.toLong())
        var candidate = after(due)
        var guard = 0
        while (candidate < completedOn && guard++ < 10_000) candidate = after(candidate)
        return candidate
    }

    /** The instances strictly after [from] up to [until], for showing what's ahead. */
    fun between(from: LocalDate, until: LocalDate): List<LocalDate> {
        if (kind == RepeatKind.NONE || kind == RepeatKind.AFTER_COMPLETION) return emptyList()
        val dates = mutableListOf<LocalDate>()
        var d = after(from)
        while (d <= until && dates.size < 400) {
            dates += d
            d = after(d)
        }
        return dates
    }

    /** The rule's next date strictly after [date]. */
    private fun after(date: LocalDate): LocalDate = when (kind) {
        RepeatKind.NONE, RepeatKind.AFTER_COMPLETION -> date.plusDays(step.toLong())
        RepeatKind.DAILY -> date.plusDays(step.toLong())
        RepeatKind.WEEKLY -> nextWeekly(date)
        RepeatKind.MONTHLY_DAY -> dayInMonth(date.withDayOfMonth(1).plusMonths(step.toLong()))
        RepeatKind.MONTHLY_WEEKDAY -> weekdayInMonth(date.withDayOfMonth(1).plusMonths(step.toLong()))
        RepeatKind.YEARLY -> date.plusYears(step.toLong())
    }

    /** The next chosen weekday after [date], in a week that's a multiple of [interval] weeks
     * from [date]'s week. With no days chosen, the same weekday [interval] weeks on. */
    private fun nextWeekly(date: LocalDate): LocalDate {
        if (weekdays == 0) return date.plusWeeks(step.toLong())
        val anchorWeek = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var d = date.plusDays(1)
        repeat(7 * step + 7) {
            val week = ChronoUnit.WEEKS.between(anchorWeek, d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
            if (week % step == 0L && hasWeekday(d.dayOfWeek)) return d
            d = d.plusDays(1)
        }
        return date.plusWeeks(step.toLong())
    }

    private fun dayInMonth(firstOfMonth: LocalDate): LocalDate =
        if (monthDay < 1) firstOfMonth.with(TemporalAdjusters.lastDayOfMonth())
        else firstOfMonth.withDayOfMonth(monthDay.coerceAtMost(firstOfMonth.lengthOfMonth()))

    private fun weekdayInMonth(firstOfMonth: LocalDate): LocalDate {
        val day = DayOfWeek.of(weekday.coerceIn(1, 7))
        return if (nth < 1) firstOfMonth.with(TemporalAdjusters.lastInMonth(day))
        else firstOfMonth.with(TemporalAdjusters.dayOfWeekInMonth(nth.coerceIn(1, 4), day))
    }

    /** Stored as one text column: "KIND;interval;weekdays;monthDay;nth;weekday". */
    fun encode(): String = listOf(kind.name, interval, weekdays, monthDay, nth, weekday).joinToString(";")

    companion object {
        val NONE = Recurrence()

        fun decode(value: String?): Recurrence {
            val parts = value?.split(';') ?: return NONE
            val kind = parts.getOrNull(0)?.let { name -> RepeatKind.entries.find { it.name == name } } ?: return NONE
            fun int(i: Int, default: Int) = parts.getOrNull(i)?.toIntOrNull() ?: default
            return Recurrence(kind, int(1, 1), int(2, 0), int(3, 1), int(4, 1), int(5, 1))
        }

        fun weekdayMask(days: Collection<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }
    }
}
