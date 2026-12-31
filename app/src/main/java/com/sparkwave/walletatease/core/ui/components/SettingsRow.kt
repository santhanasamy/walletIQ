package com.sparkwave.walletatease.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource

@Composable
internal fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    glyph: AppGlyph? = null,
    value: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    supporting: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val titleColor = when {
        !enabled -> colors.onSurface
        destructive -> colors.error
        else -> colors.onSurface
    }

    // The supporting note sits under the row, aligned with the leading icon (ListItem's 16dp inset).
    Column(
        modifier
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        ListItem(
            headlineContent = { Text(title, color = titleColor, maxLines = integerResource(R.integer.limit_lines_summary), overflow = TextOverflow.Ellipsis) },
            leadingContent = if (glyph != null) {
                {
                    val iconColor = when {
                        !enabled -> colors.onSurfaceVariant
                        destructive -> colors.error
                        else -> colors.onSurfaceVariant
                    }
                    CompositionLocalProvider(LocalContentColor provides iconColor) {
                        AppIcon(glyph, description = null)
                    }
                }
            } else null,
            trailingContent = {
                if (trailing != null) {
                    trailing()
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (value != null) {
                            Text(
                                value,
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (showChevron) {
                            AppIcon(AppGlyph.Next, description = null)
                        }
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        if (supporting != null) {
            Text(
                supporting,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    glyph: AppGlyph? = null,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val titleColor = if (enabled) colors.onSurface else colors.onSurface

    ListItem(
        headlineContent = { Text(title, color = titleColor, maxLines = integerResource(R.integer.limit_lines_summary), overflow = TextOverflow.Ellipsis) },
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.38f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        leadingContent = if (glyph != null) {
            {
                val iconColor = if (enabled) colors.onSurfaceVariant else colors.onSurfaceVariant
                CompositionLocalProvider(LocalContentColor provides iconColor) {
                    AppIcon(glyph, description = null)
                }
            }
        } else null,
        trailingContent = {
            Switch(checked = checked, onCheckedChange = null)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

/**
 * Groups settings rows with dividers automatically placed between them.
 */
@Composable
internal fun SettingsRowGroup(rows: List<@Composable () -> Unit>) {
    Column {
        rows.forEachIndexed { index, row ->
            row()
            if (index < rows.size - 1) {
                HorizontalDivider()
            }
        }
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 390)
@Composable
private fun SettingsRowPreviewLight() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        Surface {
            SettingsRowGroup(
                rows = listOf(
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_change_pin),
                            onClick = {},
                            glyph = AppGlyph.Lock
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_display_currency_label),
                            onClick = {},
                            glyph = AppGlyph.Currency,
                            value = "USD"
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.ledger_manage_budgets),
                            onClick = {},
                            glyph = AppGlyph.Budget
                        )
                    }
                )
            )
        }
    }
}

@Preview(name = "Dark", showBackground = true, widthDp = 390)
@Composable
private fun SettingsRowPreviewDark() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            SettingsRowGroup(
                rows = listOf(
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_change_pin),
                            onClick = {},
                            glyph = AppGlyph.Lock
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_sign_out),
                            onClick = {},
                            glyph = AppGlyph.SignOut,
                            destructive = true
                        )
                    }
                )
            )
        }
    }
}

@Preview(name = "Disabled", showBackground = true, widthDp = 390)
@Composable
private fun SettingsRowPreviewDisabled() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            SettingsRowGroup(
                rows = listOf(
                    {
                        SettingsRow(
                            title = stringResource(R.string.ledger_save_backup),
                            onClick = {},
                            glyph = AppGlyph.Backup,
                            enabled = false
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.ledger_restore_backup),
                            onClick = {},
                            glyph = AppGlyph.Restore
                        )
                    }
                )
            )
        }
    }
}

@Preview(name = "With value and chevron", showBackground = true, widthDp = 390)
@Composable
private fun SettingsRowPreviewWithValue() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            SettingsRowGroup(
                rows = listOf(
                    {
                        SettingsRow(
                            title = stringResource(R.string.ledger_manage_budgets),
                            onClick = {},
                            glyph = AppGlyph.Budget
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_display_currency_label),
                            onClick = {},
                            glyph = AppGlyph.Currency,
                            value = "USD",
                            showChevron = false
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_default_category_label),
                            onClick = {},
                            glyph = AppGlyph.Category,
                            value = "Groceries",
                            showChevron = false
                        )
                    }
                )
            )
        }
    }
}

@Preview(name = "With Switch", showBackground = true, widthDp = 390)
@Composable
private fun SettingsRowPreviewWithSwitch() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            SettingsRowGroup(
                rows = listOf(
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_biometric_auth),
                            onClick = {},
                            glyph = AppGlyph.Fingerprint,
                            trailing = {
                                Switch(checked = true, onCheckedChange = {})
                            }
                        )
                    },
                    {
                        SettingsRow(
                            title = stringResource(R.string.settings_biometric_auth),
                            onClick = {},
                            glyph = AppGlyph.Fingerprint,
                            trailing = {
                                Switch(checked = false, onCheckedChange = {})
                            }
                        )
                    }
                )
            )
        }
    }
}
