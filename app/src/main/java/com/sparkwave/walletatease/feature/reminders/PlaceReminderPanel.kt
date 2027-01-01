package com.sparkwave.walletatease.feature.reminders

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.categoryTitle
import com.sparkwave.walletatease.feature.categories.components.CategoryBadge
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.ui.components.SelectField
import com.sparkwave.walletatease.core.ui.components.SelectionDialog
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.text.style.TextOverflow
import com.sparkwave.walletatease.core.designsystem.limitInput

@SuppressLint("MissingPermission")
@Composable
internal fun PlaceReminderPanel(categories: List<String>) {
    val context = LocalContext.current
    val vm: ReminderViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val saved by vm.state.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(categories.firstOrNull().orEmpty()) }
    var categoryOpen by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var savingHome by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val locationRequest = remember { android.os.CancellationSignal() }
    DisposableEffect(locationRequest) { onDispose { locationRequest.cancel() } }
    var message by remember { mutableStateOf("") }
    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        message = if (canMonitor(context)) context.getString(R.string.places_permission_tap_save) else
            context.getString(R.string.places_permission_precise)
    }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        message = if (it) context.getString(R.string.places_permission_tap_save) else context.getString(R.string.places_permission_background)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        message = if (it) context.getString(R.string.places_permission_tap_save) else context.getString(R.string.places_permission_notifications)
    }
    fun settings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    val summaryLines = integerResource(R.integer.limit_lines_summary)
    val placeLimit = integerResource(R.integer.limit_input_place)
    PanelCard {
        SectionTitle(stringResource(R.string.places_title))
        Text(stringResource(R.string.places_description))
        if (saved.isEmpty()) EmptyState(
            glyph = AppGlyph.Location,
            title = stringResource(R.string.places_empty),
            message = stringResource(R.string.places_empty_hint)
        )
        if (saved.none { it.home }) {
            Button(onClick = { savingHome = true; message = ""; adding = true }) { Text(stringResource(R.string.places_set_home)) }
        }
        saved.forEach { place ->
            Text(if (place.home) stringResource(R.string.places_home_reminder) else stringResource(
                R.string.places_place_reminder,
                place.name,
                categoryTitle(place.category)
            ),
                maxLines = summaryLines,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = {
                vm.remove(place)
            }) { Text(stringResource(R.string.places_remove, place.name), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        OutlinedButton(onClick = { savingHome = false; message = ""; adding = true }) { Text(stringResource(R.string.places_add_button)) }
    }
    if (adding) AlertDialog(
        onDismissRequest = { if (!busy) adding = false },
        title = { Text(stringResource(if (savingHome) R.string.places_dialog_set_home else R.string.places_dialog_save_place)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (savingHome) Text(stringResource(R.string.places_dialog_home_description))
                else {
                OutlinedTextField(name, { name = it.limitInput(placeLimit) }, label = { Text(stringResource(R.string.places_place_name)) }, singleLine = true)
                SelectField(
                    label = stringResource(R.string.picker_label_category),
                    value = if (category.isEmpty()) stringResource(R.string.places_select_category) else categoryTitle(category),
                    onClick = { categoryOpen = true },
                    enabled = categories.isNotEmpty()
                )
                }
                if (message.isNotEmpty()) {
                    Text(message)
                    TextButton(onClick = ::settings) { Text(stringResource(R.string.places_open_settings)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (savingHome || (name.isNotBlank() && category in categories)), onClick = {
                when {
                    !permitted(context, ACCESS_FINE_LOCATION) ->
                        foreground.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                    !canMonitor(context) && Build.VERSION.SDK_INT >= 30 -> {
                        message = context.getString(R.string.places_permission_allow_always)
                        settings()
                    }
                    Build.VERSION.SDK_INT >= 29 && !canMonitor(context) -> background.launch(ACCESS_BACKGROUND_LOCATION)
                    !canNotify(context) && Build.VERSION.SDK_INT >= 33 && !permitted(context, POST_NOTIFICATIONS) ->
                        notifications.launch(POST_NOTIFICATIONS)
                    !canNotify(context) -> {
                        message = context.getString(R.string.places_permission_notifications)
                        settings()
                    }
                    else -> {
                        val manager = context.getSystemService(LocationManager::class.java)
                        val provider = listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                            .firstOrNull { it in manager.getProviders(true) }
                        if (provider == null) {
                            message = context.getString(R.string.places_error_location_off)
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
                                        message = context.getString(R.string.places_error_no_fix)
                                    } else {
                                        if (vm.save(label, selected, location.latitude, location.longitude, home)) {
                                            adding = false
                                            name = ""
                                            message = ""
                                        } else {

                                            message = context.getString(R.string.places_error_register)
                                        }
                                    }
                                }
                            }.onFailure { busy = false; message = context.getString(R.string.places_error_get_location) }
                        }
                    }
                }
            }) { Text(stringResource(if (busy) R.string.places_finding_location else R.string.places_dialog_save_place)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { adding = false }) { Text(stringResource(R.string.common_cancel)) } }
    )

    if (categoryOpen) {
        SelectionDialog(
            title = stringResource(R.string.picker_title_category),
            options = categories,
            selected = category.takeIf { it.isNotEmpty() },
            label = { categoryTitle(it) },
            onSelect = { category = it },
            onDismiss = { categoryOpen = false },
            leading = { CategoryBadge(it, Modifier.size(28.dp)) }
        )
    }
}
