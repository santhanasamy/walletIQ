package com.app.walletiq.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.app.walletiq.*
import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.feature.transactioneditor.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import com.app.walletiq.feature.categories.*
import com.app.walletiq.LocalCategoryIcons
import com.app.walletiq.orderedCategories

@Composable
internal fun LedgerRoute(vm: LedgerViewModel, editor: EditorViewModel, prefs: PreferencesState,
                        suggestion: String?, onSuggestionUsed: () -> Unit) {
 val state by vm.state.collectAsStateWithLifecycle()
 LaunchedEffect(prefs.threshold) { vm.threshold(prefs.threshold) }
 val screen = when (val value = state) {
  LedgerState.Loading -> {
   Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
   return
  }
  LedgerState.Error -> {
   Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Button(onClick = vm::retry) { Text("Could not load transactions. Retry") }
   }
   return
  }
  is LedgerState.Ready -> value.data
 }
 val budgets = screen.ledger.budgets
 val rules = screen.schedules
 val categories = orderedCategories(screen.ledger.categories)
 val categoryIcons = screen.ledger.icons
 val categoryEditor: CategoryViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val categoryDraft by categoryEditor.state.collectAsStateWithLifecycle()
 var categoryToDelete by rememberSaveable { mutableStateOf<String?>(null) }
 val tab by vm.tab.collectAsStateWithLifecycle()
 val settingsPage by vm.page.collectAsStateWithLifecycle()
 val selectedDay by vm.day.collectAsStateWithLifecycle()
 val search by vm.query.collectAsStateWithLifecycle()
 var alertsVisible by rememberSaveable { mutableStateOf(false) }
 BackHandler(tab != 0 || settingsPage != 0, onBack = vm::back)
 var deletingRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
 var calendarDay by remember { mutableStateOf<LocalDate?>(null) }
 val confirming by vm.confirming.collectAsStateWithLifecycle()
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
 val plans: PlanViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
 val plan by plans.state.collectAsStateWithLifecycle()
 val monthly = screen.monthly
 val spending = screen.spending
 val warnings = screen.warnings
 val threshold = screen.threshold
 val previousSpending = screen.previous
 val draft by editor.state.collectAsStateWithLifecycle()
 val preferred = prefs.preferred.takeIf { it in categories } ?: categories.firstOrNull().orEmpty()
 fun newTransaction(income: Boolean = false, date: String? = null) {
  editor.open(null, income, date, preferred)
 }
 LaunchedEffect(suggestion) {
  if (suggestion != null) {
   editor.open(null, false, null, suggestion.takeIf { it in categories } ?: preferred)
   onSuggestionUsed()
  }
 }
 val feedback = remember { SnackbarHostState() }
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
     saved.error?.let { feedback.showSnackbar(it) }
    }
   }
   kotlinx.coroutines.flow.merge(vm.messages, editor.events).collect { feedback.showSnackbar(it) }
  }
 }
 val settings = LocalSettings.current
 CompositionLocalProvider(LocalCategoryIcons provides categoryIcons) {
 LedgerScaffold(tab, onTabChange = { vm.navigate(it) }, onAdd = { newTransaction() },
  alerts = warnings.size, onAlerts = { alertsVisible = true }, feedback = feedback, onSettings = { vm.navigate(4) }) { destination, insets ->
  when (destination) {
   0 -> OverviewPage(
    insets, selectedMonth, selectMonth, monthly,
       orderedCategories(categories + spending.keys + budgets.keys), budgets, spending,
    previousSpending = previousSpending, threshold = threshold, used = screen.used, total = screen.total, income = screen.income, limits = screen.limits,
    forecast = { MonthlyForecastPanel(screen.current, screen.forecasts) },
    onDay = { calendarDay = it }, onExpense = { newTransaction() }, onIncome = { newTransaction(true) },
    onViewAll = { vm.navigate(1) }, onReports = { vm.navigate(3) }, onBudgets = { vm.navigate(4, 1) }
   )
   1 -> HistoryPage(insets, screen.matches(search), search, vm::search,
    onExport = { exportLauncher.launch("expenses-" + LocalDate.now() + ".csv") },
    onEdit = { editor.open(it, it.income, it.date, preferred) }, onDelete = { pendingDelete = it })
   2 -> LedgerPage(insets) {
    MonthSwitcher(selectedMonth) { selectMonth(it); vm.selectDay(it.atDay(1)) }
    val day = LocalDate.parse(selectedDay).takeIf { YearMonth.from(it) == selectedMonth } ?: selectedMonth.atDay(1)
    LedgerPanel { CalendarMonth(selectedMonth, screen.dayTotals, day) { vm.selectDay(it) } }
    LedgerPanel {
     SectionTitle(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())))
     val daily = screen.daily[day.toString()].orEmpty()
     if (daily.isEmpty()) Text("No transactions for this date.")
     daily.forEach { item ->
      TransactionRow(item, onEdit = { editor.open(item, item.income, item.date, preferred) }, onDelete = { pendingDelete = item })
     }
     Button(onClick = { newTransaction(date = day.toString()) }) { Text("Add expense for this date") }
    }
   }
   3 -> LedgerPage(insets) {
    FinanceReports(screen.report, vm::range)
    MonthlyForecastPanel(screen.current, screen.forecasts)
   }
   else -> if (settingsPage == 1) LedgerPage(insets) {
    TextButton(onClick = { vm.navigate(4) }) { Text("Back to settings") }
    MonthSwitcher(selectedMonth, selectMonth)
    LedgerPanel {
     SectionTitle("Category budgets")
     Button(onClick = { plans.open(categories.firstOrNull().orEmpty()) }) { Text("Set budget") }
     orderedCategories(categories + budgets.keys).forEach { name ->
      BudgetLine(name, screen.used[name] ?: 0L, budgets[name], false, threshold)
     }
    }
   } else ToolsPage(
    insets = insets, page = settingsPage, onPage = { vm.navigate(4, it) },
    categories = categories, rules = rules, threshold = threshold,
    onThreshold = { value -> settings?.update { copy(threshold = value) } },
    onExport = { exportLauncher.launch("expenses-" + LocalDate.now() + ".csv") },
    onAddCategory = { child -> categoryEditor.open(CategoryTarget.Settings, child = child) },
    onEditCategory = { categoryEditor.open(CategoryTarget.Settings, it, icon = categoryIcons[it]) },
    onDeleteCategory = { categoryToDelete = it },
    onAddRule = { income -> plans.open(categories.firstOrNull().orEmpty(), income) },
    onEditRule = { plans.open(it.category, it.income, it) },
    onDeleteRule = { deletingRuleId = it.id },
    onToggleRule = vm::toggle,
    onBackup = { backupLauncher.launch("expense-backup-" + LocalDate.now() + ".json") },
    onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
   )
  }
 }
 if (alertsVisible) AlertDialog(
  onDismissRequest = { alertsVisible = false }, title = { Text("Budget alerts") },
  text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   if (warnings.isEmpty()) Text("No budget alerts for this month.")
   warnings.forEach { (name, limit) -> Text(name + " Â· " + dollars(screen.used[name] ?: 0L) + " of " + dollars(limit)) }
  } },
  confirmButton = { TextButton(onClick = { alertsVisible = false; vm.navigate(4, 1) }) { Text("View budgets") } },
  dismissButton = { TextButton(onClick = { alertsVisible = false }) { Text("Close") } }
 )
 if(confirming) AlertDialog(onDismissRequest={vm.confirmRestore(false)},title={Text("Replace all data?")},text={Text("Restoring this backup will erase existing transactions, budgets, recurring rules and custom categories on this phone. This cannot be undone.")},confirmButton={TextButton(onClick={vm.confirmRestore(true)}) {Text("Restore")}},dismissButton={TextButton(onClick={vm.confirmRestore(false)}) {Text("Cancel")}})
 categoryToDelete?.let { category ->
  val affected = categories.filter { it == category || it.startsWith("$category â€º ") }
  val inUse = affected.any { it in screen.linked }
  var replacement by rememberSaveable(category) { mutableStateOf("") }

  val candidates = categories - affected.toSet()
  AlertDialog(
   onDismissRequest = { categoryToDelete = null },
   title = { Text("Delete category?") },
   text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(if (inUse) "Choose a replacement for linked transactions, budgets and recurring schedules. Transactions are kept."
     else "Delete " + category + if (affected.size > 1) " and its subcategories?" else "?")
    if (inUse && candidates.isNotEmpty()) CategorySelectors(replacement, candidates) { replacement = it }
    if (inUse && candidates.isEmpty()) Text("Create a replacement category before deleting this one.")

   } },
   confirmButton = {
    TextButton(enabled = !inUse || replacement in candidates, onClick = {
     vm.removeCategory(category, affected.toSet(), replacement.takeIf { inUse })
     categoryToDelete = null
    }) { Text(if (inUse) "Reassign and delete" else "Delete") }
   },
   dismissButton = { TextButton(onClick = { categoryToDelete = null }) { Text("Cancel") } }
  )
 }

 deletingRuleId?.let { id ->
  AlertDialog(
   onDismissRequest = { deletingRuleId = null }, title = { Text("Delete recurring schedule?") },
   text = { Text("Past payments stay in your transactions.") },
   confirmButton = { TextButton(onClick = {
    vm.removeRule(id); deletingRuleId = null
   }) { Text("Delete schedule") } },
   dismissButton = { TextButton(onClick = { deletingRuleId = null }) { Text("Cancel") } }
  )
 }
 calendarDay?.let { day ->
  val dayEntries = screen.daily[day.toString()].orEmpty()
  AlertDialog(
   onDismissRequest = { calendarDay = null },
   title = { Text(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))) },
   text = {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     if (dayEntries.isEmpty()) Text("No transactions")
     dayEntries.forEach { TransactionRow(it) }
    }
   },
   confirmButton = {
    TextButton(onClick = {
     calendarDay = null
     newTransaction(date = day.toString())
    }) { Text("Add transaction") }
   },
   dismissButton = { TextButton(onClick = { calendarDay = null }) { Text("Close") } }
  )
 }
 pendingDelete?.let { item -> AlertDialog(onDismissRequest={pendingDelete=null},title={Text("Delete transaction?")},text={Text("This cannot be undone.")},confirmButton={TextButton(onClick={vm.delete(item.id);pendingDelete=null}) { Text("Delete") }},dismissButton={TextButton(onClick={pendingDelete=null}) { Text("Cancel") }}) }
 draft?.let { value ->
  EntryDialog(categories, { categoryEditor.open(CategoryTarget.Transaction) }, value, editor::edit, editor::close, { editor.save(it) })
  if (value.duplicate) DuplicateDialog(value, { editor.edit(value.copy(duplicate = false)) },
      { editor.save(value.another, true) }, editor::discardDuplicate)
 }
 plan?.let { PlanDialog(it, categories, { categoryEditor.open(CategoryTarget.Plan) }, plans::edit, plans::close, plans::save) }
 categoryDraft?.let { value ->
  AddCategoryDialog(categories, value, categoryEditor::edit, categoryEditor::close) { categoryEditor.save(categories) }
 }
 }
}
