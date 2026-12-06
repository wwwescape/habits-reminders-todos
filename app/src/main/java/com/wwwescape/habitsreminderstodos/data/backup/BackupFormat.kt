package com.wwwescape.habitsreminderstodos.data.backup

import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.CommitOutcome
import com.wwwescape.habitsreminderstodos.data.db.Commitment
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
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Everything a backup holds. Pending rings are left out: they are rebuilt from the tasks. */
data class BackupData(
    val lists: List<TaskList>,
    val tasks: List<Task>,
    val subtasks: List<Subtask>,
    val events: List<ItemEvent>,
    val settings: Map<String, Any>,
    val habitGroups: List<HabitGroup> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val habitEntries: List<HabitEntry> = emptyList(),
    val habitPauses: List<HabitPause> = emptyList(),
    val places: List<Place> = emptyList(),
    val triggers: List<ItemTrigger> = emptyList(),
    val commitments: List<Commitment> = emptyList(),
)

class BackupException(message: String) : Exception(message)

/**
 * The backup file: plain JSON, readable and stable across versions. Field names are written out
 * here rather than derived from the classes, so renaming a property never breaks old backups.
 */
object BackupFormat {
    const val APP_ID = "com.wwwescape.habitsreminderstodos"
    const val FORMAT_VERSION = 1

    fun encode(data: BackupData, appVersion: String, exportedAt: Long): String {
        val root = JSONObject()
            .put("app", APP_ID)
            .put("format", FORMAT_VERSION)
            .put("appVersion", appVersion)
            .put("exportedAt", exportedAt)
            .put(
                "data",
                JSONObject()
                    .put("lists", JSONArray(data.lists.map(::listJson)))
                    .put("tasks", JSONArray(data.tasks.map(::taskJson)))
                    .put("subtasks", JSONArray(data.subtasks.map(::subtaskJson)))
                    .put("events", JSONArray(data.events.map(::eventJson)))
                    .put("settings", settingsJson(data.settings))
                    .put("habitGroups", JSONArray(data.habitGroups.map(::groupJson)))
                    .put("habits", JSONArray(data.habits.map(::habitJson)))
                    .put("habitEntries", JSONArray(data.habitEntries.map(::entryJson)))
                    .put("habitPauses", JSONArray(data.habitPauses.map(::pauseJson)))
                    .put("places", JSONArray(data.places.map(::placeJson)))
                    .put("triggers", JSONArray(data.triggers.map(::triggerJson)))
                    .put("commitments", JSONArray(data.commitments.map(::commitmentJson))),
            )
        return root.toString(2)
    }

    /** Reads a backup, or throws [BackupException] if it isn't one this app can restore. */
    fun decode(text: String): BackupData {
        val root = runCatching { JSONObject(text) }.getOrElse { throw BackupException("Not a backup file") }
        if (root.optString("app") != APP_ID) throw BackupException("Not a backup from this app")
        val format = root.optInt("format", -1)
        if (format < 1 || format > FORMAT_VERSION) throw BackupException("Backup format $format is not supported")
        val data = root.optJSONObject("data") ?: throw BackupException("The backup is empty")
        return runCatching {
            BackupData(
                lists = data.getJSONArray("lists").objects().map(::readList),
                tasks = data.getJSONArray("tasks").objects().map(::readTask),
                subtasks = data.getJSONArray("subtasks").objects().map(::readSubtask),
                events = data.optJSONArray("events")?.objects()?.map(::readEvent).orEmpty(),
                settings = data.optJSONObject("settings")?.let(::readSettings).orEmpty(),
                habitGroups = data.optJSONArray("habitGroups")?.objects()?.map(::readGroup).orEmpty(),
                habits = data.optJSONArray("habits")?.objects()?.map(::readHabit).orEmpty(),
                habitEntries = data.optJSONArray("habitEntries")?.objects()?.map(::readEntry).orEmpty(),
                habitPauses = data.optJSONArray("habitPauses")?.objects()?.map(::readPause).orEmpty(),
                places = data.optJSONArray("places")?.objects()?.map(::readPlace).orEmpty(),
                triggers = data.optJSONArray("triggers")?.objects()?.map(::readTrigger).orEmpty(),
                commitments = data.optJSONArray("commitments")?.objects()?.map(::readCommitment).orEmpty(),
            )
        }.getOrElse { throw BackupException("The backup is damaged: ${it.message}") }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun listJson(l: TaskList) = JSONObject()
        .put("id", l.id).put("name", l.name).put("color", l.color).put("sortOrder", l.sortOrder)
        .put("defaultNag", l.defaultNag.name).put("createdAt", l.createdAt)

    private fun readList(o: JSONObject) = TaskList(
        id = o.getLong("id"),
        name = o.getString("name"),
        color = o.getInt("color"),
        sortOrder = o.optInt("sortOrder"),
        defaultNag = enumOr(o.optString("defaultNag"), NagLevel.ALARM),
        createdAt = o.optLong("createdAt"),
    )

    private fun taskJson(t: Task) = JSONObject()
        .put("id", t.id).put("listId", t.listId).put("title", t.title).put("notes", t.notes)
        .put("priority", t.priority.name)
        .put("dueDate", t.dueDate?.toString() ?: JSONObject.NULL)
        .put("dueMinute", t.dueMinute ?: JSONObject.NULL)
        .put("reminderOffsets", JSONArray(t.reminderOffsets))
        .put("recurrence", t.recurrence.encode())
        .put("nagLevel", t.nagLevel?.name ?: JSONObject.NULL)
        .put("state", t.state.name)
        .put("createdAt", t.createdAt)
        .put("completedAt", t.completedAt ?: JSONObject.NULL)
        .put("rescheduleCount", t.rescheduleCount)
        .put("challenge", t.challenge?.name ?: JSONObject.NULL)
        .put("challengeKey", t.challengeKey)

    private fun readTask(o: JSONObject): Task {
        val offsets = o.optJSONArray("reminderOffsets")
        return Task(
            id = o.getLong("id"),
            listId = o.getLong("listId"),
            title = o.getString("title"),
            notes = o.optString("notes"),
            priority = enumOr(o.optString("priority"), Priority.NONE),
            dueDate = o.nullableString("dueDate")?.let(LocalDate::parse),
            dueMinute = if (o.isNull("dueMinute")) null else o.getInt("dueMinute"),
            reminderOffsets = offsets?.let { a -> (0 until a.length()).map { a.getInt(it) } }.orEmpty(),
            recurrence = o.nullableString("recurrence")?.let(Recurrence::decode) ?: Recurrence.NONE,
            nagLevel = o.nullableString("nagLevel")?.let { name -> NagLevel.entries.find { it.name == name } },
            state = enumOr(o.optString("state"), TaskState.OPEN),
            createdAt = o.optLong("createdAt"),
            completedAt = if (o.isNull("completedAt")) null else o.getLong("completedAt"),
            rescheduleCount = o.optInt("rescheduleCount"),
            challenge = o.nullableString("challenge")?.let { name -> Challenge.entries.find { it.name == name } },
            challengeKey = o.optString("challengeKey"),
        )
    }

    private fun subtaskJson(s: Subtask) = JSONObject()
        .put("id", s.id).put("taskId", s.taskId).put("title", s.title).put("done", s.done).put("sortOrder", s.sortOrder)

    private fun readSubtask(o: JSONObject) = Subtask(
        id = o.getLong("id"),
        taskId = o.getLong("taskId"),
        title = o.getString("title"),
        done = o.optBoolean("done"),
        sortOrder = o.optInt("sortOrder"),
    )

    private fun eventJson(e: ItemEvent) = JSONObject()
        .put("id", e.id).put("sourceType", e.sourceType.name).put("sourceId", e.sourceId)
        .put("at", e.at).put("action", e.action.name).put("detail", e.detail)

    private fun readEvent(o: JSONObject) = ItemEvent(
        id = o.getLong("id"),
        sourceType = SourceType.valueOf(o.getString("sourceType")),
        sourceId = o.getLong("sourceId"),
        at = o.getLong("at"),
        action = EventAction.valueOf(o.getString("action")),
        detail = o.optString("detail"),
    )

    private fun groupJson(g: HabitGroup) = JSONObject()
        .put("id", g.id).put("name", g.name).put("color", g.color).put("sortOrder", g.sortOrder)

    private fun readGroup(o: JSONObject) = HabitGroup(
        id = o.getLong("id"), name = o.getString("name"), color = o.getInt("color"), sortOrder = o.optInt("sortOrder"),
    )

    private fun habitJson(h: Habit) = JSONObject()
        .put("id", h.id).put("groupId", h.groupId ?: JSONObject.NULL).put("name", h.name).put("notes", h.notes)
        .put("color", h.color).put("emoji", h.emoji).put("type", h.type.name).put("target", h.target).put("unit", h.unit)
        .put("frequency", h.frequency.encode())
        .put("reminderMinutes", JSONArray(h.reminderMinutes))
        .put("habitReminderOffsets", JSONArray(h.reminderOffsets))
        .put("nagLevel", h.nagLevel?.name ?: JSONObject.NULL)
        .put("challenge", h.challenge?.name ?: JSONObject.NULL)
        .put("challengeKey", h.challengeKey)
        .put("skipsPerMonth", h.skipsPerMonth)
        .put("stackAfterHabitId", h.stackAfterHabitId ?: JSONObject.NULL)
        .put("stackDelayMinutes", h.stackDelayMinutes)
        .put("startDate", h.startDate.toString())
        .put("archived", h.archived)
        .put("sortOrder", h.sortOrder)
        .put("createdAt", h.createdAt)

    private fun readHabit(o: JSONObject): Habit {
        val minutes = o.optJSONArray("reminderMinutes")
        val offsets = o.optJSONArray("habitReminderOffsets")
        return Habit(
            id = o.getLong("id"),
            groupId = if (o.isNull("groupId")) null else o.getLong("groupId"),
            name = o.getString("name"),
            notes = o.optString("notes"),
            color = o.getInt("color"),
            emoji = o.optString("emoji"),
            type = enumOr(o.optString("type"), HabitType.YES_NO),
            target = o.optDouble("target", 1.0),
            unit = o.optString("unit"),
            frequency = HabitFrequency.decode(o.optString("frequency")),
            reminderMinutes = minutes?.let { a -> (0 until a.length()).map { a.getInt(it) } }.orEmpty(),
            // Backups from before offsets: at the time.
            reminderOffsets = offsets?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: listOf(0),
            nagLevel = o.nullableString("nagLevel")?.let { name -> NagLevel.entries.find { it.name == name } },
            challenge = o.nullableString("challenge")?.let { name -> Challenge.entries.find { it.name == name } },
            challengeKey = o.optString("challengeKey"),
            skipsPerMonth = o.optInt("skipsPerMonth"),
            stackAfterHabitId = if (o.isNull("stackAfterHabitId")) null else o.optLong("stackAfterHabitId"),
            stackDelayMinutes = o.optInt("stackDelayMinutes"),
            startDate = LocalDate.parse(o.getString("startDate")),
            archived = o.optBoolean("archived"),
            sortOrder = o.optInt("sortOrder"),
            createdAt = o.optLong("createdAt"),
            remindFrom = 0,
        )
    }

    private fun entryJson(e: HabitEntry) = JSONObject()
        .put("habitId", e.habitId).put("date", e.date.toString()).put("value", e.value)
        .put("status", e.status.name).put("note", e.note).put("at", e.at)

    private fun readEntry(o: JSONObject) = HabitEntry(
        habitId = o.getLong("habitId"),
        date = LocalDate.parse(o.getString("date")),
        value = o.optDouble("value", 0.0),
        status = enumOr(o.optString("status"), EntryStatus.DONE),
        note = o.optString("note"),
        at = o.optLong("at"),
    )

    private fun pauseJson(p: HabitPause) = JSONObject()
        .put("id", p.id).put("habitId", p.habitId).put("from", p.fromDate.toString()).put("to", p.toDate.toString())

    private fun readPause(o: JSONObject) = HabitPause(
        id = o.getLong("id"), habitId = o.getLong("habitId"),
        fromDate = LocalDate.parse(o.getString("from")), toDate = LocalDate.parse(o.getString("to")),
    )

    private fun placeJson(p: Place) = JSONObject()
        .put("id", p.id).put("name", p.name).put("latitude", p.latitude).put("longitude", p.longitude).put("radiusMeters", p.radiusMeters)

    private fun readPlace(o: JSONObject) = Place(
        id = o.getLong("id"), name = o.getString("name"), latitude = o.getDouble("latitude"),
        longitude = o.getDouble("longitude"), radiusMeters = o.optInt("radiusMeters", 150),
    )

    private fun commitmentJson(c: Commitment) = JSONObject()
        .put("date", c.date.toString()).put("taskId", c.taskId).put("sortOrder", c.sortOrder)
        .put("outcome", c.outcome?.name ?: JSONObject.NULL).put("createdAt", c.createdAt)

    private fun readCommitment(o: JSONObject) = Commitment(
        date = LocalDate.parse(o.getString("date")),
        taskId = o.getLong("taskId"),
        sortOrder = o.optInt("sortOrder"),
        outcome = o.optString("outcome").takeIf { o.has("outcome") && !o.isNull("outcome") }?.let { CommitOutcome.valueOf(it) },
        createdAt = o.optLong("createdAt"),
    )

    private fun triggerJson(t: ItemTrigger) = JSONObject()
        .put("id", t.id).put("sourceType", t.sourceType.name).put("sourceId", t.sourceId)
        .put("kind", t.kind.name).put("value", t.value).put("label", t.label)

    private fun readTrigger(o: JSONObject) = ItemTrigger(
        id = o.getLong("id"),
        sourceType = SourceType.valueOf(o.getString("sourceType")),
        sourceId = o.getLong("sourceId"),
        kind = TriggerKind.valueOf(o.getString("kind")),
        value = o.getString("value"),
        label = o.optString("label"),
    )

    /** Settings keep their type, so each restores to the same kind of preference. */
    private fun settingsJson(values: Map<String, Any>): JSONObject {
        val out = JSONObject()
        values.toSortedMap().forEach { (name, value) ->
            val (type, v) = when (value) {
                is Boolean -> "boolean" to value
                is Int -> "int" to value
                is Long -> "long" to value
                is Float -> "float" to value.toDouble()
                is String -> "string" to value
                is Set<*> -> "stringSet" to JSONArray(value.map { it.toString() })
                else -> return@forEach
            }
            out.put(name, JSONObject().put("type", type).put("value", v))
        }
        return out
    }

    private fun readSettings(o: JSONObject): Map<String, Any> = buildMap {
        o.keys().forEach { name ->
            val entry = o.optJSONObject(name) ?: return@forEach
            val value: Any = when (entry.optString("type")) {
                "boolean" -> entry.getBoolean("value")
                "int" -> entry.getInt("value")
                "long" -> entry.getLong("value")
                "float" -> entry.getDouble("value").toFloat()
                "string" -> entry.getString("value")
                "stringSet" -> entry.getJSONArray("value").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                else -> return@forEach
            }
            put(name, value)
        }
    }

    private fun JSONObject.nullableString(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        enumValues<T>().find { it.name == name } ?: fallback
}
