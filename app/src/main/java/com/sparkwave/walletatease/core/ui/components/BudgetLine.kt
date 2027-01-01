package com.sparkwave.walletatease.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.categoryTitle
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun BudgetLine(
    category: String,
    used: Long,
    limit: Long?,
    showSpending: Boolean,
    threshold: Int = 80,
    leading: (@Composable () -> Unit)? = null,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            Text(title ?: categoryTitle(category), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trailing != null) trailing() else Text(
                if (showSpending) dollars(used) else limit?.let(::dollars) ?: stringResource(R.string.ledger_budget_not_set),
                color = if (limit == null && !showSpending) colors.onSurfaceVariant else colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                softWrap = false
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
                if (showSpending) stringResource(R.string.ledger_budget_label, dollars(limit)) else stringResource(R.string.ledger_budget_spent, dollars(used)),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget lines")
@Composable
private fun BudgetLinePreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BudgetLine("Groceries", used = 12580, limit = 45000, showSpending = false)
            BudgetLine("Eat Out", used = 17200, limit = 20000, showSpending = true)
            BudgetLine("Shopping", used = 31000, limit = 25000, showSpending = false)
            BudgetLine("Health", used = 0, limit = null, showSpending = false)
        }
    }
}
