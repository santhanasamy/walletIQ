package com.app.walletiq.feature.settings.sections

import androidx.compose.material3.AlertDialog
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
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.asString
import com.app.walletiq.core.ui.components.SettingsRow

/**
 * Settings card that loads demo data. Renders nothing when no seeder is bound (release builds)
 * and in Compose Preview, which can't create Hilt ViewModels.
 */
@Composable
internal fun DemoDataSection(syncEnabled: Boolean, feedback: SnackbarHostState) {
    if (LocalInspectionMode.current) return
    val vm: DemoDataViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    if (!vm.available) return
    val loading by vm.loading.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(result) {
        val message = result ?: return@LaunchedEffect
        vm.consumed()
        feedback.showSnackbar(message.asString(context))
    }
    DemoDataCard(enabled = !loading, onLoad = { vm.load(includeCollaboration = syncEnabled) })
}

@Composable
private fun DemoDataCard(enabled: Boolean, onLoad: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    PanelCard {
        SettingsRow(
            title = stringResource(R.string.settings_demo_data),
            onClick = { confirming = true },
            glyph = AppGlyph.Add,
            enabled = enabled
        )
    }
    if (confirming) {
        DemoDataDialog(
            onLoad = {
                confirming = false
                onLoad()
            },
            onDismiss = { confirming = false }
        )
    }
}

@Composable
private fun DemoDataDialog(onLoad: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_demo_data_title)) },
        text = { Text(stringResource(R.string.settings_demo_data_warning)) },
        confirmButton = { TextButton(onClick = onLoad) { Text(stringResource(R.string.settings_demo_data_load)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DemoDataCardPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface { DemoDataCard(enabled = true, onLoad = {}) }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DemoDataDialogPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        DemoDataDialog(onLoad = {}, onDismiss = {})
    }
}
