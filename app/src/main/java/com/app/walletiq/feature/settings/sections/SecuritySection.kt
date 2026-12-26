package com.app.walletiq.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.BuildConfig
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.core.ui.asString
import com.app.walletiq.core.ui.components.SettingsRow
import com.app.walletiq.core.ui.components.SettingsRowGroup
import com.app.walletiq.core.ui.components.SettingsSwitchRow
import com.app.walletiq.feature.authentication.LocalSignOut
import com.app.walletiq.feature.authentication.LocalSwitchAccount
import com.app.walletiq.feature.authentication.PinInput
import com.app.walletiq.feature.categories.LocalSettings
import com.app.walletiq.feature.settings.PinChange

@Composable
internal fun SecuritySection() {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    val pin by vm.pin.collectAsStateWithLifecycle()
    val changing = pin.changing
    val message = pin.message
    val hasPin = remember(pin) { vm.pinConfigured() }
    PanelCard {
        SectionTitle(stringResource(R.string.settings_security))
        SettingsRowGroup(
            rows = buildList {
                add {
                    SettingsRow(
                        title = stringResource(if (hasPin) R.string.settings_change_pin else R.string.settings_set_passcode),
                        onClick = { vm.editPin(PinChange(changing = true)) },
                        glyph = AppGlyph.Lock
                    )
                }
                add {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_biometric_auth),
                        checked = state.biometrics,
                        onCheckedChange = { value -> vm.update { copy(biometrics = value) } },
                        glyph = AppGlyph.Fingerprint
                    )
                }
                if (BuildConfig.DEBUG) {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_send_test_crash),
                            onClick = { throw RuntimeException("Crashlytics test crash") },
                            glyph = AppGlyph.Alerts,
                            showChevron = false
                        )
                    }
                }
            }
        )
        if (message == UiText.Res(R.string.settings_pin_changed) || message == UiText.Res(R.string.settings_passcode_set)) {
            Text(message.asString())
        }
    }
    if (changing) PinDialog(vm, pin)
}

/** Last card on the Settings page: Switch account and Sign out. Hidden when no sign-out handler is provided (previews). */
@Composable
internal fun SignOutSection() {
    val signOut = LocalSignOut.current ?: return
    val switchAccount = LocalSwitchAccount.current
    PanelCard {
        SettingsRowGroup(
            rows = buildList {
                if (switchAccount != null) {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_switch_account),
                            onClick = switchAccount,
                            glyph = AppGlyph.Person
                        )
                    }
                }
                add {
                    SettingsRow(
                        title = stringResource(R.string.settings_sign_out),
                        onClick = signOut,
                        glyph = AppGlyph.SignOut,
                        destructive = true,
                        showChevron = false
                    )
                }
            }
        )
    }
}

@Composable
private fun PinDialog(vm: com.app.walletiq.feature.settings.SettingsViewModel, pin: PinChange) {
    val (_, current, next, confirm, message, busy) = pin
    AlertDialog(
        onDismissRequest = { if (!busy) vm.editPin(PinChange()) },
        title = { Text(stringResource(if (pin.setting) R.string.settings_dialog_set_passcode else R.string.settings_dialog_change_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!pin.setting) PinInput(
                    current,
                    { vm.editPin(pin.copy(current = it)) },
                    stringResource(R.string.settings_current_pin)
                )
                PinInput(next, { vm.editPin(pin.copy(next = it)) }, stringResource(R.string.settings_new_pin))
                PinInput(confirm, { vm.editPin(pin.copy(confirm = it)) }, stringResource(R.string.settings_confirm_new_pin))
                if (message != null) Text(message.asString(), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = pin.canSave,
                onClick = vm::changePin
            ) { Text(stringResource(if (pin.setting) R.string.common_save else R.string.settings_save_pin)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { vm.editPin(PinChange()) }) {
                Text(
                    stringResource(R.string.common_cancel)
                )
            }
        }
    )
}
