package com.wwwescape.habitsreminderstodos.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.backup.BackupData
import com.wwwescape.habitsreminderstodos.data.habits.HabitFrequency
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class Converters {
    @TypeConverter fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun epochDayToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
    @TypeConverter fun intsToString(values: List<Int>): String = values.joinToString(",")
    @TypeConverter fun stringToInts(value: String): List<Int> = value.split(',').mapNotNull { it.trim().toIntOrNull() }
    @TypeConverter fun recurrenceToString(recurrence: Recurrence): String = recurrence.encode()
    @TypeConverter fun stringToRecurrence(value: String?): Recurrence = Recurrence.decode(value)
    @TypeConverter fun frequencyToString(frequency: HabitFrequency): String = frequency.encode()
    @TypeConverter fun stringToFrequency(value: String?): HabitFrequency = HabitFrequency.decode(value)
}

@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<TaskList>>

    @Query("SELECT * FROM lists ORDER BY sortOrder, id")
    suspend fun getAll(): List<TaskList>

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun get(id: Long): TaskList?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM lists")
    suspend fun maxSortOrder(): Int

    @Insert suspend fun insert(list: TaskList): Long
    @Update suspend fun update(list: TaskList)
    @Delete suspend fun delete(list: TaskList)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE state = 'OPEN'")
    suspend fun getOpen(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Query("SELECT * FROM tasks WHERE listId = :listId")
    suspend fun getForList(listId: Long): List<Task>

    @Insert suspend fun insert(task: Task): Long
    @Update suspend fun update(task: Task)
    @Delete suspend fun delete(task: Task)
}

@Dao
abstract class SubtaskDao {
    @Query("SELECT * FROM subtasks ORDER BY sortOrder, id")
    abstract fun observeAll(): Flow<List<Subtask>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder, id")
    abstract suspend fun getForTask(taskId: Long): List<Subtask>

    @Query("UPDATE subtasks SET done = :done WHERE id = :id")
    abstract suspend fun setDone(id: Long, done: Boolean)

    @Query("UPDATE subtasks SET done = 0 WHERE taskId = :taskId")
    abstract suspend fun resetForTask(taskId: Long)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    protected abstract suspend fun deleteForTask(taskId: Long)

    @Insert protected abstract suspend fun insertAll(items: List<Subtask>)

    /** Replaces a task's checklist with [items], in their given order. */
    @Transaction
    open suspend fun replaceForTask(taskId: Long, items: List<Subtask>) {
        deleteForTask(taskId)
        insertAll(items.mapIndexed { i, s -> s.copy(id = 0, taskId = taskId, sortOrder = i) })
    }
}

@Dao
interface CommitmentDao {
    @Query("SELECT * FROM commitments WHERE date >= :from ORDER BY date, sortOrder, createdAt")
    fun observeSince(from: LocalDate): Flow<List<Commitment>>

    @Query("SELECT * FROM commitments WHERE date = :date ORDER BY sortOrder, createdAt")
    suspend fun getFor(date: LocalDate): List<Commitment>

    @Query("SELECT * FROM commitments WHERE date >= :from")
    suspend fun getSince(from: LocalDate): List<Commitment>

    @Query("SELECT * FROM commitments WHERE date = :date AND taskId = :taskId")
    suspend fun get(date: LocalDate, taskId: Long): Commitment?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(commitment: Commitment)

    @Query("DELETE FROM commitments WHERE date = :date AND taskId = :taskId")
    suspend fun delete(date: LocalDate, taskId: Long)
}

@Dao
interface OccurrenceDao {
    @Query("SELECT * FROM occurrences WHERE id = :id")
    suspend fun get(id: Long): Occurrence?

    @Query("SELECT * FROM occurrences WHERE sourceType = :type AND sourceId = :sourceId AND remindAt = :remindAt")
    suspend fun find(type: SourceType, sourceId: Long, remindAt: Long): Occurrence?

    @Query("SELECT * FROM occurrences WHERE state IN ('SCHEDULED', 'RINGING')")
    suspend fun getOpen(): List<Occurrence>

    @Query("SELECT * FROM occurrences WHERE sourceType = :type AND sourceId = :sourceId AND state IN ('SCHEDULED', 'RINGING')")
    suspend fun getOpenFor(type: SourceType, sourceId: Long): List<Occurrence>

    /** Due to ring by [until]. */
    @Query("SELECT * FROM occurrences WHERE state IN ('SCHEDULED', 'RINGING') AND nextRingAt IS NOT NULL AND nextRingAt <= :until ORDER BY nextRingAt")
    suspend fun getDue(until: Long): List<Occurrence>

    @Query("SELECT MIN(nextRingAt) FROM occurrences WHERE state IN ('SCHEDULED', 'RINGING') AND nextRingAt IS NOT NULL")
    suspend fun nextRingAt(): Long?

    @Query("SELECT * FROM occurrences WHERE state = 'RINGING' ORDER BY remindAt")
    fun observeRinging(): Flow<List<Occurrence>>

    @Query("SELECT * FROM occurrences WHERE state = 'RINGING' ORDER BY remindAt")
    suspend fun getRinging(): List<Occurrence>

    @Insert suspend fun insert(occurrence: Occurrence): Long
    @Update suspend fun update(occurrence: Occurrence)
    @Delete suspend fun delete(occurrence: Occurrence)

    @Query("DELETE FROM occurrences WHERE sourceType = :type AND sourceId = :sourceId AND state IN ('SCHEDULED', 'RINGING')")
    suspend fun deleteOpenFor(type: SourceType, sourceId: Long)

    @Query("DELETE FROM occurrences WHERE sourceType = :type AND sourceId = :sourceId")
    suspend fun deleteAllFor(type: SourceType, sourceId: Long)

    @Query("DELETE FROM occurrences WHERE sourceType = 'TASK' AND sourceId NOT IN (SELECT id FROM tasks)")
    suspend fun deleteOrphanedTaskOccurrences()

    @Query("DELETE FROM occurrences WHERE sourceType = 'HABIT' AND sourceId NOT IN (SELECT id FROM habits)")
    suspend fun deleteOrphanedHabitOccurrences()

    /** Clears out answered rings from before [before], so the table doesn't grow forever. An open
     * task's stay: they're what keeps its past reminders from ringing again. */
    @Query(
        "DELETE FROM occurrences WHERE state NOT IN ('SCHEDULED', 'RINGING') AND remindAt < :before " +
            "AND (sourceType != 'TASK' OR sourceId IN (SELECT id FROM tasks WHERE state != 'OPEN'))",
    )
    suspend fun deleteClosedBefore(before: Long)

    /** Focus timers running, for their countdown notifications. */
    @Query("SELECT * FROM occurrences WHERE state = 'SCHEDULED' AND focusUntil IS NOT NULL AND focusUntil > :now")
    fun observeFocusing(now: Long): Flow<List<Occurrence>>

    @Query("SELECT * FROM occurrences WHERE state = 'SCHEDULED' AND focusUntil IS NOT NULL AND focusUntil > :now")
    suspend fun getFocusing(now: Long): List<Occurrence>
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Habit>>

    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    suspend fun getAll(): List<Habit>

    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sortOrder, id")
    suspend fun getActive(): List<Habit>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun get(id: Long): Habit?

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observe(id: Long): Flow<Habit?>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM habits")
    suspend fun maxSortOrder(): Int

    @Insert suspend fun insert(habit: Habit): Long
    @Update suspend fun update(habit: Habit)
    @Delete suspend fun delete(habit: Habit)

    @Query("SELECT * FROM habit_groups ORDER BY sortOrder, id")
    fun observeGroups(): Flow<List<HabitGroup>>

    @Query("SELECT * FROM habit_groups ORDER BY sortOrder, id")
    suspend fun getGroups(): List<HabitGroup>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM habit_groups")
    suspend fun maxGroupSortOrder(): Int

    @Insert suspend fun insertGroup(group: HabitGroup): Long
    @Update suspend fun updateGroup(group: HabitGroup)
    @Delete suspend fun deleteGroup(group: HabitGroup)

    @Query("UPDATE habits SET groupId = NULL WHERE groupId = :groupId")
    suspend fun ungroup(groupId: Long)

    @Query("SELECT * FROM habit_entries")
    fun observeEntries(): Flow<List<HabitEntry>>

    @Query("SELECT * FROM habit_entries WHERE habitId = :habitId")
    suspend fun getEntries(habitId: Long): List<HabitEntry>

    @Query("SELECT * FROM habit_entries WHERE date >= :from")
    suspend fun getAllEntriesSince(from: LocalDate): List<HabitEntry>

    @Query("SELECT * FROM habit_entries WHERE habitId = :habitId AND date = :date")
    suspend fun getEntry(habitId: Long, date: LocalDate): HabitEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEntry(entry: HabitEntry)

    @Query("DELETE FROM habit_entries WHERE habitId = :habitId AND date = :date")
    suspend fun deleteEntry(habitId: Long, date: LocalDate)

    @Query("SELECT * FROM habit_pauses")
    fun observePauses(): Flow<List<HabitPause>>

    @Query("SELECT * FROM habit_pauses")
    suspend fun getAllPauses(): List<HabitPause>

    @Query("SELECT * FROM habit_pauses WHERE habitId = :habitId")
    suspend fun getPauses(habitId: Long): List<HabitPause>

    @Insert suspend fun insertPause(pause: HabitPause): Long
    @Delete suspend fun deletePause(pause: HabitPause)
}

@Dao
interface TriggerDao {
    @Query("SELECT * FROM triggers")
    suspend fun getAll(): List<ItemTrigger>

    @Query("SELECT * FROM triggers")
    fun observeAll(): Flow<List<ItemTrigger>>

    @Query("SELECT * FROM triggers WHERE sourceType = :type AND sourceId = :sourceId")
    suspend fun getFor(type: SourceType, sourceId: Long): List<ItemTrigger>

    @Query("SELECT * FROM triggers WHERE kind = :kind")
    suspend fun getOfKind(kind: TriggerKind): List<ItemTrigger>

    @Query("DELETE FROM triggers WHERE sourceType = :type AND sourceId = :sourceId")
    suspend fun deleteFor(type: SourceType, sourceId: Long)

    @Insert suspend fun insert(trigger: ItemTrigger): Long
    @Update suspend fun update(trigger: ItemTrigger)

    @Query("SELECT * FROM places ORDER BY name")
    fun observePlaces(): Flow<List<Place>>

    @Query("SELECT * FROM places ORDER BY name")
    suspend fun getPlaces(): List<Place>

    @Query("SELECT * FROM places WHERE id = :id")
    suspend fun getPlace(id: Long): Place?

    @Insert suspend fun insertPlace(place: Place): Long
    @Update suspend fun updatePlace(place: Place)
    @Delete suspend fun deletePlace(place: Place)

    @Query("DELETE FROM triggers WHERE kind IN ('ARRIVE', 'LEAVE') AND value = :placeId")
    suspend fun deleteForPlace(placeId: String)
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE taskId = :taskId ORDER BY createdAt")
    fun observeFor(taskId: Long): Flow<List<Attachment>>

    @Query("SELECT * FROM attachments WHERE taskId = :taskId ORDER BY createdAt")
    suspend fun getFor(taskId: Long): List<Attachment>

    @Insert suspend fun insert(attachment: Attachment): Long
    @Delete suspend fun delete(attachment: Attachment)
}

@Dao
interface EventDao {
    @Insert suspend fun insert(event: ItemEvent): Long

    @Query("SELECT * FROM events WHERE sourceType = :type AND sourceId = :sourceId ORDER BY at DESC")
    fun observeFor(type: SourceType, sourceId: Long): Flow<List<ItemEvent>>

    @Query("SELECT * FROM events ORDER BY at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ItemEvent>>

    @Query("SELECT * FROM events WHERE at >= :since ORDER BY at")
    fun observeSince(since: Long): Flow<List<ItemEvent>>

    @Query("SELECT * FROM events WHERE sourceType = 'TASK' AND action = 'DONE' AND at >= :since")
    suspend fun tasksDoneSince(since: Long): List<ItemEvent>

    @Query("DELETE FROM events WHERE sourceType = :type AND sourceId = :sourceId")
    suspend fun deleteFor(type: SourceType, sourceId: Long)
}

/** Whole-database reads and the all-or-nothing replace behind backup and restore. */
@Dao
abstract class BackupDao {
    @Query("SELECT * FROM lists") abstract suspend fun lists(): List<TaskList>
    @Query("SELECT * FROM tasks") abstract suspend fun tasks(): List<Task>
    @Query("SELECT * FROM subtasks") abstract suspend fun subtasks(): List<Subtask>
    @Query("SELECT * FROM events") abstract suspend fun events(): List<ItemEvent>
    @Query("SELECT * FROM habit_groups") abstract suspend fun habitGroups(): List<HabitGroup>
    @Query("SELECT * FROM habits") abstract suspend fun habits(): List<Habit>
    @Query("SELECT * FROM habit_entries") abstract suspend fun habitEntries(): List<HabitEntry>
    @Query("SELECT * FROM habit_pauses") abstract suspend fun habitPauses(): List<HabitPause>
    @Query("SELECT * FROM places") abstract suspend fun places(): List<Place>
    @Query("SELECT * FROM triggers") abstract suspend fun triggers(): List<ItemTrigger>

    @Insert protected abstract suspend fun insertLists(items: List<TaskList>)
    @Insert protected abstract suspend fun insertTasks(items: List<Task>)
    @Insert protected abstract suspend fun insertSubtasks(items: List<Subtask>)
    @Insert protected abstract suspend fun insertEvents(items: List<ItemEvent>)
    @Insert protected abstract suspend fun insertHabitGroups(items: List<HabitGroup>)
    @Insert protected abstract suspend fun insertHabits(items: List<Habit>)
    @Insert protected abstract suspend fun insertHabitEntries(items: List<HabitEntry>)
    @Insert protected abstract suspend fun insertHabitPauses(items: List<HabitPause>)
    @Insert protected abstract suspend fun insertPlaces(items: List<Place>)
    @Insert protected abstract suspend fun insertTriggers(items: List<ItemTrigger>)
    @Insert protected abstract suspend fun insertCommitments(items: List<Commitment>)
    @Query("SELECT * FROM commitments") abstract suspend fun commitments(): List<Commitment>
    @Query("DELETE FROM commitments") protected abstract suspend fun clearCommitments()

    @Query("DELETE FROM occurrences") protected abstract suspend fun clearOccurrences()
    @Query("DELETE FROM events") protected abstract suspend fun clearEvents()
    @Query("DELETE FROM subtasks") protected abstract suspend fun clearSubtasks()
    @Query("DELETE FROM tasks") protected abstract suspend fun clearTasks()
    @Query("DELETE FROM lists") protected abstract suspend fun clearLists()
    @Query("DELETE FROM habit_entries") protected abstract suspend fun clearHabitEntries()
    @Query("DELETE FROM habit_pauses") protected abstract suspend fun clearHabitPauses()
    @Query("DELETE FROM habits") protected abstract suspend fun clearHabits()
    @Query("DELETE FROM habit_groups") protected abstract suspend fun clearHabitGroups()
    @Query("DELETE FROM triggers") protected abstract suspend fun clearTriggers()
    @Query("DELETE FROM places") protected abstract suspend fun clearPlaces()
    @Query("DELETE FROM attachments") protected abstract suspend fun clearAttachments()

    /** Replaces everything in one transaction: either all of it lands, or nothing changes. Ids
     * are kept, so rows still point at each other. Pending rings are dropped; the caller sets
     * them up again from the restored tasks. */
    @Transaction
    open suspend fun replaceAll(data: BackupData) {
        clearOccurrences()
        clearEvents()
        clearTriggers()
        clearPlaces()
        clearAttachments()
        clearCommitments()
        clearSubtasks()
        clearTasks()
        clearLists()
        clearHabitEntries()
        clearHabitPauses()
        clearHabits()
        clearHabitGroups()
        insertLists(data.lists)
        insertTasks(data.tasks)
        insertSubtasks(data.subtasks)
        insertEvents(data.events)
        insertHabitGroups(data.habitGroups)
        insertHabits(data.habits)
        insertHabitEntries(data.habitEntries)
        insertHabitPauses(data.habitPauses)
        insertPlaces(data.places)
        insertTriggers(data.triggers)
        insertCommitments(data.commitments)
    }
}

@Database(
    entities = [
        TaskList::class, Task::class, Subtask::class, Occurrence::class, ItemEvent::class,
        HabitGroup::class, Habit::class, HabitEntry::class, HabitPause::class,
        ItemTrigger::class, Place::class, Attachment::class, Commitment::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lists(): ListDao
    abstract fun tasks(): TaskDao
    abstract fun subtasks(): SubtaskDao
    abstract fun occurrences(): OccurrenceDao
    abstract fun events(): EventDao
    abstract fun backup(): BackupDao
    abstract fun habits(): HabitDao
    abstract fun triggers(): TriggerDao
    abstract fun attachments(): AttachmentDao
    abstract fun commitments(): CommitmentDao

    companion object {
        const val NAME = "habits_reminders_todos.db"

        /** The Inbox: always there, can't be deleted, where tasks go by default. */
        const val INBOX_ID = 1L

        /** The Inbox's color: the app's blue. */
        const val INBOX_COLOR = 0xFF2A7FFF.toInt()

        /** v2: the day's commitments, and the time spent focusing on a ring. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE occurrences ADD COLUMN focusedMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `commitments` (`date` INTEGER NOT NULL, `taskId` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `outcome` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`date`, `taskId`), " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_commitments_taskId` ON `commitments` (`taskId`)")
            }
        }

        /** v3: habits' reminder offsets. Existing habits keep ringing at their times. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN reminderOffsets TEXT NOT NULL DEFAULT '0'")
            }
        }

        /** v4: an emoji per habit. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "INSERT INTO lists (id, name, color, sortOrder, defaultNag, createdAt) VALUES (?, ?, ?, 0, 'ALARM', ?)",
                            arrayOf<Any>(INBOX_ID, context.getString(R.string.list_inbox), INBOX_COLOR, System.currentTimeMillis()),
                        )
                    }
                })
                .build()
    }
}
