package com.sparkwave.walletatease.feature.settings.apptoggles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle

/**
 * App Toggles page body: a list of feature toggles with switches, a "Changed" chip when overridden,
 * and a "Reset all" tonal button when any toggle is overridden.
 */
@Composable
internal fun AppTogglesScreen(
    toggles: List<FeatureToggle>,
    onToggle: (key: String, enabled: Boolean) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (toggles.isEmpty()) {
            item { EmptyState() }
        } else {
            item {
                PanelCard {
                    Column {
                        toggles.forEachIndexed { index, toggle ->
                            if (index > 0) {
                                HorizontalDivider()
                            }
                            ToggleRow(toggle, onToggle)
                        }
                    }
                }
            }
            val anyOverridden = toggles.any { it.overridden }
            if (anyOverridden) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        FilledTonalButton(onClick = onResetAll) {
                            Text(stringResource(R.string.settings_app_toggles_reset_all))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(toggle: FeatureToggle, onToggle: (String, Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = toggle.enabled, role = Role.Switch, onValueChange = { onToggle(toggle.key, it) })
            .padding(vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = toggle.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    // Shrink and wrap the title so the Changed chip keeps its natural width.
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (toggle.overridden) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = colors.secondaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.settings_app_toggles_changed),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = toggle.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = toggle.enabled, onCheckedChange = null)
    }
}

@Composable
private fun EmptyState() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.settings_app_toggles_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true, name = "App toggles light")
@Composable
private fun AppTogglesScreenLightPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        Surface {
            AppTogglesScreen(
                toggles = listOf(
                    FeatureToggle(
                        key = "ledger_switcher_fullscreen_v1",
                        title = "Full-screen ledger switcher (V1)",
                        description = "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide.",
                        default = false,
                        enabled = false,
                        overridden = false
                    ),
                    FeatureToggle(
                        key = "sample_feature",
                        title = "Sample Feature",
                        description = "A sample feature toggle to demonstrate the UI.",
                        default = false,
                        enabled = true,
                        overridden = true
                    )
                ),
                onToggle = { _, _ -> },
                onResetAll = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "App toggles dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppTogglesScreenDarkPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            AppTogglesScreen(
                toggles = listOf(
                    FeatureToggle(
                        key = "ledger_switcher_fullscreen_v1",
                        title = "Full-screen ledger switcher (V1)",
                        description = "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide.",
                        default = false,
                        enabled = true,
                        overridden = true
                    )
                ),
                onToggle = { _, _ -> },
                onResetAll = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "App toggles empty")
@Composable
private fun AppTogglesScreenEmptyPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        Surface {
            AppTogglesScreen(
                toggles = emptyList(),
                onToggle = { _, _ -> },
                onResetAll = {}
            )
        }
    }
}
