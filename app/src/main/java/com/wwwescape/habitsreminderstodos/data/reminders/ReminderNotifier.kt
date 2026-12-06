package com.wwwescape.habitsreminderstodos.data.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.ui.alarm.AlarmActivity
import com.wwwescape.habitsreminderstodos.util.ringingDetail
import com.wwwescape.habitsreminderstodos.util.ringingTitle

/**
 * Keeps the notifications in step with what's ringing. Alarm-level reminders share one
 * notification that rings on the alarm volume until answered and opens [AlarmActivity] full
 * screen; gentle and persistent ones each get a heads-up of their own. Every one opens
 * [AlarmActivity], where it gets its answer.
 */
object ReminderNotifier {

    private const val TAG_ALARM = "alarm"
    private const val TAG_ITEM = "item"
    private const val TAG_TEST = "test"
    private const val TAG_FOCUS = "focus"
    private const val TAG_SUMMARY = "summary"
    private const val TAG_REPLY = "reply"
    private const val ALARM_ID = 1
    private const val TEST_ID = 2
    private const val SUMMARY_ID = 3

    /** Gentle and persistent rings that sound together fold into one group. */
    private const val GROUP_RINGS = "com.wwwescape.habitsreminderstodos.RINGS"

    /** How long the "Moved to Fri 9:00" echo of a reply stays up. */
    private const val ECHO_MILLIS = 6_000L

    /**
     * Shows everything sounding and takes down anything that no longer is. Rings in [justRang]
     * alert (sound, vibration, full screen); the rest update quietly.
     */
    suspend fun refresh(context: Context, justRang: Set<Long>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val sounding = Reminders.ringingItems(context).filter { it.occurrence.sounding }
        val showing = mutableSetOf<Pair<String, Int>>()
        if (ReminderChannel.canNotify(context)) {
            ReminderChannel.ensureChannel(context)
            val reminders = SettingsRepository.current(context).reminders
            val alarms = sounding.filter { it.nag.isAlarm }
            if (alarms.isNotEmpty()) {
                val alert = alarms.any { it.occurrence.id in justRang }
                manager.notify(TAG_ALARM, ALARM_ID, alarmNotification(context, alarms, alert, reminders.fullScreen, reminders.startMinutes, reminders.snooze.minutes))
                showing += TAG_ALARM to ALARM_ID
            }
            // Focus timers counting down.
            val now = System.currentTimeMillis()
            AppDatabase.get(context).occurrences().getFocusing(now).forEach { occurrence ->
                val id = occurrence.id.toInt()
                val title = titleFor(context, occurrence.sourceType, occurrence.sourceId)
                manager.notify(TAG_FOCUS, id, focusNotification(context, title, occurrence.id, occurrence.focusUntil ?: now))
                showing += TAG_FOCUS to id
            }
            val nudges = sounding.filter { !it.nag.isAlarm }
            val snoozeMinutes = reminders.snooze.minutes
            nudges.forEach { item ->
                val id = item.occurrence.id.toInt()
                manager.notify(TAG_ITEM, id, itemNotification(context, item, alert = item.occurrence.id in justRang, snoozeMinutes))
                showing += TAG_ITEM to id
            }
            // Several at once read as one stack, like a single message listing them.
            if (nudges.size > 1) {
                manager.notify(TAG_SUMMARY, SUMMARY_ID, summaryNotification(context, nudges))
                showing += TAG_SUMMARY to SUMMARY_ID
            }
        }
        manager.activeNotifications
            .filter { (it.tag == TAG_ALARM || it.tag == TAG_ITEM || it.tag == TAG_FOCUS || it.tag == TAG_SUMMARY) && (it.tag to it.id) !in showing }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun alarmNotification(
        context: Context,
        items: List<RingingItem>,
        alert: Boolean,
        fullScreen: Boolean,
        startMinutes: Int,
        snoozeMinutes: Int,
    ): Notification {
        val open = openIntent(context)
        val title = if (items.size == 1) ringingTitle(context, items.first()) else context.getString(R.string.notification_title_many, items.size)
        val lines = items.map { item ->
            listOfNotNull(ringingTitle(context, item).takeIf { items.size > 1 }, ringingDetail(context, item)).joinToString(" · ")
        }
        val channel = if (items.any { it.nag == NagLevel.RELENTLESS }) ReminderChannel.RELENTLESS_CHANNEL_ID else ReminderChannel.CHANNEL_ID
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(lines.joinToString(", "))
            .setStyle(NotificationCompat.InboxStyle().also { style -> lines.forEach(style::addLine) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(!alert)
            .setContentIntent(open)
        if (fullScreen) builder.setFullScreenIntent(open, true)
        val ids = items.map { it.occurrence.id }.toLongArray()
        val single = items.singleOrNull()
        when {
            // A task asks to be started, not ticked: Start opens the focus screen.
            single != null && single.type == SourceType.TASK && !single.afterFocus && !single.occurrence.isAdvanceNotice -> builder.addAction(
                0,
                context.getString(R.string.action_start_minutes, startMinutes),
                PendingIntent.getActivity(
                    context,
                    single.occurrence.id.toInt(),
                    AlarmActivity.startIntent(context, single.occurrence.id, startMinutes),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            single != null && single.canAnswerFromNotification() ->
                builder.addAction(0, context.getString(R.string.action_done), action(context, ReminderReceiver.ACTION_DONE, ids))
        }
        if (items.any { it.canSnooze }) {
            builder.addAction(0, snoozeLabel(context, items, snoozeMinutes), action(context, ReminderReceiver.ACTION_SNOOZE, ids))
        }
        if (single != null && single.canReply()) builder.addAction(replyAction(context, single.occurrence.id))
        // FLAG_INSISTENT: the channel's sound repeats for as long as the notification is up, unless
        // everything in it has gone unanswered for so long that nobody can be there.
        val insistent = items.any { !RingingRules.isUnattended(it.occurrence.attempt) }
        return builder.build().apply { if (insistent) flags = flags or Notification.FLAG_INSISTENT }
    }

    private fun itemNotification(context: Context, item: RingingItem, alert: Boolean, snoozeMinutes: Int): Notification {
        val ids = longArrayOf(item.occurrence.id)
        val text = ringingDetail(context, item).orEmpty()
        val builder = NotificationCompat.Builder(context, ReminderChannel.NUDGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(ringingTitle(context, item))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(!alert)
            .setAutoCancel(false)
            .setContentIntent(openIntent(context))
            .setGroup(GROUP_RINGS)
            // Swiped away: it waits on Today, and a persistent one comes back at its follow-up.
            .setDeleteIntent(action(context, ReminderReceiver.ACTION_SILENCE, ids))
        val notes = item.task?.notes ?: item.habit?.notes
        if (!notes.isNullOrBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText("$text\n$notes"))
        }
        when {
            item.occurrence.isAdvanceNotice ->
                builder.addAction(0, context.getString(R.string.action_got_it), action(context, ReminderReceiver.ACTION_ACKNOWLEDGE, ids))
            item.habit?.type == HabitType.MEASURABLE && item.challenge == Challenge.NONE ->
                builder.addAction(0, context.getString(R.string.action_plus_one), action(context, ReminderReceiver.ACTION_PLUS_ONE, ids))
            item.canAnswerFromNotification() ->
                builder.addAction(0, context.getString(R.string.action_done), action(context, ReminderReceiver.ACTION_DONE, ids))
        }
        if (item.canSnooze) {
            builder.addAction(0, context.getString(R.string.action_snooze_minutes, snoozeMinutes), action(context, ReminderReceiver.ACTION_SNOOZE, ids))
        }
        if (item.canReply()) builder.addAction(replyAction(context, item.occurrence.id))
        return builder.build()
    }

    private fun summaryNotification(context: Context, items: List<RingingItem>): Notification {
        val lines = items.map { ringingTitle(context, it) }
        return NotificationCompat.Builder(context, ReminderChannel.NUDGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.notification_title_many, items.size))
            .setContentText(lines.joinToString(", "))
            .setStyle(NotificationCompat.InboxStyle().also { style -> lines.forEach(style::addLine) })
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP_RINGS)
            .setGroupSummary(true)
            // The rings in it alert; the stack itself never does.
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setContentIntent(openIntent(context))
            .build()
    }

    /** "+10 min", or plain Snooze when relentless snoozes shrink each time. */
    private fun snoozeLabel(context: Context, items: List<RingingItem>, snoozeMinutes: Int): String =
        if (items.any { it.nag == NagLevel.RELENTLESS }) {
            context.getString(R.string.action_snooze)
        } else {
            context.getString(R.string.action_snooze_minutes, snoozeMinutes)
        }

    /** Typing an answer into the notification: "5pm", "tomorrow 9", "done", "drop". Not for
     * challenges, which need their own screen, nor relentless rings, which a word can't put off. */
    private fun RingingItem.canReply(): Boolean =
        !occurrence.isAdvanceNotice && challenge == Challenge.NONE && nag != NagLevel.RELENTLESS &&
            (type == SourceType.TASK || type == SourceType.HABIT)

    private fun replyAction(context: Context, occurrenceId: Long): NotificationCompat.Action {
        val input = RemoteInput.Builder(ReminderReceiver.EXTRA_REPLY)
            .setLabel(context.getString(R.string.reply_hint))
            .build()
        // Mutable so the system can add the typed text; the intent is explicit, to our own
        // unexported receiver.
        val intent = PendingIntent.getBroadcast(
            context,
            occurrenceId.toInt(),
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_REPLY)
                .setData(Uri.parse("hrt://rings/$occurrenceId/reply"))
                .putExtra(ReminderReceiver.EXTRA_OCCURRENCES, longArrayOf(occurrenceId)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        return NotificationCompat.Action.Builder(0, context.getString(R.string.action_reply), intent)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .build()
    }

    /** What a typed reply did, shown briefly in place of the ring: "Moved to Fri 9:00". */
    fun showReplyEcho(context: Context, occurrenceId: Long, title: String, text: String) {
        if (!ReminderChannel.canNotify(context)) return
        val notification = NotificationCompat.Builder(context, ReminderChannel.NUDGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(ECHO_MILLIS)
            .setContentIntent(openIntent(context))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(TAG_REPLY, occurrenceId.toInt(), notification)
    }

    /** Done straight from the notification: not for advance notices, challenges, or the plan
     * and review, which need their own screen. */
    private fun RingingItem.canAnswerFromNotification(): Boolean =
        !occurrence.isAdvanceNotice && challenge == Challenge.NONE && (type == SourceType.TASK || type == SourceType.HABIT)

    private fun focusNotification(context: Context, title: String, occurrenceId: Long, until: Long): Notification =
        NotificationCompat.Builder(context, ReminderChannel.FOCUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.focus_running, title))
            .setContentText(context.getString(R.string.focus_running_body))
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(until)
            .setShowWhen(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openIntent(context))
            .addAction(0, context.getString(R.string.action_done), action(context, ReminderReceiver.ACTION_DONE, longArrayOf(occurrenceId)))
            .build()

    private suspend fun titleFor(context: Context, type: SourceType, sourceId: Long): String {
        val db = AppDatabase.get(context)
        return when (type) {
            SourceType.TASK -> db.tasks().get(sourceId)?.title
            SourceType.HABIT -> db.habits().get(sourceId)?.name
            SourceType.PLAN -> context.getString(R.string.plan_title)
            SourceType.REVIEW -> context.getString(R.string.review_title)
        }.orEmpty()
    }

    /** The test reminder from Settings: the alarm notification for a sample task, with sound,
     * full screen and all, and nothing stored. Its one action stops it. */
    fun showTest(context: Context, fullScreen: Boolean) {
        if (!ReminderChannel.canNotify(context)) return
        ReminderChannel.ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            TEST_ID,
            AlarmActivity.testIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            context,
            TEST_ID,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_TEST_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, ReminderChannel.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.test_task_title))
            .setContentText(context.getString(R.string.test_task_body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_stop), stop)
        if (fullScreen) builder.setFullScreenIntent(open, true)
        val notification = builder.build().apply { flags = flags or Notification.FLAG_INSISTENT }
        context.getSystemService(NotificationManager::class.java).notify(TAG_TEST, TEST_ID, notification)
    }

    fun cancelTest(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(TAG_TEST, TEST_ID)
    }

    private fun openIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            ALARM_ID,
            AlarmActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** One PendingIntent per action and set of rings, told apart by its data URI. */
    private fun action(context: Context, action: String, occurrenceIds: LongArray): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("hrt://rings/${occurrenceIds.joinToString("-")}/$action"))
                .putExtra(ReminderReceiver.EXTRA_OCCURRENCES, occurrenceIds),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
