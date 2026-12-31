package com.sparkwave.walletatease.feature.settings

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.RecurringRule
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.feature.authentication.GoogleProfile
import com.sparkwave.walletatease.feature.authentication.LocalProfile
import com.sparkwave.walletatease.feature.legal.LegalDocumentScreen
import com.sparkwave.walletatease.feature.main.Schedule
import com.sparkwave.walletatease.feature.settings.categories.ManageCategoriesScreen
import com.sparkwave.walletatease.feature.settings.recurring.RecurringPaymentsScreen
import com.sparkwave.walletatease.feature.settings.reminders.LocationRemindersScreen
import com.sparkwave.walletatease.feature.settings.sections.AppearanceSection
import com.sparkwave.walletatease.feature.settings.sections.DataManagementSection
import com.sparkwave.walletatease.feature.settings.sections.DeveloperSettingsSection
import com.sparkwave.walletatease.feature.settings.sections.LegalSection
import com.sparkwave.walletatease.feature.settings.sections.PreferencesSection
import com.sparkwave.walletatease.feature.settings.sections.ProfileSection
import com.sparkwave.walletatease.feature.settings.sections.SecuritySection
import com.sparkwave.walletatease.feature.settings.sections.SignOutSection
import com.sparkwave.walletatease.feature.settings.sections.ThemeSection

private const val PAGE_MAIN = 0
private const val PAGE_CATEGORIES = 2
private const val PAGE_RECURRING = 3
private const val PAGE_REMINDERS = 4
private const val PAGE_CONNECTED_ACCOUNTS = 5
private const val PAGE_PRIVACY = 6
private const val PAGE_TERMS = 7
/** Couldn't sync page; MainRoute builds its list only while this page is open. */
internal const val PAGE_SYNC_ISSUES = 8

/** Settings focus key: scroll the main page to the Online sync switch and highlight it. */
internal const val SETTINGS_FOCUS_ONLINE_SYNC = "online_sync"
private const val PAGE_APP_TOGGLES = 9
private const val PAGE_RESET = 10

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    page: Int,
    onPage: (Int) -> Unit,
    onBack: () -> Unit,
    categories: List<String>,
    categoryIcons: Map<String, String>,
    iconOverrides: Set<String>,
    rules: Map<Boolean, List<Schedule>>,
    threshold: Int,
    onThreshold: (Int) -> Unit,
    onExport: () -> Unit,
    categoryEditorState: com.sparkwave.walletatease.feature.settings.categories.CategoryEditState?,
    onOpenCategoryEditor: (com.sparkwave.walletatease.feature.settings.categories.CategoryEditState) -> Unit,
    onCloseCategoryEditor: () -> Unit,
    onSaveCategory: (original: String?, parent: String?, leaf: String, icon: String, onComplete: (String?) -> Unit) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onChangeIcon: (String, String, onComplete: (String?) -> Unit) -> Unit,
    onResetIcon: (String) -> Unit,
    onAddRule: (Boolean) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onBudgets: () -> Unit,
    onReorder: (List<String>, Int, Int) -> Unit,
    feedback: SnackbarHostState,
    syncStatus: com.sparkwave.walletatease.core.sync.SyncStatus,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    recurringEditor: (@Composable () -> Unit)? = null,
    // Phase 5: Collaboration parameters
    ledgers: List<com.sparkwave.walletatease.core.model.LedgerInfo> = emptyList(),
    currentUserUid: String = "",
    onInviteMember: (ledgerId: String, email: String, role: com.sparkwave.walletatease.core.model.MemberRole) -> Unit = { _, _, _ -> },
    onRemoveMember: (ledgerId: String, memberId: String) -> Unit = { _, _ -> },
    onLeaveLedger: (ledgerId: String) -> Unit = {},
    onRenameLedger: (ledgerId: String, newName: String) -> Unit = { _, _ -> },
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    // Couldn't sync page (quarantined rows, grouped by ledger)
    syncIssues: List<Pair<String, List<com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem>>> = emptyList(),
    onRetryIssue: (com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem) -> Unit = {},
    onRetryAllIssues: () -> Unit = {},
    onDiscardIssue: (com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem) -> Unit = {},
    onDiscardAllIssues: (ledgerId: String) -> Unit = {},
    // Reset page rescue backup
    onRescueBackup: () -> Unit = {},
    activeLedgerName: String,
    // One-shot row to scroll to and highlight on the main page (SETTINGS_FOCUS_*), then [onFocusShown].
    focus: String? = null,
    onFocusShown: () -> Unit = {}
) {
    // 0 = recurring expenses, 1 = recurring income; drives both the tabs and the add button.
    // Declared before the editor early-returns so the tab survives opening and closing an editor.
    var recurringTab by rememberSaveable { mutableIntStateOf(0) }
    if (recurringEditor != null) {
        recurringEditor()
        return
    }
    // The legal pages are their own full-screen Scaffold: a WebView can't sit inside ScreenContent.
    if (page == PAGE_PRIVACY || page == PAGE_TERMS) {
        val privacy = page == PAGE_PRIVACY
        LegalDocumentScreen(
            title = stringResource(if (privacy) R.string.legal_privacy_title else R.string.legal_terms_title),
            url = if (privacy) LegalDocuments.PRIVACY_URL else LegalDocuments.TERMS_URL,
            onBack = onBack
        )
        return
    }
    // The editor is its own full-screen Scaffold. Hosting it inside the Settings Scaffold
    // stacked two top bars (top cut off) and consumed the navigation-bar inset (bottom bar under the system buttons).
    if (categoryEditorState != null) {
        com.sparkwave.walletatease.feature.settings.categories.CategoryEditorScreen(
            state = categoryEditorState,
            categoryIcons = categoryIcons,
            categories = categories,
            iconOverrides = iconOverrides,
            onBack = onCloseCategoryEditor,
            onSave = { leafName, iconKey ->
                val fullName = if (categoryEditorState.parent != null) "${categoryEditorState.parent} › $leafName" else leafName
                val isNameUnchanged = categoryEditorState.originalName == fullName
                val currentIcon = iconKey ?: com.sparkwave.walletatease.core.model.categoryCatalog.defaultIconKey(fullName) ?: "tag"
                val originalResolvedIcon = com.sparkwave.walletatease.core.model.resolveIconKey(categoryIcons[categoryEditorState.originalName.orEmpty()]) ?: com.sparkwave.walletatease.core.model.categoryCatalog.defaultIconKey(categoryEditorState.originalName.orEmpty())
                val isIconUnchanged = com.sparkwave.walletatease.core.model.resolveIconKey(currentIcon) == originalResolvedIcon

                if (isNameUnchanged && isIconUnchanged) {
                    onCloseCategoryEditor()
                    return@CategoryEditorScreen
                }

                if (categoryEditorState.isIncome || (isNameUnchanged && !isIconUnchanged)) {
                    onChangeIcon(categoryEditorState.originalName ?: fullName, currentIcon) { error ->
                        if (error == null) {
                            onCloseCategoryEditor()
                        }
                    }
                } else {
                    onSaveCategory(categoryEditorState.originalName, categoryEditorState.parent, leafName, currentIcon) { error ->
                        if (error == null) {
                            onCloseCategoryEditor()
                        }
                    }
                }
            },
            onDelete = if (categoryEditorState.isCustom && categoryEditorState.originalName != null) {
                {
                    onDeleteCategory(categoryEditorState.originalName)
                    onCloseCategoryEditor()
                }
            } else null,
            onResetIcon = if (categoryEditorState.originalName != null && categoryEditorState.originalName in iconOverrides) {
                {
                    onResetIcon(categoryEditorState.originalName)
                    onCloseCategoryEditor()
                }
            } else null
        )
        return
    }
    // Reset Data is its own full-screen Scaffold with LazyColumn; render it before the Settings Scaffold
    if (page == PAGE_RESET) {
        val vm: com.sparkwave.walletatease.feature.settings.reset.DataResetViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
        val state = vm.state.collectAsStateWithLifecycle().value

        // Refresh on entry
        androidx.compose.runtime.LaunchedEffect(Unit) {
            vm.refresh()
        }

        com.sparkwave.walletatease.feature.settings.reset.ResetDataScreen(
            state = state,
            onSoftScope = vm::onSoftScope,
            onTogglePerson = vm::onTogglePerson,
            onSoftReset = vm::onSoftReset,
            onToggleHard = vm::onToggleHard,
            onSelectAllHard = vm::onSelectAllHard,
            onHardReset = vm::onHardReset,
            onBack = { onPage(PAGE_MAIN) }
        )

        // Show dialogs
        state.warning?.let { counts ->
            com.sparkwave.walletatease.feature.settings.reset.ResetWarningDialog(
                counts = counts,
                hard = state.warningKind == com.sparkwave.walletatease.core.datareset.ResetKind.HARD,
                activeLedgerName = activeLedgerName,
                onBackupFirst = onRescueBackup,
                onConfirm = {
                    if (state.warningKind == com.sparkwave.walletatease.core.datareset.ResetKind.HARD) {
                        vm.onConfirmHard()
                    } else {
                        vm.onConfirmSoft()
                    }
                },
                onDismiss = vm::dismissWarning
            )
        }

        state.busy?.let { progress ->
            com.sparkwave.walletatease.feature.settings.reset.ResetProgressDialog(progress)
        }

        state.results?.let { results ->
            com.sparkwave.walletatease.feature.settings.reset.ResetResultDialog(
                results = results,
                onDismiss = vm::dismissResults
            )
        }

        return
    }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(feedback) },
        bottomBar = {
            if (page == PAGE_RECURRING) {
                val income = recurringTab == 1
                com.sparkwave.walletatease.core.ui.components.BottomActionBar(
                    primary = com.sparkwave.walletatease.core.ui.components.BottomAction(
                        stringResource(if (income) R.string.ledger_add_recurring_income else R.string.ledger_add_recurring_expense),
                        { onAddRule(income) }
                    )
                )
            } else if (page == PAGE_SYNC_ISSUES && syncIssues.isNotEmpty()) {
                com.sparkwave.walletatease.core.ui.components.BottomActionBar(
                    primary = com.sparkwave.walletatease.core.ui.components.BottomAction(
                        stringResource(R.string.sync_issues_retry_all),
                        onRetryAllIssues,
                        tag = "sync-issues-retry-all"
                    )
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    val title = when (page) {
                        PAGE_CATEGORIES -> R.string.settings_manage_categories
                        PAGE_RECURRING -> R.string.ledger_recurring_payments
                        PAGE_REMINDERS -> R.string.ledger_location_reminders
                        PAGE_CONNECTED_ACCOUNTS -> R.string.collab_title
                        PAGE_SYNC_ISSUES -> R.string.sync_issues_title
                        PAGE_APP_TOGGLES -> R.string.settings_app_toggles
                        PAGE_RESET -> R.string.reset_data_title
                        else -> R.string.ledger_settings_title
                    }
                    TopBarTitle(stringResource(title))
                },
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
                    categoryIcons = categoryIcons,
                    iconOverrides = iconOverrides,
                    rules = rules,
                    threshold = threshold,
                    onThreshold = onThreshold,
                    onExport = onExport,
                    onOpenCategoryEditor = onOpenCategoryEditor,
                    onSaveCategory = onSaveCategory,
                    onDeleteCategory = onDeleteCategory,
                    onChangeIcon = onChangeIcon,
                    onResetIcon = onResetIcon,
                    onAddRule = onAddRule,
                    onToggleRule = onToggleRule,
                    onEditRule = onEditRule,
                    onDeleteRule = onDeleteRule,
                    onBackup = onBackup,
                    onRestore = onRestore,
                    onBudgets = onBudgets,
                    onReorder = onReorder,
                    recurringTab = recurringTab,
                    onRecurringTab = { recurringTab = it },
                    syncStatus = syncStatus,
                    onToggleSync = onToggleSync,
                    onSyncNow = onSyncNow,
                    ledgers = ledgers,
                    currentUserUid = currentUserUid,
                    onInviteMember = onInviteMember,
                    onRemoveMember = onRemoveMember,
                    onLeaveLedger = onLeaveLedger,
                    onRenameLedger = onRenameLedger,
                    onDeleteLedger = onDeleteLedger,
                    syncIssues = syncIssues,
                    onRetryIssue = onRetryIssue,
                    onDiscardIssue = onDiscardIssue,
                    onDiscardAllIssues = onDiscardAllIssues,
                    feedback = feedback,
                    focus = focus,
                    onFocusShown = onFocusShown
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
    categoryIcons: Map<String, String>,
    iconOverrides: Set<String>,
    rules: Map<Boolean, List<Schedule>>,
    threshold: Int,
    onThreshold: (Int) -> Unit,
    onExport: () -> Unit,
    onOpenCategoryEditor: (com.sparkwave.walletatease.feature.settings.categories.CategoryEditState) -> Unit,
    onSaveCategory: (original: String?, parent: String?, leaf: String, icon: String, onComplete: (String?) -> Unit) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onChangeIcon: (String, String, onComplete: (String?) -> Unit) -> Unit,
    onResetIcon: (String) -> Unit,
    onAddRule: (Boolean) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onBudgets: () -> Unit,
    onReorder: (List<String>, Int, Int) -> Unit,
    recurringTab: Int,
    onRecurringTab: (Int) -> Unit,
    syncStatus: com.sparkwave.walletatease.core.sync.SyncStatus,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    ledgers: List<com.sparkwave.walletatease.core.model.LedgerInfo>,
    currentUserUid: String,
    onInviteMember: (ledgerId: String, email: String, role: com.sparkwave.walletatease.core.model.MemberRole) -> Unit,
    onRemoveMember: (ledgerId: String, memberId: String) -> Unit,
    onLeaveLedger: (ledgerId: String) -> Unit,
    onRenameLedger: (ledgerId: String, newName: String) -> Unit,
    onDeleteLedger: (ledgerId: String) -> Unit,
    syncIssues: List<Pair<String, List<com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem>>>,
    onRetryIssue: (com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem) -> Unit,
    onDiscardIssue: (com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem) -> Unit,
    onDiscardAllIssues: (ledgerId: String) -> Unit,
    feedback: SnackbarHostState,
    focus: String?,
    onFocusShown: () -> Unit
) {
    // PAGE_APP_TOGGLES has fillMaxSize LazyColumn, render it outside ScreenContent like PAGE_RESET
    if (page == PAGE_APP_TOGGLES) {
        val vm: com.sparkwave.walletatease.feature.settings.apptoggles.FeatureTogglesViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
        val toggles = vm.toggles.collectAsStateWithLifecycle().value
        Box(Modifier.padding(insets)) {
            com.sparkwave.walletatease.feature.settings.apptoggles.AppTogglesScreen(
                toggles = toggles,
                onToggle = vm::set,
                onResetAll = vm::resetAll
            )
        }
        return
    }

    ScreenContent(insets, bottomSpacing = 16.dp) {
        when (page) {
            PAGE_CATEGORIES -> ManageCategoriesScreen(
                categories = categories,
                categoryIcons = categoryIcons,
                onOpenEditor = onOpenCategoryEditor,
                onReorder = onReorder
            )
            PAGE_RECURRING -> RecurringPaymentsScreen(
                rules = rules,
                selectedTab = recurringTab,
                onTabChange = onRecurringTab,
                onToggleRule = onToggleRule,
                onEditRule = onEditRule,
                onDeleteRule = onDeleteRule
            )
            PAGE_REMINDERS -> LocationRemindersScreen(categories)
            PAGE_CONNECTED_ACCOUNTS -> com.sparkwave.walletatease.feature.settings.connectedaccounts.ConnectedAccountsScreen(
                insets = PaddingValues(0.dp),
                ledgers = ledgers,
                currentUserUid = currentUserUid,
                onInvite = onInviteMember,
                onRemoveMember = onRemoveMember,
                onLeave = onLeaveLedger,
                onRenameLedger = onRenameLedger,
                onDeleteLedger = onDeleteLedger
            )
            PAGE_SYNC_ISSUES -> com.sparkwave.walletatease.feature.settings.syncissues.SyncIssuesScreen(
                groups = syncIssues,
                onRetry = onRetryIssue,
                onDiscard = onDiscardIssue,
                onDiscardAll = onDiscardAllIssues
            )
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
                        onReminders = { onPage(PAGE_REMINDERS) },
                        onConnectedAccounts = { onPage(PAGE_CONNECTED_ACCOUNTS) }
                    )
                }
                DataManagementSection(
                    onBackup, onRestore, onExport, syncStatus, onToggleSync, onSyncNow,
                    onSyncIssues = { onPage(PAGE_SYNC_ISSUES) },
                    onReset = { onPage(PAGE_RESET) },
                    highlightSync = focus == SETTINGS_FOCUS_ONLINE_SYNC,
                    onHighlightShown = onFocusShown
                )
                SecuritySection()
                LegalSection(onPrivacy = { onPage(PAGE_PRIVACY) }, onTerms = { onPage(PAGE_TERMS) })
                DeveloperSettingsSection(
                    syncEnabled = syncStatus.enabled,
                    feedback = feedback,
                    onAppToggles = { onPage(PAGE_APP_TOGGLES) }
                )
                SignOutSection()
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun SettingsScreenPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        CompositionLocalProvider(LocalProfile provides GoogleProfile("Sam", "sam@example.com", null)) {
            SettingsScreen(
                page = 0,
                onPage = {},
                onBack = {},
                categories = listOf("Groceries", "Eat Out", "Transport"),
                categoryIcons = emptyMap(),
                iconOverrides = emptySet(),
                rules = emptyMap(),
                threshold = 80,
                onThreshold = {},
                onExport = {},
                onSaveCategory = { _, _, _, _, callback -> callback(null) },
                onDeleteCategory = {},
                onChangeIcon = { _, _, callback -> callback(null) },
                onResetIcon = {},
                onAddRule = {},
                onToggleRule = { _, _ -> },
                onEditRule = {},
                onDeleteRule = {},
                onBackup = {},
                onRestore = {},
                onBudgets = {},
                categoryEditorState = null,
                onOpenCategoryEditor = {},
                onCloseCategoryEditor = {},
                onReorder = { _, _, _ -> },
                feedback = SnackbarHostState(),
                syncStatus = com.sparkwave.walletatease.core.sync.SyncStatus(false, com.sparkwave.walletatease.core.sync.SyncStatus.State.IDLE, null, 0, null),
                onToggleSync = {},
                onSyncNow = {},
                ledgers = emptyList(),
                currentUserUid = "",
                onInviteMember = { _, _, _ -> },
                onRemoveMember = { _, _ -> },
                onLeaveLedger = {},
                onRenameLedger = { _, _ -> },
                onDeleteLedger = {},
                onRescueBackup = {},
                activeLedgerName = "Personal"
            )
        }
    }
}
