package com.wwwescape.habitsreminderstodos.data.schedule

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Task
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
}
