package com.wwwescape.habitsreminderstodos.data.parse

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import com.wwwescape.habitsreminderstodos.data.schedule.RepeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class QuickAddParserTest {

    /** A Monday. */
    private val today = LocalDate.parse("2026-12-07")
    private fun parse(text: String) = QuickAddParser.parse(text, today)

    @Test fun plainTextIsJustATitle() {
        val p = parse("Buy milk")
        assertEquals("Buy milk", p.title)
        assertNull(p.dueDate)
        assertNull(p.dueMinute)
    }

    @Test fun tomorrowAtTime() {
        val p = parse("Call mum tomorrow 6pm")
        assertEquals("Call mum", p.title)
        assertEquals(today.plusDays(1), p.dueDate)
        assertEquals(18 * 60, p.dueMinute)
    }

    @Test fun twentyFourHourTimeMeansToday() {
        val p = parse("Standup 9:30")
        assertEquals(today, p.dueDate)
        assertEquals(9 * 60 + 30, p.dueMinute)
    }

    @Test fun atBareHourIsAfternoon() {
        assertEquals(17 * 60, parse("Pick up kids at 5").dueMinute)
        assertEquals(9 * 60, parse("Gym at 9").dueMinute)
    }

    @Test fun weekdayNames() {
        assertEquals(LocalDate.parse("2026-12-11"), parse("Pay rent on fri").dueDate)
        assertEquals(LocalDate.parse("2026-12-11"), parse("Pay rent friday").dueDate)
        assertEquals(LocalDate.parse("2026-12-14"), parse("Plan next mon").dueDate)
    }

    @Test fun shortDayNamesAloneStayInTheTitle() {
        assertEquals("Buy sun cream", parse("Buy sun cream").title)
    }

    @Test fun inSomeDays() {
        val p = parse("Renew passport in 3 weeks")
        assertEquals("Renew passport", p.title)
        assertEquals(today.plusWeeks(3), p.dueDate)
    }

    @Test fun explicitDates() {
        assertEquals(LocalDate.parse("2026-12-24"), parse("Wrap presents on 24 Dec").dueDate)
        assertEquals(LocalDate.parse("2026-12-24"), parse("Wrap presents dec 24th").dueDate)
        // Already passed this year: next year.
        assertEquals(LocalDate.parse("2027-03-01"), parse("Taxes 1/3").dueDate)
    }

    @Test fun everyDayAndEveryNDays() {
        assertEquals(Recurrence(RepeatKind.DAILY), parse("Vitamins every day").recurrence)
        assertEquals(Recurrence(RepeatKind.DAILY, interval = 3), parse("Water plants every 3 days").recurrence)
        assertEquals(today, parse("Vitamins every day").dueDate)
    }

    @Test fun everyWeekOnDays() {
        val p = parse("Gym every week on mon,wed,fri 7:00")
        assertEquals("Gym", p.title)
        val mask = Recurrence.weekdayMask(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(Recurrence(RepeatKind.WEEKLY, weekdays = mask), p.recurrence)
        assertEquals(7 * 60, p.dueMinute)
    }

    @Test fun everyNamedDay() {
        val p = parse("Bins every tuesday and friday")
        assertEquals("Bins", p.title)
        val mask = Recurrence.weekdayMask(listOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY))
        assertEquals(mask, p.recurrence.weekdays)
        assertEquals(LocalDate.parse("2026-12-08"), p.dueDate)
    }

    @Test fun everyWeekday() {
        val p = parse("Review inbox every weekday")
        assertEquals(RepeatKind.WEEKLY, p.recurrence.kind)
        assertEquals(0b0011111, p.recurrence.weekdays)
    }

    @Test fun everyMonthOnTheFirst() {
        val p = parse("Pay rent every month on the 1st")
        assertEquals("Pay rent", p.title)
        assertEquals(Recurrence(RepeatKind.MONTHLY_DAY, monthDay = 1), p.recurrence)
        assertEquals(LocalDate.parse("2027-01-01"), p.dueDate)
    }

    @Test fun everyMonthUsesTheDueDay() {
        assertEquals(7, parse("Backup every month").recurrence.monthDay)
    }

    @Test fun everyYear() {
        assertEquals(RepeatKind.YEARLY, parse("Anniversary every year on 20 Jan").recurrence.kind)
    }

    @Test fun markers() {
        val p = parse("Fix the sink #home_jobs !high @relentless")
        assertEquals("Fix the sink", p.title)
        assertEquals("home jobs", p.listName)
        assertEquals(Priority.HIGH, p.priority)
        assertEquals(NagLevel.RELENTLESS, p.nag)
        assertEquals(Priority.HIGH, parse("Urgent thing !!").priority)
        assertEquals(Priority.LOW, parse("Someday !low").priority)
        assertEquals(NagLevel.GENTLE, parse("Read @gentle").nag)
    }

    @Test fun times() {
        assertEquals(0, QuickAddParser.parseTime("12am"))
        assertEquals(12 * 60, QuickAddParser.parseTime("12pm"))
        assertEquals(18 * 60, QuickAddParser.parseTime("18h"))
        assertNull(QuickAddParser.parseTime("25:00"))
        assertNull(QuickAddParser.parseTime("9:75"))
    }

    @Test fun understoodWordsAreMarkedWhereTheyAre() {
        val text = "Call mum  tomorrow 6pm #family !high @alarm"
        val parts = QuickAddParser.parse(text, today).parts
        fun word(part: ParsedPart) = text.substring(part.start, part.end)
        assertEquals(listOf("tomorrow", "6pm", "#family", "!high", "@alarm"), parts.map(::word))
        assertEquals(
            listOf(PartKind.WHEN, PartKind.WHEN, PartKind.LIST, PartKind.PRIORITY, PartKind.NAG),
            parts.map { it.kind },
        )
    }
}
