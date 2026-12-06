package com.wwwescape.habitsreminderstodos.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.Place
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.TriggerKind
import com.wwwescape.habitsreminderstodos.data.triggers.Triggers
import com.wwwescape.habitsreminderstodos.util.formatMinute

fun triggerIcon(kind: TriggerKind): ImageVector = when (kind) {
    TriggerKind.ARRIVE, TriggerKind.LEAVE -> Icons.Rounded.Place
    TriggerKind.BLUETOOTH -> Icons.Rounded.Bluetooth
    TriggerKind.WIFI -> Icons.Rounded.Wifi
    TriggerKind.UNLOCK -> Icons.Rounded.LockOpen
}

@Composable
fun triggerText(trigger: ItemTrigger, places: List<Place>): String {
    val context = LocalContext.current
    return when (trigger.kind) {
        TriggerKind.ARRIVE -> stringResource(R.string.trigger_arrive, places.find { it.id.toString() == trigger.value }?.name ?: trigger.label)
        TriggerKind.LEAVE -> stringResource(R.string.trigger_leave, places.find { it.id.toString() == trigger.value }?.name ?: trigger.label)
        TriggerKind.BLUETOOTH -> stringResource(R.string.trigger_bluetooth, trigger.label.ifBlank { trigger.value })
        TriggerKind.WIFI -> stringResource(R.string.trigger_wifi, trigger.value)
        TriggerKind.UNLOCK -> stringResource(R.string.trigger_unlock, formatMinute(context, trigger.value.toIntOrNull() ?: 0))
    }
}

/**
 * "Also remind me when…": the item's triggers as chips, and a way to add more. Asks for what
 * each kind needs (location, nearby devices) when it's added, not before.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerEditor(
    triggers: List<ItemTrigger>,
    places: List<Place>,
    onChange: (List<ItemTrigger>) -> Unit,
    onManagePlaces: () -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        triggers.forEach { trigger ->
            InputChip(
                selected = false,
                onClick = { onChange(triggers - trigger) },
                leadingIcon = { Icon(triggerIcon(trigger.kind), contentDescription = null) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_trigger)) },
                label = { Text(triggerText(trigger, places)) },
            )
        }
        AssistChip(
            onClick = { adding = true },
            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            label = { Text(stringResource(R.string.action_add_trigger)) },
        )
    }
    if (adding) {
        AddTriggerDialog(
            places = places,
            onDismiss = { adding = false },
            onAdd = {
                adding = false
                onChange(triggers + it)
            },
            onManagePlaces = {
                adding = false
                onManagePlaces()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
private fun AddTriggerDialog(
    places: List<Place>,
    onDismiss: () -> Unit,
    onAdd: (ItemTrigger) -> Unit,
    onManagePlaces: () -> Unit,
) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(TriggerKind.ARRIVE) }
    var placeId by remember { mutableStateOf(places.firstOrNull()?.id) }
    var ssid by remember { mutableStateOf("") }
    var minute by remember { mutableStateOf(8 * 60) }
    var pickingTime by remember { mutableStateOf(false) }
    var device by remember { mutableStateOf<Pair<String, String>?>(null) }
    var permissionTick by remember { mutableStateOf(0) }

    val fineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissionTick++ }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionTick++ }
    val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionTick++ }

    // Read again whenever a permission answer comes back.
    val hasLocation = remember(permissionTick) { Triggers.hasLocation(context) }
    val hasFine = remember(permissionTick) { Triggers.hasWifi(context) }
    val hasBluetooth = remember(permissionTick) { Triggers.hasBluetooth(context) }
    val bonded = remember(permissionTick, hasBluetooth) {
        if (!hasBluetooth) emptyList() else runCatching {
            context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
                .map { (it.name ?: it.address) to it.address }
        }.getOrDefault(emptyList())
    }

    fun requestLocation(background: Boolean) {
        if (!hasFine) {
            fineLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (background && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    val ready = when (kind) {
        TriggerKind.ARRIVE, TriggerKind.LEAVE -> hasLocation && placeId != null
        TriggerKind.BLUETOOTH -> hasBluetooth && device != null
        TriggerKind.WIFI -> ssid.isNotBlank()
        TriggerKind.UNLOCK -> true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.title_add_trigger)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TriggerKind.ARRIVE to R.string.trigger_kind_arrive,
                        TriggerKind.LEAVE to R.string.trigger_kind_leave,
                        TriggerKind.BLUETOOTH to R.string.trigger_kind_bluetooth,
                        TriggerKind.WIFI to R.string.trigger_kind_wifi,
                        TriggerKind.UNLOCK to R.string.trigger_kind_unlock,
                    ).forEach { (k, label) ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            leadingIcon = { Icon(triggerIcon(k), contentDescription = null) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                when (kind) {
                    TriggerKind.ARRIVE, TriggerKind.LEAVE -> {
                        if (!hasLocation) {
                            Hint(stringResource(R.string.trigger_location_needed))
                            OutlinedButton(onClick = { requestLocation(background = true) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (hasFine) R.string.action_allow_all_the_time else R.string.action_allow_location))
                            }
                        }
                        if (places.isEmpty()) {
                            Hint(stringResource(R.string.trigger_no_places))
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                places.forEach { place ->
                                    FilterChip(selected = placeId == place.id, onClick = { placeId = place.id }, label = { Text(place.name) })
                                }
                            }
                        }
                        TextButton(onClick = onManagePlaces) { Text(stringResource(R.string.action_manage_places)) }
                    }
                    TriggerKind.BLUETOOTH -> {
                        if (!hasBluetooth) {
                            Hint(stringResource(R.string.trigger_bluetooth_needed))
                            OutlinedButton(
                                onClick = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.action_allow_nearby)) }
                        } else if (bonded.isEmpty()) {
                            Hint(stringResource(R.string.trigger_no_devices))
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                bonded.forEach { d ->
                                    FilterChip(selected = device == d, onClick = { device = d }, label = { Text(d.first) })
                                }
                            }
                        }
                    }
                    TriggerKind.WIFI -> {
                        OutlinedTextField(
                            value = ssid,
                            onValueChange = { ssid = it },
                            label = { Text(stringResource(R.string.field_wifi_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (hasFine) {
                            TextButton(onClick = { Triggers.currentSsid(context)?.let { ssid = it } }) {
                                Text(stringResource(R.string.action_use_current_wifi))
                            }
                        } else {
                            Hint(stringResource(R.string.trigger_wifi_needs_location))
                            OutlinedButton(onClick = { requestLocation(background = false) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.action_allow_location))
                            }
                        }
                    }
                    TriggerKind.UNLOCK -> {
                        Hint(stringResource(R.string.trigger_unlock_hint))
                        OutlinedButton(onClick = { pickingTime = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(formatMinute(context, minute))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                val trigger = when (kind) {
                    TriggerKind.ARRIVE, TriggerKind.LEAVE -> ItemTrigger(
                        sourceType = SourceType.TASK, sourceId = 0, kind = kind, value = placeId.toString(),
                        label = places.find { it.id == placeId }?.name.orEmpty(),
                    )
                    TriggerKind.BLUETOOTH -> ItemTrigger(sourceType = SourceType.TASK, sourceId = 0, kind = kind, value = device!!.second, label = device!!.first)
                    TriggerKind.WIFI -> ItemTrigger(sourceType = SourceType.TASK, sourceId = 0, kind = kind, value = ssid.trim())
                    TriggerKind.UNLOCK -> ItemTrigger(sourceType = SourceType.TASK, sourceId = 0, kind = kind, value = minute.toString())
                }
                onAdd(trigger)
            }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (pickingTime) {
        TimeDialog(initialMinute = minute, onDismiss = { pickingTime = false }, onConfirm = {
            pickingTime = false
            minute = it
        })
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
