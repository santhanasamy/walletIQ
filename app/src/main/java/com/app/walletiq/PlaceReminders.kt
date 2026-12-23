package com.app.walletiq

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.feature.reminders.ReminderViewModel
import com.app.walletiq.categoryTitle

internal data class ReminderPlace(val id: String, val name: String, val category: String, val latitude: Double, val longitude: Double, val home: Boolean)
private const val ACTION_NEAR_PLACE = "com.app.walletiq.NEAR_PLACE"
private const val ACTION_ADD_EXPENSE = "com.app.walletiq.ADD_PLACE_EXPENSE"
private const val CHANNEL = "expense_places"
private val registered = mutableSetOf<String>()

private fun prefs(context: Context) = context.getSharedPreferences("expense_places", Context.MODE_PRIVATE)
private fun places(context: Context) = prefs(context).all.mapNotNull { (id, value) ->
    if (!id.startsWith("place:") || value !is String) return@mapNotNull null
    runCatching {
        val json = JSONObject(value)
        ReminderPlace(id, json.getString("name"), json.getString("category"), json.getDouble("lat"), json.getDouble("lon"), json.optBoolean("home"))
    }.getOrNull()
}.sortedBy { it.name }

private fun permitted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PERMISSION_GRANTED

private fun canMonitor(context: Context) = permitted(context, ACCESS_FINE_LOCATION) &&
    (Build.VERSION.SDK_INT < 29 || permitted(context, ACCESS_BACKGROUND_LOCATION))

private fun canNotify(context: Context) =
    (Build.VERSION.SDK_INT < 33 || permitted(context, POST_NOTIFICATIONS)) &&
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

private fun proximityIntent(context: Context, id: String): PendingIntent {
    val target = Intent(context, PlaceReminderReceiver::class.java).setAction(ACTION_NEAR_PLACE)
        .setData(Uri.fromParts("expense-place", id, null))
    val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    return PendingIntent.getBroadcast(context, 0, target, mutable)
}

@SuppressLint("MissingPermission")
private fun register(context: Context, place: ReminderPlace): Boolean {
    val manager = context.getSystemService(LocationManager::class.java)
    return runCatching {
        manager.addProximityAlert(place.latitude, place.longitude, 150f, -1, proximityIntent(context, place.id))
        registered.add(place.id)
        true
    }.getOrDefault(false)
}

internal fun restorePlaceAlerts(context: Context) {
    if (!canMonitor(context)) {
        registered.clear()
        return
    }
    places(context).filterNot { it.id in registered }.forEach { register(context, it) }
}

internal fun renameReminderCategory(context: Context, original: String, replacement: String) {
    if (original == replacement) return
    val preferences = prefs(context)
    val editor = preferences.edit()
    places(context).filter { it.category == original || it.category.startsWith("$original â€º ") }.forEach { place ->
        val record = preferences.getString(place.id, null) ?: return@forEach
        val updated = JSONObject(record).put("category", replacement + place.category.removePrefix(original))
        editor.putString(place.id, updated.toString())
    }
    editor.apply()
}

internal fun reassignReminderCategories(context: Context, previous: Set<String>, replacement: String) {
    val preferences = prefs(context)
    val editor = preferences.edit()
    places(context).filter { it.category in previous }.forEach { place ->
        val record = preferences.getString(place.id, null) ?: return@forEach
        editor.putString(place.id, JSONObject(record).put("category", replacement).toString())
    }
    editor.apply()
}

internal fun reminderCategory(context: Context, intent: Intent): String? =
    if (intent.action == ACTION_ADD_EXPENSE) places(context).firstOrNull { it.id == intent.data?.schemeSpecificPart }?.let { if (it.home) "" else it.category } else null

class PlaceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            registered.clear()
            restorePlaceAlerts(context)
            return
        }
        if (intent.action != ACTION_NEAR_PLACE || !canMonitor(context)) return
        val id = intent.data?.schemeSpecificPart ?: return
        val place = places(context).firstOrNull { it.id == id } ?: return
        val preferences = prefs(context)
        val entering = intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)
        if (!entering) {
            if (place.home) preferences.edit().putBoolean("away:$id", true).apply()
            return
        }
        if (place.home && !preferences.getBoolean("away:$id", false)) return
        if (!canNotify(context)) return
        val now = System.currentTimeMillis()
        if (!place.home && now - preferences.getLong("last:$id", 0L) in 0 until 7_200_000L) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Expense reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).setAction(ACTION_ADD_EXPENSE)
            .setData(Uri.fromParts("expense-place", id, null))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            manager.notify(id, 1, Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_map)
                .setContentTitle(if (place.home) "Back home?" else "Add an expense?")
                .setContentText(if (place.home) "Tap to log one or more expenses." else "Youâ€™re near a saved place. Tap to log a purchase.")
                .setContentIntent(tap).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).build())
            preferences.edit().putLong("last:$id", now).remove("away:$id").apply()
        }
    }
}

internal class ReminderRepository @javax.inject.Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    val locations = callbackFlow {
        val preferences = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("place:")) trySend(places(context))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(places(context))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun remove(place: ReminderPlace) {
        prefs(context).edit().remove(place.id).remove("last:" + place.id).remove("away:" + place.id).apply()
        registered.remove(place.id)
        runCatching {
            context.getSystemService(LocationManager::class.java).removeProximityAlert(proximityIntent(context, place.id))
        }
        context.getSystemService(NotificationManager::class.java).cancel(place.id, 1)
    }

    fun save(label: String, selected: String, latitude: Double, longitude: Double, home: Boolean): Boolean {
        if (home && places(context).any { it.home }) return false
        val place = ReminderPlace("place:" + UUID.randomUUID(), label, selected, latitude, longitude, home)
        val record = JSONObject().put("name", label).put("category", selected)
            .put("lat", place.latitude).put("lon", place.longitude).put("home", home)
        prefs(context).edit().putString(place.id, record.toString()).apply()
        if (register(context, place)) return true
        prefs(context).edit().remove(place.id).apply()
        return false
    }
}

@SuppressLint("MissingPermission")
@Composable
internal fun PlaceReminderPanel(categories: List<String>) {
    val context = LocalContext.current
    val vm: ReminderViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val saved by vm.state.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(categories.firstOrNull().orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var savingHome by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val locationRequest = remember { android.os.CancellationSignal() }
    DisposableEffect(locationRequest) { onDispose { locationRequest.cancel() } }
    var message by remember { mutableStateOf("") }
    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        message = if (canMonitor(context)) "Tap Save current place to continue." else
            "Allow precise location and background access in Android settings to continue."
    }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        message = if (it) "Tap Save current place to continue." else "Allow background location in Android settings."
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        message = if (it) "Tap Save current place to continue." else "Enable expense notifications in Android settings."
    }
    fun settings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    LedgerPanel {
        SectionTitle("Location reminders")
        Text("Save your location while at home. After you leave and return, the app can remind you to log your expenses.")
        if (saved.none { it.home }) {
            Button(onClick = { savingHome = true; message = ""; adding = true }) { Text("Set home location") }
        }
        saved.forEach { place ->
            Text(if (place.home) "Home Â· Return reminder" else place.name + " Â· " + categoryTitle(
                place.category
            )
            )
            TextButton(onClick = {
                vm.remove(place)
            }) { Text("Remove " + place.name) }
        }
        OutlinedButton(onClick = { savingHome = false; message = ""; adding = true }) { Text("Add place reminder") }
    }
    if (adding) AlertDialog(
        onDismissRequest = { if (!busy) adding = false },
        title = { Text(if (savingHome) "Set home location" else "Save current place") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (savingHome) Text("Save your current location as Home. Precise and background location are used to detect when you return.")
                else {
                OutlinedTextField(name, { name = it }, label = { Text("Place name") }, singleLine = true)
                Box {
                    OutlinedButton(onClick = { menu = true }) { Text(if (category.isEmpty()) "Select category" else categoryTitle(
                        category
                    )
                    ) }
                    DropdownMenu(menu, { menu = false }) {
                        categories.forEach { item ->
                            DropdownMenuItem(text = { Text(categoryTitle(item)) }, onClick = { category = item; menu = false })
                        }
                    }
                }
                }
                if (message.isNotEmpty()) {
                    Text(message)
                    TextButton(onClick = ::settings) { Text("Open Android settings") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (savingHome || (name.isNotBlank() && category in categories)), onClick = {
                when {
                    !permitted(context, ACCESS_FINE_LOCATION) ->
                        foreground.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                    !canMonitor(context) && Build.VERSION.SDK_INT >= 30 -> {
                        message = "Choose Allow all the time for location in Android settings."
                        settings()
                    }
                    Build.VERSION.SDK_INT >= 29 && !canMonitor(context) -> background.launch(ACCESS_BACKGROUND_LOCATION)
                    !canNotify(context) && Build.VERSION.SDK_INT >= 33 && !permitted(context, POST_NOTIFICATIONS) ->
                        notifications.launch(POST_NOTIFICATIONS)
                    !canNotify(context) -> {
                        message = "Enable expense notifications in Android settings."
                        settings()
                    }
                    else -> {
                        val manager = context.getSystemService(LocationManager::class.java)
                        val provider = listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                            .firstOrNull { it in manager.getProviders(true) }
                        if (provider == null) {
                            message = "Turn on device location to save this place."
                        } else {
                            busy = true
                            val home = savingHome
                            val label = if (home) "Home" else name.trim()
                            val selected = if (home) "" else category
                            runCatching {
                                LocationManagerCompat.getCurrentLocation(manager, provider, locationRequest,
                                    ContextCompat.getMainExecutor(context)) { location ->
                                    busy = false
                                    if (location == null || location.accuracy > 150f) {
                                        message = "A precise location fix is unavailable. Try again at the place."
                                    } else {
                                        if (vm.save(label, selected, location.latitude, location.longitude, home)) {
                                            adding = false
                                            name = ""
                                            message = ""
                                        } else {

                                            message = "Could not register the reminder. Check location settings and try again."
                                        }
                                    }
                                }
                            }.onFailure { busy = false; message = "Could not get a location fix. Try again." }
                        }
                    }
                }
            }) { Text(if (busy) "Finding locationâ€¦" else "Save current place") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { adding = false }) { Text("Cancel") } }
    )
}
