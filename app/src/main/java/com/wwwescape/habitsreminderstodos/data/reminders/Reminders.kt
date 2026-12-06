package com.wwwescape.habitsreminderstodos.data.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.wwwescape.habitsreminderstodos.MainActivity
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.HabitRepository
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.EventAction
import com.wwwescape.habitsreminderstodos.data.db.ItemEvent
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Occurrence
import com.wwwescape.habitsreminderstodos.data.db.OccurrenceState
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.data.schedule.ReminderRules
import com.wwwescape.habitsreminderstodos.data.schedule.ReminderRules.toMillis
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.data.triggers.Triggers
import com.wwwescape.habitsreminderstodos.util.dateTimeText
import com.wwwescape.habitsreminderstodos.util.ringingTitle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The alarm engine. Every pending ring is an [Occurrence] row, for a task, a habit, or the
 * morning plan or evening review. This keeps exactly one exact alarm set, for the earliest
 * [Occurrence.nextRingAt] (or just after midnight, to set up the new day), and when it fires
 * rings whatever is due.
 *
 * Every reminder ends in an outcome: done (or checked in), rescheduled to a real time, or
 * dropped (or skipped). Snooze, close and the focus timer only delay it.
 */
object Reminders {

    private const val NEXT_ALARM_REQUEST = 0
    private const val TEST_ALARM_REQUEST = 2

    /** Rings due within this of the alarm are rung together, as one bundle. */
    private const val BUNDLE_WINDOW_MILLIS = 30_000L

    /** Habit reminder times missed by more than this (phone off, say) are let go. */
    private const val CATCH_UP_MILLIS = 2 * 60 * 60_000L

    /** A trigger doesn't ring the same item again within this. */
    private const val TRIGGER_QUIET_MILLIS = 30 * 60_000L

    /** Answered rings are kept this long. */
    private const val KEEP_CLOSED_MILLIS = 30 * 24 * 60 * 60_000L

    /** Off the main thread, so a tap never waits on this work, and to the end even if the screen
     * that asked closes meanwhile: stopping halfway could leave no alarm set. */
    private val engine = Dispatchers.Default + NonCancellable

    private val mutex = Mutex()

    /** Brings the pending rings in line with the tasks, habits and settings, sets the next
     * alarm, and refreshes what's showing. Safe to call any time; called after every change. */
    suspend fun sync(context: Context) = withContext(engine) {
        mutex.withLock {
            generate(context)
            scheduleNext(context)
        }
        ReminderNotifier.refresh(context, justRang = emptySet())
        runCatching { Triggers.sync(context) }
        runCatching { com.wwwescape.habitsreminderstodos.widget.Widgets.refresh(context) }
        Unit
    }

    /** One transaction: one write to disk, and the screens refresh once instead of per row. */
    private suspend fun generate(context: Context) {
        val settings = SettingsRepository.current(context)
        AppDatabase.get(context).withTransaction { generate(context, settings) }
    }

    private suspend fun generate(context: Context, settings: AppSettings) {
        val db = AppDatabase.get(context)
        val dao = db.occurrences()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        dao.deleteOrphanedTaskOccurrences()
        dao.deleteOrphanedHabitOccurrences()
        dao.deleteClosedBefore(now - KEEP_CLOSED_MILLIS)
        val openRings = dao.getOpen()

        // Tasks.
        val lists = db.lists().getAll().associateBy { it.id }
        val openTasks = db.tasks().getOpen()
        val openIds = openTasks.map { it.id }.toSet()
        val committed = committedToday(context, today)
        // Rings left behind by tasks closed some other way.
        val taskRings = openRings.filter { it.sourceType == SourceType.TASK }.groupBy { it.sourceId }
        taskRings.filterKeys { it !in openIds }.values.flatten().forEach { dao.delete(it) }
        openTasks.forEach { task ->
            val isCommitted = task.id in committed
            val nag = RingingRules.taskNag(task, lists[task.listId], settings, isCommitted)
            val defaultMinute = settings.reminders.defaultReminderMinute
            val due = ReminderRules.dueDateTime(task, defaultMinute)
            val dueAt = due?.toMillis(zone)
            // A commitment always rings at the time picked for it, whatever the task's own
            // reminders say.
            val committedRing = due?.takeIf { isCommitted && task.dueDate == today }
            val wanted = (ReminderRules.reminderTimes(task, defaultMinute) + listOfNotNull(committedRing)).distinct()
                .associateBy { it.toMillis(zone) }
                .filterKeys { it >= task.remindFrom }
            val rings = taskRings[task.id].orEmpty()
            rings.filter { it.isUntouched && it.remindAt !in wanted }.forEach { dao.delete(it) }
            val set = rings.mapTo(mutableSetOf()) { it.remindAt }
            wanted.forEach { (remindAt, time) ->
                if (remindAt !in set && dao.find(SourceType.TASK, task.id, remindAt) == null) {
                    val ringAt = settings.reminders.quietHours.adjust(time, nag).toMillis(zone)
                    dao.insert(Occurrence(sourceType = SourceType.TASK, sourceId = task.id, dueAt = dueAt, remindAt = remindAt, nextRingAt = ringAt))
                }
            }
        }

        // Habits: today's and tomorrow's reminder times, while they're still needed.
        val habits = db.habits().getAll()
        // Only the entries that decide whether a day still needs reminding, not years of them.
        val entries = db.habits().getAllEntriesSince(HabitHistory.reminderEntriesFrom(today)).groupBy { it.habitId }
        val pauses = db.habits().getAllPauses().groupBy { it.habitId }
        val habitRings = openRings.filter { it.sourceType == SourceType.HABIT }.groupBy { it.sourceId }
        habits.forEach { habit ->
            val history = HabitHistory(habit, entries[habit.id].orEmpty(), pauses[habit.id].orEmpty(), settings.weekStart.day)
            val nag = RingingRules.habitNag(habit, settings)
            val wanted = mutableMapOf<Long, LocalDateTime>()
            if (!habit.archived) {
                listOf(today, today.plusDays(1)).filter(history::needsReminder).forEach { date ->
                    ReminderRules.habitReminderMinutes(habit.reminderMinutes, habit.reminderOffsets).forEach { minute ->
                        val time = date.atStartOfDay().plusMinutes(minute.toLong())
                        val at = time.toMillis(zone)
                        if (at >= habit.remindFrom && at >= now - CATCH_UP_MILLIS) wanted[at] = time
                    }
                }
            }
            val rings = habitRings[habit.id].orEmpty()
            rings.forEach { occurrence ->
                val date = Instant.ofEpochMilli(occurrence.remindAt).atZone(zone).toLocalDate()
                when {
                    habit.archived -> dao.delete(occurrence)
                    date < today -> dao.update(occurrence.closed(OccurrenceState.DROPPED))
                    !history.needsReminder(date) -> dao.update(occurrence.closed(OccurrenceState.DONE))
                    occurrence.isUntouched && !occurrence.adHoc && occurrence.remindAt !in wanted -> dao.delete(occurrence)
                }
            }
            val set = rings.mapTo(mutableSetOf()) { it.remindAt }
            wanted.forEach { (remindAt, time) ->
                if (remindAt !in set && dao.find(SourceType.HABIT, habit.id, remindAt) == null) {
                    val ringAt = settings.reminders.quietHours.adjust(time, nag).toMillis(zone)
                    dao.insert(Occurrence(sourceType = SourceType.HABIT, sourceId = habit.id, dueAt = null, remindAt = remindAt, nextRingAt = ringAt))
                }
            }
        }

        // The morning plan and evening review.
        val routine = settings.routine
        routineRings(context, SourceType.PLAN, routine.planEnabled, routine.planMinute, today, now)
        routineRings(context, SourceType.REVIEW, routine.reviewEnabled, routine.reviewMinute, today, now)
    }

    private suspend fun routineRings(context: Context, type: SourceType, enabled: Boolean, minute: Int, today: LocalDate, now: Long) {
        val dao = AppDatabase.get(context).occurrences()
        val zone = ZoneId.systemDefault()
        val wanted = if (!enabled) emptySet() else listOf(today, today.plusDays(1))
            .map { it.atStartOfDay().plusMinutes(minute.toLong()).toMillis(zone) }
            .filter { it > now - 60_000L }
            .toSet()
        dao.getOpenFor(type, 0).forEach { occurrence ->
            val date = Instant.ofEpochMilli(occurrence.remindAt).atZone(zone).toLocalDate()
            when {
                date < today -> dao.update(occurrence.closed(OccurrenceState.DROPPED))
                occurrence.isUntouched && occurrence.remindAt !in wanted -> dao.delete(occurrence)
            }
        }
        wanted.forEach { at ->
            if (dao.find(type, 0, at) == null) {
                dao.insert(Occurrence(sourceType = type, sourceId = 0, dueAt = null, remindAt = at, nextRingAt = at))
            }
        }
    }

    private val Occurrence.isUntouched: Boolean
        get() = state == OccurrenceState.SCHEDULED && attempt == 0 && snoozesUsed == 0 && focusUntil == null

    private fun Occurrence.closed(state: OccurrenceState) = copy(state = state, nextRingAt = null, sounding = false, focusUntil = null)

    private suspend fun scheduleNext(context: Context) {
        val next = AppDatabase.get(context).occurrences().nextRingAt()
        // Just after midnight, the new day's habit reminders and routine rings get set up.
        val dayRollover = LocalDate.now().plusDays(1).atStartOfDay().plusMinutes(1).toMillis()
        val pending = PendingIntent.getBroadcast(
            context,
            NEXT_ALARM_REQUEST,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_RING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setAlarm(context, minOf(next ?: Long.MAX_VALUE, dayRollover), pending, exactIfAllowed = next != null && next <= dayRollover)
    }

    /** The alarm went off: ring everything due, set each one's follow-up, and move the alarm on. */
    suspend fun ring(context: Context) = withContext(engine) {
        val justRang = mutableSetOf<Long>()
        mutex.withLock {
            generate(context)
            val db = AppDatabase.get(context)
            val dao = db.occurrences()
            val settings = SettingsRepository.current(context)
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val due = dao.getDue(now + BUNDLE_WINDOW_MILLIS)
            val items = resolveNow(context, due, settings).associateBy { it.id }
            due.forEach { occurrence ->
                val item = items[occurrence.id]
                val stillWanted = when (occurrence.sourceType) {
                    SourceType.TASK -> item?.task?.state == TaskState.OPEN
                    SourceType.HABIT -> item?.habit != null && !item.habit.archived &&
                        (occurrence.adHoc || item.history?.needsReminder(item.date) == true)
                    SourceType.PLAN, SourceType.REVIEW -> true
                }
                if (item == null || !stillWanted) {
                    dao.update(occurrence.closed(OccurrenceState.DONE))
                    return@forEach
                }
                val attempt = occurrence.attempt + 1
                // The nag level this ring escalates to, if it does.
                val nag = RingingRules.escalated(item.nag, attempt, settings)
                val maxRings = settings.reminders.maxRings
                if (RingingRules.isCapped(nag, attempt, maxRings)) {
                    // Rung enough: it stops nagging and waits on Today for an answer.
                    dao.update(occurrence.copy(state = OccurrenceState.RINGING, attempt = attempt, nextRingAt = null, sounding = false, focusUntil = null))
                    return@forEach
                }
                val followUp = RingingRules.followUpMinutes(nag, settings.reminders.followUp.minutes, attempt, settings.reminders.escalate, maxRings)
                val nextRing = followUp?.let {
                    val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone).plusMinutes(it.toLong())
                    settings.reminders.quietHours.adjust(at, nag).toMillis(zone)
                }
                dao.update(occurrence.copy(state = OccurrenceState.RINGING, attempt = attempt, nextRingAt = nextRing, sounding = true, focusUntil = null))
                justRang += occurrence.id
            }
            scheduleNext(context)
        }
        ReminderNotifier.refresh(context, justRang)
        // The widgets follow the day's rings, including the midnight rollover, so they need no
        // timer of their own (updatePeriodMillis is 0).
        runCatching { com.wwwescape.habitsreminderstodos.widget.Widgets.refresh(context) }
        Unit
    }

    /** The tasks committed for [day] and not finished yet. */
    private suspend fun committedToday(context: Context, day: LocalDate = LocalDate.now()): Set<Long> =
        AppDatabase.get(context).commitments().getFor(day).filter { it.outcome == null }.map { it.taskId }.toSet()

    private suspend fun resolveNow(context: Context, occurrences: List<Occurrence>, settings: AppSettings): List<RingingItem> {
        val db = AppDatabase.get(context)
        val taskIds = occurrences.filter { it.sourceType == SourceType.TASK }.map { it.sourceId }.toSet()
        val habitIds = occurrences.filter { it.sourceType == SourceType.HABIT }.map { it.sourceId }.toSet()
        val tasks = taskIds.mapNotNull { db.tasks().get(it) }.associateBy { it.id }
        val habits = habitIds.mapNotNull { db.habits().get(it) }.associateBy { it.id }
        val entries = habitIds.flatMap { db.habits().getEntries(it) }
        val pauses = habitIds.flatMap { db.habits().getPauses(it) }
        return RingingRules.resolve(occurrences, tasks, db.lists().getAll().associateBy { it.id }, habits, entries, pauses, settings, committedToday(context))
    }

    /** Everything ringing (sounding or waiting for an answer), with what it's for. */
    suspend fun ringingItems(context: Context): List<RingingItem> =
        resolveNow(context, AppDatabase.get(context).occurrences().getRinging(), SettingsRepository.current(context))

    // Outcomes, and the ways of putting one off.

    /** [proof] is the path of a photo taken for a photo challenge, kept in the history. */
    suspend fun done(context: Context, occurrenceId: Long, proof: String? = null) {
        val occurrence = AppDatabase.get(context).occurrences().get(occurrenceId) ?: return
        // Finished before the focus timer ran out: count only the time actually spent.
        val now = System.currentTimeMillis()
        val until = occurrence.focusUntil
        if (until != null && until > now) {
            AppDatabase.get(context).occurrences().update(occurrence.copy(focusedMillis = (occurrence.focusedMillis - (until - now)).coerceAtLeast(1)))
        }
        if (proof != null) {
            AppDatabase.get(context).events().insert(
                ItemEvent(sourceType = occurrence.sourceType, sourceId = occurrence.sourceId, occurrenceId = occurrenceId, action = EventAction.PROOF, detail = proof),
            )
        }
        when (occurrence.sourceType) {
            SourceType.TASK -> TaskRepository.complete(context, occurrence.sourceId, occurrenceId)
            SourceType.HABIT -> HabitRepository.checkIn(context, occurrence.sourceId, occurrence.date(), amount = null, occurrenceId = occurrenceId)
            SourceType.PLAN, SourceType.REVIEW -> update(
                context,
                listOf(occurrenceId),
                if (occurrence.sourceType == SourceType.PLAN) EventAction.PLANNED else EventAction.REVIEWED,
            ) { it.closed(OccurrenceState.DONE) }
        }
    }

    /** Logs [amount] towards a measurable habit; this ring is answered even if the target isn't
     * reached yet, and the day's later reminders still ring until it is. */
    suspend fun checkIn(context: Context, occurrenceId: Long, amount: Double) {
        val occurrence = AppDatabase.get(context).occurrences().get(occurrenceId) ?: return
        if (occurrence.sourceType != SourceType.HABIT) return
        HabitRepository.checkIn(context, occurrence.sourceId, occurrence.date(), amount, occurrenceId)
    }

    /** Drops a task, or skips a repeating task's instance or a habit's day. */
    suspend fun drop(context: Context, occurrenceId: Long) {
        val occurrence = AppDatabase.get(context).occurrences().get(occurrenceId) ?: return
        when (occurrence.sourceType) {
            SourceType.TASK -> TaskRepository.drop(context, occurrence.sourceId, occurrenceId)
            SourceType.HABIT -> HabitRepository.skip(context, occurrence.sourceId, occurrence.date())
            SourceType.PLAN, SourceType.REVIEW -> update(context, listOf(occurrenceId), EventAction.DROPPED) { it.closed(OccurrenceState.DROPPED) }
        }
    }

    /** An avoid habit slipped today. */
    suspend fun slip(context: Context, occurrenceId: Long) {
        val occurrence = AppDatabase.get(context).occurrences().get(occurrenceId) ?: return
        if (occurrence.sourceType == SourceType.HABIT) HabitRepository.slip(context, occurrence.sourceId, occurrence.date())
    }

    /** Notes an advance notice; the task's later reminders still ring. */
    suspend fun acknowledge(context: Context, occurrenceId: Long) {
        update(context, listOf(occurrenceId), EventAction.ACKNOWLEDGED) { it.closed(OccurrenceState.ACKNOWLEDGED) }
    }

    /** Marks one ring answered without touching its item (a habit's partial check-in). */
    internal suspend fun answer(context: Context, occurrenceId: Long) {
        update(context, listOf(occurrenceId), action = null) { it.closed(OccurrenceState.DONE) }
    }

    /** Rings again at [at]: a real time, picked by the user. */
    suspend fun reschedule(context: Context, occurrenceId: Long, at: LocalDateTime) {
        val db = AppDatabase.get(context)
        val occurrence = db.occurrences().get(occurrenceId) ?: return
        if (occurrence.sourceType == SourceType.TASK) {
            db.tasks().get(occurrence.sourceId)?.let { db.tasks().update(it.copy(rescheduleCount = it.rescheduleCount + 1)) }
        }
        update(context, listOf(occurrenceId), EventAction.RESCHEDULED, detail = at.toString()) {
            it.copy(state = OccurrenceState.SCHEDULED, nextRingAt = at.toMillis(), sounding = false, focusUntil = null)
        }
    }

    /**
     * A reply typed into the notification: done, let go, or a new time ("5pm", "tomorrow 9",
     * "30"). Shows briefly what it understood, in place of the ring.
     */
    suspend fun reply(context: Context, occurrenceId: Long, text: String) {
        val occurrence = AppDatabase.get(context).occurrences().get(occurrenceId) ?: return
        val settings = SettingsRepository.current(context)
        val item = resolveNow(context, listOf(occurrence), settings).firstOrNull()
        val title = item?.let { ringingTitle(context, it) }.orEmpty()
        val now = LocalDateTime.now()
        val echo = when (val reply = ReminderRules.parseReply(text, now, settings.reminders.defaultReminderMinute)) {
            ReminderRules.Reply.Done -> {
                done(context, occurrenceId)
                context.getString(R.string.reply_done)
            }
            ReminderRules.Reply.LetGo -> {
                drop(context, occurrenceId)
                context.getString(R.string.reply_let_go)
            }
            is ReminderRules.Reply.At -> {
                reschedule(context, occurrenceId, reply.time)
                context.getString(
                    R.string.reply_moved,
                    dateTimeText(context, reply.time),
                )
            }
            ReminderRules.Reply.NotUnderstood -> {
                // Put the ring back as it was (the reply box leaves it waiting) and say why.
                ReminderNotifier.refresh(context, justRang = emptySet())
                context.getString(R.string.reply_not_understood)
            }
        }
        ReminderNotifier.showReplyEcho(context, occurrenceId, title, echo)
    }

    /** "Start": a countdown of [minutes], then it rings again to ask "Done?". Started again
     * while a session runs, the session is extended ("Keep going"). */
    suspend fun focus(context: Context, occurrenceId: Long, minutes: Int) {
        val now = System.currentTimeMillis()
        update(context, listOf(occurrenceId), EventAction.FOCUS, detail = minutes.toString()) {
            val until = maxOf(it.focusUntil ?: now, now) + minutes * 60_000L
            it.copy(
                state = OccurrenceState.SCHEDULED,
                nextRingAt = until,
                sounding = false,
                focusUntil = until,
                focusedMillis = it.focusedMillis + minutes * 60_000L,
            )
        }
    }

    /** Starts a focus session on [taskId] straight away, from Today, on its next ring or a new
     * one. Returns the ring's id. */
    suspend fun start(context: Context, taskId: Long, minutes: Int): Long {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        val id = mutex.withLock {
            db.occurrences().getOpenFor(SourceType.TASK, taskId).minByOrNull { it.nextRingAt ?: Long.MAX_VALUE }?.id
                ?: db.occurrences().insert(
                    Occurrence(sourceType = SourceType.TASK, sourceId = taskId, dueAt = null, remindAt = now, nextRingAt = now, adHoc = true),
                )
        }
        focus(context, id, minutes)
        return id
    }

    /** "Stop here": ends a focus session early without finishing. The task waits on Today and
     * comes back at the follow-up. */
    suspend fun stopFocus(context: Context, occurrenceId: Long) {
        val settings = SettingsRepository.current(context)
        val now = System.currentTimeMillis()
        update(context, listOf(occurrenceId), EventAction.CLOSED, detail = "focus") {
            val left = ((it.focusUntil ?: now) - now).coerceAtLeast(0)
            it.copy(
                state = OccurrenceState.RINGING,
                sounding = false,
                focusUntil = null,
                focusedMillis = (it.focusedMillis - left).coerceAtLeast(1),
                nextRingAt = settings.reminders.followUp.minutes?.let { m -> now + m * 60_000L },
            )
        }
    }

    /** Snoozes what still has snoozes left; a relentless reminder out of them keeps ringing. */
    suspend fun snooze(context: Context, occurrenceIds: Collection<Long>) {
        val settings = SettingsRepository.current(context)
        val items = resolveNow(context, occurrenceIds.mapNotNull { AppDatabase.get(context).occurrences().get(it) }, settings)
            .associateBy { it.id }
        val now = System.currentTimeMillis()
        val snoozing = occurrenceIds.filter { items[it]?.canSnooze != false }
        // A snooze puts a task off just like picking a later time does.
        snoozing.mapNotNull { items[it]?.task }.distinctBy { it.id }.forEach { task ->
            AppDatabase.get(context).tasks().get(task.id)?.let { AppDatabase.get(context).tasks().update(it.copy(rescheduleCount = it.rescheduleCount + 1)) }
        }
        update(context, snoozing, EventAction.SNOOZED) {
            val nag = items[it.id]?.nag ?: NagLevel.ALARM
            val minutes = RingingRules.snoozeMinutes(nag, settings.reminders.snooze.minutes, it.snoozesUsed)
            it.copy(state = OccurrenceState.SCHEDULED, nextRingAt = now + minutes * 60_000L, snoozesUsed = it.snoozesUsed + 1, sounding = false)
        }
    }

    /** Silences without an answer: the reminders wait on Today and ring at their follow-up. */
    suspend fun close(context: Context, occurrenceIds: Collection<Long>) {
        update(context, occurrenceIds, EventAction.CLOSED) { it.copy(sounding = false) }
    }

    /** A gentle or persistent notification was swiped away: the same as closing it, unlogged. */
    suspend fun silence(context: Context, occurrenceId: Long) {
        update(context, listOf(occurrenceId), action = null) { it.copy(sounding = false) }
    }

    /** Closes every open ring of an item from [date]'s reminders, e.g. once a habit is done. */
    internal suspend fun closeFor(context: Context, type: SourceType, sourceId: Long, date: LocalDate?, state: OccurrenceState) {
        val db = AppDatabase.get(context)
        mutex.withLock {
            db.occurrences().getOpenFor(type, sourceId)
                .filter { date == null || it.date() == date }
                .forEach { db.occurrences().update(it.closed(state)) }
        }
    }

    /** A place, device, network or unlock trigger fired: ring its item now, if it still needs it. */
    suspend fun fire(context: Context, trigger: ItemTrigger) {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        if (now - trigger.lastFiredAt < TRIGGER_QUIET_MILLIS) return
        val settings = SettingsRepository.current(context)
        val wanted = when (trigger.sourceType) {
            SourceType.TASK -> db.tasks().get(trigger.sourceId)?.state == TaskState.OPEN
            SourceType.HABIT -> db.habits().get(trigger.sourceId)?.let { habit ->
                HabitHistory(habit, db.habits().getEntries(habit.id), db.habits().getPauses(habit.id), settings.weekStart.day)
                    .needsReminder(LocalDate.now())
            } == true
            else -> false
        }
        if (!wanted) return
        db.triggers().update(trigger.copy(lastFiredAt = now))
        val dueAt = if (trigger.sourceType == SourceType.TASK) {
            db.tasks().get(trigger.sourceId)?.let { ReminderRules.dueDateTime(it, settings.reminders.defaultReminderMinute)?.toMillis() }
        } else {
            null
        }
        mutex.withLock {
            if (db.occurrences().find(trigger.sourceType, trigger.sourceId, now) == null) {
                db.occurrences().insert(
                    Occurrence(sourceType = trigger.sourceType, sourceId = trigger.sourceId, dueAt = dueAt, remindAt = now, nextRingAt = now, adHoc = true),
                )
            }
            db.events().insert(ItemEvent(sourceType = trigger.sourceType, sourceId = trigger.sourceId, action = EventAction.TRIGGERED, detail = trigger.kind.name))
        }
        ring(context)
    }

    /** Rings [habitId] at [at] (habit stacking), unless something is already set then. */
    internal suspend fun ringHabitAt(context: Context, habitId: Long, at: Long) {
        val dao = AppDatabase.get(context).occurrences()
        mutex.withLock {
            if (dao.find(SourceType.HABIT, habitId, at) == null) {
                dao.insert(Occurrence(sourceType = SourceType.HABIT, sourceId = habitId, dueAt = null, remindAt = at, nextRingAt = at, adHoc = true))
            }
        }
    }

    private suspend fun update(
        context: Context,
        occurrenceIds: Collection<Long>,
        action: EventAction?,
        detail: String = "",
        change: (Occurrence) -> Occurrence,
    ) = withContext(engine) {
        val db = AppDatabase.get(context)
        mutex.withLock {
            occurrenceIds.forEach { id ->
                val occurrence = db.occurrences().get(id) ?: return@forEach
                if (occurrence.state != OccurrenceState.SCHEDULED && occurrence.state != OccurrenceState.RINGING) return@forEach
                db.occurrences().update(change(occurrence))
                if (action != null) {
                    db.events().insert(ItemEvent(sourceType = occurrence.sourceType, sourceId = occurrence.sourceId, occurrenceId = id, action = action, detail = detail))
                }
            }
            scheduleNext(context)
        }
        ReminderNotifier.refresh(context, justRang = emptySet())
    }

    private fun Occurrence.date(): LocalDate = Instant.ofEpochMilli(remindAt).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Rings the Settings test reminder after [delaySeconds], through a real alarm, so it can
     * be seen as it would appear with the phone locked. */
    fun scheduleTest(context: Context, delaySeconds: Int) {
        val pending = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_TEST),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setAlarm(context, System.currentTimeMillis() + delaySeconds * 1000L, pending)
    }

    /** An alarm-clock alarm when allowed (exact, and honored in Doze), otherwise the best
     * inexact alarm that still fires while idle. The midnight rollover alone needn't be exact. */
    internal fun setAlarm(context: Context, atMillis: Long, operation: PendingIntent, exactIfAllowed: Boolean = true) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (exactIfAllowed && ReminderChannel.canScheduleExact(context)) {
            val show = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), operation)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
        }
    }
}
