package com.wwwescape.habitsreminderstodos.data.insights

import com.wwwescape.habitsreminderstodos.data.db.CommitOutcome
import com.wwwescape.habitsreminderstodos.data.db.Commitment
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.habits.Streak
import com.wwwescape.habitsreminderstodos.data.habits.StreakUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class ProgressTest {

    private val today = LocalDate.parse("2026-12-19")

    private fun day(offset: Long, vararg outcomes: CommitOutcome?) =
        today.minusDays(offset) to outcomes.mapIndexed { i, o -> Commitment(date = today.minusDays(offset), taskId = i + 1L, outcome = o) }

    @Test fun finishedPlansInARowMakeTheStreak() {
        val history = mapOf(
            day(1, CommitOutcome.DONE, CommitOutcome.DONE),
            day(2, CommitOutcome.DONE, CommitOutcome.LET_GO),
            day(3, CommitOutcome.DONE, null),
            day(4, CommitOutcome.DONE),
        )
        assertEquals(2, Progress.commitmentStreak(history, today))
    }

    @Test fun anUnfinishedTodayDoesNotBreakItButAFinishedOneCounts() {
        assertEquals(1, Progress.commitmentStreak(mapOf(day(0, null), day(1, CommitOutcome.DONE)), today))
        assertEquals(2, Progress.commitmentStreak(mapOf(day(0, CommitOutcome.DONE), day(1, CommitOutcome.DONE)), today))
    }

    @Test fun daysWithoutAPlanAreSkippedAndAllLetGoIsNotFinished() {
        assertEquals(2, Progress.commitmentStreak(mapOf(day(1, CommitOutcome.DONE), day(3, CommitOutcome.DONE)), today))
        assertEquals(0, Progress.commitmentStreak(mapOf(day(1, CommitOutcome.LET_GO)), today))
        assertFalse(Progress.dayFinished(emptyList()))
    }

    @Test fun theRecapShowsAtTheTurnOfTheWeek() {
        // 2026-12-19 is a Saturday, 12-20 a Sunday, 12-21 a Monday.
        assertTrue(Progress.showsRecap(LocalDate.parse("2026-12-20"), DayOfWeek.MONDAY))
        assertTrue(Progress.showsRecap(LocalDate.parse("2026-12-21"), DayOfWeek.MONDAY))
        assertFalse(Progress.showsRecap(LocalDate.parse("2026-12-19"), DayOfWeek.MONDAY))
    }

    @Test fun theRecapCountsTheWeek() {
        fun at(daysAgo: Long, hour: Int) = today.minusDays(daysAgo).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val events = listOf(
            ItemEvent(sourceType = SourceType.TASK, sourceId = 1, at = at(0, 8), action = EventAction.DONE),
            ItemEvent(sourceType = SourceType.TASK, sourceId = 2, at = at(1, 9), action = EventAction.DONE),
            ItemEvent(sourceType = SourceType.TASK, sourceId = 3, at = at(2, 19), action = EventAction.DONE),
            ItemEvent(sourceType = SourceType.TASK, sourceId = 4, at = at(2, 10), action = EventAction.SNOOZED),
            ItemEvent(sourceType = SourceType.TASK, sourceId = 5, at = at(3, 10), action = EventAction.DROPPED),
            // Too old, and a habit.
            ItemEvent(sourceType = SourceType.TASK, sourceId = 6, at = at(9, 10), action = EventAction.DONE),
            ItemEvent(sourceType = SourceType.HABIT, sourceId = 1, at = at(0, 10), action = EventAction.DONE),
        )
        val tasks = listOf(
            Task(id = 7, listId = 1, title = "Taxes", rescheduleCount = 4),
            Task(id = 8, listId = 1, title = "Bins", rescheduleCount = 1),
        )
        val recap = Progress.weekRecap(events, tasks, today, ZoneOffset.UTC)
        assertEquals(3, recap.finished)
        assertEquals(1, recap.putOff)
        assertEquals(1, recap.letGo)
        assertEquals(DayPart.MORNING, recap.bestPart)
        assertEquals("Taxes", recap.mostPutOff?.title)
    }

    @Test fun milestonesAreReachedOnceOnTheWayUp() {
        assertEquals(7, Progress.milestoneReached(Streak(6, 6, StreakUnit.DAYS), Streak(7, 7, StreakUnit.DAYS)))
        assertNull(Progress.milestoneReached(Streak(7, 7, StreakUnit.DAYS), Streak(8, 8, StreakUnit.DAYS)))
        assertNull(Progress.milestoneReached(Streak(8, 8, StreakUnit.DAYS), Streak(7, 8, StreakUnit.DAYS)))
        assertNull(Progress.milestoneReached(null, Streak(30, 30, StreakUnit.DAYS)))
        assertEquals(4, Progress.milestoneReached(Streak(3, 3, StreakUnit.WEEKS), Streak(4, 4, StreakUnit.WEEKS)))
    }
}
