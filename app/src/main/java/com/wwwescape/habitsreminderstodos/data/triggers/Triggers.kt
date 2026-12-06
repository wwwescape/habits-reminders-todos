package com.wwwescape.habitsreminderstodos.data.triggers

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.TaskState
import com.wwwescape.habitsreminderstodos.data.db.TriggerKind
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.schedule.ReminderRules.toMillis
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Also remind me when…": arriving at or leaving a place (geofences, on the device), connecting
 * to a Bluetooth device or a Wi-Fi network, and the first unlock after a set time. Each one,
 * when it happens, rings its task or habit through [Reminders.fire].
 */
object Triggers {

    private const val GEOFENCE_REQUEST = 10
    private const val NETWORK_REQUEST = 11
    private const val UNLOCK_REQUEST = 12

    /** How often a pending unlock trigger checks whether the phone has been unlocked yet. */
    private const val UNLOCK_POLL_MILLIS = 5 * 60_000L

    /** How late a place trigger may be told about an arrival or departure. */
    private const val GEOFENCE_RESPONSIVENESS_MILLIS = 2 * 60_000

    fun hasLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION))

    fun hasBluetooth(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(context, Manifest.permission.BLUETOOTH_CONNECT)

    /** Reading the Wi-Fi network's name needs location access on Android 8.1+. */
    fun hasWifi(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** The triggers whose item still needs them: open tasks and active habits. */
    private suspend fun live(context: Context): List<ItemTrigger> {
        val db = AppDatabase.get(context)
        return db.triggers().getAll().filter { trigger ->
            when (trigger.sourceType) {
                SourceType.TASK -> db.tasks().get(trigger.sourceId)?.state == TaskState.OPEN
                SourceType.HABIT -> db.habits().get(trigger.sourceId)?.archived == false
                else -> false
            }
        }
    }

    /** Registers what the live triggers need with the system, and drops what they don't. */
    suspend fun sync(context: Context) {
        val triggers = live(context)
        syncGeofences(context, triggers)
        syncNetwork(context, triggers.any { it.kind == TriggerKind.WIFI })
        syncUnlock(context, triggers.filter { it.kind == TriggerKind.UNLOCK })
    }

    @SuppressLint("MissingPermission")
    private suspend fun syncGeofences(context: Context, triggers: List<ItemTrigger>) {
        val client = LocationServices.getGeofencingClient(context)
        val pending = geofenceIntent(context)
        client.removeGeofences(pending)
        if (!hasLocation(context)) return
        val placeIds = triggers.filter { it.kind == TriggerKind.ARRIVE || it.kind == TriggerKind.LEAVE }.mapNotNull { it.value.toLongOrNull() }.toSet()
        if (placeIds.isEmpty()) return
        val places = AppDatabase.get(context).triggers().getPlaces().filter { it.id in placeIds }
        if (places.isEmpty()) return
        val fences = places.take(100).map { place ->
            Geofence.Builder()
                .setRequestId(place.id.toString())
                .setCircularRegion(place.latitude, place.longitude, place.radiusMeters.coerceAtLeast(100).toFloat())
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                // Lets Play services batch location checks instead of watching closely: a big
                // battery saving, for at most a couple of minutes' delay on arriving or leaving.
                .setNotificationResponsiveness(GEOFENCE_RESPONSIVENESS_MILLIS)
                .build()
        }
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(0)
            .addGeofences(fences)
            .build()
        client.addGeofences(request, pending)
    }

    private fun geofenceIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            GEOFENCE_REQUEST,
            Intent(context, TriggerReceiver::class.java).setAction(TriggerReceiver.ACTION_GEOFENCE),
            // Mutable: Play services adds the geofence event to it.
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
        )

    private fun networkIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            NETWORK_REQUEST,
            Intent(context, TriggerReceiver::class.java).setAction(TriggerReceiver.ACTION_NETWORK),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
        )

    private fun syncNetwork(context: Context, wanted: Boolean) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val pending = networkIntent(context)
        runCatching { manager.unregisterNetworkCallback(pending) }
        if (!wanted) return
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching { manager.registerNetworkCallback(request, pending) }
    }

    /** Sets a check for the next unlock trigger's time today or tomorrow. */
    private suspend fun syncUnlock(context: Context, triggers: List<ItemTrigger>) {
        val pending = PendingIntent.getBroadcast(
            context,
            UNLOCK_REQUEST,
            Intent(context, TriggerReceiver::class.java).setAction(TriggerReceiver.ACTION_UNLOCK_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val waiting = triggers.filter { isUnlockDue(it, now) }
        val next = if (waiting.isNotEmpty()) {
            now + UNLOCK_POLL_MILLIS
        } else {
            triggers.flatMap { t ->
                val minute = t.value.toIntOrNull() ?: return@flatMap emptyList()
                listOf(today, today.plusDays(1)).map { it.atStartOfDay().plusMinutes(minute.toLong()).toMillis() }
            }.filter { it > now }.minOrNull()
        }
        if (next == null) {
            context.getSystemService(android.app.AlarmManager::class.java).cancel(pending)
        } else {
            // A non-waking alarm: an unlock can only happen with the phone awake, so there is no
            // point waking a sleeping phone to check. It's delivered as soon as the phone wakes.
            context.getSystemService(android.app.AlarmManager::class.java)
                .set(android.app.AlarmManager.RTC, next, pending)
        }
    }

    /** Its time has passed today, and it hasn't rung yet today. */
    private fun isUnlockDue(trigger: ItemTrigger, now: Long): Boolean {
        val minute = trigger.value.toIntOrNull() ?: return false
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val at = today.atStartOfDay().plusMinutes(minute.toLong()).toMillis(zone)
        val firedToday = Instant.ofEpochMilli(trigger.lastFiredAt).atZone(zone).toLocalDate() == today
        return now >= at && !firedToday
    }

    private fun isUnlocked(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    // What fired.

    suspend fun onPlace(context: Context, placeId: Long, arrived: Boolean) {
        val kind = if (arrived) TriggerKind.ARRIVE else TriggerKind.LEAVE
        live(context).filter { it.kind == kind && it.value == placeId.toString() }.forEach { Reminders.fire(context, it) }
    }

    suspend fun onBluetooth(context: Context, address: String) {
        live(context).filter { it.kind == TriggerKind.BLUETOOTH && it.value.equals(address, ignoreCase = true) }
            .forEach { Reminders.fire(context, it) }
    }

    suspend fun onWifi(context: Context) {
        val ssid = currentSsid(context) ?: return
        live(context).filter { it.kind == TriggerKind.WIFI && it.value.equals(ssid, ignoreCase = false) }
            .forEach { Reminders.fire(context, it) }
    }

    suspend fun onUnlockCheck(context: Context) {
        val now = System.currentTimeMillis()
        val due = live(context).filter { it.kind == TriggerKind.UNLOCK && isUnlockDue(it, now) }
        if (due.isNotEmpty() && isUnlocked(context)) {
            due.forEach { trigger ->
                Reminders.fire(context, trigger)
                // Counts as today's ring even if the item didn't need it, so it stops checking.
                AppDatabase.get(context).triggers().update(trigger.copy(lastFiredAt = now))
            }
        }
        syncUnlock(context, live(context).filter { it.kind == TriggerKind.UNLOCK })
    }

    /** The connected Wi-Fi network's name, without quotes, if it can be read. */
    @Suppress("DEPRECATION")
    fun currentSsid(context: Context): String? {
        if (!hasWifi(context)) return null
        val info = context.getSystemService(WifiManager::class.java)?.connectionInfo ?: return null
        return info.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }
}
