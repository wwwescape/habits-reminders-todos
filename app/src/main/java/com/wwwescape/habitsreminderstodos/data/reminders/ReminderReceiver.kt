package com.wwwescape.habitsreminderstodos.data.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The alarm going off, the notifications' buttons, and the Settings test reminder. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val ids = intent.getLongArrayExtra(EXTRA_OCCURRENCES)?.toList().orEmpty()
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_RING -> Reminders.ring(app)
                    ACTION_DONE -> ids.forEach { Reminders.done(app, it) }
                    ACTION_ACKNOWLEDGE -> ids.forEach { Reminders.acknowledge(app, it) }
                    ACTION_PLUS_ONE -> ids.forEach { Reminders.checkIn(app, it, 1.0) }
                    ACTION_SNOOZE -> Reminders.snooze(app, ids)
                    ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(EXTRA_REPLY)?.toString().orEmpty()
                        ids.firstOrNull()?.let { Reminders.reply(app, it, text) }
                    }
                    ACTION_SILENCE -> ids.forEach { Reminders.silence(app, it) }
                    ACTION_TEST -> ReminderNotifier.showTest(app, SettingsRepository.current(app).reminders.fullScreen)
                    ACTION_TEST_STOP -> ReminderNotifier.cancelTest(app)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_RING = "com.wwwescape.habitsreminderstodos.RING"
        const val ACTION_DONE = "com.wwwescape.habitsreminderstodos.DONE"
        const val ACTION_ACKNOWLEDGE = "com.wwwescape.habitsreminderstodos.ACKNOWLEDGE"
        const val ACTION_PLUS_ONE = "com.wwwescape.habitsreminderstodos.PLUS_ONE"
        const val ACTION_SNOOZE = "com.wwwescape.habitsreminderstodos.SNOOZE"
        const val ACTION_SILENCE = "com.wwwescape.habitsreminderstodos.SILENCE"
        const val ACTION_REPLY = "com.wwwescape.habitsreminderstodos.REPLY"
        const val ACTION_TEST = "com.wwwescape.habitsreminderstodos.TEST"
        const val ACTION_TEST_STOP = "com.wwwescape.habitsreminderstodos.TEST_STOP"

        const val EXTRA_OCCURRENCES = "occurrences"
        const val EXTRA_REPLY = "reply"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/** Alarms don't survive a reboot, an app update or a clock change, so set them up again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Reminders.sync(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
