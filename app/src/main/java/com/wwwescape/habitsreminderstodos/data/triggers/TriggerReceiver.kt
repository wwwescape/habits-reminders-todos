package com.wwwescape.habitsreminderstodos.data.triggers

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Geofence transitions, Wi-Fi connections and the unlock check, all from the app's own
 * PendingIntents. */
class TriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_GEOFENCE -> {
                        val event = GeofencingEvent.fromIntent(intent)
                        if (event?.hasError() == true) Triggers.forgetGeofences()
                        if (event != null && !event.hasError()) {
                            val arrived = event.geofenceTransition == Geofence.GEOFENCE_TRANSITION_ENTER
                            val left = event.geofenceTransition == Geofence.GEOFENCE_TRANSITION_EXIT
                            if (arrived || left) {
                                event.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }.forEach {
                                    Triggers.onPlace(app, it, arrived)
                                }
                            }
                        }
                    }
                    ACTION_NETWORK -> Triggers.onWifi(app)
                    ACTION_UNLOCK_CHECK -> Triggers.onUnlockCheck(app)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_GEOFENCE = "com.wwwescape.habitsreminderstodos.GEOFENCE"
        const val ACTION_NETWORK = "com.wwwescape.habitsreminderstodos.NETWORK"
        const val ACTION_UNLOCK_CHECK = "com.wwwescape.habitsreminderstodos.UNLOCK_CHECK"

        internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/** A Bluetooth device connected (one of the broadcasts apps may still receive in the manifest). */
class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val address = device?.address ?: return
        val app = context.applicationContext
        val pending = goAsync()
        TriggerReceiver.scope.launch {
            try {
                Triggers.onBluetooth(app, address)
            } finally {
                pending.finish()
            }
        }
    }
}
