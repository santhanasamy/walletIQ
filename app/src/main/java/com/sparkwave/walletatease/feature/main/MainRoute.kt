package com.sparkwave.walletatease.feature.main

import androidx.compose.foundation.layout.padding
import com.sparkwave.walletatease.core.ui.components.EmptyStateTone
import com.sparkwave.walletatease.core.ui.components.EmptyStateSize
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.PreferencesState
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.feature.transactioneditor.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import com.sparkwave.walletatease.feature.categories.CategoryTarget
import com.sparkwave.walletatease.feature.categories.CategoryViewModel
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.categories.LocalSettings
import com.sparkwave.walletatease.feature.categories.orderedCategories
import com.sparkwave.walletatease.feature.categories.components.CategorySelectors
import com.sparkwave.walletatease.core.model.pickableCategories
import com.sparkwave.walletatease.core.model.defaultCategory
import androidx.compose.ui.platform.LocalContext
import com.sparkwave.walletatease.core.ui.asString
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.rememberCoroutineScope
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.clip
import com.sparkwave.walletatease.core.ui.components.TransactionRow
import com.sparkwave.walletatease.feature.home.HomeScreen
import com.sparkwave.walletatease.feature.transactions.TransactionsScreen
import com.sparkwave.walletatease.feature.transactions.TxRange
import com.sparkwave.walletatease.feature.transactions.bounds
import com.sparkwave.walletatease.feature.transactions.exportScope
import com.sparkwave.walletatease.feature.transactions.exportSummary
import com.sparkwave.walletatease.feature.transactions.rangeLabel
import com.sparkwave.walletatease.feature.transactions.components.ExportConfirmDialog
import com.sparkwave.walletatease.feature.transactions.components.txRangeChipLabel
import com.sparkwave.walletatease.feature.settings.SettingsScreen
import com.sparkwave.walletatease.feature.settings.SyncOperation
import com.sparkwave.walletatease.feature.main.RescueBackupOutcome


@Composable
internal fun MainRoute(vm: LedgerViewModel, editor: EditorViewModel, prefs: PreferencesState,
                        suggestion: String?, onSuggestionUsed: () -> Unit) {
 val state by vm.state.collectAsStateWithLifecycle()
 LaunchedEffect(prefs.threshold) { vm.threshold(prefs.threshold) }
 val screen = when (val value = state) {
  LedgerState.Loading -> {
   Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
   return
  }
  LedgerState.Error -> {
   Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    EmptyState(
     glyph = AppGlyph.Alerts,
     title = stringResource(R.string.ledger_error_load_title),
     message = stringResource(R.string.ledger_error_load_message),
     size = EmptyStateSize.Page,
     tone = EmptyStateTone.Error,
     actionLabel = stringResource(R.string.ledger_error_retry),
     onAction = vm::retry
    )
   }
   return
  }
  is LedgerState.Ready -> value.data
 }
 val budgets = screen.ledger.budgets
 val rules = screen.schedules
 val categories = orderedCategories(screen.ledger.categories)
 val pickable = pickableCategories(categories)
 val categoryIcons = screen.ledger.icons
 val categoryEditor: CategoryViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val categoryDraft by categoryEditor.state.collectAsStateWithLifecycle()
 val settingsViewModel: com.sparkwave.walletatease.feature.settings.SettingsViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val syncStatus by settingsViewModel.syncStatus.collectAsStateWithLifecycle()
 val syncIssuesViewModel: com.sparkwave.walletatease.feature.settings.syncissues.SyncIssuesViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val mergeChoice by settingsViewModel.mergeChoice.collectAsStateWithLifecycle()
 // Account notices: the first-sync confirmation (S4) here, the linked account for Ledger Details (S3).
 val accountNotice: com.sparkwave.walletatease.feature.accountlink.AccountNoticeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val accountNoticeState by accountNotice.state.collectAsStateWithLifecycle()
 val linkedAccount = com.sparkwave.walletatease.feature.accountlink.LocalLinkedAccount.current
 val signedIn = com.sparkwave.walletatease.feature.authentication.LocalProfile.current != null
 var showMergeConflictDialog by rememberSaveable { mutableStateOf(false) }
 var showUseCloudConfirmDialog by rememberSaveable { mutableStateOf(false) }
 var mergeInProgress by rememberSaveable { mutableStateOf(false) }
 var waitingForRescueBackup by rememberSaveable { mutableStateOf(false) }
 // Phase 5: Collaboration
 val collaborationViewModel: com.sparkwave.walletatease.feature.settings.connectedaccounts.CollaborationViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val pendingInvites by collaborationViewModel.pendingInvites.collectAsStateWithLifecycle(emptyList())
 val needsEmailVerification by collaborationViewModel.needsEmailVerification.collectAsStateWithLifecycle()
 // Verification only shows up after a reload, so re-check whenever the app comes back (e.g. from the mail app).
 androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
  collaborationViewModel.refreshVerification()
 }
 // No sync runs at unlock otherwise: queue one so ledgers shared from other devices are discovered now.
 LaunchedEffect(Unit) { settingsViewModel.requestBackgroundSync() }
 // Feature toggles
 val featureTogglesViewModel: com.sparkwave.walletatease.feature.settings.apptoggles.FeatureTogglesViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val featureToggles by featureTogglesViewModel.toggles.collectAsStateWithLifecycle()
 val useFullScreenSwitcher = featureToggles.firstOrNull { it.key == com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys.LEDGER_SWITCHER_FULLSCREEN_V1 }?.enabled != false
 val infoStyle = if (featureToggles.firstOrNull { it.key == com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys.ONBOARDING_FIGMA_STYLE }?.enabled != false)
  com.sparkwave.walletatease.feature.onboarding.OnboardingStyle.Figma else com.sparkwave.walletatease.feature.onboarding.OnboardingStyle.AppTheme
 var categoryToDelete by rememberSaveable { mutableStateOf<String?>(null) }
 var showCreateSharedLedgerDialog by rememberSaveable { mutableStateOf(false) }
 var showNewTripDialog by rememberSaveable { mutableStateOf(false) }
 var showSyncRequiredDialog by rememberSaveable { mutableStateOf(false) }
 var showSettleUpDialog by rememberSaveable { mutableStateOf(false) }
 val tab by vm.tab.collectAsStateWithLifecycle()
 val settingsPage by vm.page.collectAsStateWithLifecycle()
 val settingsFocus by vm.settingsFocus.collectAsStateWithLifecycle()
 val settingsOpen by vm.settingsOpen.collectAsStateWithLifecycle()
 val categoryEditorOpen by vm.categoryEditorOpen.collectAsStateWithLifecycle()
 val tripDetailsOpen by vm.tripDetailsOpen.collectAsStateWithLifecycle()
 val ledgerDetailsId by vm.ledgerDetailsId.collectAsStateWithLifecycle()
 val selectedDay by vm.day.collectAsStateWithLifecycle()
 val search by vm.query.collectAsStateWithLifecycle()
 val txFilter by vm.txFilter.collectAsStateWithLifecycle()
 val today = vm.today()
 val visibleTx = screen.filtered(txFilter, search, today)
 var exportConfirmOpen by rememberSaveable { mutableStateOf(false) }
 var alertsVisible by rememberSaveable { mutableStateOf(false) }
 // Phase 2: Ledger switcher
 val ledgers by vm.ledgers.collectAsStateWithLifecycle()
 val ledgersLoaded by vm.ledgersLoaded.collectAsStateWithLifecycle()
 val activeLedger by vm.activeLedger.collectAsStateWithLifecycle()
 var ledgerSwitcherVisible by rememberSaveable { mutableStateOf(false) }
 // Phase 3: Trip management
 val tripMembers by vm.tripMembers.collectAsStateWithLifecycle()
 val tripBalances by vm.tripBalances.collectAsStateWithLifecycle()
 val tripSettlements by vm.tripSettlements.collectAsStateWithLifecycle()
 val tripSpentByPerson by vm.tripSpentByPerson.collectAsStateWithLifecycle()
 val tripPaidByPerson by vm.tripPaidByPerson.collectAsStateWithLifecycle()
 val tripSummary by vm.tripSummary.collectAsStateWithLifecycle()
 val isTrip = activeLedger?.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP
 val isTripArchived = activeLedger?.archived == true
 // Viewers of a shared or trip ledger can only look: add and edit actions are hidden or ignored.
 val canEdit by vm.canEdit.collectAsStateWithLifecycle()
 var categoryEditorState by rememberSaveable { mutableStateOf<com.sparkwave.walletatease.feature.settings.categories.CategoryEditState?>(null) }
 val closeSwitcher = { ledgerSwitcherVisible = false }
 BackHandler(tab != 0 || settingsOpen || categoryEditorOpen || tripDetailsOpen || ledgerDetailsId != null || (ledgerSwitcherVisible && useFullScreenSwitcher)) {
  if (ledgerSwitcherVisible && useFullScreenSwitcher) {
   closeSwitcher()
  } else {
   vm.back()
  }
 }
 // A ledger deleted or left elsewhere (or by sync) closes its Ledger Details page.
 LaunchedEffect(ledgerDetailsId, ledgers, ledgersLoaded) {
  if (com.sparkwave.walletatease.feature.ledgers.shouldCloseDetails(ledgerDetailsId, ledgers, ledgersLoaded)) vm.closeLedgerDetails()
 }
 var deletingRuleId by rememberSaveable { mutableStateOf<String?>(null) }
 var calendarDay by remember { mutableStateOf<LocalDate?>(null) }
 val confirming by vm.confirming.collectAsStateWithLifecycle()
 val restoreOwner by vm.restoreOwner.collectAsStateWithLifecycle()
 val selectedMonth = screen.month
 val selectMonth: (YearMonth) -> Unit = vm::month
 val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
  uri?.let { vm.export(it.toString(), false, prefs.currency) }
 }
 val rescueBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
  uri?.let { vm.saveRescueBackup(it.toString()) }
 }
 val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
  uri?.let { vm.read(it.toString()) }
 }
 val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
  uri?.let { vm.export(it.toString(), true, prefs.currency) }
 }
 val filteredExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
  uri?.let { vm.exportFiltered(it.toString(), prefs.currency) }
 }
 var pendingDelete by remember { mutableStateOf<Entry?>(null) }
 var previewEntry by remember { mutableStateOf<Entry?>(null) }
 val plans: PlanViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val plan by plans.state.collectAsStateWithLifecycle()
 val monthly = screen.monthly
 val spending = screen.spending
 val warnings = screen.warnings
 val threshold = screen.threshold
 val previousSpending = screen.previous
 val draft by editor.state.collectAsStateWithLifecycle()
 val preferred = defaultCategory(prefs.preferred, pickable)
 // Current user's member ID in the active trip
 val currentMemberId = if (isTrip) tripMembers.find { it.uid == collaborationViewModel.currentUserUid }?.id.orEmpty() else ""
 fun newTransaction(income: Boolean = false, date: String? = null) {
  if (!canEdit) return
  editor.open(null, income, date, preferred, isTrip, currentMemberId, tripMembers)
 }
 LaunchedEffect(suggestion) {
  if (suggestion != null) {
   if (canEdit) editor.open(null, false, null, suggestion.takeIf { it in pickable } ?: preferred, isTrip, currentMemberId, tripMembers)
   onSuggestionUsed()
  }
 }
 LaunchedEffect(Unit) {
  // Navigate to Transactions tab after successfully saving a NEW entry
  editor.newEntrySaved.collect {
   vm.navigate(1)
  }
 }
 LaunchedEffect(Unit) {
  // Navigate to Transactions tab after successfully saving a NEW recurring rule
  plans.newRuleSaved.collect {
   vm.navigate(1)
  }
 }
 LaunchedEffect(mergeChoice) {
  if (mergeChoice != null) {
   showMergeConflictDialog = true
  }
 }
 val feedback = remember { SnackbarHostState() }
 val context = LocalContext.current
 val tripEntrySplits by vm.tripEntrySplits.collectAsStateWithLifecycle()
 val splitSummaryFor: (Entry) -> String? = { entry ->
  if (!isTrip) null else tripEntrySplits[entry.id]?.let {
   com.sparkwave.walletatease.feature.trips.buildSplitSummary(it.paidByMemberId, it.splitMode, it.splits.size, currentMemberId, tripMembers, context)
  }
 }
 val splitDetailsFor: (Entry) -> List<Pair<String, String>>? = { entry ->
  if (!isTrip) null else tripEntrySplits[entry.id]?.splits?.map { split ->
   val member = tripMembers.find { it.id == split.memberId }
   val name = when {
    split.memberId == currentMemberId -> context.getString(R.string.editor_trip_you)
    !member?.displayName.isNullOrBlank() -> member!!.displayName
    !member?.emailLower.isNullOrBlank() -> member!!.emailLower
    else -> context.getString(R.string.trip_unknown_member)
   }
   name to dollars(split.shareCents)
  }
 }
 val rescueBackupOutcome by vm.rescueBackupOutcome.collectAsStateWithLifecycle()
 val syncOperation by settingsViewModel.syncOperation.collectAsStateWithLifecycle()
 // Handle rescue backup completion for merge conflict resolution
 LaunchedEffect(rescueBackupOutcome, waitingForRescueBackup) {
  if (waitingForRescueBackup) {
   when (val outcome = rescueBackupOutcome) {
    is RescueBackupOutcome.Verified -> {
     // Backup was verified, now resolve with USE_CLOUD
     waitingForRescueBackup = false
     showUseCloudConfirmDialog = false
     vm.clearRescueBackupOutcome()
     settingsViewModel.resolveMergeConflict(com.sparkwave.walletatease.core.sync.MergeDecision.USE_CLOUD)
    }
    is RescueBackupOutcome.Failed -> {
     waitingForRescueBackup = false
     vm.clearRescueBackupOutcome()
     feedback.showSnackbar(outcome.reason.asString(context))
    }
    else -> { /* Saving or null */ }
   }
  }
 }
 // Handle sync operation errors
 LaunchedEffect(syncOperation) {
  when (val op = syncOperation) {
   is SyncOperation.Error -> {
    feedback.showSnackbar(op.message.asString(context))
    settingsViewModel.clearSyncOperation()
   }
   else -> { /* InProgress or null */ }
  }
 }
 val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
 LaunchedEffect(lifecycle, feedback) {
  lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
   launch {
    categoryEditor.events.collect { saved ->
     when (saved.target) {
      CategoryTarget.Transaction -> editor.state.value?.let { editor.edit(it.copy(category = saved.name)) }
      CategoryTarget.Plan -> plans.state.value?.let { plans.edit(it.copy(category = saved.name)) }
      CategoryTarget.Settings -> Unit
     }
     saved.error?.let { feedback.showSnackbar(it.asString(context)) }
    }
   }
   kotlinx.coroutines.flow.merge(vm.messages, editor.events).collect { feedback.showSnackbar(it.asString(context)) }
  }
 }
 val settings = LocalSettings.current
 val stateHolder = rememberSaveableStateHolder()
 val iconOverrides = screen.ledger.iconOverrides
 val scope = rememberCoroutineScope()
 // Invites show on Home for every ledger kind, trips included. An unverified email can't read
 // invites, so it gets the verify prompt instead.
 val resendVerification: () -> Unit = {
  collaborationViewModel.resendVerificationEmail { result ->
   val message = if (result.isSuccess) R.string.collab_verification_sent else R.string.collab_verification_send_failed
   scope.launch { feedback.showSnackbar(context.getString(message)) }
  }
 }
 val inviteBanner: @Composable () -> Unit = {
  if (needsEmailVerification) {
   com.sparkwave.walletatease.feature.home.components.VerifyEmailBanner(
    onResendVerification = resendVerification,
    onCheckVerified = {
     collaborationViewModel.refreshVerification { verified ->
      if (!verified) scope.launch { feedback.showSnackbar(context.getString(R.string.collab_verification_pending)) }
     }
    }
   )
  } else {
   pendingInvites.firstOrNull()?.let { invite ->
    com.sparkwave.walletatease.feature.home.components.InviteBanner(
     invite = invite,
     isEmailVerified = collaborationViewModel.isEmailVerified,
     onAccept = {
      collaborationViewModel.acceptInvite(invite) { result ->
       result.onSuccess { vm.retry() }
        .onFailure { scope.launch { feedback.showSnackbar(context.getString(R.string.collab_error_accept_failed)) } }
      }
     },
     onDecline = {
      collaborationViewModel.declineInvite(invite) { }
     },
     onResendVerification = resendVerification
    )
   }
  }
 }
 CompositionLocalProvider(LocalCategoryIcons provides categoryIcons) {
 val detailsTrip = activeLedger?.takeIf { isTrip }
 val detailsLedger = com.sparkwave.walletatease.feature.ledgers.resolveDetailsLedger(ledgerDetailsId, ledgers)
 if (detailsLedger != null) {
  // Full-screen Ledger details (personal or shared) for the ledger picked in the switcher. It does
  // not switch the active ledger.
  val ledgerId = detailsLedger.id
  val showError: (Int) -> Unit = { message -> scope.launch { feedback.showSnackbar(context.getString(message)) } }
  val leaveDetails: () -> Unit = {
   if (vm.activeLedgerId.value == ledgerId) {
    ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
   }
   vm.retry()
   vm.closeLedgerDetails()
  }
  val accountNow = com.sparkwave.walletatease.feature.accountlink.rememberMinuteNow()
  com.sparkwave.walletatease.feature.ledgers.LedgerDetailsScreen(
   ledger = detailsLedger,
   currentUserUid = collaborationViewModel.currentUserUid,
   linkedAccount = linkedAccount,
   linkedAccountSync = com.sparkwave.walletatease.feature.accountlink.ledgerDetailsSyncLine(syncStatus, signedIn, accountNow).asString(),
   feedback = feedback,
   onBack = vm::back,
   onSave = { name, emoji, onSaved ->
    collaborationViewModel.editLedger(ledgerId, name, emoji) { result ->
     result.onSuccess { onSaved(); vm.retry() }.onFailure { showError(R.string.collab_error_edit_failed) }
    }
   },
   onInvite = { email, name ->
    collaborationViewModel.inviteMember(ledgerId, email, com.sparkwave.walletatease.core.model.MemberRole.EDITOR, name) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_invite_failed) }
    }
   },
   onRemoveMember = { memberId ->
    collaborationViewModel.removeMember(ledgerId, memberId) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_remove_failed) }
    }
   },
   onDelete = {
    collaborationViewModel.deleteLedger(ledgerId) { result ->
     result.onSuccess { leaveDetails() }.onFailure { showError(R.string.collab_error_delete_failed) }
    }
   },
   onLeave = {
    collaborationViewModel.leaveLedger(ledgerId) { result ->
     result.onSuccess { leaveDetails() }.onFailure { showError(R.string.collab_error_leave_failed) }
    }
   }
  )
 } else if (tripDetailsOpen && detailsTrip != null) {
  // Full-screen Trip details replace the tabs, like Settings. The dialogs below (budget, settle up)
  // render after this branch, so they still show over it.
  val tripId = detailsTrip.id
  val uid = collaborationViewModel.currentUserUid
  val showError: (Int) -> Unit = { message -> scope.launch { feedback.showSnackbar(context.getString(message)) } }
  val leaveDetails: () -> Unit = {
   vm.closeTripDetails()
   ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
   vm.retry()
  }
  com.sparkwave.walletatease.feature.trips.TripDetailsScreen(
   trip = detailsTrip,
   members = tripMembers,
   currentUserUid = uid,
   summary = tripSummary,
   tripBudget = screen.ledger.tripBudget,
   balances = tripBalances,
   isOwner = com.sparkwave.walletatease.feature.ledgers.isLedgerOwner(detailsTrip, uid),
   feedback = feedback,
   onBack = vm::back,
   onEditTrip = { name, emoji, start, end, currency ->
    collaborationViewModel.editTrip(tripId, name, emoji, start, end, currency) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_edit_trip_failed) }
    }
   },
   onSetBudget = { current -> if (canEdit) plans.openBudget(com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET, current) },
   onAddParticipant = { email, name ->
    collaborationViewModel.inviteMember(tripId, email, com.sparkwave.walletatease.core.model.MemberRole.EDITOR, name) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_invite_failed) }
    }
   },
   onRenameParticipant = { memberId, name ->
    collaborationViewModel.renameMember(tripId, memberId, name) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_rename_member_failed) }
    }
   },
   onRemoveParticipant = { memberId ->
    collaborationViewModel.removeMember(tripId, memberId) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_remove_failed) }
    }
   },
   onSettleUp = { if (canEdit) showSettleUpDialog = true },
   onArchive = { archived ->
    collaborationViewModel.setArchived(tripId, archived) { result ->
     result.onSuccess { vm.retry() }.onFailure { showError(R.string.collab_error_archive_failed) }
    }
   },
   onDelete = {
    collaborationViewModel.deleteLedger(tripId) { result ->
     result.onSuccess { leaveDetails() }.onFailure { showError(R.string.collab_error_delete_failed) }
    }
   },
   onLeave = {
    collaborationViewModel.leaveLedger(tripId) { result ->
     result.onSuccess { leaveDetails() }.onFailure { showError(R.string.collab_error_leave_failed) }
    }
   }
  )
 } else if (ledgerSwitcherVisible && useFullScreenSwitcher) {
  // Full-screen Switch Ledger V1. It has its own snackbar host: MainScaffold's is not shown here, so
  // sync, delete and leave errors would otherwise be dropped.
  Box(Modifier.fillMaxSize()) {
  com.sparkwave.walletatease.feature.main.ledgerswitcher.LedgerSwitcherScreenV1(
   ledgers = ledgers,
   activeLedgerId = activeLedger?.id.orEmpty(),
   syncEnabled = syncStatus.enabled,
   signedIn = signedIn,
   currentUid = collaborationViewModel.currentUserUid,
   onBack = closeSwitcher,
   // The ledger-type guide's Enable sync: same path as the sync-required dialog (merge prompt, errors).
   onEnableSync = { settingsViewModel.toggleSync(true) },
   syncInProgress = syncOperation is SyncOperation.InProgress,
   // The guide's "Open Settings › Online sync" link: leave the switcher, scroll Settings to the switch.
   onOpenSyncSettings = {
    closeSwitcher()
    vm.openSettings(focus = com.sparkwave.walletatease.feature.settings.SETTINGS_FOCUS_ONLINE_SYNC)
   },
   infoStyle = infoStyle,
   onSelect = { id -> vm.selectLedger(id) },
   onCreateSharedLedger = {
    if (syncStatus.enabled) {
     showCreateSharedLedgerDialog = true
    } else {
     showSyncRequiredDialog = true
    }
   },
   onCreateTrip = {
    if (syncStatus.enabled) {
     showNewTripDialog = true
    } else {
     showSyncRequiredDialog = true
    }
   },
   onOpenDetails = { ledger ->
    if (ledger.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP) {
     vm.selectLedger(ledger.id)
     vm.openTripDetails()
    } else {
     vm.openLedgerDetails(ledger.id)
    }
   },
   onDeleteLedger = { ledgerId ->
    collaborationViewModel.deleteLedger(ledgerId) { result ->
     result.onSuccess {
      if (vm.activeLedgerId.value == ledgerId) {
       ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
      }
      vm.retry()
     }.onFailure { scope.launch { feedback.showSnackbar(context.getString(R.string.collab_error_delete_failed)) } }
    }
   },
   onLeaveLedger = { ledgerId ->
    collaborationViewModel.leaveLedger(ledgerId) { result ->
     result.onSuccess {
      if (vm.activeLedgerId.value == ledgerId) {
       ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
      }
      vm.retry()
     }.onFailure { scope.launch { feedback.showSnackbar(context.getString(R.string.collab_error_leave_failed)) } }
    }
   }
  )
  SnackbarHost(feedback, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
  }
 } else if (settingsOpen) {
  // The Couldn't sync list (one description query per row) is only built while its page is open.
  val syncIssuesOpen = settingsPage == com.sparkwave.walletatease.feature.settings.PAGE_SYNC_ISSUES
  val syncIssues = if (syncIssuesOpen) syncIssuesViewModel.state.collectAsStateWithLifecycle().value else emptyList()
  val syncIssuesMessage by syncIssuesViewModel.message.collectAsStateWithLifecycle()
  LaunchedEffect(syncIssuesMessage) {
   syncIssuesMessage?.let {
    feedback.showSnackbar(it.asString(context))
    syncIssuesViewModel.messageShown()
   }
  }
  SettingsScreen(
   page = settingsPage,
   onPage = { vm.openSettings(it) },
   focus = settingsFocus,
   onFocusShown = vm::settingsFocusShown,
   onBack = vm::back,
   categories = categories,
   categoryIcons = categoryIcons,
   iconOverrides = iconOverrides,
   rules = rules,
   threshold = threshold,
   onThreshold = { value -> settings?.update { copy(threshold = value) } },
   onExport = { exportLauncher.launch(vm.fileName(BackupKind.Transactions)) },
   categoryEditorState = if (categoryEditorOpen) categoryEditorState else null,
   onOpenCategoryEditor = { state ->
    if (!canEdit) return@SettingsScreen
    categoryEditorState = state
    vm.openCategoryEditor()
   },
   onCloseCategoryEditor = {
    vm.closeCategoryEditor()
    categoryEditorState = null
   },
   onSaveCategory = { original, parent, leaf, icon, onComplete ->
    scope.launch {
     val error = categoryEditor.saveFromSheet(original, parent, leaf, icon, categories)
     onComplete(error?.asString(context))
    }
   },
   onDeleteCategory = { if (canEdit) categoryToDelete = it },
   onChangeIcon = { name, iconKey, onComplete ->
    scope.launch {
     val error = categoryEditor.changeIconFromSheet(name, iconKey)
     onComplete(error?.asString(context))
    }
   },
   onResetIcon = { if (canEdit) vm.resetIcon(it) },
   onAddRule = { income -> if (canEdit) plans.open(pickable.firstOrNull().orEmpty(), income) },
   onToggleRule = { id, active -> if (canEdit) vm.toggle(id, active) },
   onEditRule = { rule ->
    if (!canEdit) return@SettingsScreen
    val posted = screen.schedules[rule.income]?.find { it.rule.id == rule.id }?.postedCount ?: 0
    plans.open(rule.category, rule.income, rule, posted)
   },
   onDeleteRule = { if (canEdit) deletingRuleId = it.id },
   onBackup = { backupLauncher.launch(vm.fileName(BackupKind.Backup)) },
   onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
   onBudgets = { vm.navigate(4) },
   onReorder = { siblings, index, offset -> settings?.move(siblings, index, offset) },
   feedback = feedback,
   syncStatus = syncStatus,
   onToggleSync = settingsViewModel::toggleSync,
   onSyncNow = settingsViewModel::syncNow,
   // Phase 5: Collaboration parameters
   ledgers = ledgers,
   currentUserUid = collaborationViewModel.currentUserUid,
   onInviteMember = { ledgerId, email, role ->
    scope.launch {
     collaborationViewModel.inviteMember(ledgerId, email, role) { result ->
      result.onFailure {
       scope.launch {
        feedback.showSnackbar(context.getString(R.string.collab_error_invite_failed))
       }
      }
     }
    }
   },
   onRemoveMember = { ledgerId, memberId ->
    scope.launch {
     collaborationViewModel.removeMember(ledgerId, memberId) { result ->
      result.onFailure {
       scope.launch {
        feedback.showSnackbar(context.getString(R.string.collab_error_remove_failed))
       }
      }
     }
    }
   },
   onLeaveLedger = { ledgerId ->
    scope.launch {
     collaborationViewModel.leaveLedger(ledgerId) { result ->
      result.onSuccess {
       // If we left the active ledger, switch to personal
       if (activeLedger?.id == ledgerId) {
        val personalLedger = ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }
        personalLedger?.let { vm.selectLedger(it.id) }
       }
       vm.retry()
       vm.closeSettings()
      }.onFailure {
       scope.launch {
        feedback.showSnackbar(context.getString(R.string.collab_error_leave_failed))
       }
      }
     }
    }
   },
   onRenameLedger = { ledgerId, newName ->
    scope.launch {
     collaborationViewModel.renameLedger(ledgerId, newName) { result ->
      result.onSuccess {
       vm.retry()
      }.onFailure {
       scope.launch {
        feedback.showSnackbar(context.getString(R.string.collab_error_rename_failed))
       }
      }
     }
    }
   },
   onDeleteLedger = { ledgerId ->
    scope.launch {
     collaborationViewModel.deleteLedger(ledgerId) { result ->
      result.onSuccess {
       // If we deleted the active ledger, switch to personal
       if (activeLedger?.id == ledgerId) {
        val personalLedger = ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }
        personalLedger?.let { vm.selectLedger(it.id) }
       }
       vm.retry()
       vm.closeSettings()
      }.onFailure {
       scope.launch {
        feedback.showSnackbar(context.getString(R.string.collab_error_delete_failed))
       }
      }
     }
    }
   },
   syncIssues = syncIssues,
   onRetryIssue = syncIssuesViewModel::retry,
   onRetryAllIssues = syncIssuesViewModel::retryAll,
   onDiscardIssue = syncIssuesViewModel::discard,
   onDiscardAllIssues = syncIssuesViewModel::discardAll,
   onRescueBackup = { rescueBackupLauncher.launch(vm.fileName(BackupKind.Rescue)) },
   // The recurring editor replaces the Settings Scaffold, like the category editor.
   recurringEditor = plan?.takeIf { it.income != null }?.let { value -> {
    com.sparkwave.walletatease.feature.settings.recurring.RecurringEditorScreen(
     value, pickable, { categoryEditor.open(CategoryTarget.Plan) }, { categoryEditor.open(CategoryTarget.Plan, child = true) },
     plans::edit, plans::close, plans::save
    )
   } },
   activeLedgerName = activeLedger?.name ?: context.getString(R.string.ledger_section_personal)
  )
 } else {
 MainScaffold(tab, onTabChange = { vm.navigate(it) }, onAdd = { newTransaction() }, showAdd = canEdit,
  alerts = warnings.size, onAlerts = { alertsVisible = true }, feedback = feedback, onSettings = { vm.openSettings() },
  // Phase 2: Ledger switcher
  ledgers = ledgers,
  activeLedger = activeLedger,
  onLedgerSelect = vm::selectLedger,
  showLedgerSwitcher = ledgerSwitcherVisible && !useFullScreenSwitcher,
  onShowLedgerSwitcher = { ledgerSwitcherVisible = true },
  onDismissLedgerSwitcher = { ledgerSwitcherVisible = false },
  syncEnabled = syncStatus.enabled,
  onCreateSharedLedger = {
   if (syncStatus.enabled) {
    showCreateSharedLedgerDialog = true
   } else {
    showSyncRequiredDialog = true
   }
  },
  onCreateTrip = {
   if (syncStatus.enabled) {
    showNewTripDialog = true
   } else {
    showSyncRequiredDialog = true
   }
  },
  currentUid = collaborationViewModel.currentUserUid,
  onDeleteLedger = { ledgerId ->
   collaborationViewModel.deleteLedger(ledgerId) { result ->
    result.onSuccess {
     if (vm.activeLedgerId.value == ledgerId) {
      ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
     }
     vm.retry()
    }.onFailure { scope.launch { feedback.showSnackbar(context.getString(R.string.collab_error_delete_failed)) } }
   }
  },
  onLeaveLedger = { ledgerId ->
   collaborationViewModel.leaveLedger(ledgerId) { result ->
    result.onSuccess {
     if (vm.activeLedgerId.value == ledgerId) {
      ledgers.firstOrNull { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }?.let { vm.selectLedger(it.id) }
     }
     vm.retry()
    }.onFailure { scope.launch { feedback.showSnackbar(context.getString(R.string.collab_error_leave_failed)) } }
   }
  },
  // A trip opens Trip details; personal and shared ledgers open Ledger details without switching.
  // Select the trip first; selectLedger() closes details, so openTripDetails() must come after it.
  onOpenDetails = { ledger ->
   if (ledger.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP) {
    vm.selectLedger(ledger.id)
    vm.openTripDetails()
   } else {
    vm.openLedgerDetails(ledger.id)
   }
  }
 ) { destination, insets ->
  stateHolder.SaveableStateProvider(destination) {
   when (destination) {
   0 -> {
    if (isTrip) {
     // Phase 3: Trip home screen
     com.sparkwave.walletatease.feature.home.TripHomeScreen(
      insets = insets,
      trip = activeLedger,
      members = tripMembers,
      balances = tripBalances,
      entries = monthly,
      onSettleUp = { if (canEdit) showSettleUpDialog = true },
      onViewAll = { vm.navigate(1) },
      onPreviewTransaction = { previewEntry = it },
      isArchived = isTripArchived,
      splitSummary = splitSummaryFor,
      currentUserMemberId = tripMembers.find { it.uid == collaborationViewModel.currentUserUid }?.id,
      inviteBanner = inviteBanner,
      onOpenDetails = vm::openTripDetails
     )
    } else {
     HomeScreen(
      insets, selectedMonth, selectMonth, monthly,
         orderedCategories(categories + spending.keys + budgets.keys), budgets, spending,
      previousSpending = previousSpending, threshold = threshold, used = screen.used, total = screen.total, income = screen.income, limits = screen.limits,
      forecast = { com.sparkwave.walletatease.feature.reports.components.MonthlyForecastPanel(screen.current, screen.forecasts) },
      onDay = { calendarDay = it }, onExpense = { newTransaction() }, onIncome = { newTransaction(true) },
      onViewAll = { vm.navigate(1) }, onReports = { vm.navigate(3) }, onBudgets = { vm.navigate(4) },
      onPreviewTransaction = { previewEntry = it },
      inviteBanner = inviteBanner
     )
    }
   }
   1 -> TransactionsScreen(insets, visibleTx, search, vm::search,
    filter = txFilter, onFilterChange = vm::setTxFilter, exportEnabled = visibleTx.isNotEmpty(), today = today,
    onExport = { exportConfirmOpen = true },
    onPreview = { previewEntry = it },
    onEdit = { if (canEdit) editor.open(it, it.income, it.date, preferred, isTrip, currentMemberId, tripMembers) }, onDelete = { if (canEdit) pendingDelete = it },
    splitSummary = splitSummaryFor)
   2 -> com.sparkwave.walletatease.feature.calendar.CalendarScreen(
    insets = insets,
    month = selectedMonth,
    selectedDay = selectedDay,
    dayTotals = screen.dayTotals,
    daily = screen.daily,
    onMonthChange = { selectMonth(it); vm.selectDay(it.atDay(1)) },
    onSelectDay = vm::selectDay,
    onAddForDay = { date -> newTransaction(date = date) },
    onPreview = { previewEntry = it },
    onEdit = { if (canEdit) editor.open(it, it.income, it.date, preferred, isTrip, currentMemberId, tripMembers) },
    onDelete = { if (canEdit) pendingDelete = it }
   )
   3 -> com.sparkwave.walletatease.feature.reports.ReportsScreen(
    insets = insets,
    report = screen.report,
    current = screen.current,
    forecasts = screen.forecasts,
    onRange = vm::range,
    isTrip = isTrip,
    tripMembers = tripMembers,
    spentByPerson = tripSpentByPerson,
    paidByPerson = tripPaidByPerson
   )
   else -> com.sparkwave.walletatease.feature.budget.BudgetScreen(
    insets = insets,
    month = selectedMonth,
    categories = categories,
    categoryIcons = categoryIcons,
    budgets = budgets,
    spending = spending,
    threshold = threshold,
    onMonthChange = selectMonth,
    onEditBudget = { category, current -> if (canEdit) plans.openBudget(category, current) },
    onAddCategory = { if (canEdit) categoryEditor.open(CategoryTarget.Settings) },
    onAddSubcategory = { if (canEdit) categoryEditor.open(CategoryTarget.Settings, child = true) },
    onReorder = { siblings, index, offset -> settings?.move(siblings, index, offset) },
    isTrip = isTrip,
    tripBudget = screen.ledger.tripBudget
   )
   }
  }
 }
 }
 if (alertsVisible) AlertDialog(
  onDismissRequest = { alertsVisible = false }, title = { Text(stringResource(R.string.ledger_budget_alerts)) },
  text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   if (warnings.isEmpty() && budgets.isEmpty()) EmptyState(
    glyph = AppGlyph.Budget,
    title = stringResource(R.string.ledger_no_budgets_title),
    message = stringResource(R.string.ledger_set_budget_prompt)
   ) else if (warnings.isEmpty()) EmptyState(
    glyph = AppGlyph.Check,
    title = stringResource(R.string.ledger_no_alerts_title),
    message = stringResource(R.string.ledger_no_alerts)
   )
   val alertNameLimit = integerResource(R.integer.limit_display_name)
   val alertMaxLines = integerResource(R.integer.limit_lines_summary)
   warnings.forEach { (name, pair) ->
    val (spent, limit) = pair
    // Clip the category so the amounts at the end of the sentence stay visible
    Text(
     stringResource(R.string.ledger_alert_item, name.clip(alertNameLimit), dollars(spent), dollars(limit)),
     maxLines = alertMaxLines,
     overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
    )
   }
  } },
  confirmButton = { TextButton(onClick = { alertsVisible = false; vm.navigate(4) }) { Text(stringResource(R.string.ledger_view_budgets)) } },
  dismissButton = { TextButton(onClick = { alertsVisible = false }) { Text(stringResource(R.string.common_close)) } }
 )
 if(confirming) AlertDialog(onDismissRequest={vm.confirmRestore(false)},title={Text(stringResource(R.string.ledger_replace_all_data))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {Text(stringResource(R.string.ledger_restore_warning));restoreOwner?.let {Text(stringResource(R.string.backup_meta_other_account, it))}}},confirmButton={TextButton(onClick={vm.confirmRestore(true)}) {Text(stringResource(R.string.ledger_restore))}},dismissButton={TextButton(onClick={vm.confirmRestore(false)}) {Text(stringResource(R.string.common_cancel))}})
 categoryToDelete?.let { category ->
  val affected = categories.filter { it == category || it.startsWith("$category › ") }
  val inUse = affected.any { it in screen.linked }
  var replacement by rememberSaveable(category) { mutableStateOf("") }

  val candidates = pickableCategories(categories) - affected.toSet()
  AlertDialog(
   onDismissRequest = { categoryToDelete = null },
   title = { Text(stringResource(R.string.ledger_delete_category)) },
   text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(if (inUse) stringResource(R.string.ledger_category_replacement_prompt)
     else stringResource(if (affected.size > 1) R.string.ledger_delete_category_confirm else R.string.ledger_delete_category_simple, category))
    if (inUse && candidates.isNotEmpty()) CategorySelectors(replacement, candidates) { replacement = it }
    if (inUse && candidates.isEmpty()) Text(stringResource(R.string.ledger_create_replacement_first))

   } },
   confirmButton = {
    TextButton(enabled = !inUse || replacement in candidates, onClick = {
     vm.removeCategory(category, affected.toSet(), replacement.takeIf { inUse })
     categoryToDelete = null
    }) { Text(stringResource(if (inUse) R.string.ledger_reassign_and_delete else R.string.common_delete)) }
   },
   dismissButton = { TextButton(onClick = { categoryToDelete = null }) { Text(stringResource(R.string.common_cancel)) } }
  )
 }

 deletingRuleId?.let { id ->
  val rule = screen.ledger.rules.find { it.id == id }
  val postedCount = screen.schedules[rule?.income]?.find { it.rule.id == id }?.postedCount ?: 0
  var deletePosted by rememberSaveable(id) { mutableStateOf(false) }
  AlertDialog(
   onDismissRequest = { deletingRuleId = null },
   title = { Text(stringResource(R.string.ledger_delete_schedule_title)) },
   text = {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
     if (postedCount > 0) {
      Text(pluralStringResource(R.plurals.recurring_delete_posted_message, postedCount, postedCount))
      Row(
       Modifier.fillMaxWidth(),
       horizontalArrangement = Arrangement.SpaceBetween,
       verticalAlignment = Alignment.CenterVertically
      ) {
       Text(
        pluralStringResource(R.plurals.recurring_delete_posted_option, postedCount, postedCount),
        modifier = Modifier.weight(1f)
       )
       androidx.compose.material3.Checkbox(
        checked = deletePosted,
        onCheckedChange = { deletePosted = it }
       )
      }
     } else {
      Text(stringResource(R.string.ledger_delete_schedule_message))
     }
    }
   },
   confirmButton = { TextButton(onClick = {
    vm.removeRule(id, deletePosted); deletingRuleId = null
   }) { Text(stringResource(R.string.ledger_delete_schedule)) } },
   dismissButton = { TextButton(onClick = { deletingRuleId = null }) { Text(stringResource(R.string.common_cancel)) } }
  )
 }
 calendarDay?.let { day ->
  val dayEntries = screen.daily[day.toString()].orEmpty()
  AlertDialog(
   onDismissRequest = { calendarDay = null },
   title = { Text(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))) },
   text = {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     if (dayEntries.isEmpty()) EmptyState(
      glyph = AppGlyph.Calendar,
      title = stringResource(R.string.ledger_no_transactions_for_date),
      message = stringResource(R.string.ledger_no_transactions_for_date_hint)
     )
     dayEntries.forEach { TransactionRow(it, onClick = { previewEntry = it }) }
    }
   },
   confirmButton = {
    if (canEdit) TextButton(onClick = {
     calendarDay = null
     newTransaction(date = day.toString())
    }) { Text(stringResource(R.string.ledger_add_transaction)) }
   },
   dismissButton = { TextButton(onClick = { calendarDay = null }) { Text(stringResource(R.string.common_close)) } }
  )
 }
 pendingDelete?.let { item -> AlertDialog(onDismissRequest={pendingDelete=null},title={Text(stringResource(R.string.ledger_delete_transaction))},text={Text(stringResource(R.string.ledger_cannot_undo))},confirmButton={TextButton(onClick={vm.delete(item.id);pendingDelete=null}) { Text(stringResource(R.string.common_delete)) }},dismissButton={TextButton(onClick={pendingDelete=null}) { Text(stringResource(R.string.common_cancel)) }}) }
 previewEntry?.let { item -> TransactionPreviewDialog(item,
  onEdit = { if (canEdit) editor.open(item, item.income, item.date, preferred, isTrip, currentMemberId, tripMembers) },
  onDelete = { if (canEdit) pendingDelete = item },
  onDismiss = { previewEntry = null },
  tripSplitSummary = splitSummaryFor(item),
  tripSplitDetails = splitDetailsFor(item)) }
 draft?.let { value ->
  val computedSplitAmounts = if (isTrip) editor.computeSplitAmounts(tripMembers) else emptyMap()
  EntryDialog(pickable, { categoryEditor.open(CategoryTarget.Transaction) }, { categoryEditor.open(CategoryTarget.Transaction, child = true) },
   value, editor::edit, editor::close, { editor.save(it, false, isTrip, tripMembers) },
   isTripLedger = isTrip, tripMembers = tripMembers, currentMemberId = currentMemberId,
   computedSplitAmounts = computedSplitAmounts)
  if (value.duplicate) DuplicateDialog(value, { editor.edit(value.copy(duplicate = false)) },
      { editor.save(value.another, true, isTrip, tripMembers) }, editor::discardDuplicate)
 }
 // Budget dialog (income == null)
 plan?.let { if (it.income == null) PlanDialog(it, pickable, { categoryEditor.open(CategoryTarget.Plan) }, { categoryEditor.open(CategoryTarget.Plan, child = true) },
  plans::edit, plans::close, plans::save, onRemove = plans::removeBudget) }
 plan?.overAllocationWarning?.let { warning ->
  OverAllocationDialog(warning, plans::confirmSave, plans::cancelOverAllocation)
 }
 categoryDraft?.let { value ->
  AddCategoryDialog(categories, value, categoryEditor::edit, categoryEditor::close) { categoryEditor.save(categories) }
 }
 // Phase 5: Create shared ledger dialogs
 if (exportConfirmOpen) {
  // The chip name, plus its dates when the range has bounds ("This Month (12/01/2026 – 12/31/2026)").
  val bounds = txFilter.bounds(today)
  val rangeName = if (txFilter.range == TxRange.CUSTOM && bounds != null) stringResource(R.string.ledger_filter_custom)
   else txRangeChipLabel(txFilter)
  val rangeText = bounds?.let { "$rangeName (${rangeLabel(it.start, it.endInclusive, Locale.getDefault())})" } ?: rangeName
  ExportConfirmDialog(
   rangeText = rangeText,
   search = search,
   summary = exportSummary(visibleTx),
   onConfirm = {
    exportConfirmOpen = false
    filteredExportLauncher.launch(vm.exportFileName(txFilter.exportScope(today)))
   },
   onDismiss = { exportConfirmOpen = false }
  )
 }
 if (showSyncRequiredDialog) {
  AlertDialog(
   onDismissRequest = { showSyncRequiredDialog = false },
   title = { Text(stringResource(R.string.collab_create_ledger_title)) },
   text = {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
     Text(stringResource(R.string.collab_sync_required_hint))
    }
   },
   confirmButton = {
    TextButton(onClick = {
     showSyncRequiredDialog = false
     settingsViewModel.toggleSync(true)
    }) {
     Text(stringResource(R.string.ledger_sync_enable))
    }
   },
   dismissButton = {
    TextButton(onClick = { showSyncRequiredDialog = false }) {
     Text(stringResource(android.R.string.cancel))
    }
   }
  )
 }
 if (showCreateSharedLedgerDialog) {
  CreateSharedLedgerDialog(
   onDismiss = { showCreateSharedLedgerDialog = false },
   onCreate = { name, emoji ->
    scope.launch {
     collaborationViewModel.createSharedLedger(name, emoji) { result ->
      result.onSuccess { ledgerId ->
       vm.selectLedger(ledgerId)
       showCreateSharedLedgerDialog = false
      }.onFailure { error ->
       scope.launch {
        feedback.showSnackbar(
         context.getString(R.string.collab_error_create_failed)
        )
       }
      }
     }
    }
   }
  )
 }
 // Phase 3: Create trip dialog
 if (showNewTripDialog) {
  com.sparkwave.walletatease.feature.trips.NewTripDialog(
   onDismiss = { showNewTripDialog = false },
   onCreate = { name, emoji, startDate, endDate, currency, participants ->
    scope.launch {
     collaborationViewModel.createTrip(name, emoji, startDate, endDate, currency, participants) { result ->
      result.onSuccess { created ->
       vm.selectLedger(created.ledgerId)
       showNewTripDialog = false
       if (created.failedInvites > 0) {
        scope.launch {
         feedback.showSnackbar(
          context.resources.getQuantityString(R.plurals.trip_invites_failed, created.failedInvites, created.failedInvites)
         )
        }
       }
      }.onFailure { error ->
       scope.launch {
        feedback.showSnackbar(
         context.getString(R.string.collab_error_create_failed)
        )
       }
      }
     }
    }
   }
  )
 }
 // Phase 3: Settle up dialog
 if (showSettleUpDialog && isTrip) {
  com.sparkwave.walletatease.feature.trips.SettleUpDialog(
   members = tripMembers,
   suggestedTransfers = tripBalances?.suggestedTransfers ?: emptyList(),
   onDismiss = { showSettleUpDialog = false },
   onSave = { settlement ->
    vm.saveSettlement(settlement)
    showSettleUpDialog = false
   }
  )
 }
 // Sync merge conflict dialog
 if (showMergeConflictDialog && mergeChoice != null) {
  AlertDialog(
   onDismissRequest = {
    showMergeConflictDialog = false
    settingsViewModel.toggleSync(false)
   },
   title = { Text(stringResource(R.string.ledger_sync_merge_title)) },
   text = { Text(stringResource(R.string.ledger_sync_merge_message)) },
   confirmButton = {
    TextButton(
     enabled = syncOperation !is SyncOperation.InProgress,
     onClick = {
      showMergeConflictDialog = false
      settingsViewModel.resolveMergeConflict(com.sparkwave.walletatease.core.sync.MergeDecision.MERGE_BOTH)
     }
    ) {
     if (syncOperation is SyncOperation.InProgress) {
      CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
     }
     Text(stringResource(R.string.ledger_sync_merge_both))
    }
   },
   dismissButton = {
    Column {
     TextButton(
      enabled = syncOperation !is SyncOperation.InProgress,
      onClick = {
       showMergeConflictDialog = false
       showUseCloudConfirmDialog = true
      }
     ) {
      Text(stringResource(R.string.ledger_sync_use_cloud))
     }
     TextButton(
      enabled = syncOperation !is SyncOperation.InProgress,
      onClick = {
       showMergeConflictDialog = false
       settingsViewModel.toggleSync(false)
      }
     ) {
      Text(stringResource(android.R.string.cancel))
     }
    }
   }
  )
 }
 // Use cloud data confirmation dialog
 if (showUseCloudConfirmDialog) {
  AlertDialog(
   onDismissRequest = { showUseCloudConfirmDialog = false },
   title = { Text(stringResource(R.string.ledger_sync_use_cloud_confirm_title)) },
   text = {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
     Text(stringResource(R.string.ledger_sync_use_cloud_confirm_message))
    }
   },
   confirmButton = {
    TextButton(
     onClick = {
      waitingForRescueBackup = true
      rescueBackupLauncher.launch(vm.fileName(BackupKind.Rescue))
     }
    ) {
     Text(stringResource(R.string.ledger_sync_rescue_backup))
    }
   },
   dismissButton = {
    Column {
     TextButton(
      enabled = syncOperation !is SyncOperation.InProgress,
      onClick = {
       showUseCloudConfirmDialog = false
       settingsViewModel.resolveMergeConflict(com.sparkwave.walletatease.core.sync.MergeDecision.USE_CLOUD)
      }
     ) {
      Text(stringResource(R.string.ledger_sync_skip_backup))
     }
     TextButton(
      onClick = { showUseCloudConfirmDialog = false }
     ) {
      Text(stringResource(android.R.string.cancel))
     }
    }
   }
  )
 }
 // One-time first-sync confirmation (S4): a level check, so a background first sync shows it on
 // the next open. Held back while the merge question is pending.
 if (accountNoticeState.firstSyncDue && linkedAccount != null && mergeChoice == null) {
  com.sparkwave.walletatease.feature.accountlink.FirstSyncDialog(account = linkedAccount, onOk = accountNotice::acknowledgeFirstSync)
 }
 }
}
