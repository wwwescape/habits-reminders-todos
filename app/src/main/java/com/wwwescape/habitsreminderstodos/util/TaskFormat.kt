package com.wwwescape.habitsreminderstodos.util

import android.content.Context
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import com.wwwescape.habitsreminderstodos.data.schedule.RepeatKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** "Today", "Tomorrow", "Yesterday", or "Fri, 12 Dec" (with the year when it isn't this one). */
fun dayText(context: Context, date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> context.getString(R.string.today)
    today.plusDays(1) -> context.getString(R.string.tomorrow)
    today.minusDays(1) -> context.getString(R.string.yesterday)
    else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE, d MMM" else "EEE, d MMM yyyy", Locale.getDefault()))
}

/** "Today, 18:00", "Fri, 12 Dec", or null with no due date. */
fun dueText(context: Context, task: Task, today: LocalDate = LocalDate.now()): String? {
    val date = task.dueDate ?: return null
    val day = dayText(context, date, today)
    return task.dueMinute?.let { "$day, ${formatMinute(context, it)}" } ?: day
}

/** "Tomorrow, 9:00 AM". */
fun dateTimeText(context: Context, at: LocalDateTime): String =
    "${dayText(context, at.toLocalDate())}, ${formatMinute(context, at.hour * 60 + at.minute)}"

/** "At the due time", "15 minutes before", "1 hour before", "2 days before". */
fun offsetText(context: Context, minutesBefore: Int): String {
    val res = context.resources
    return when {
        minutesBefore == 0 -> context.getString(R.string.reminder_at_due)
        minutesBefore % 1440 == 0 -> res.getQuantityString(R.plurals.reminder_days_before, minutesBefore / 1440, minutesBefore / 1440)
        minutesBefore % 60 == 0 -> res.getQuantityString(R.plurals.reminder_hours_before, minutesBefore / 60, minutesBefore / 60)
        else -> res.getQuantityString(R.plurals.reminder_minutes_before, minutesBefore, minutesBefore)
    }
}

/** "Every day", "Every 2 weeks on Mon, Wed", "Monthly on the last day", "3 days after done". */
fun recurrenceText(context: Context, recurrence: Recurrence): String {
    val res = context.resources
    val n = recurrence.interval.coerceAtLeast(1)
    val locale = Locale.getDefault()
    return when (recurrence.kind) {
        RepeatKind.NONE -> context.getString(R.string.repeat_none)
        RepeatKind.DAILY -> res.getQuantityString(R.plurals.repeat_every_days, n, n)
        RepeatKind.WEEKLY -> {
            val days = DayOfWeek.entries.filter { recurrence.hasWeekday(it) }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
            val every = res.getQuantityString(R.plurals.repeat_every_weeks, n, n)
            if (days.isEmpty()) every else context.getString(R.string.repeat_on_days, every, days)
        }
        RepeatKind.MONTHLY_DAY -> {
            val every = res.getQuantityString(R.plurals.repeat_every_months, n, n)
            val day = if (recurrence.monthDay < 1) context.getString(R.string.repeat_last_day) else context.getString(R.string.repeat_day_n, recurrence.monthDay)
            context.getString(R.string.repeat_on_days, every, day)
        }
        RepeatKind.MONTHLY_WEEKDAY -> {
            val every = res.getQuantityString(R.plurals.repeat_every_months, n, n)
            val weekday = DayOfWeek.of(recurrence.weekday.coerceIn(1, 7)).getDisplayName(TextStyle.FULL, locale)
            val ordinal = context.resources.getStringArray(R.array.ordinals).let { names ->
                if (recurrence.nth < 1) names.last() else names[(recurrence.nth - 1).coerceIn(0, 3)]
            }
            context.getString(R.string.repeat_on_days, every, context.getString(R.string.repeat_nth_weekday, ordinal, weekday))
        }
        RepeatKind.YEARLY -> res.getQuantityString(R.plurals.repeat_every_years, n, n)
        RepeatKind.AFTER_COMPLETION -> res.getQuantityString(R.plurals.repeat_after_done, n, n)
    }
}

fun nagLabelRes(nag: NagLevel): Int = when (nag) {
    NagLevel.GENTLE -> R.string.nag_gentle
    NagLevel.PERSISTENT -> R.string.nag_persistent
    NagLevel.ALARM -> R.string.nag_alarm
    NagLevel.RELENTLESS -> R.string.nag_relentless
}

fun nagDescriptionRes(nag: NagLevel): Int = when (nag) {
    NagLevel.GENTLE -> R.string.nag_gentle_description
    NagLevel.PERSISTENT -> R.string.nag_persistent_description
    NagLevel.ALARM -> R.string.nag_alarm_description
    NagLevel.RELENTLESS -> R.string.nag_relentless_description
}

fun challengeLabelRes(challenge: Challenge): Int = when (challenge) {
    Challenge.NONE -> R.string.challenge_none
    Challenge.CHECKLIST -> R.string.challenge_checklist
    Challenge.HOLD -> R.string.challenge_hold
    Challenge.TYPE -> R.string.challenge_type
    Challenge.MATH -> R.string.challenge_math
    Challenge.NFC -> R.string.challenge_nfc
    Challenge.QR -> R.string.challenge_qr
    Challenge.PHOTO -> R.string.challenge_photo
}
