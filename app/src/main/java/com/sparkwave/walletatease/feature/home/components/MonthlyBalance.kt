package com.sparkwave.walletatease.feature.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.LocalAppearance
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.dollars

@Composable
internal fun MonthlyBalance(spent: Long, earned: Long, budget: Long, previousSpending: Long = 0) {
    val palette = LocalAppearance.current.palette
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(palette.deep, palette.primary)))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val grid = 20.dp.toPx()
            val lineColor = palette.glow.copy(alpha = 0.09f)
            for (column in 0..(size.width / grid).toInt()) {
                val x = column * grid
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            for (row in 0..(size.height / grid).toInt()) {
                val y = row * grid
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            val center = Offset(size.width - 4.dp.toPx(), 24.dp.toPx())
            for (radius in listOf(44.dp, 64.dp, 84.dp, 104.dp)) {
                drawCircle(palette.glow.copy(alpha = 0.13f), radius.toPx(), center, style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.ledger_available_balance), color = palette.glow, style = MaterialTheme.typography.labelLarge)
                Text(dollars(earned - spent), color = Color.White, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace))
            }
            if (previousSpending > 0) {
                val change = (spent.toDouble() / previousSpending - 1) * 100
                Text(stringResource(R.string.ledger_spending_vs_previous, change),
                    color = palette.glow, style = MaterialTheme.typography.labelMedium)
            }
            HorizontalDivider(color = palette.glow.copy(alpha = 0.28f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ledger_income), color = palette.glow, style = MaterialTheme.typography.labelMedium)
                    Text(dollars(earned), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ledger_expenses), color = palette.glow, style = MaterialTheme.typography.labelMedium)
                    Text(dollars(spent), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (budget > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ledger_budget_remaining, dollars(budget - spent)), color = Color.White)
                    LinearProgressIndicator(
                        progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.glow,
                        trackColor = palette.glow.copy(alpha = 0.26f)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly balance")
@Composable
private fun MonthlyBalancePreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(16.dp)) {
            MonthlyBalance(spent = 164550, earned = 480000, budget = 300000, previousSpending = 152000)
        }
    }
}
