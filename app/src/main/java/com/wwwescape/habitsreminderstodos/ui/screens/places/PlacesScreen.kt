package com.wwwescape.habitsreminderstodos.ui.screens.places

import android.Manifest
import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Place
import com.wwwescape.habitsreminderstodos.data.triggers.Triggers
import com.wwwescape.habitsreminderstodos.ui.components.EmptyStateNotice
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import kotlinx.coroutines.launch
import java.util.Locale

/** The places that "arrive at" and "leave" triggers use: home, work, the gym. */
@Composable
fun PlacesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.get(context).triggers() }
    val places by remember { dao.observePlaces() }.collectAsState(initial = null)
    var editing by remember { mutableStateOf<Place?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        ReadableWidth {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hint") {
                    Text(stringResource(R.string.places_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (places?.isEmpty() == true) {
                    item(key = "empty") {
                        EmptyStateNotice(
                            title = stringResource(R.string.empty_places_title),
                            body = stringResource(R.string.empty_places_body),
                            icon = Icons.Rounded.Place,
                        )
                    }
                }
                items(places.orEmpty(), key = { it.id }) { place ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth().clickable { editing = place },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                            Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(place.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(R.string.place_detail, coordinates(place.latitude, place.longitude), place.radiusMeters),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Place(name = "", latitude = 0.0, longitude = 0.0) },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_new_place)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { place ->
        PlaceDialog(
            initial = place,
            onDismiss = { editing = null },
            onSave = { saved ->
                editing = null
                scope.launch {
                    if (saved.id == 0L) dao.insertPlace(saved) else dao.updatePlace(saved)
                    runCatching { Triggers.sync(context.applicationContext) }
                }
            },
            onDelete = if (place.id != 0L) {
                {
                    editing = null
                    scope.launch {
                        dao.deleteForPlace(place.id.toString())
                        dao.deletePlace(place)
                        runCatching { Triggers.sync(context.applicationContext) }
                    }
                }
            } else {
                null
            },
        )
    }
}

private fun coordinates(lat: Double, lng: Double) = String.format(Locale.US, "%.5f, %.5f", lat, lng)

/** A place: its name, where it is (here, or typed), and how close counts as "there". */
@SuppressLint("MissingPermission")
@Composable
private fun PlaceDialog(initial: Place, onDismiss: () -> Unit, onSave: (Place) -> Unit, onDelete: (() -> Unit)?) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var lat by remember { mutableStateOf(if (initial.id == 0L) "" else initial.latitude.toString()) }
    var lng by remember { mutableStateOf(if (initial.id == 0L) "" else initial.longitude.toString()) }
    var radius by remember { mutableStateOf(initial.radiusMeters.toFloat()) }
    var locating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.place_location_failed)

    fun locate() {
        locating = true
        error = null
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                locating = false
                if (location != null) {
                    lat = location.latitude.toString()
                    lng = location.longitude.toString()
                } else {
                    error = failed
                }
            }
            .addOnFailureListener {
                locating = false
                error = failed
            }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) locate() else error = failed
    }

    val latitude = lat.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val longitude = lng.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.title_new_place else R.string.title_edit_place)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_place_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = !locating,
                    onClick = {
                        if (Triggers.hasLocation(context)) locate()
                        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                ) {
                    if (locating) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.MyLocation, contentDescription = null)
                    Text(stringResource(R.string.action_use_current_location), modifier = Modifier.padding(start = 8.dp))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lat,
                        onValueChange = { lat = it.trim() },
                        label = { Text(stringResource(R.string.field_latitude)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lng,
                        onValueChange = { lng = it.trim() },
                        label = { Text(stringResource(R.string.field_longitude)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(stringResource(R.string.place_radius, radius.toInt()))
                Slider(value = radius, onValueChange = { radius = (it / 25).toInt() * 25f }, valueRange = 100f..1000f)
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.action_delete_place), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && latitude != null && longitude != null,
                onClick = {
                    onSave(initial.copy(name = name.trim(), latitude = latitude!!, longitude = longitude!!, radiusMeters = radius.toInt()))
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
