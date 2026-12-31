package com.sparkwave.walletatease.feature.reminders

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import com.sparkwave.walletatease.MainActivity
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.backup.BackupPlace

internal data class ReminderPlace(val id: String, val name: String, val category: String, val latitude: Double, val longitude: Double, val home: Boolean)
private const val ACTION_NEAR_PLACE = "com.sparkwave.walletatease.NEAR_PLACE"
private const val ACTION_ADD_EXPENSE = "com.sparkwave.walletatease.ADD_PLACE_EXPENSE"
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

internal fun permitted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PERMISSION_GRANTED

internal fun canMonitor(context: Context) = permitted(context, ACCESS_FINE_LOCATION) &&
    (Build.VERSION.SDK_INT < 29 || permitted(context, ACCESS_BACKGROUND_LOCATION))

internal fun canNotify(context: Context) =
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
    places(context).filter { it.category == original || it.category.startsWith("$original › ") }.forEach { place ->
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
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.places_notification_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).setAction(ACTION_ADD_EXPENSE)
            .setData(Uri.fromParts("expense-place", id, null))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            manager.notify(id, 1, Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_map)
                .setContentTitle(context.getString(if (place.home) R.string.places_notification_home_title else R.string.places_notification_place_title))
                .setContentText(context.getString(if (place.home) R.string.places_notification_home_text else R.string.places_notification_place_text))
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

    fun removeAll() {
        snapshot().forEach { place -> remove(place) }
        prefs(context).edit().clear().commit()
        registered.clear()
    }

    fun snapshot(): List<ReminderPlace> = places(context)

    /** Replaces every place with the backup's places, then registers the geofences when location is allowed. */
    fun replaceAll(places: List<BackupPlace>) {
        val preferences = prefs(context)
        val manager = context.getSystemService(LocationManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        snapshot().forEach { place ->
            registered.remove(place.id)
            runCatching { manager.removeProximityAlert(proximityIntent(context, place.id)) }
            notifications.cancel(place.id, 1)
        }
        val editor = preferences.edit()
        preferences.all.keys.filter { it.startsWith("place:") || it.startsWith("last:") || it.startsWith("away:") }
            .forEach { editor.remove(it) }
        places.forEach { place ->
            val record = JSONObject().put("name", place.name).put("category", place.category)
                .put("lat", place.lat).put("lon", place.lon).put("home", place.home)
            editor.putString("place:" + UUID.randomUUID(), record.toString())
        }
        editor.commit()
        restorePlaceAlerts(context)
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
