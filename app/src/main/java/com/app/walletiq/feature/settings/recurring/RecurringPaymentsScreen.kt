package com.app.walletiq.feature.settings.recurring

import com.app.walletiq.core.ui.components.EmptyStateSize
import com.app.walletiq.core.ui.components.EmptyState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.RecurringRule
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.ScreenContent
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.core.ui.components.BottomAction
import com.app.walletiq.core.ui.components.BottomActionBar
import com.app.walletiq.feature.categories.categoryTitle
import com.app.walletiq.feature.categories.components.ChartValue
import com.app.walletiq.feature.categories.components.DisplayChart
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.dollars
import com.app.walletiq.feature.categories.components.CategoryMark
import com.app.walletiq.feature.main.Schedule
import com.app.walletiq.feature.transactioneditor.frequencyLabel
import com.app.walletiq.core.designsystem.bleed
import java.time.YearMonth
import androidx.compose.ui.text.style.TextOverflow

@Composable
private fun RecurringSection(
 income: Boolean,
 matching: List<Schedule>,
 onToggleRule: (String, Boolean) -> Unit,
 onEditRule: (RecurringRule) -> Unit,
 onDeleteRule: (RecurringRule) -> Unit
) {
 val context = androidx.compose.ui.platform.LocalContext.current
 val incomeLabel = stringResource(R.string.ledger_income)
 // Chart card, empty state and rule cards share one rhythm with the rest of the page.
 Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
  val values = matching.map { it.rule }.filter { it.active && it.cents > 0 }.map { rule ->
   val title = if (rule.note.isNotBlank()) rule.note else if (income) {
    val isKnownIncomeType = rule.category.isNotBlank() && categoryCatalog.incomeTypes.contains(rule.category)
    if (isKnownIncomeType) rule.category else incomeLabel
   } else categoryTitle(rule.category)
   ChartValue(title, rule.cents.toDouble(), dollars(rule.cents))
  }
  if (values.isNotEmpty()) {
   PanelCard {
    DisplayChart(if (income) "recurring_income" else "recurring_expenses", values, caption = stringResource(R.string.ledger_active_schedules))
   }
  }
  if (matching.isEmpty()) {
   EmptyState(
    glyph = if (income) AppGlyph.Inflow else AppGlyph.Calendar,
    title = stringResource(if (income) R.string.recurring_income_empty else R.string.recurring_expense_empty),
    message = stringResource(if (income) R.string.recurring_income_empty_hint else R.string.recurring_expense_empty_hint),
    size = EmptyStateSize.Page
   )
  }
  matching.forEach { (rule, next, _) ->
   PanelCard {
    Row(
     Modifier.fillMaxWidth(),
     horizontalArrangement = Arrangement.spacedBy(12.dp),
     verticalAlignment = Alignment.CenterVertically
    ) {
     if (!income) {
      CategoryMark(rule.category)
     } else {
      val isKnownIncomeType = rule.category.isNotBlank() && categoryCatalog.incomeTypes.contains(rule.category)
      if (isKnownIncomeType) {
       CategoryMark(rule.category)
      } else {
       AppIcon(AppGlyph.Inflow)
      }
     }
     Column(Modifier.weight(1f)) {
      val title = rule.note.ifBlank { if (income) {
       val isKnownIncomeType = rule.category.isNotBlank() && categoryCatalog.incomeTypes.contains(rule.category)
       if (isKnownIncomeType) rule.category else stringResource(R.string.ledger_recurring_income_label)
      } else rule.category }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
       Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
       Text(dollars(rule.cents), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
      }
      val freq = frequencyLabel(rule.frequency)
      val schedule = if (rule.endDate == null) {
       stringResource(R.string.ledger_schedule_from, freq, rule.start)
      } else {
       stringResource(R.string.ledger_schedule_from_to, freq, rule.start, rule.endDate)
      }
      Text(schedule, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (!income && rule.note.isNotBlank()) Text(rule.category, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
     }
     Switch(
      checked = rule.active,
      onCheckedChange = { onToggleRule(rule.id, it) },
      modifier = Modifier.semantics {
       contentDescription = if (income) {
        if (rule.note.isBlank()) context.getString(R.string.ledger_repeat_income) else context.getString(R.string.ledger_repeat_income_note, rule.note)
       } else context.getString(R.string.ledger_repeat_expense, rule.category)
      }
     )
    }
    Text(if (!rule.active) stringResource(R.string.ledger_paused) else next?.let { stringResource(R.string.ledger_next_payment, it) } ?: stringResource(R.string.ledger_schedule_ended), style = MaterialTheme.typography.bodySmall)
    Row {
     TextButton(onClick = { onEditRule(rule) }) { Text(stringResource(R.string.common_edit)) }
     TextButton(onClick = { onDeleteRule(rule) }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
    }
   }
  }
 }
}

/** Body of the Recurring payments page. Settings hosts it inside its ScreenContent and owns the add button. */
@Composable
internal fun RecurringPaymentsScreen(
    rules: Map<Boolean, List<Schedule>>,
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit
) {
    val income = selectedTab == 1
    // ScreenContent pads 20dp each side; bleed the tabs back out to full width.
    TabRow(selectedTabIndex = selectedTab, modifier = Modifier.bleed(start = 20.dp, end = 20.dp)) {
        Tab(
            selected = selectedTab == 0,
            onClick = { onTabChange(0) },
            text = { Text(stringResource(R.string.ledger_recurring_expenses)) }
        )
        Tab(
            selected = selectedTab == 1,
            onClick = { onTabChange(1) },
            text = { Text(stringResource(R.string.ledger_recurring_income)) }
        )
    }
    RecurringSection(income, rules[income].orEmpty(), onToggleRule, onEditRule, onDeleteRule)
}

private val previewMonth: YearMonth = YearMonth.of(2026, 12)

@Preview(showBackground = true, widthDp = 390, heightDp = 1100, name = "Recurring payments")
@Composable
private fun RecurringPaymentsScreenPreview() {
    val rent = RecurringRule("00000000-0000-0000-0000-000000000010", 145000, "Housing", "Rent", previewMonth.atDay(1).toString(), "Monthly", true, null, false)
    val gym = RecurringRule("00000000-0000-0000-0000-000000000011", 4500, "Health", "", previewMonth.atDay(5).toString(), "Monthly", false, null, false)
    val salary = RecurringRule("00000000-0000-0000-0000-000000000012", 240000, "Salary", "Bi-weekly paycheck", previewMonth.atDay(1).toString(), "Biweekly", true, null, true)
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        androidx.compose.material3.Scaffold(
            bottomBar = {
                BottomActionBar(primary = BottomAction(stringResource(R.string.ledger_add_recurring_expense), {}))
            }
        ) { insets ->
            ScreenContent(insets = insets) {
                RecurringPaymentsScreen(
                    rules = mapOf(
                        false to listOf(Schedule(rent, previewMonth.plusMonths(1).atDay(1), 12), Schedule(gym, null, 0)),
                        true to listOf(Schedule(salary, previewMonth.atDay(15), 24))
                    ),
                    selectedTab = 0,
                    onTabChange = {},
                    onToggleRule = { _, _ -> },
                    onEditRule = {},
                    onDeleteRule = {}
                )
            }
        }
    }
}
