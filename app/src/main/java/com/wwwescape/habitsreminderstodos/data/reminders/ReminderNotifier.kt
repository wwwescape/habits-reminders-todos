package com.wwwescape.habitsreminderstodos.data.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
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
    private const val ALARM_ID = 1
    private const val TEST_ID = 2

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
            val fullScreen = SettingsRepository.current(context).reminders.fullScreen
            val alarms = sounding.filter { it.nag.isAlarm }
            if (alarms.isNotEmpty()) {
                val alert = alarms.any { it.occurrence.id in justRang }
                manager.notify(TAG_ALARM, ALARM_ID, alarmNotification(context, alarms, alert, fullScreen))
                showing += TAG_ALARM to ALARM_ID
            }
            // Focus timers counting down.
            val now = System.currentTimeMillis()
            AppDatabase.get(context).occurrences().getFocusing(now).forEach { occurrence ->
                val id = occurrence.id.toInt()
                val title = titleFor(context, occurrence.sourceType, occurrence.sourceId)
                manager.notify(TAG_FOCUS, id, focusNotification(context, title, occurrence.focusUntil ?: now))
                showing += TAG_FOCUS to id
            }
            sounding.filter { !it.nag.isAlarm }.forEach { item ->
                val id = item.occurrence.id.toInt()
                manager.notify(TAG_ITEM, id, itemNotification(context, item, alert = item.occurrence.id in justRang))
                showing += TAG_ITEM to id
            }
        }
        manager.activeNotifications
            .filter { (it.tag == TAG_ALARM || it.tag == TAG_ITEM || it.tag == TAG_FOCUS) && (it.tag to it.id) !in showing }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun alarmNotification(context: Context, items: List<RingingItem>, alert: Boolean, fullScreen: Boolean): Notification {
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
        if (single != null && single.canAnswerFromNotification()) {
            builder.addAction(0, context.getString(R.string.action_done), action(context, ReminderReceiver.ACTION_DONE, ids))
        }
        if (items.any { it.canSnooze }) {
            builder.addAction(0, context.getString(R.string.action_snooze), action(context, ReminderReceiver.ACTION_SNOOZE, ids))
        }
        // FLAG_INSISTENT: the channel's sound repeats for as long as the notification is up.
        return builder.build().apply { flags = flags or Notification.FLAG_INSISTENT }
    }

    private fun itemNotification(context: Context, item: RingingItem, alert: Boolean): Notification {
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
            builder.addAction(0, context.getString(R.string.action_snooze), action(context, ReminderReceiver.ACTION_SNOOZE, ids))
        }
        return builder.build()
    }

    /** Done straight from the notification: not for advance notices, challenges, or the plan
     * and review, which need their own screen. */
    private fun RingingItem.canAnswerFromNotification(): Boolean =
        !occurrence.isAdvanceNotice && challenge == Challenge.NONE && (type == SourceType.TASK || type == SourceType.HABIT)

    private fun focusNotification(context: Context, title: String, until: Long): Notification =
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
