package com.app.walletiq.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.RecurringRule
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ScreenContent
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.feature.main.Schedule
import com.app.walletiq.feature.settings.categories.CategorySettingsScreen
import com.app.walletiq.feature.settings.recurring.RecurringPaymentsScreen
import com.app.walletiq.feature.settings.reminders.LocationRemindersScreen
import com.app.walletiq.feature.settings.sections.AppearanceSection
import com.app.walletiq.feature.settings.sections.DataManagementSection
import com.app.walletiq.feature.settings.sections.PreferencesSection
import com.app.walletiq.feature.settings.sections.ProfileSection
import com.app.walletiq.feature.settings.sections.SecuritySection
import com.app.walletiq.feature.settings.sections.SignOutSection
import com.app.walletiq.feature.settings.sections.ThemeSection

private const val PAGE_MAIN = 0
private const val PAGE_CATEGORIES = 2
private const val PAGE_RECURRING = 3
private const val PAGE_REMINDERS = 4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    page: Int,
    onPage: (Int) -> Unit,
    onBack: () -> Unit,
    categories: List<String>,
    rules: Map<Boolean, List<Schedule>>,
    threshold: Int,
    onThreshold: (Int) -> Unit,
    onExport: () -> Unit,
    onAddCategory: (Boolean) -> Unit,
    onEditCategory: (String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onAddRule: (Boolean) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onBudgets: () -> Unit,
    feedback: SnackbarHostState
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(feedback) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ledger_settings_title), style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
                SettingsContent(
                    insets = padding,
                    page = page,
                    onPage = onPage,
                    categories = categories,
                    rules = rules,
                    threshold = threshold,
                    onThreshold = onThreshold,
                    onExport = onExport,
                    onAddCategory = onAddCategory,
                    onEditCategory = onEditCategory,
                    onDeleteCategory = onDeleteCategory,
                    onAddRule = onAddRule,
                    onToggleRule = onToggleRule,
                    onEditRule = onEditRule,
                    onDeleteRule = onDeleteRule,
                    onBackup = onBackup,
                    onRestore = onRestore,
                    onBudgets = onBudgets
                )
            }
        }
    }
}

@Composable
private fun SettingsContent(
    insets: PaddingValues,
    page: Int,
    onPage: (Int) -> Unit,
    categories: List<String>,
    rules: Map<Boolean, List<Schedule>>,
    threshold: Int,
    onThreshold: (Int) -> Unit,
    onExport: () -> Unit,
    onAddCategory: (Boolean) -> Unit,
    onEditCategory: (String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onAddRule: (Boolean) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onBudgets: () -> Unit
) {
    ScreenContent(insets, bottomSpacing = 16.dp) {
        if (page != PAGE_MAIN) TextButton(onClick = { onPage(PAGE_MAIN) }) { Text(stringResource(R.string.ledger_back_to_settings)) }
        when (page) {
            PAGE_CATEGORIES -> CategorySettingsScreen(categories, onAddCategory, onEditCategory, onDeleteCategory)
            PAGE_RECURRING -> RecurringPaymentsScreen(rules, onAddRule, onToggleRule, onEditRule, onDeleteRule)
            PAGE_REMINDERS -> LocationRemindersScreen(categories)
            else -> {
                ProfileSection()
                AppearanceSection()
                ThemeSection()
                PanelCard {
                    SectionTitle(stringResource(R.string.ledger_preferences))
                    PreferencesSection(
                        categories = categories,
                        threshold = threshold,
                        onThreshold = onThreshold,
                        onBudgets = onBudgets,
                        onCategories = { onPage(PAGE_CATEGORIES) },
                        onRecurring = { onPage(PAGE_RECURRING) },
                        onReminders = { onPage(PAGE_REMINDERS) }
                    )
                }
                DataManagementSection(onBackup, onRestore, onExport)
                SecuritySection()
                SignOutSection()
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun SettingsScreenPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        SettingsScreen(
            page = 0,
            onPage = {},
            onBack = {},
            categories = listOf("Groceries", "Dining", "Transport"),
            rules = emptyMap(),
            threshold = 80,
            onThreshold = {},
            onExport = {},
            onAddCategory = {},
            onEditCategory = {},
            onDeleteCategory = {},
            onAddRule = {},
            onToggleRule = { _, _ -> },
            onEditRule = {},
            onDeleteRule = {},
            onBackup = {},
            onRestore = {},
            onBudgets = {},
            feedback = SnackbarHostState()
        )
    }
}
