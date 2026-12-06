package com.wwwescape.habitsreminderstodos.data.backup

import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.EntryStatus
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitEntry
import com.wwwescape.habitsreminderstodos.data.db.HabitGroup
import com.wwwescape.habitsreminderstodos.data.db.HabitPause
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.Place
import com.wwwescape.habitsreminderstodos.data.db.TriggerKind
import com.wwwescape.habitsreminderstodos.data.habits.FrequencyKind
import com.wwwescape.habitsreminderstodos.data.habits.HabitFrequency
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import com.wwwescape.habitsreminderstodos.data.schedule.RepeatKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BackupFormatTest {

    private val data = BackupData(
        lists = listOf(
            TaskList(id = 1, name = "Inbox", color = 0xFF2A7FFF.toInt(), createdAt = 10),
            TaskList(id = 2, name = "Home", color = 0xFF00AA00.toInt(), sortOrder = 1, defaultNag = NagLevel.GENTLE, createdAt = 20),
        ),
        tasks = listOf(
            Task(
                id = 5, listId = 2, title = "Water plants", notes = "Balcony too", priority = Priority.HIGH,
                dueDate = LocalDate.parse("2026-12-06"), dueMinute = 18 * 60, reminderOffsets = listOf(0, 30),
                recurrence = Recurrence(RepeatKind.WEEKLY, weekdays = 3), nagLevel = NagLevel.PERSISTENT,
                createdAt = 30, remindFrom = 0, rescheduleCount = 2,
            ),
            Task(id = 6, listId = 1, title = "Done thing", state = TaskState.DONE, createdAt = 40, completedAt = 50, remindFrom = 0),
        ),
        subtasks = listOf(Subtask(id = 9, taskId = 5, title = "Fill can", done = true, sortOrder = 0)),
        events = listOf(ItemEvent(id = 11, sourceType = SourceType.TASK, sourceId = 6, at = 50, action = EventAction.DONE, detail = "2026-12-05")),
        habitGroups = listOf(HabitGroup(id = 1, name = "Health", color = 0xFF00AA00.toInt(), sortOrder = 0)),
        habits = listOf(
            Habit(
                id = 3, groupId = 1, name = "Water", notes = "Glasses", color = 0xFF2A7FFF.toInt(), type = HabitType.MEASURABLE,
                target = 8.0, unit = "glasses", frequency = HabitFrequency(FrequencyKind.TIMES_PER_WEEK, n = 5),
                reminderMinutes = listOf(600, 900), reminderOffsets = listOf(0, 15), nagLevel = NagLevel.ALARM, challenge = Challenge.QR, challengeKey = "kitchen",
                skipsPerMonth = 2, stackAfterHabitId = 4, stackDelayMinutes = 10, startDate = LocalDate.parse("2026-11-01"),
                createdAt = 60, remindFrom = 0,
            ),
            Habit(id = 4, name = "No sugar", color = 0, type = HabitType.AVOID, startDate = LocalDate.parse("2026-11-02"), createdAt = 70, remindFrom = 0),
        ),
        habitEntries = listOf(HabitEntry(3, LocalDate.parse("2026-12-01"), 6.5, EntryStatus.PARTIAL, note = "hot day", at = 80)),
        habitPauses = listOf(HabitPause(id = 2, habitId = 3, fromDate = LocalDate.parse("2026-12-10"), toDate = LocalDate.parse("2026-12-20"))),
        places = listOf(Place(id = 7, name = "Gym", latitude = 38.7, longitude = -9.14, radiusMeters = 200)),
        triggers = listOf(ItemTrigger(id = 8, sourceType = SourceType.HABIT, sourceId = 3, kind = TriggerKind.ARRIVE, value = "7", label = "Gym")),
        settings = mapOf("snooze" to 10, "quiet_enabled" to true, "theme" to "DARK", "since" to 123L, "scale" to 1.5f, "tags" to setOf("a", "b")),
    )

    @Test fun roundTripsEverything() {
        val decoded = BackupFormat.decode(BackupFormat.encode(data, appVersion = "1.0", exportedAt = 99))
        assertEquals(data.lists, decoded.lists)
        // remindFrom isn't stored: a restore sets it to "now".
        assertEquals(data.tasks, decoded.tasks.map { it.copy(remindFrom = 0) })
        assertEquals(data.subtasks, decoded.subtasks)
        assertEquals(data.events, decoded.events)
        assertEquals(data.settings, decoded.settings)
        assertEquals(data.habitGroups, decoded.habitGroups)
        assertEquals(data.habits, decoded.habits.map { it.copy(remindFrom = 0) })
        assertEquals(data.habitEntries, decoded.habitEntries)
        assertEquals(data.habitPauses, decoded.habitPauses)
        assertEquals(data.places, decoded.places)
        assertEquals(data.triggers.map { it.copy(lastFiredAt = 0) }, decoded.triggers.map { it.copy(lastFiredAt = 0) })
    }

    @Test(expected = BackupException::class) fun rejectsOtherApps() {
        BackupFormat.decode("""{"app":"com.example","format":1,"data":{}}""")
    }

    @Test(expected = BackupException::class) fun rejectsNewerFormats() {
        BackupFormat.decode("""{"app":"${BackupFormat.APP_ID}","format":${BackupFormat.FORMAT_VERSION + 1},"data":{}}""")
    }

    @Test(expected = BackupException::class) fun rejectsNonJson() {
        BackupFormat.decode("not json")
    }
}
