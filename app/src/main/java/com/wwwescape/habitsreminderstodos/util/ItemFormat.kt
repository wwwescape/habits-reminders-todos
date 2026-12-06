package com.wwwescape.habitsreminderstodos.util

import android.content.Context
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.habits.StreakUnit
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import java.time.LocalDate

/** What a ringing reminder is for, as a title. */
fun ringingTitle(context: Context, item: RingingItem): String = when (item.type) {
    SourceType.TASK -> item.task?.title.orEmpty()
    SourceType.HABIT -> item.habit?.label.orEmpty()
    SourceType.PLAN -> context.getString(R.string.plan_title)
    SourceType.REVIEW -> context.getString(R.string.review_title)
}

/** A line under the title: when it's due and where, or how the habit's going. */
fun ringingDetail(context: Context, item: RingingItem): String? = when (item.type) {
    SourceType.TASK -> item.task?.let { task -> listOfNotNull(dueText(context, task), item.list?.name).joinToString(" · ").ifEmpty { null } }
    SourceType.HABIT -> item.habit?.let { habit -> item.history?.let { habitProgressText(context, habit, it, item.date) } }
    SourceType.PLAN -> context.getString(R.string.plan_body)
    SourceType.REVIEW -> context.getString(R.string.review_body)
}

/** "3 of 8 glasses", "Day 12", "21 days clean", or "Starts tomorrow" before it has begun. */
fun habitProgressText(context: Context, habit: Habit, history: HabitHistory, date: LocalDate = LocalDate.now()): String {
    if (date < habit.startDate) {
        return if (habit.startDate == date.plusDays(1)) {
            context.getString(R.string.habit_starts_tomorrow)
        } else {
            context.getString(R.string.habit_starts, dayText(context, habit.startDate, date))
        }
    }
    val res = context.resources
    return when (habit.type) {
        HabitType.MEASURABLE -> context.getString(R.string.habit_progress, formatAmount(history.value(date)), formatAmount(habit.target), habit.unit).trim()
        HabitType.AVOID -> history.daysClean(date).toInt().let { res.getQuantityString(R.plurals.days_clean, it, it) }
        HabitType.YES_NO -> streakText(context, history, date)
    }
}

/** "12-day streak", "3-week streak", or "No streak yet". */
fun streakText(context: Context, history: HabitHistory, today: LocalDate = LocalDate.now()): String {
    val streak = history.streak(today)
    if (streak.current == 0) return context.getString(R.string.streak_none)
    val res = context.resources
    return when (streak.unit) {
        StreakUnit.DAYS -> res.getQuantityString(R.plurals.streak_days, streak.current, streak.current)
        StreakUnit.WEEKS -> res.getQuantityString(R.plurals.streak_weeks, streak.current, streak.current)
        StreakUnit.MONTHS -> res.getQuantityString(R.plurals.streak_months, streak.current, streak.current)
    }
}
