package com.wwwescape.habitsreminderstodos.data.habits

import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitRulesTest {

    /** A Monday. */
    private val today = LocalDate.parse("2026-12-07")
    private fun d(offset: Long) = today.plusDays(offset)

    private fun habit(
        type: HabitType = HabitType.YES_NO,
        frequency: HabitFrequency = HabitFrequency(),
        target: Double = 1.0,
        skips: Int = 0,
        start: LocalDate = d(-13),
    ) = Habit(id = 1, name = "H", color = 0, type = type, frequency = frequency, target = target, skipsPerMonth = skips, startDate = start)

    private fun done(date: LocalDate, value: Double = 1.0, status: EntryStatus = EntryStatus.DONE) = HabitEntry(1, date, value, status)

    @Test fun dailyStreakCountsBackFromYesterdayWhileTodayIsPending() {
        val h = HabitHistory(habit(), listOf(done(d(-1)), done(d(-2)), done(d(-3))))
        assertEquals(DayState.PENDING, h.dayState(today, today))
        assertEquals(3, h.streak(today).current)
    }

    @Test fun aMissedDayBreaksTheStreakButKeepsTheBest() {
        val h = HabitHistory(habit(), listOf(done(d(-1)), done(d(-3)), done(d(-4)), done(d(-5))))
        val streak = h.streak(today)
        assertEquals(1, streak.current)
        assertEquals(3, streak.best)
        assertEquals(DayState.MISSED, h.dayState(d(-2), today))
    }

    @Test fun pausedDaysNeitherCountNorBreak() {
        val pause = HabitPause(habitId = 1, fromDate = d(-3), toDate = d(-2))
        val h = HabitHistory(habit(), listOf(done(d(-1)), done(d(-4))), listOf(pause))
        assertEquals(DayState.PAUSED, h.dayState(d(-2), today))
        assertEquals(2, h.streak(today).current)
        assertFalse(h.needsReminder(d(-2)))
    }

    @Test fun aHabitStartingLaterAsksNothingUntilItsStartDate() {
        val h = HabitHistory(habit(start = d(2)), emptyList())
        assertFalse(h.needsReminder(today))
        assertFalse(h.isScheduled(d(1)))
        assertEquals(DayState.NOT_DUE, h.dayState(today, today))
        assertEquals(0, h.streak(today).current)
        assertTrue(h.needsReminder(d(2)))
        assertEquals(DayState.PENDING, h.dayState(d(2), d(2)))
    }

    @Test fun pickingDaysStartsFromOneAndAllSevenIsEveryDay() {
        val monday = HabitFrequency().toggleDay(DayOfWeek.MONDAY)
        assertEquals(HabitFrequency(FrequencyKind.WEEKDAYS, weekdays = 1), monday)
        assertEquals(monday, monday.toggleDay(DayOfWeek.MONDAY))
        assertEquals(5, monday.toggleDay(DayOfWeek.WEDNESDAY).weekdays)
        assertEquals(monday, HabitFrequency(FrequencyKind.TIMES_PER_WEEK, n = 3).toggleDay(DayOfWeek.MONDAY))
        assertEquals(HabitFrequency(), DayOfWeek.entries.drop(1).fold(monday) { f, day -> f.toggleDay(day) })
    }

    /** Reminders load only recent entries; that must never change the answer. */
    @Test fun recentEntriesAreEnoughToKnowIfADayNeedsReminding() {
        val start = d(-100)
        val entries = (-100L..0L).filter { it % 3 != 0L }
            .map { done(d(it), status = if (it % 5 == 0L) EntryStatus.SKIPPED else EntryStatus.DONE) }
        val frequencies = listOf(
            HabitFrequency(),
            HabitFrequency(FrequencyKind.TIMES_PER_WEEK, n = 4),
            HabitFrequency(FrequencyKind.TIMES_PER_MONTH, n = 12),
        )
        for (frequency in frequencies) for (back in 0L..40L) {
            val day = d(-back)
            val known = entries.filter { it.date <= day }
            val h = habit(frequency = frequency, skips = 2, start = start)
            val full = HabitHistory(h, known)
            val recent = HabitHistory(h, known.filter { it.date >= HabitHistory.reminderEntriesFrom(day) })
            assertEquals(full.needsReminder(day), recent.needsReminder(day))
            assertEquals(full.needsReminder(day.plusDays(1)), recent.needsReminder(day.plusDays(1)))
        }
    }

    @Test fun skipsWithinAllowanceKeepTheStreak() {
        val h = HabitHistory(habit(skips = 1), listOf(done(d(-1)), done(d(-2), 0.0, EntryStatus.SKIPPED), done(d(-3))))
        assertEquals(DayState.SKIPPED, h.dayState(d(-2), today))
        assertEquals(2, h.streak(today).current)
    }

    @Test fun skipsBeyondAllowanceCountAsMissed() {
        val h = HabitHistory(habit(skips = 1), listOf(done(d(-2), 0.0, EntryStatus.SKIPPED), done(d(-1), 0.0, EntryStatus.SKIPPED)))
        assertEquals(DayState.SKIPPED, h.dayState(d(-2), today))
        assertEquals(DayState.MISSED, h.dayState(d(-1), today))
    }

    @Test fun weekdaysHabitIgnoresOtherDays() {
        val mask = 1 shl (DayOfWeek.MONDAY.value - 1)
        val h = HabitHistory(habit(frequency = HabitFrequency(FrequencyKind.WEEKDAYS, weekdays = mask)), emptyList())
        assertEquals(DayState.NOT_DUE, h.dayState(d(-1), today))
        assertTrue(h.needsReminder(today))
        assertFalse(h.needsReminder(d(1)))
    }

    @Test fun weeklyQuotaStopsRemindingOnceMet() {
        val f = HabitFrequency(FrequencyKind.TIMES_PER_WEEK, n = 2)
        // Week starts Monday (today): two done this week.
        val h = HabitHistory(habit(frequency = f), listOf(done(today), done(d(1))))
        assertFalse(h.needsReminder(d(2)))
        val partial = HabitHistory(habit(frequency = f), listOf(done(today)))
        assertTrue(partial.needsReminder(d(2)))
        assertEquals(DayState.OPTIONAL, partial.dayState(d(-1), today))
    }

    @Test fun weeklyQuotaStreakIsInWeeks() {
        val f = HabitFrequency(FrequencyKind.TIMES_PER_WEEK, n = 1)
        val h = HabitHistory(habit(frequency = f), listOf(done(d(-13)), done(d(-5))))
        val streak = h.streak(today)
        assertEquals(StreakUnit.WEEKS, streak.unit)
        assertEquals(2, streak.current)
    }

    @Test fun measurableNeedsTheTarget() {
        val h = HabitHistory(habit(type = HabitType.MEASURABLE, target = 8.0), listOf(done(today, 3.0, EntryStatus.PARTIAL), done(d(-1), 8.0, EntryStatus.PARTIAL)))
        assertEquals(DayState.PARTIAL, h.dayState(today, today))
        assertEquals(DayState.DONE, h.dayState(d(-1), today))
        assertTrue(h.needsReminder(today))
        assertEquals(11.0, h.total(), 0.0)
    }

    @Test fun avoidHabitIsCleanUntilASlip() {
        val h = HabitHistory(habit(type = HabitType.AVOID, start = d(-10)), listOf(done(d(-4), 0.0, EntryStatus.SLIP)))
        assertEquals(DayState.CLEAN, h.dayState(d(-5), today))
        assertEquals(DayState.SLIP, h.dayState(d(-4), today))
        assertEquals(4, h.daysClean(today))
    }

    @Test fun everyNDaysFromTheStart() {
        val h = HabitHistory(habit(frequency = HabitFrequency(FrequencyKind.EVERY_N_DAYS, n = 3), start = d(-6)), emptyList())
        assertTrue(h.isScheduled(today))
        assertFalse(h.isScheduled(d(-1)))
        assertTrue(h.isScheduled(d(-3)))
    }

    @Test fun successRateCountsOnlyDecidedDays() {
        val h = HabitHistory(habit(start = d(-3)), listOf(done(d(-3)), done(d(-1))))
        // -3 done, -2 missed, -1 done, today pending.
        assertEquals(2.0 / 3.0, h.successRate(today, d(-3))!!, 1e-9)
    }

    @Test fun frequencyRoundTrips() {
        val f = HabitFrequency(FrequencyKind.TIMES_PER_MONTH, n = 12, weekdays = 0b0101010)
        assertEquals(f, HabitFrequency.decode(f.encode()))
    }
}
