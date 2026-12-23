package com.app.walletiq.feature.home

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.walletiq.*
import com.app.walletiq.ExpensePalette
import com.app.walletiq.categoryTitle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun ledgerContentPadding(insets: PaddingValues, topSpacing: Dp = 0.dp): PaddingValues {
 val direction = LocalLayoutDirection.current
 return PaddingValues(
  start = insets.calculateStartPadding(direction) + 20.dp,
  top = insets.calculateTopPadding() + topSpacing,
  end = insets.calculateEndPadding(direction) + 20.dp,
  bottom = insets.calculateBottomPadding() + 96.dp
 )
}

@Composable
internal fun LedgerPage(insets: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
 Column(
  Modifier
   .fillMaxSize()
   .verticalScroll(rememberScrollState())
   .padding(ledgerContentPadding(insets)),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  content = content
 )
}

@Composable
internal fun OverviewPage(
 insets: PaddingValues,
 month: YearMonth,
 onMonthChange: (YearMonth) -> Unit,
 entries: List<Entry>,
 categories: List<String>,
 budgets: Map<String, Long>,
 spending: Map<String, Long>,
 forecast: @Composable () -> Unit,
 onDay: (LocalDate) -> Unit,
 total: Long, income: Long, limits: Long, used: Map<String, Long>,
 previousSpending: Long = 0,
 threshold: Int = 80,
 onExpense: () -> Unit = {},
 onIncome: () -> Unit = {},
 onViewAll: () -> Unit = {},
 onReports: () -> Unit = {},
 onBudgets: () -> Unit = {}
) {
 LedgerPage(insets) {
  DashboardGreeting()
  MonthSwitcher(month, onMonthChange)
  MonthlyBalance(total, income, limits, previousSpending)
  DashboardActions(onExpense, onIncome, onReports, onBudgets)
  LedgerPanel {
   SectionTitle("Spending overview")
   Text(dollars(total), style = MaterialTheme.typography.headlineSmall)
   SpendingDonut(spending)
  }
  LedgerPanel {
   Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { SectionTitle("Recent transactions") }
    TextButton(onClick = onViewAll) { Text("View all") }
   }
   if (entries.isEmpty()) Text("No transactions this month.", color = MaterialTheme.colorScheme.onSurfaceVariant)
   entries.take(4).forEachIndexed { index, entry ->
    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    TransactionRow(entry)
   }
  }
  LedgerPanel {
   SectionTitle("Budget progress")
   if (budgets.isEmpty()) Text("Set a budget to track spending against your plan.")
   categories.filter { it in budgets }.forEach { name ->
    BudgetLine(name, used[name] ?: 0L, budgets[name], false, threshold)
   }
   TextButton(onClick = onBudgets) { Text("Manage budgets") }
  }
  forecast()
 }
}

@Composable
internal fun HistoryPage(
 insets: PaddingValues,
 entries: List<Entry>,
 search: String, onSearch: (String) -> Unit,
 onExport: () -> Unit,
 onEdit: (Entry) -> Unit,
 onDelete: (Entry) -> Unit
) {

 val matches = entries
 LazyColumn(
  modifier = Modifier.fillMaxSize(),
  contentPadding = ledgerContentPadding(insets, topSpacing = 4.dp),
  verticalArrangement = Arrangement.spacedBy(10.dp)
 ) {
  item {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("Transactions")
    OutlinedTextField(
     search, { onSearch(it) },
     label = { Text("Search transactions") },
     singleLine = true,
     shape = RoundedCornerShape(18.dp),
     modifier = Modifier.fillMaxWidth()
    )
    TextButton(onClick = onExport) { Text("Export transactions to CSV") }
   }
  }
  if (matches.isEmpty()) {
   item {
    LedgerPanel {
     Text(if (search.isBlank()) "No transactions yet." else "No matching transactions.")
    }
   }
  }
  items(matches, key = { it.id }) { entry ->
   Surface(
    Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
   ) {
    Box(Modifier.padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)) {
     TransactionRow(entry, onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) })
    }
   }
  }
 }
}

@Composable
internal fun TransactionRow(entry: Entry, onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
 val colors = MaterialTheme.colorScheme
 val title = if (entry.income) "Income" else entry.category
 val date = LocalDate.parse(entry.date).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
 val detail = listOf(date, entry.description, entry.note).filter(String::isNotBlank).joinToString(" Â· ")
 Row(
  Modifier.fillMaxWidth(),
  verticalAlignment = Alignment.CenterVertically,
  horizontalArrangement = Arrangement.spacedBy(8.dp)
 ) {
  if (entry.income) {
   Surface(shape = RoundedCornerShape(11.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { LedgerIcon(TrackerGlyph.Inflow) }
   }
  } else CategoryMark(entry.category)
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
   Text(title, style = MaterialTheme.typography.titleMedium)
   Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
  }
  val amount = (if (entry.income) "+" else "âˆ’") + dollars(entry.cents)
  Text(
   amount,
   Modifier.widthIn(max = 138.dp),
   color = if (entry.income) colors.secondary else colors.onSurface,
   style = MaterialTheme.typography.titleSmall
  )
  if (onEdit != null && onDelete != null) {
   var menuOpen by remember { mutableStateOf(false) }
   Box {
    IconButton(onClick = { menuOpen = true }) {
     LedgerIcon(TrackerGlyph.Options, description = "Options for $title transaction")
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
     DropdownMenuItem(text = { Text("Edit") }, onClick = { menuOpen = false; onEdit() })
     DropdownMenuItem(text = { Text("Delete", color = colors.error) }, onClick = { menuOpen = false; onDelete() })
    }
   }
  }
 }
}

@Composable
internal fun BudgetLine(category: String, used: Long, limit: Long?, showSpending: Boolean, threshold: Int = 80) {
 val colors = MaterialTheme.colorScheme
 Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
   Text(categoryTitle(category), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
   Text(
    if (showSpending) dollars(used) else limit?.let(::dollars) ?: "Not set",
    color = if (limit == null && !showSpending) colors.onSurfaceVariant else colors.onSurface,
    style = MaterialTheme.typography.bodyMedium
   )
  }
  if (limit != null && limit > 0) {
   val ratio = used.toFloat() / limit
   val progress by animateFloatAsState(ratio.coerceIn(0f, 1f), label = "Budget progress")
   LinearProgressIndicator(
    progress = { progress },
    modifier = Modifier.fillMaxWidth(),
    color = if (ratio > 1f) colors.error else if (ratio >= threshold / 100f) Color(0xFFCF830C) else colors.primary,
    trackColor = colors.surfaceVariant
   )
   Text(
    if (showSpending) "Budget: ${dollars(limit)}" else "${dollars(used)} spent",
    color = colors.onSurfaceVariant,
    style = MaterialTheme.typography.bodySmall
   )
  }
 }
}

@Composable
internal fun ToolsPage(
 insets: PaddingValues, page: Int, onPage: (Int) -> Unit,
 categories: List<String>, rules: Map<Boolean, List<Schedule>>, threshold: Int,
 onThreshold: (Int) -> Unit, onExport: () -> Unit,
 onAddCategory: (Boolean) -> Unit, onEditCategory: (String) -> Unit, onDeleteCategory: (String) -> Unit,
 onAddRule: (Boolean) -> Unit, onToggleRule: (Long, Boolean) -> Unit,
 onEditRule: (RecurringRule) -> Unit, onDeleteRule: (RecurringRule) -> Unit,
 onBackup: () -> Unit, onRestore: () -> Unit
) {
 LedgerPage(insets) {
  if (page != 0) TextButton(onClick = { onPage(0) }) { Text("Back to settings") }
  when (page) {
   2 -> {
  LedgerPanel {
   SectionTitle("Categories")
   OutlinedButton(onClick = { onAddCategory(false) }) { Text("Add category") }
   OutlinedButton(enabled = categories.any { " â€º " !in it }, onClick = { onAddCategory(true) }) { Text("Add subcategory") }
   var selected by rememberSaveable { mutableStateOf("") }
   CategorySelectors(selected.takeIf { it in categories }.orEmpty(), categories) { selected = it }
   CategoryPresentationSettings(selected, categories)
   val validSelection = selected in categories
   Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    TextButton(enabled = validSelection, onClick = { onEditCategory(selected) }) { Text("Edit") }
    TextButton(enabled = validSelection, onClick = { onDeleteCategory(selected) }) { Text("Delete") }
   }
  }

   }
   3 -> {
    RecurringSection(false, rules[false].orEmpty(), onAddRule, onToggleRule, onEditRule, onDeleteRule)
    RecurringSection(true, rules[true].orEmpty(), onAddRule, onToggleRule, onEditRule, onDeleteRule)
   }
   4 -> PlaceReminderPanel(categories)
   else -> {
    SectionTitle("Settings")
    AppearanceSettings()
    SecuritySettings()
    LedgerPanel {
     SectionTitle("Data management")
     Button(onClick = onBackup) { Text("Save JSON backup") }
     OutlinedButton(onClick = onRestore) { Text("Restore JSON backup") }
     OutlinedButton(onClick = onExport) { Text("Export CSV") }
    }
    LedgerPanel {
     SectionTitle("Preferences")
     FinancePreferences(categories, threshold, onThreshold)
     OutlinedButton(onClick = { onPage(1) }) { Text("Manage budgets") }
     OutlinedButton(onClick = { onPage(2) }) { Text("Category management") }
     OutlinedButton(onClick = { onPage(3) }) { Text("Recurring payments") }
     OutlinedButton(onClick = { onPage(4) }) { Text("Location reminders") }
    }
   }
  }
 }
}

@Composable
private fun RecurringSection(
 income: Boolean,
 matching: List<Schedule>,
 onAddRule: (Boolean) -> Unit,
 onToggleRule: (Long, Boolean) -> Unit,
 onEditRule: (RecurringRule) -> Unit,
 onDeleteRule: (RecurringRule) -> Unit
) {
 LedgerPanel {
  SectionTitle(if (income) "Recurring income" else "Recurring expenses")
  val values = matching.map { it.rule }.filter { it.active && it.cents > 0 }.map { rule ->
   val title = if (rule.note.isNotBlank()) rule.note else if (income) "Income" else categoryTitle(
       rule.category
   )
   ChartValue(title, rule.cents.toDouble(), dollars(rule.cents))
  }
  if (values.isNotEmpty()) {
   DisplayChart(if (income) "recurring_income" else "recurring_expenses", values, caption = "Active schedules Â· amount per occurrence")
  }
  matching.forEach { (rule, next) ->
   Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
   ) {
    if (!income) CategoryMark(rule.category) else LedgerIcon(TrackerGlyph.Inflow)
    Column(Modifier.weight(1f)) {
     val title = rule.note.ifBlank { if (income) "Recurring income" else rule.category }
     Text("$title Â· ${dollars(rule.cents)}", style = MaterialTheme.typography.titleMedium)
     val end = rule.endDate?.let { " to $it" }.orEmpty()
     Text("${rule.frequency} from ${rule.start}$end", style = MaterialTheme.typography.bodySmall)
     if (!income && rule.note.isNotBlank()) Text(rule.category, style = MaterialTheme.typography.bodySmall)
    }
    Switch(
     checked = rule.active,
     onCheckedChange = { onToggleRule(rule.id, it) },
     modifier = Modifier.semantics {
      contentDescription = if (income) {
       if (rule.note.isBlank()) "Repeat income" else "Repeat income Â· ${rule.note}"
      } else "Repeat ${rule.category} expense"
     }
    )
   }
   Text(if (!rule.active) "Paused" else next?.let { "Next payment Â· " + it } ?: "Schedule ended", style = MaterialTheme.typography.bodySmall)
   Row {
    TextButton(onClick = { onEditRule(rule) }) { Text("Edit") }
    TextButton(onClick = { onDeleteRule(rule) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
   }
   HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
  OutlinedButton(onClick = { onAddRule(income) }) {
   Text(if (income) "Add recurring income" else "Add recurring expense")
  }
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_NO, name = "Overview")
@Preview(showBackground = true, widthDp = 800, heightDp = 1024, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Overview tablet")
@Composable
private fun LedgerOverviewPreview() {
 val month = YearMonth.now()
 val entries = listOf(
  Entry(1, 12580, "Groceries", "Weekly shop", month.atDay(8).toString(), false),
  Entry(2, 3875, "Dining", "Dinner", month.atDay(6).toString(), false),
  Entry(3, 240000, "Income", "Paycheck", month.atDay(1).toString(), true)
 )
 TrackerTheme(dark = androidx.compose.foundation.isSystemInDarkTheme(), palette = ExpensePalette.Emerald) {
  LedgerScaffold(tab = 0, onTabChange = {}, onAdd = {}) { _, insets ->
   OverviewPage(insets, month, {}, entries, defaultCategories, mapOf("Groceries" to 45000L),
    mapOf("Groceries" to 12580L, "Dining" to 3875L),
    used = mapOf("Groceries" to 12580L), total = 16455L, income = 240000L, limits = 45000L, forecast = {},
    onDay = {}
   )
  }
 }
}

@Composable
internal fun CalendarMonth(month: YearMonth, totals: Map<String, Long>, selected: LocalDate? = null, onDay: (LocalDate) -> Unit) {
 val firstDay = month.atDay(1)
 val offset = firstDay.dayOfWeek.value - 1
 val today = LocalDate.now()
 val colors = MaterialTheme.colorScheme
 Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
  Row(Modifier.fillMaxWidth()) {
   listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
    Box(Modifier
     .weight(1f)
     .height(24.dp), contentAlignment = Alignment.Center) {
     Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
   }
  }
  repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    repeat(7) { weekday ->
     val day = week * 7 + weekday - offset + 1
     if (day in 1..month.lengthOfMonth()) {
      val date = month.atDay(day)
      val total = totals[date.toString()] ?: 0L
      val color = when {
       date == selected -> colors.primary
       date == today -> colors.primaryContainer
       total > 0 -> colors.surfaceVariant
       else -> colors.surface
      }
      Surface(
       onClick = { onDay(date) },
       modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .semantics {
         contentDescription = if (total > 0) "$date, ${dollars(total)} spent" else date.toString()
        },
       shape = RoundedCornerShape(10.dp),
       color = color,
       contentColor = if (date == selected) colors.onPrimary else colors.onSurface
      ) {
       Column(
        Modifier.padding(vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
       ) {
        Text(day.toString(), style = MaterialTheme.typography.labelMedium)
        if (total > 0) {
         val shortAmount = if (total >= 100000) "${total / 100000}k" else (total / 100).toString()
         Text(shortAmount, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
        }
       }
      }
     } else {
      Spacer(Modifier.weight(1f))
     }
    }
   }
  }
 }
}
