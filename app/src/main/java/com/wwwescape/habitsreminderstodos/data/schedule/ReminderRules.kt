package com.wwwescape.habitsreminderstodos.data.schedule

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Task
import java.time.LocalDateTime
import java.time.ZoneId

/** Quiet hours, as minutes of the day. [start] after [end] means the window crosses midnight. */
data class QuietHours(
    val enabled: Boolean = false,
    val start: Int = 22 * 60,
    val end: Int = 7 * 60,
    /** Alarm-level reminders ring through quiet hours. */
    val alarmsBreakThrough: Boolean = true,
) {
    fun contains(minuteOfDay: Int): Boolean = when {
        !enabled || start == end -> false
        start < end -> minuteOfDay in start until end
        else -> minuteOfDay >= start || minuteOfDay < end
    }

    /** [at], or the end of quiet hours if [at] falls inside them and [nag] doesn't break through. */
    fun adjust(at: LocalDateTime, nag: NagLevel): LocalDateTime {
        if (nag == NagLevel.ALARM && alarmsBreakThrough) return at
        val minute = at.hour * 60 + at.minute
        if (!contains(minute)) return at
        val endToday = at.toLocalDate().atStartOfDay().plusMinutes(end.toLong())
        return if (endToday > at) endToday else endToday.plusDays(1)
    }
}

/** Pure scheduling rules for task reminders, covered by unit tests. */
object ReminderRules {

    /** When the task's current instance is due: its date at its time, or at [defaultMinute]
     * for a task due "any time" that day. Null without a due date. */
    fun dueDateTime(task: Task, defaultMinute: Int): LocalDateTime? =
        task.dueDate?.atStartOfDay()?.plusMinutes((task.dueMinute ?: defaultMinute).toLong())

    /** Every moment the task's current instance should remind, earliest first. */
    fun reminderTimes(task: Task, defaultMinute: Int): List<LocalDateTime> {
        val due = dueDateTime(task, defaultMinute) ?: return emptyList()
        return task.reminderOffsets.distinct().sortedDescending().map { due.minusMinutes(it.toLong()) }
    }

    /** How long after ringing a reminder at [nag] rings again, or null if it doesn't. */
    fun followUpMinutes(nag: NagLevel, followUp: Int?): Int? = when (nag) {
        NagLevel.GENTLE -> null
        NagLevel.PERSISTENT, NagLevel.ALARM -> followUp
        // Relentless always comes back, even with follow-ups off.
        NagLevel.RELENTLESS -> followUp ?: 5
    }

    fun LocalDateTime.toMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atZone(zone).toInstant().toEpochMilli()
}
