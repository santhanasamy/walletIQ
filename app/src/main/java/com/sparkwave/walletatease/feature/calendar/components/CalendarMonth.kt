package com.sparkwave.walletatease.feature.calendar.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.expenseMoneyShort
import com.sparkwave.walletatease.dollars
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

internal fun weekIndexOf(month: YearMonth, date: LocalDate): Int {
    return (month.atDay(1).dayOfWeek.value - 1 + date.dayOfMonth - 1) / 7
}

@Composable
internal fun CalendarMonth(month: YearMonth, totals: Map<String, Long>, selected: LocalDate? = null, collapsed: Boolean = false, onDay: (LocalDate) -> Unit) {
    val firstDay = month.atDay(1)
    val offset = firstDay.dayOfWeek.value - 1
    val today = LocalDate.now()
    val colors = MaterialTheme.colorScheme
    val focus = when {
        selected != null && YearMonth.from(selected) == month -> selected
        YearMonth.from(today) == month -> today
        else -> month.atDay(1)
    }
    val focusWeek = if (collapsed) weekIndexOf(month, focus) else -1
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
            if (!collapsed || week == focusWeek) {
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
                            val context = androidx.compose.ui.platform.LocalContext.current
                            Surface(
                                onClick = { onDay(date) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(date.toString())
                                    .semantics {
                                        contentDescription = if (total > 0) context.getString(R.string.ledger_calendar_day_spent, date, dollars(total)) else date.toString()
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
                                        val shortAmount = expenseMoneyShort(total)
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
}

private val previewMonth: YearMonth = YearMonth.of(2026, 12)

@Preview(showBackground = true, widthDp = 390, name = "Calendar month")
@Composable
private fun CalendarMonthPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(16.dp)) {
            CalendarMonth(
                month = previewMonth,
                totals = mapOf(
                    previewMonth.atDay(4).toString() to 6420L,
                    previewMonth.atDay(6).toString() to 3875L,
                    previewMonth.atDay(8).toString() to 12580L,
                    previewMonth.atDay(19).toString() to 185000L
                ),
                selected = previewMonth.atDay(8),
                onDay = {}
            )
        }
    }
}
