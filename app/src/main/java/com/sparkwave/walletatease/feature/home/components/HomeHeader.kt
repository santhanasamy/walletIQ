package com.sparkwave.walletatease.feature.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.displaySettings
import java.time.LocalTime
import androidx.compose.ui.res.integerResource

@Composable
internal fun HomeGreeting() {
    val name = displaySettings?.name.orEmpty().trim()
    val greetingRes = when (LocalTime.now().hour) {
        in 0..11 -> R.string.ledger_greeting_morning
        in 12..16 -> R.string.ledger_greeting_afternoon
        else -> R.string.ledger_greeting_evening
    }
    val greeting = stringResource(greetingRes)
    Text(if (name.isBlank()) greeting else stringResource(R.string.ledger_greeting_with_name, greeting, name), style = MaterialTheme.typography.headlineMedium,
        maxLines = integerResource(R.integer.limit_lines_summary), overflow = TextOverflow.Ellipsis)
}

private val quickActionPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
internal fun HomeQuickActions(expense: () -> Unit, income: () -> Unit, reports: () -> Unit, budgets: () -> Unit) {
    @Composable
    fun androidx.compose.foundation.layout.RowScope.ExpenseButton() {
        Button(onClick = expense, modifier = Modifier.weight(1f), contentPadding = quickActionPadding) {
            AppIcon(AppGlyph.Add, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.ledger_add_expense), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    @Composable
    fun androidx.compose.foundation.layout.RowScope.IncomeButton() {
        FilledTonalButton(onClick = income, modifier = Modifier.weight(1f), contentPadding = quickActionPadding) {
            AppIcon(AppGlyph.Add, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.ledger_add_income), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    @Composable
    fun androidx.compose.foundation.layout.RowScope.ReportsButton() {
        OutlinedButton(onClick = reports, modifier = Modifier.weight(1f), contentPadding = quickActionPadding) {
            AppIcon(AppGlyph.Eye, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.ledger_view_reports), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    @Composable
    fun androidx.compose.foundation.layout.RowScope.BudgetsButton() {
        OutlinedButton(onClick = budgets, modifier = Modifier.weight(1f), contentPadding = quickActionPadding) {
            AppIcon(AppGlyph.Budget, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.ledger_manage_budgets), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    BoxWithConstraints {
        val isWide = maxWidth >= 600.dp
        if (isWide) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseButton()
                IncomeButton()
                ReportsButton()
                BudgetsButton()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseButton()
                    IncomeButton()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportsButton()
                    BudgetsButton()
                }
            }
        }
    }
}

@Preview
@Composable
private fun HomeHeaderPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeGreeting()
            HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
        }
    }
}

@Preview(widthDp = 360)
@Composable
private fun HomeQuickActionsPreview360() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}

@Preview(widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeQuickActionsPreview360Dark() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}

@Preview(widthDp = 411)
@Composable
private fun HomeQuickActionsPreview411() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}

@Preview(widthDp = 411, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeQuickActionsPreview411Dark() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}

@Preview(widthDp = 700)
@Composable
private fun HomeQuickActionsPreview700() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}

@Preview(widthDp = 700, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeQuickActionsPreview700Dark() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                HomeQuickActions(expense = {}, income = {}, reports = {}, budgets = {})
            }
        }
    }
}
