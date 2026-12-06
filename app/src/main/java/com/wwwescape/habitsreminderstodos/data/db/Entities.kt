package com.wwwescape.habitsreminderstodos.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wwwescape.habitsreminderstodos.data.habits.HabitFrequency
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import java.time.LocalDate

enum class Priority { NONE, LOW, MEDIUM, HIGH }

/** How hard a reminder pushes. */
enum class NagLevel {
    /** A normal notification. Swiping it away leaves the reminder waiting on Today. */
    GENTLE,

    /** A heads-up notification that comes back at the follow-up interval until answered. */
    PERSISTENT,

    /** Full screen over the lock screen, ringing until answered, and back at each follow-up. */
    ALARM,

    /** An alarm that escalates, has a limited snooze budget, and wants a challenge before Done. */
    RELENTLESS;

    /** Rings full screen, on the alarm channel. */
    val isAlarm: Boolean get() = this == ALARM || this == RELENTLESS
}

/** What has to be done on the alarm screen before Done counts. */
enum class Challenge {
    NONE,

    /** Tick every step of the checklist. */
    CHECKLIST,

    /** Press and hold for three seconds. */
    HOLD,

    /** Type the item's name. */
    TYPE,

    /** Solve three sums. */
    MATH,

    /** Scan the NFC tag stuck on the thing itself. */
    NFC,

    /** Scan the QR code stuck on the thing itself. */
    QR,

    /** Take a photo as proof. */
    PHOTO;

    /** Needs a tag or code registered first. */
    val needsKey: Boolean get() = this == NFC || this == QR
}

enum class TaskState { OPEN, DONE, DROPPED }

/** What an [Occurrence] belongs to. Habits join in phase 2. */
enum class SourceType {
    TASK,
    HABIT,

    /** The morning plan; sourceId is 0. */
    PLAN,

    /** The evening review; sourceId is 0. */
    REVIEW,
}

enum class OccurrenceState {
    /** Waiting for [Occurrence.nextRingAt]. */
    SCHEDULED,

    /** Has rung and has no outcome yet. Rings again at [Occurrence.nextRingAt], if set. */
    RINGING,

    /** The task was done (or the habit checked in). */
    DONE,

    /** An advance notice ("1 day before") that was noted; the later reminders still ring. */
    ACKNOWLEDGED,

    /** The task was dropped, or this instance of a repeating one skipped. */
    DROPPED,
}

enum class EventAction { DONE, DROPPED, SNOOZED, RESCHEDULED, CLOSED, ACKNOWLEDGED, REOPENED, CHECKED_IN, SKIPPED, SLIPPED, FOCUS, TRIGGERED, PLANNED, REVIEWED, PROOF }

@Entity(tableName = "lists")
data class TaskList(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB. */
    val color: Int,
    val sortOrder: Int = 0,
    val defaultNag: NagLevel = NagLevel.ALARM,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(entity = TaskList::class, parentColumns = ["id"], childColumns = ["listId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("listId"), Index("dueDate")],
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val title: String,
    val notes: String = "",
    val priority: Priority = Priority.NONE,
    /** For a repeating task, the date of its current instance. */
    val dueDate: LocalDate? = null,
    /** Minute of the day the task is due, or null for "any time that day". */
    val dueMinute: Int? = null,
    /** Reminders, as minutes before the due time (0 = at the due time). A task due with no time
     * counts from the default reminder time in Settings. */
    val reminderOffsets: List<Int> = emptyList(),
    val recurrence: Recurrence = Recurrence.NONE,
    /** Null: the list's default. */
    val nagLevel: NagLevel? = null,
    val state: TaskState = TaskState.OPEN,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    /** Reminders before this instant never ring. Set when the task is saved, completed or moved
     * on to its next instance, so an edit never sets off a burst of reminders from the past. */
    val remindFrom: Long = System.currentTimeMillis(),
    /** How often a reminder of this task has been put off to a new time. */
    val rescheduleCount: Int = 0,
    /** Null: none, or the default challenge when the task is relentless. */
    val challenge: Challenge? = null,
    /** The NFC tag id or QR text the challenge expects. */
    val challengeKey: String = "",
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [ForeignKey(entity = Task::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Subtask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val done: Boolean = false,
    val sortOrder: Int = 0,
)

/**
 * One reminder ringing (or waiting to ring) for a task or habit. Every pending ring lives here,
 * so snoozes, follow-ups and reschedules survive reboots. [remindAt] is when it was first meant
 * to ring and, with the source, identifies it; [nextRingAt] is when it rings next.
 */
@Entity(
    tableName = "occurrences",
    indices = [Index(value = ["sourceType", "sourceId", "remindAt"], unique = true), Index("nextRingAt"), Index("state")],
)
data class Occurrence(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: SourceType,
    val sourceId: Long,
    /** When the task's instance is due, if it has a date. */
    val dueAt: Long?,
    val remindAt: Long,
    val nextRingAt: Long?,
    val state: OccurrenceState = OccurrenceState.SCHEDULED,
    /** Times it has rung. */
    val attempt: Int = 0,
    val snoozesUsed: Int = 0,
    /** Ringing right now (its notification is up), as opposed to waiting on Today. */
    val sounding: Boolean = false,
    /** A focus timer is running until then; it asks "Done?" when it ends. */
    val focusUntil: Long? = null,
    /** Made by a trigger or habit stacking rather than the item's own reminder times, so a
     * sync doesn't tidy it away. */
    val adHoc: Boolean = false,
    /** Time spent in focus sessions on this ring. Above zero, the next ring is a focus session
     * ending ("Time's up: done?"). */
    @ColumnInfo(defaultValue = "0") val focusedMillis: Long = 0,
) {
    /** A reminder ahead of the due time, so a later one (or the task's due time) is still to come. */
    val isAdvanceNotice: Boolean get() = dueAt != null && remindAt < dueAt
}

/** How a day's commitment ended. Still open: null. */
enum class CommitOutcome { DONE, LET_GO }

/**
 * One of the few tasks picked for a day in the morning plan ("today's three"), at a time chosen
 * then. Committed tasks ring as alarms; the rest stay gentle. The row stays once the task is
 * finished, so the day's progress ("2 of 3") counts it.
 */
@Entity(
    tableName = "commitments",
    primaryKeys = ["date", "taskId"],
    foreignKeys = [ForeignKey(entity = Task::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Commitment(
    val date: LocalDate,
    val taskId: Long,
    val sortOrder: Int = 0,
    val outcome: CommitOutcome? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** The history: everything done with a task or habit, and when. */
@Entity(tableName = "events", indices = [Index(value = ["sourceType", "sourceId"]), Index("at")])
data class ItemEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: SourceType,
    val sourceId: Long,
    val occurrenceId: Long? = null,
    val at: Long = System.currentTimeMillis(),
    val action: EventAction,
    /** The instance's due date for DONE / DROPPED, or the new time for RESCHEDULED. */
    val detail: String = "",
)

// Habits

enum class HabitType {
    /** Done or not: "Meditate". */
    YES_NO,

    /** An amount towards a daily target: "Drink 8 glasses". */
    MEASURABLE,

    /** Something to stay away from: every day counts unless a slip is logged. */
    AVOID,
}

/** What a day's entry says. A due day with no entry, once past, counts as missed. */
enum class EntryStatus {
    /** Done, or the target reached. */
    DONE,

    /** Some of the target. */
    PARTIAL,

    /** Skipped on purpose; uses the skip allowance. */
    SKIPPED,

    /** An avoid habit slipped. */
    SLIP,
}

@Entity(tableName = "habit_groups")
data class HabitGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
    val sortOrder: Int = 0,
)

@Entity(tableName = "habits", indices = [Index("groupId")])
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long? = null,
    val name: String,
    val notes: String = "",
    val color: Int,
    /** An emoji shown with the name everywhere, or empty for none. */
    @ColumnInfo(defaultValue = "") val emoji: String = "",
    val type: HabitType = HabitType.YES_NO,
    /** Daily target for a measurable habit; 1 otherwise. */
    val target: Double = 1.0,
    val unit: String = "",
    val frequency: HabitFrequency = HabitFrequency(),
    /** The times of day it's meant to be done, as minutes of the day. None: any time, and no
     * reminders. */
    val reminderMinutes: List<Int> = emptyList(),
    /** Reminders, as minutes before each of those times (0 = at the time), as for tasks. */
    @ColumnInfo(defaultValue = "0") val reminderOffsets: List<Int> = listOf(0),
    /** Null: the default from Settings. */
    val nagLevel: NagLevel? = null,
    val challenge: Challenge? = null,
    val challengeKey: String = "",
    /** Skips a month that don't count as missed. */
    val skipsPerMonth: Int = 0,
    /** Habit stacking: ring this habit [stackDelayMinutes] after that one is checked in. */
    val stackAfterHabitId: Long? = null,
    val stackDelayMinutes: Int = 0,
    val startDate: LocalDate = LocalDate.now(),
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** Reminders before this instant never ring, as for tasks. */
    val remindFrom: Long = System.currentTimeMillis(),
)

/** The name with its emoji in front, for titles: "💧 Water". */
val Habit.label: String get() = if (emoji.isBlank()) name else "$emoji $name"

@Entity(
    tableName = "habit_entries",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
)
data class HabitEntry(
    val habitId: Long,
    val date: LocalDate,
    /** The amount logged (1 for a yes/no habit that's done). */
    val value: Double,
    val status: EntryStatus,
    val note: String = "",
    val at: Long = System.currentTimeMillis(),
)

/** Days off (holiday, illness) that neither count nor break a streak. Both ends included. */
@Entity(
    tableName = "habit_pauses",
    foreignKeys = [ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("habitId")],
)
data class HabitPause(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val fromDate: LocalDate,
    val toDate: LocalDate,
) {
    operator fun contains(date: LocalDate): Boolean = date >= fromDate && date <= toDate
}

// Context triggers

enum class TriggerKind {
    /** value: place id. */
    ARRIVE,

    /** value: place id. */
    LEAVE,

    /** value: the device's address; label: its name. */
    BLUETOOTH,

    /** value: the network's SSID. */
    WIFI,

    /** value: minute of the day; rings at the first unlock after it. */
    UNLOCK,
}

/** "Also remind me when…": a task or habit rings when this happens. */
@Entity(tableName = "triggers", indices = [Index(value = ["sourceType", "sourceId"]), Index("kind")])
data class ItemTrigger(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: SourceType,
    val sourceId: Long,
    val kind: TriggerKind,
    val value: String,
    val label: String = "",
    /** When it last rang, so a flapping connection doesn't ring it again and again. */
    val lastFiredAt: Long = 0,
)

@Entity(tableName = "places")
data class Place(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = 150,
)

/** A file kept with a task: a document, an image. [uri] is a persisted content URI. */
@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(entity = Task::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val name: String,
    val uri: String,
    val mimeType: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
