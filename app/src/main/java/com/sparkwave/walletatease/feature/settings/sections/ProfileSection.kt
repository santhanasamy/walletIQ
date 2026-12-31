package com.sparkwave.walletatease.feature.settings.sections

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.authentication.GoogleProfile
import com.sparkwave.walletatease.feature.authentication.LocalProfile
import com.sparkwave.walletatease.feature.categories.LocalSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.ui.res.integerResource
import com.sparkwave.walletatease.core.designsystem.limitInput

@Composable
internal fun ProfileSection() {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    val profile = LocalProfile.current
    val nameLimit = integerResource(R.integer.limit_input_name)
    ProfileHeader(
        name = state.name,
        profile = profile,
        photo = rememberProfilePhoto(profile?.photoUrl),
        onSaveName = { value -> vm.update { copy(name = value.trim().limitInput(nameLimit)) } }
    )
}

/** Finance, travel and ledger photos (Unsplash License, see THIRD_PARTY_NOTICES.md) behind the profile header. */
private val ProfileBackdrops = listOf(
    R.drawable.profile_bg_flight,
    R.drawable.profile_bg_travel_map,
    R.drawable.profile_bg_savings,
    R.drawable.profile_bg_ledger
)

/** Clearly visible but soft; a bottom fade keeps the name and email readable in light and dark themes. */
private const val ProfileBackdropAlpha = 0.32f

/** Centered avatar, name and email over a faint random backdrop. The local name wins over the Google name. */
@Composable
internal fun ProfileHeader(name: String, profile: GoogleProfile?, photo: ImageBitmap?, onSaveName: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shownName = name.ifBlank { profile?.name.orEmpty() }
    var editing by rememberSaveable { mutableStateOf(false) }
    // A new random backdrop each time Settings opens; bundled, so it never touches the network.
    val backdrop = remember { ProfileBackdrops.random() }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
      Box {
        Image(
            painterResource(backdrop),
            contentDescription = null,
            modifier = Modifier.matchParentSize().testTag("profile_backdrop"),
            contentScale = ContentScale.Crop,
            alpha = ProfileBackdropAlpha
        )
        // Fades the lower half toward the card colour so the name and hint read cleanly.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.35f to Color.Transparent, 1f to colors.surface.copy(alpha = 0.6f))
            )
        )
        Column(
            Modifier.fillMaxWidth().padding(PanelCardPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(Modifier.size(88.dp), shape = CircleShape, color = colors.primaryContainer) {
                if (photo != null) {
                    Image(
                        photo,
                        contentDescription = stringResource(R.string.settings_profile_photo),
                        modifier = Modifier.size(88.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        AppIcon(AppGlyph.Person, Modifier.size(44.dp), stringResource(R.string.settings_profile_photo))
                    }
                }
            }
            if (shownName.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_profile_add_name), style = MaterialTheme.typography.titleMedium)
                    FilledIconButton(onClick = { editing = true }, modifier = Modifier.size(32.dp).testTag("profile_add_name")) {
                        AppIcon(AppGlyph.Add, Modifier.size(18.dp), stringResource(R.string.settings_profile_add_name))
                    }
                }
                Text(
                    stringResource(R.string.settings_profile_name_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        shownName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    FilledTonalIconButton(onClick = { editing = true }, modifier = Modifier.size(32.dp).testTag("profile_edit_name")) {
                        AppIcon(AppGlyph.Edit, Modifier.size(16.dp), stringResource(R.string.settings_profile_edit_name))
                    }
                }
            }
            if (profile != null) {
                Text(
                    profile.email ?: stringResource(R.string.settings_profile_google),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    stringResource(R.string.settings_profile_signed_out),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_signed_out")
                )
            }
        }
      }
    }
    if (editing) NameDialog(shownName, onDismiss = { editing = false }, onSave = { onSaveName(it); editing = false })
}

@Composable
private fun NameDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    val nameLimit = integerResource(R.integer.limit_input_name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_your_name)) },
        text = {
            OutlinedTextField(
                value,
                { value = it.limitInput(nameLimit) },
                label = { Text(stringResource(R.string.settings_your_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_field")
            )
        },
        confirmButton = { Button(onClick = { onSave(value) }) { Text(stringResource(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

/** Downloads the Google photo once and keeps it in the app cache, so later opens work offline. */
@Composable
private fun rememberProfilePhoto(url: String?): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, url) {
        value = if (url == null) null else withContext(Dispatchers.IO) { loadPhoto(context, url) }
    }.value
}

private fun loadPhoto(context: Context, url: String): ImageBitmap? = runCatching {
    val file = File(context.cacheDir, "profile_${url.hashCode()}.img")
    if (!file.exists()) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        val partial = File(context.cacheDir, "${file.name}.part")
        try {
            connection.inputStream.use { input -> partial.outputStream().use { input.copyTo(it) } }
            partial.renameTo(file)
        } finally {
            connection.disconnect()
            partial.delete()
        }
    }
    BitmapFactory.decodeFile(file.path)?.asImageBitmap() ?: run { file.delete(); null }
}.getOrNull()

@Preview(showBackground = true, widthDp = 390, name = "Profile, no name")
@Composable
private fun ProfileHeaderEmptyPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        ProfileHeader(name = "", profile = null, photo = null, onSaveName = {})
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Profile, Google")
@Composable
private fun ProfileHeaderGooglePreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Rose) {
        ProfileHeader(name = "", profile = GoogleProfile("Alex Morgan", "alex@example.com", null), photo = null, onSaveName = {})
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Profile, signed out")
@Composable
private fun ProfileHeaderSignedOutPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Orchid) {
        ProfileHeader(name = "Sam", profile = null, photo = null, onSaveName = {})
    }
}
