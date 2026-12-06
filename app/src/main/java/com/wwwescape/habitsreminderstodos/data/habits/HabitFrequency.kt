package com.wwwescape.habitsreminderstodos.data.habits

import java.time.DayOfWeek

enum class FrequencyKind {
    /** Every day. */
    DAILY,

    /** On [HabitFrequency.weekdays]. */
    WEEKDAYS,

    /** [HabitFrequency.n] times a week, on any days. */
    TIMES_PER_WEEK,

    /** [HabitFrequency.n] times a month, on any days. */
    TIMES_PER_MONTH,

    /** Every [HabitFrequency.n] days from the start date. */
    EVERY_N_DAYS,
}

/** How often a habit is meant to happen. Pure, stored as one text column. */
data class HabitFrequency(
    val kind: FrequencyKind = FrequencyKind.DAILY,
    val n: Int = 1,
    /** WEEKDAYS: bit (day.value - 1) per day, Monday = bit 0. */
    val weekdays: Int = ALL_DAYS,
) {
    /** Counted per week or month rather than per day. */
    val isQuota: Boolean get() = kind == FrequencyKind.TIMES_PER_WEEK || kind == FrequencyKind.TIMES_PER_MONTH

    val isEveryDay: Boolean get() = kind == FrequencyKind.DAILY || (kind == FrequencyKind.WEEKDAYS && weekdays == ALL_DAYS)

    fun hasWeekday(day: DayOfWeek): Boolean = weekdays and (1 shl (day.value - 1)) != 0

    /** Adds or removes [day]. Coming from every day or a flexible goal, starts with just that day;
     * all seven is every day, and the last day left stays. */
    fun toggleDay(day: DayOfWeek): HabitFrequency {
        val bit = 1 shl (day.value - 1)
        if (kind != FrequencyKind.WEEKDAYS || isEveryDay) return HabitFrequency(FrequencyKind.WEEKDAYS, weekdays = bit)
        return when (val days = weekdays xor bit) {
            0 -> this
            ALL_DAYS -> HabitFrequency()
            else -> copy(weekdays = days)
        }
    }

    fun encode(): String = listOf(kind.name, n, weekdays).joinToString(";")

    companion object {
        const val ALL_DAYS = 0b1111111

        fun decode(value: String?): HabitFrequency {
            val parts = value?.split(';') ?: return HabitFrequency()
            val kind = parts.getOrNull(0)?.let { name -> FrequencyKind.entries.find { it.name == name } } ?: return HabitFrequency()
            return HabitFrequency(kind, parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1, parts.getOrNull(2)?.toIntOrNull() ?: ALL_DAYS)
        }
    }
}
