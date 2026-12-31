package com.sparkwave.walletatease.feature.reports.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.bleed
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.ui.expenseMoney
import com.sparkwave.walletatease.dollars
import androidx.compose.ui.text.style.TextOverflow

/**
 * Trip reports: by-person spending and payment summary.
 * Shows:
 * - Spent per person (sum of their split shares)
 * - Paid per person (sum of entries they paid for)
 */
@Composable
internal fun TripPersonReport(
    members: List<Member>,
    spentByPerson: Map<String, Long>,
    paidByPerson: Map<String, Long>
) {
    val totalSpent = spentByPerson.values.sum()
    val totalPaid = paidByPerson.values.sum()
    val maxAmount = maxOf(totalSpent, totalPaid, 1L)

    PanelCard {
        SectionTitle(stringResource(R.string.trip_reports_by_person_title))
        members.forEachIndexed { index, member ->
            if (index > 0) {
                HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding))
            }
            PersonRow(
                member = member,
                spent = spentByPerson[member.id] ?: 0L,
                paid = paidByPerson[member.id] ?: 0L,
                maxAmount = maxAmount
            )
        }
    }
}

@Composable
private fun PersonRow(
    member: Member,
    spent: Long,
    paid: Long,
    maxAmount: Long
) {
    val totalSpent = spent // Total this person owes (their share)
    val totalSpentPercent = if (maxAmount > 0) (spent * 100.0 / maxAmount).toInt() else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = member.displayName,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Spent (their share of all expenses)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.trip_reports_spent_share),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = dollars(spent),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (totalSpentPercent > 0) {
                    Text(
                        text = "$totalSpentPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Paid (total they paid for)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.trip_reports_paid_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = dollars(paid),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Net balance
        val balance = paid - spent
        val balanceText = when {
            balance > 0 -> stringResource(R.string.trip_balance_owed_to_you, dollars(balance))
            balance < 0 -> stringResource(R.string.trip_balance_you_owe, dollars(-balance))
            else -> stringResource(R.string.trip_balance_settled)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.trip_reports_net_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = balanceText,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    balance > 0 -> MaterialTheme.colorScheme.primary
                    balance < 0 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
