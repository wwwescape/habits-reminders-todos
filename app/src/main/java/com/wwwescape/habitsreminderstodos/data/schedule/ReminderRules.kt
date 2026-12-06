package com.wwwescape.habitsreminderstodos.data.schedule

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.parse.QuickAddParser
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

    /** The minutes of the day a habit meant for [times] reminds at, [offsets] before each. One
     * that would fall on the day before rings at midnight instead, so it stays on its own day. */
    fun habitReminderMinutes(times: List<Int>, offsets: List<Int>): List<Int> =
        times.flatMap { time -> offsets.map { (time - it).coerceAtLeast(0) } }.distinct().sorted()

    /** How long after ringing a reminder at [nag] rings again, or null if it doesn't. */
    fun followUpMinutes(nag: NagLevel, followUp: Int?): Int? = when (nag) {
        NagLevel.GENTLE -> null
        NagLevel.PERSISTENT, NagLevel.ALARM -> followUp
        // Relentless always comes back, even with follow-ups off.
        NagLevel.RELENTLESS -> followUp ?: 5
    }

    /** What a reply typed into a reminder's notification means. */
    sealed interface Reply {
        data object Done : Reply
        data object LetGo : Reply
        data class At(val time: LocalDateTime) : Reply
        data object NotUnderstood : Reply
    }

    private val doneWords = setOf("done", "did it", "finished", "ok done", "yes", "y", "✓", "✔")
    private val letGoWords = setOf("drop", "let go", "let it go", "skip", "cancel", "no")
    private val minutesRegex = Regex("""^(?:in\s+)?(\d{1,3})\s*(m|min|mins|minute|minutes)?$""")
    private val hoursRegex = Regex("""^(?:in\s+)?(\d{1,2})\s*(hr|hrs|hour|hours)$""")

    /**
     * Reads a reply like "done", "drop", "15", "in 2 hours", "5pm", "tomorrow 9" or "fri" into
     * an answer, the way quick add reads dates. A time already past today means tomorrow; a day
     * without a time rings at [defaultMinute]. Pure, so it's unit-tested.
     */
    fun parseReply(text: String, now: LocalDateTime, defaultMinute: Int): Reply {
        val words = text.trim().lowercase().trimEnd('.', '!').replace(Regex("\\s+"), " ")
        if (words.isEmpty()) return Reply.NotUnderstood
        if (words in doneWords) return Reply.Done
        if (words in letGoWords) return Reply.LetGo
        minutesRegex.matchEntire(words)?.let { m ->
            val n = m.groupValues[1].toLong()
            if (n > 0) return Reply.At(now.plusMinutes(n).withSecond(0).withNano(0))
        }
        hoursRegex.matchEntire(words)?.let { m ->
            val n = m.groupValues[1].toLong()
            if (n > 0) return Reply.At(now.plusHours(n).withSecond(0).withNano(0))
        }
        // A bare number was minutes, above; "18h" and "at 5" are times of day, as in quick add.
        // "tomorrow 9": a bare hour after a day is a time ("at 9"), which quick add wouldn't guess.
        val withTime = words.replace(dayThenHourRegex, "$1 at $2")
        val parsed = QuickAddParser.parse(withTime, now.toLocalDate())
        val date = parsed.dueDate ?: return Reply.NotUnderstood
        // Anything left over that isn't a date ("call bob") means it wasn't a time.
        if (parsed.title != withTime && parsed.title.isNotBlank() && parsed.title.split(' ').any { it !in fillerWords }) {
            return Reply.NotUnderstood
        }
        var at = date.atStartOfDay().plusMinutes((parsed.dueMinute ?: defaultMinute).toLong())
        if (at <= now) {
            at = when {
                // "5pm" said at 6pm: tomorrow at 5pm.
                parsed.dueMinute != null && date == now.toLocalDate() -> at.plusDays(1)
                // "today" with no time, after the default time: in an hour.
                else -> now.plusHours(1).withSecond(0).withNano(0)
            }
        }
        return Reply.At(at)
    }

    private val dayThenHourRegex =
        Regex("""^(.*\b(?:today|tomorrow|tmr|tmrw|tonight|monday|tuesday|wednesday|thursday|friday|saturday|sunday))\s+(\d{1,2})$""")

    private val fillerWords = setOf("at", "on", "by", "remind", "me", "again", "later", "please", "in", "the")

    fun LocalDateTime.toMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atZone(zone).toInstant().toEpochMilli()
}
