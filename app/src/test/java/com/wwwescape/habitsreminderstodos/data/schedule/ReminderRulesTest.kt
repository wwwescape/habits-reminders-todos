package com.wwwescape.habitsreminderstodos.data.schedule

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.reminders.RingingRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ReminderRulesTest {

    private val night = QuietHours(enabled = true, start = 22 * 60, end = 7 * 60)

    @Test fun quietHoursAcrossMidnight() {
        assertTrue(night.contains(23 * 60))
        assertTrue(night.contains(6 * 60 + 59))
        assertFalse(night.contains(7 * 60))
        assertFalse(night.contains(12 * 60))
    }

    @Test fun quietHoursWithinADay() {
        val lunch = QuietHours(enabled = true, start = 13 * 60, end = 14 * 60)
        assertTrue(lunch.contains(13 * 60 + 30))
        assertFalse(lunch.contains(14 * 60))
    }

    @Test fun disabledQuietHoursContainNothing() {
        assertFalse(night.copy(enabled = false).contains(23 * 60))
    }

    @Test fun lateEveningRingMovesToNextMorning() {
        val at = LocalDateTime.parse("2026-12-06T23:30")
        assertEquals(LocalDateTime.parse("2026-12-07T07:00"), night.adjust(at, NagLevel.GENTLE))
    }

    @Test fun earlyMorningRingMovesToSameMorning() {
        val at = LocalDateTime.parse("2026-12-07T02:00")
        assertEquals(LocalDateTime.parse("2026-12-07T07:00"), night.adjust(at, NagLevel.PERSISTENT))
    }

    @Test fun alarmsBreakThroughUnlessTurnedOff() {
        val at = LocalDateTime.parse("2026-12-06T23:30")
        assertEquals(at, night.adjust(at, NagLevel.ALARM))
        assertEquals(LocalDateTime.parse("2026-12-07T07:00"), night.copy(alarmsBreakThrough = false).adjust(at, NagLevel.ALARM))
    }

    @Test fun reminderTimesEarliestFirst() {
        val task = Task(listId = 1, title = "t", dueDate = LocalDate.parse("2026-12-06"), dueMinute = 18 * 60, reminderOffsets = listOf(0, 60, 15))
        assertEquals(
            listOf("2026-12-06T17:00", "2026-12-06T17:45", "2026-12-06T18:00").map(LocalDateTime::parse),
            ReminderRules.reminderTimes(task, defaultMinute = 9 * 60),
        )
    }

    @Test fun anyTimeTaskUsesDefaultTime() {
        val task = Task(listId = 1, title = "t", dueDate = LocalDate.parse("2026-12-06"), reminderOffsets = listOf(0))
        assertEquals(listOf(LocalDateTime.parse("2026-12-06T09:00")), ReminderRules.reminderTimes(task, defaultMinute = 9 * 60))
    }

    @Test fun noDateNoReminders() {
        val task = Task(listId = 1, title = "t", reminderOffsets = listOf(0))
        assertEquals(emptyList<LocalDateTime>(), ReminderRules.reminderTimes(task, defaultMinute = 9 * 60))
    }

    @Test fun gentleNeverFollowsUp() {
        assertNull(ReminderRules.followUpMinutes(NagLevel.GENTLE, 5))
        assertEquals(5, ReminderRules.followUpMinutes(NagLevel.ALARM, 5))
        assertNull(ReminderRules.followUpMinutes(NagLevel.PERSISTENT, null))
    }

    @Test fun habitRemindersComeBeforeEachTime() {
        assertEquals(listOf(585, 600, 885, 900), ReminderRules.habitReminderMinutes(listOf(600, 900), listOf(0, 15)))
        assertEquals(emptyList<Int>(), ReminderRules.habitReminderMinutes(emptyList(), listOf(0)))
        assertEquals(emptyList<Int>(), ReminderRules.habitReminderMinutes(listOf(600), emptyList()))
    }

    @Test fun anEarlyHabitReminderStaysOnItsOwnDay() {
        assertEquals(listOf(0, 10), ReminderRules.habitReminderMinutes(listOf(10), listOf(0, 30)))
    }

    // Replies typed into a notification. 2026-12-19 is a Saturday.
    private val sixPm = LocalDateTime.of(2026, 12, 19, 18, 0)
    private fun reply(text: String) = ReminderRules.parseReply(text, sixPm, defaultMinute = 9 * 60)

    @Test fun replyWordsAnswerIt() {
        assertEquals(ReminderRules.Reply.Done, reply("Done"))
        assertEquals(ReminderRules.Reply.Done, reply("done."))
        assertEquals(ReminderRules.Reply.LetGo, reply("drop"))
        assertEquals(ReminderRules.Reply.LetGo, reply("let it go"))
        assertEquals(ReminderRules.Reply.NotUnderstood, reply(""))
        assertEquals(ReminderRules.Reply.NotUnderstood, reply("call bob"))
    }

    @Test fun replyNumbersAreMinutesOrHoursFromNow() {
        assertEquals(ReminderRules.Reply.At(sixPm.plusMinutes(30)), reply("30"))
        assertEquals(ReminderRules.Reply.At(sixPm.plusMinutes(15)), reply("in 15 min"))
        assertEquals(ReminderRules.Reply.At(sixPm.plusHours(2)), reply("2 hours"))
    }

    @Test fun replyTimesAndDays() {
        // 5pm has passed: tomorrow at 5pm.
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 20, 17, 0)), reply("5pm"))
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 19, 21, 30)), reply("9:30pm"))
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 20, 9, 0)), reply("tomorrow 9"))
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 20, 9, 0)), reply("tomorrow"))
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 25, 9, 0)), reply("friday"))
        assertEquals(ReminderRules.Reply.At(LocalDateTime.of(2026, 12, 20, 9, 0)), reply("remind me tomorrow"))
    }

    @Test fun nagsStopAfterTheCapButRelentlessKeepsGoing() {
        assertFalse(RingingRules.isCapped(NagLevel.PERSISTENT, 3, maxRings = 3))
        assertTrue(RingingRules.isCapped(NagLevel.PERSISTENT, 4, maxRings = 3))
        assertTrue(RingingRules.isCapped(NagLevel.ALARM, 4, maxRings = 3))
        assertFalse(RingingRules.isCapped(NagLevel.RELENTLESS, 40, maxRings = 3))
        assertFalse(RingingRules.isCapped(NagLevel.PERSISTENT, 40, maxRings = 0))
        // The last capped alarm still comes back once, to go quiet, even with follow-ups off.
        assertEquals(10, RingingRules.followUpMinutes(NagLevel.ALARM, null, attempt = 3, escalate = true, maxRings = 3))
        assertNull(RingingRules.followUpMinutes(NagLevel.ALARM, null, attempt = 2, escalate = true, maxRings = 3))
    }
}
