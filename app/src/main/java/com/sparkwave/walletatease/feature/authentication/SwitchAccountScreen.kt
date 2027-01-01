package com.sparkwave.walletatease.feature.authentication

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.asString

/** Everything the Switch account screen can ask for. Defaults keep previews short. */
internal data class SwitchAccountActions(
    val onSaveBackup: () -> Unit = {},
    val onVerifyPin: (String) -> Unit = {},
    val onConfirmChange: (String) -> Unit = {},
    val onErase: () -> Unit = {},
    val onContinue: () -> Unit = {},
    val onCancel: () -> Unit = {}
)

/**
 * Switch account: step 1 makes sure this device's data is safe (rescue backup), step 2 erases it
 * (sign-in path) or signs out so another account can sign in (Settings path).
 */
@Composable
internal fun SwitchAccountScreen(state: SwitchState, message: UiText?, actions: SwitchAccountActions) {
    val colors = MaterialTheme.colorScheme
    val unknown = stringResource(R.string.signin_switch_unknown_account)
    val from = state.fromHint ?: unknown

    BackHandler(enabled = state.canCancel) { actions.onCancel() }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.primary) {
                AppIcon(AppGlyph.Person, Modifier.size(40.dp))
            }
            Text(
                stringResource(R.string.signin_switch_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                if (state.origin == SwitchOrigin.SignIn) {
                    stringResource(R.string.signin_switch_warning, from, state.toHint ?: unknown)
                } else {
                    stringResource(R.string.signin_switch_warning_settings, from)
                },
                style = MaterialTheme.typography.bodyLarge
            )
            RescueStep(state, actions)
            if (state.origin == SwitchOrigin.SignIn) EraseStep(state, actions) else ContinueStep(state, actions)
            message?.let { Text(it.asString(), color = colors.error, style = MaterialTheme.typography.bodyMedium) }
            if (state.canCancel) {
                TextButton(
                    onClick = actions.onCancel,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("switch_cancel_button")
                ) { Text(stringResource(R.string.common_cancel)) }
            }
        }
    }
}

@Composable
private fun RescueStep(state: SwitchState, actions: SwitchAccountActions) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        when {
            state.assessment == SafetyAssessment.NothingToLose ->
                Text(stringResource(R.string.signin_switch_nothing_to_lose), style = MaterialTheme.typography.bodyMedium)
            state.cleared ->
                Text(stringResource(R.string.signin_switch_already_saved), style = MaterialTheme.typography.bodyMedium)
            state.assessment == null ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            !state.ownerVerified -> OwnerPinStep(actions)
            else -> {
                Text(stringResource(R.string.signin_switch_backup_body), style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = actions.onSaveBackup,
                    enabled = state.canSaveRescue,
                    shape = RoundedCornerShape(25.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("switch_rescue_button")
                ) { Text(stringResource(R.string.signin_switch_save_backup)) }
                when (state.rescue) {
                    RescueStatus.NotStarted -> Unit
                    RescueStatus.Saving -> Text(
                        stringResource(R.string.signin_switch_backup_saving),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    RescueStatus.Verified -> {
                        val entries = state.rescueCounts?.entries ?: 0
                        Text(
                            pluralStringResource(R.plurals.backup_rescue_verified, entries, entries),
                            color = colors.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    RescueStatus.Failed -> state.rescueError?.let {
                        Text(it.asString(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Login path on a device with a passcode: the passcode comes before the rescue backup. */
@Composable
private fun OwnerPinStep(actions: SwitchAccountActions) {
    var pin by remember { mutableStateOf("") }
    Text(stringResource(R.string.signin_switch_owner_pin_label), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = pin,
        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
        label = { Text(stringResource(R.string.signin_pin_label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("switch_owner_pin_field")
    )
    Button(
        onClick = { actions.onVerifyPin(pin) },
        enabled = pin.length in 4..8,
        shape = RoundedCornerShape(25.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("switch_owner_pin_button")
    ) { Text(stringResource(R.string.common_continue)) }
}

@Composable
private fun EraseStep(state: SwitchState, actions: SwitchAccountActions) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        OutlinedTextField(
            value = state.confirmText,
            onValueChange = actions.onConfirmChange,
            label = { Text(stringResource(R.string.signin_switch_type_erase, ERASE_WORD)) },
            singleLine = true,
            enabled = !state.erasing,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("switch_erase_field")
        )
        Button(
            onClick = actions.onErase,
            enabled = state.canErase,
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("switch_erase_button")
        ) {
            if (state.erasing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.onError)
                    Text(stringResource(R.string.signin_switch_erasing))
                }
            } else {
                Text(stringResource(R.string.signin_switch_erase))
            }
        }
        if (!state.cleared && state.toHint != null) {
            Text(
                stringResource(R.string.signin_switch_next_time),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ContinueStep(state: SwitchState, actions: SwitchAccountActions) {
    PanelCard {
        Button(
            onClick = actions.onContinue,
            enabled = state.canContinue,
            shape = RoundedCornerShape(25.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("switch_continue_button")
        ) { Text(stringResource(R.string.signin_switch_continue)) }
    }
}

private val previewRequired = SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Switch account - passcode first")
@Composable
private fun SwitchAccountOwnerPinPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", previewRequired),
            message = UiText.Res(R.string.signin_error_incorrect_pin),
            actions = SwitchAccountActions()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Switch account - not started")
@Composable
private fun SwitchAccountNotStartedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", previewRequired, ownerVerified = true),
            message = null,
            actions = SwitchAccountActions()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Switch account - verified, ERASE typed")
@Composable
private fun SwitchAccountVerifiedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(
                SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", previewRequired, ownerVerified = true,
                rescue = RescueStatus.Verified, rescueCounts = BackupCounts(42, 3, 5, 2), confirmText = ERASE_WORD
            ),
            message = null,
            actions = SwitchAccountActions()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Switch account - rescue failed")
@Composable
private fun SwitchAccountRescueFailedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(
                SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", previewRequired, ownerVerified = true,
                rescue = RescueStatus.Failed, rescueError = UiText.Res(R.string.backup_rescue_error_mismatch)
            ),
            message = null,
            actions = SwitchAccountActions()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Switch account - Settings, nothing to lose")
@Composable
private fun SwitchAccountSettingsPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(SwitchOrigin.Settings, "sa•••@gmail.com", null, SafetyAssessment.NothingToLose),
            message = null,
            actions = SwitchAccountActions()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Switch account - erasing (dark)")
@Composable
private fun SwitchAccountErasingDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        SwitchAccountScreen(
            SwitchState(
                SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", previewRequired, ownerVerified = true,
                rescue = RescueStatus.Verified, rescueCounts = BackupCounts(1, 0, 0, 0),
                confirmText = ERASE_WORD, erasing = true, wipeStarted = true
            ),
            message = null,
            actions = SwitchAccountActions()
        )
    }
}
