package com.wwwescape.habitsreminderstodos.data.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecurrenceTest {

    private fun date(text: String) = LocalDate.parse(text)

    @Test fun noneNeverRepeats() {
        assertNull(Recurrence.NONE.next(date("2026-12-01"), date("2026-12-01")))
    }

    @Test fun dailyWithInterval() {
        val r = Recurrence(RepeatKind.DAILY, interval = 2)
        assertEquals(date("2026-12-03"), r.next(date("2026-12-01"), date("2026-12-01")))
    }

    @Test fun doneLateNeverLandsInThePast() {
        val r = Recurrence(RepeatKind.DAILY)
        assertEquals(date("2026-12-05"), r.next(date("2026-12-01"), date("2026-12-05")))
    }

    @Test fun afterCompletionCountsFromDoneDate() {
        val r = Recurrence(RepeatKind.AFTER_COMPLETION, interval = 3)
        assertEquals(date("2026-12-08"), r.next(date("2026-12-01"), date("2026-12-05")))
    }

    @Test fun weeklyOnChosenDays() {
        val r = Recurrence(RepeatKind.WEEKLY, weekdays = Recurrence.weekdayMask(listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)))
        assertEquals(date("2026-12-10"), r.next(date("2026-12-07"), date("2026-12-07")))
        assertEquals(date("2026-12-14"), r.next(date("2026-12-10"), date("2026-12-10")))
    }

    @Test fun everyOtherWeek() {
        val r = Recurrence(RepeatKind.WEEKLY, interval = 2, weekdays = Recurrence.weekdayMask(listOf(DayOfWeek.MONDAY)))
        assertEquals(date("2026-12-21"), r.next(date("2026-12-07"), date("2026-12-07")))
    }

    @Test fun firstOnOrAfterMovesToAChosenDay() {
        val r = Recurrence(RepeatKind.WEEKLY, weekdays = Recurrence.weekdayMask(listOf(DayOfWeek.THURSDAY)))
        assertEquals(date("2026-12-10"), r.firstOnOrAfter(date("2026-12-06")))
        assertEquals(date("2026-12-10"), r.firstOnOrAfter(date("2026-12-10")))
    }

    @Test fun monthlyDayClampsToShortMonths() {
        val r = Recurrence(RepeatKind.MONTHLY_DAY, monthDay = 31)
        assertEquals(date("2027-02-28"), r.next(date("2027-01-31"), date("2027-01-31")))
        assertEquals(date("2027-03-31"), r.next(date("2027-02-28"), date("2027-02-28")))
    }

    @Test fun monthlyLastDay() {
        val r = Recurrence(RepeatKind.MONTHLY_DAY, monthDay = -1)
        assertEquals(date("2027-03-31"), r.next(date("2027-02-28"), date("2027-02-28")))
    }

    @Test fun monthlyLastFriday() {
        val r = Recurrence(RepeatKind.MONTHLY_WEEKDAY, nth = -1, weekday = DayOfWeek.FRIDAY.value)
        assertEquals(date("2027-02-26"), r.next(date("2027-01-29"), date("2027-01-29")))
        assertEquals(date("2027-03-26"), r.next(date("2027-02-26"), date("2027-02-26")))
    }

    @Test fun yearlyFromLeapDay() {
        val r = Recurrence(RepeatKind.YEARLY)
        assertEquals(date("2029-02-28"), r.next(date("2028-02-29"), date("2028-02-29")))
    }

    @Test fun betweenListsLaterInstances() {
        val r = Recurrence(RepeatKind.DAILY)
        assertEquals(
            listOf(date("2026-12-02"), date("2026-12-03"), date("2026-12-04"), date("2026-12-05")),
            r.between(date("2026-12-01"), date("2026-12-05")),
        )
        assertEquals(emptyList<LocalDate>(), Recurrence(RepeatKind.AFTER_COMPLETION).between(date("2026-12-01"), date("2026-12-31")))
    }

    @Test fun encodeRoundTrips() {
        val r = Recurrence(RepeatKind.MONTHLY_WEEKDAY, interval = 3, weekdays = 5, monthDay = -1, nth = 2, weekday = 4)
        assertEquals(r, Recurrence.decode(r.encode()))
    }

    @Test fun decodeToleratesJunk() {
        assertEquals(Recurrence.NONE, Recurrence.decode(null))
        assertEquals(Recurrence.NONE, Recurrence.decode("NOT_A_KIND;1"))
        assertEquals(Recurrence(RepeatKind.DAILY), Recurrence.decode("DAILY"))
    }
}
