package com.wwwescape.habitsreminderstodos.data.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.wwwescape.habitsreminderstodos.R

/** The reminder channels and what reminders need from the system. */
object ReminderChannel {

    /** Alarm-level reminders: alarm volume, repeated until answered. A channel's sound can't be
     * changed once created, so a new sound needs a new channel id. */
    const val CHANNEL_ID = "reminders_alarm"

    /** Gentle and persistent reminders: a heads-up with one chime, on the notification volume. */
    const val NUDGE_CHANNEL_ID = "reminders_nudge"

    /** Relentless reminders: the alarm sound with a harder, longer vibration. */
    const val RELENTLESS_CHANNEL_ID = "reminders_relentless"

    /** Running focus timers: a silent, ongoing countdown. */
    const val FOCUS_CHANNEL_ID = "focus_timer"

    /** The bundled reminder sound, res/raw/reminder_chime.ogg ("Musical reveal", Mixkit). */
    private const val SOUND_NAME = "reminder_chime"

    /** Credit for the bundled sound. The Mixkit license needs no attribution; it's given anyway. */
    const val SOUND_CREDIT_SOURCE = "Mixkit"
    const val SOUND_CREDIT_SOURCE_URL = "https://mixkit.co/free-sound-effects/"

    private fun soundUri(context: Context): Uri =
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/$SOUND_NAME")

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(NUDGE_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    NUDGE_CHANNEL_ID,
                    context.getString(R.string.notification_channel_nudges),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_nudges_description)
                    setSound(
                        soundUri(context),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (manager.getNotificationChannel(FOCUS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(FOCUS_CHANNEL_ID, context.getString(R.string.notification_channel_focus), NotificationManager.IMPORTANCE_LOW).apply {
                    description = context.getString(R.string.notification_channel_focus_description)
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (manager.getNotificationChannel(RELENTLESS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(RELENTLESS_CHANNEL_ID, context.getString(R.string.notification_channel_relentless), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.notification_channel_relentless_description)
                    setSound(
                        soundUri(context),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 1000, 300, 1000, 300, 1000)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_reminders_description)
            // Repeated until answered (the notification will be FLAG_INSISTENT), on the alarm
            // volume. Addressed by name: the channel stores this URI, and a numeric resource id
            // can change between app versions.
            setSound(
                soundUri(context),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canUseFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
