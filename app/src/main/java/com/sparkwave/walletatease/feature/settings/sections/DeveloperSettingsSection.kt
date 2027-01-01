package com.sparkwave.walletatease.feature.settings.sections

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.BuildConfig
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsRowGroup

/**
 * "Developer Settings" card, shown only in the QA (debug) build; release renders nothing.
 * Rows: App Toggles, Send test crash, and Load demo data (only when a seeder is bound).
 * Compose Preview can't create Hilt ViewModels, so the demo-data row is hidden there.
 */
@Composable
internal fun DeveloperSettingsSection(
    syncEnabled: Boolean,
    feedback: SnackbarHostState,
    onAppToggles: () -> Unit
) {
    if (!BuildConfig.DEBUG) return
    val demo: DemoDataViewModel? =
        if (LocalInspectionMode.current) null
        else androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<DemoDataViewModel>().takeIf { it.available }
    val demoLoading = demo?.loading?.collectAsStateWithLifecycle()?.value ?: false
    val demoResult = demo?.result?.collectAsStateWithLifecycle()?.value
    DeveloperSettingsCard(
        showTestCrash = true,
        demoEnabled = demo != null && !demoLoading,
        demoLoading = demoLoading,
        demoResult = demoResult,
        onLoadDemo = { demo?.load(includeCollaboration = syncEnabled) },
        onResultConsumed = { demo?.consumed() },
        onAppToggles = onAppToggles
    )
}

/** [demoEnabled] null hides the Load demo data row; otherwise it sets whether the row is enabled. */
@Composable
private fun DeveloperSettingsCard(
    showTestCrash: Boolean,
    demoEnabled: Boolean?,
    demoLoading: Boolean,
    demoResult: UiText?,
    onLoadDemo: () -> Unit,
    onResultConsumed: () -> Unit,
    onAppToggles: () -> Unit
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    PanelCard {
        SectionTitle(stringResource(R.string.settings_developer))
        SettingsRowGroup(
            rows = buildList {
                add {
                    SettingsRow(
                        title = stringResource(R.string.settings_app_toggles),
                        onClick = onAppToggles,
                        glyph = AppGlyph.Settings
                    )
                }
                if (showTestCrash) {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_send_test_crash),
                            onClick = { throw RuntimeException("Crashlytics test crash") },
                            glyph = AppGlyph.Alerts,
                            showChevron = false
                        )
                    }
                }
                if (demoEnabled != null) {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_demo_data),
                            onClick = { confirming = true },
                            glyph = AppGlyph.Add,
                            enabled = demoEnabled
                        )
                    }
                }
            }
        )
    }
    if (confirming) {
        DemoDataConfirmDialog(
            onLoad = {
                confirming = false
                onLoadDemo()
            },
            onDismiss = { confirming = false }
        )
    }
    if (demoLoading) {
        LoadingDialog()
    }
    if (demoResult != null) {
        val title = when ((demoResult as? UiText.Res)?.id) {
            R.string.settings_demo_data_done -> R.string.settings_demo_data_success_title
            R.string.settings_demo_data_already_loaded -> R.string.settings_demo_data_already_loaded_title
            else -> R.string.settings_demo_data_failed
        }
        ResultDialog(
            title = stringResource(title),
            message = demoResult.asString(context),
            onDismiss = onResultConsumed
        )
    }
}

@Composable
private fun DemoDataConfirmDialog(onLoad: () -> Unit, onDismiss: () -> Unit) {
    var loadClicked by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_demo_data_title)) },
        text = { Text(stringResource(R.string.settings_demo_data_warning)) },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!loadClicked) {
                        loadClicked = true
                        onLoad()
                    }
                },
                enabled = !loadClicked
            ) {
                Text(stringResource(R.string.settings_demo_data_load))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
private fun LoadingDialog() {
    AlertDialog(
        onDismissRequest = { /* Non-dismissable */ },
        title = { Text(stringResource(R.string.settings_demo_data_loading)) },
        text = { CircularProgressIndicator() },
        confirmButton = { }
    )
}

@Composable
private fun ResultDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) } }
    )
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DeveloperSettingsCardPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            DeveloperSettingsCard(
                showTestCrash = true,
                demoEnabled = true,
                demoLoading = false,
                demoResult = null,
                onLoadDemo = {},
                onResultConsumed = {},
                onAppToggles = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DemoDataConfirmDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        DemoDataConfirmDialog(onLoad = {}, onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun LoadingDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LoadingDialog()
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun ResultDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        ResultDialog(title = "Demo Data Loaded", message = "Demo data added: 42 transactions", onDismiss = {})
    }
}
