package com.app.walletiq.feature.main

import androidx.compose.foundation.layout.padding
import com.app.walletiq.core.ui.components.EmptyStateTone
import com.app.walletiq.core.ui.components.EmptyStateSize
import com.app.walletiq.core.ui.components.EmptyState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.app.walletiq.*
import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.core.domain.backup.BackupKind
import com.app.walletiq.feature.transactioneditor.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import com.app.walletiq.feature.categories.CategoryTarget
import com.app.walletiq.feature.categories.CategoryViewModel
import com.app.walletiq.feature.categories.LocalCategoryIcons
import com.app.walletiq.feature.categories.LocalSettings
import com.app.walletiq.feature.categories.orderedCategories
import com.app.walletiq.feature.categories.components.CategorySelectors
import com.app.walletiq.core.model.pickableCategories
import com.app.walletiq.core.model.defaultCategory
import androidx.compose.ui.platform.LocalContext
import com.app.walletiq.core.ui.asString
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
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.ui.components.TransactionRow
import com.app.walletiq.feature.home.HomeScreen
import com.app.walletiq.feature.transactions.TransactionsScreen
import com.app.walletiq.feature.settings.SettingsScreen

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
 var categoryToDelete by rememberSaveable { mutableStateOf<String?>(null) }
 val tab by vm.tab.collectAsStateWithLifecycle()
 val settingsPage by vm.page.collectAsStateWithLifecycle()
 val settingsOpen by vm.settingsOpen.collectAsStateWithLifecycle()
 val categoryEditorOpen by vm.categoryEditorOpen.collectAsStateWithLifecycle()
 val selectedDay by vm.day.collectAsStateWithLifecycle()
 val search by vm.query.collectAsStateWithLifecycle()
 var alertsVisible by rememberSaveable { mutableStateOf(false) }
 var categoryEditorState by rememberSaveable { mutableStateOf<com.app.walletiq.feature.settings.categories.CategoryEditState?>(null) }
 BackHandler(tab != 0 || settingsOpen || categoryEditorOpen, onBack = vm::back)
 var deletingRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
 var calendarDay by remember { mutableStateOf<LocalDate?>(null) }
 val confirming by vm.confirming.collectAsStateWithLifecycle()
 val restoreOwner by vm.restoreOwner.collectAsStateWithLifecycle()
 val selectedMonth = screen.month
 val selectMonth: (YearMonth) -> Unit = vm::month
 val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
  uri?.let { vm.export(it.toString(), false, prefs.currency) }
 }
 val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
  uri?.let { vm.read(it.toString()) }
 }
 val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
  uri?.let { vm.export(it.toString(), true, prefs.currency) }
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
 var previousDraft by remember { mutableStateOf<Draft?>(null) }
 fun newTransaction(income: Boolean = false, date: String? = null) {
  editor.open(null, income, date, preferred)
 }
 LaunchedEffect(suggestion) {
  if (suggestion != null) {
   editor.open(null, false, null, suggestion.takeIf { it in pickable } ?: preferred)
   onSuggestionUsed()
  }
 }
 LaunchedEffect(draft) {
  // Navigate to Transactions tab after successfully saving a NEW entry
  if (previousDraft?.id == null && previousDraft?.saving == true && draft == null) {
   vm.navigate(1)
  }
  previousDraft = draft
 }
 val feedback = remember { SnackbarHostState() }
 val context = LocalContext.current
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
 CompositionLocalProvider(LocalCategoryIcons provides categoryIcons) {
 if (settingsOpen) {
  SettingsScreen(
   page = settingsPage,
   onPage = { vm.openSettings(it) },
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
   onDeleteCategory = { categoryToDelete = it },
   onChangeIcon = { name, iconKey, onComplete ->
    scope.launch {
     val error = categoryEditor.changeIconFromSheet(name, iconKey)
     onComplete(error?.asString(context))
    }
   },
   onResetIcon = vm::resetIcon,
   onAddRule = { income -> plans.open(pickable.firstOrNull().orEmpty(), income) },
   onToggleRule = vm::toggle,
   onEditRule = { rule ->
    val posted = screen.schedules[rule.income]?.find { it.rule.id == rule.id }?.postedCount ?: 0
    plans.open(rule.category, rule.income, rule, posted)
   },
   onDeleteRule = { deletingRuleId = it.id },
   onBackup = { backupLauncher.launch(vm.fileName(BackupKind.Backup)) },
   onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
   onBudgets = { vm.navigate(4) },
   onReorder = { siblings, index, offset -> settings?.move(siblings, index, offset) },
   feedback = feedback,
   // The recurring editor replaces the Settings Scaffold, like the category editor.
   recurringEditor = plan?.takeIf { it.income != null }?.let { value -> {
    com.app.walletiq.feature.settings.recurring.RecurringEditorScreen(
     value, pickable, { categoryEditor.open(CategoryTarget.Plan) }, { categoryEditor.open(CategoryTarget.Plan, child = true) },
     plans::edit, plans::close, plans::save
    )
   } }
  )
 } else {
 MainScaffold(tab, onTabChange = { vm.navigate(it) }, onAdd = { newTransaction() },
  alerts = warnings.size, onAlerts = { alertsVisible = true }, feedback = feedback, onSettings = { vm.openSettings() }) { destination, insets ->
  stateHolder.SaveableStateProvider(destination) {
   when (destination) {
   0 -> HomeScreen(
    insets, selectedMonth, selectMonth, monthly,
       orderedCategories(categories + spending.keys + budgets.keys), budgets, spending,
    previousSpending = previousSpending, threshold = threshold, used = screen.used, total = screen.total, income = screen.income, limits = screen.limits,
    forecast = { com.app.walletiq.feature.reports.components.MonthlyForecastPanel(screen.current, screen.forecasts) },
    onDay = { calendarDay = it }, onExpense = { newTransaction() }, onIncome = { newTransaction(true) },
    onViewAll = { vm.navigate(1) }, onReports = { vm.navigate(3) }, onBudgets = { vm.navigate(4) },
    onPreviewTransaction = { previewEntry = it }
   )
   1 -> TransactionsScreen(insets, screen.matches(search), search, vm::search,
    onExport = { exportLauncher.launch(vm.fileName(BackupKind.Transactions)) },
    onPreview = { previewEntry = it },
    onEdit = { editor.open(it, it.income, it.date, preferred) }, onDelete = { pendingDelete = it })
   2 -> com.app.walletiq.feature.calendar.CalendarScreen(
    insets = insets,
    month = selectedMonth,
    selectedDay = selectedDay,
    dayTotals = screen.dayTotals,
    daily = screen.daily,
    onMonthChange = { selectMonth(it); vm.selectDay(it.atDay(1)) },
    onSelectDay = vm::selectDay,
    onAddForDay = { date -> newTransaction(date = date) },
    onPreview = { previewEntry = it },
    onEdit = { editor.open(it, it.income, it.date, preferred) },
    onDelete = { pendingDelete = it }
   )
   3 -> com.app.walletiq.feature.reports.ReportsScreen(
    insets = insets,
    report = screen.report,
    current = screen.current,
    forecasts = screen.forecasts,
    onRange = vm::range
   )
   else -> com.app.walletiq.feature.budget.BudgetScreen(
    insets = insets,
    month = selectedMonth,
    categories = categories,
    categoryIcons = categoryIcons,
    budgets = budgets,
    spending = spending,
    threshold = threshold,
    onMonthChange = selectMonth,
    onEditBudget = plans::openBudget,
    onAddCategory = { categoryEditor.open(CategoryTarget.Settings) },
    onAddSubcategory = { categoryEditor.open(CategoryTarget.Settings, child = true) },
    onReorder = { siblings, index, offset -> settings?.move(siblings, index, offset) }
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
   warnings.forEach { (name, pair) ->
    val (spent, limit) = pair
    Text(stringResource(R.string.ledger_alert_item, name, dollars(spent), dollars(limit)))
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
    TextButton(onClick = {
     calendarDay = null
     newTransaction(date = day.toString())
    }) { Text(stringResource(R.string.ledger_add_transaction)) }
   },
   dismissButton = { TextButton(onClick = { calendarDay = null }) { Text(stringResource(R.string.common_close)) } }
  )
 }
 pendingDelete?.let { item -> AlertDialog(onDismissRequest={pendingDelete=null},title={Text(stringResource(R.string.ledger_delete_transaction))},text={Text(stringResource(R.string.ledger_cannot_undo))},confirmButton={TextButton(onClick={vm.delete(item.id);pendingDelete=null}) { Text(stringResource(R.string.common_delete)) }},dismissButton={TextButton(onClick={pendingDelete=null}) { Text(stringResource(R.string.common_cancel)) }}) }
 previewEntry?.let { item -> TransactionPreviewDialog(item,
  onEdit = { editor.open(item, item.income, item.date, preferred) },
  onDelete = { pendingDelete = item },
  onDismiss = { previewEntry = null }) }
 draft?.let { value ->
  EntryDialog(pickable, { categoryEditor.open(CategoryTarget.Transaction) }, { categoryEditor.open(CategoryTarget.Transaction, child = true) },
   value, editor::edit, editor::close, { editor.save(it) })
  if (value.duplicate) DuplicateDialog(value, { editor.edit(value.copy(duplicate = false)) },
      { editor.save(value.another, true) }, editor::discardDuplicate)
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
 }
}
