package com.sparkwave.walletatease.feature.trips

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.clip
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.trip.Transfer
import com.sparkwave.walletatease.dollars

/**
 * Trip header card showing dates, total spent, and user's balance.
 */
@Composable
internal fun TripHeaderCard(
    trip: LedgerInfo,
    totalSpent: Long,
    myBalance: Long,
    currentUserMemberId: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clickable = if (onClick == null) Modifier else Modifier
        .clip(RoundedCornerShape(18.dp))
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.trip_details_open), onClick = onClick)
    PanelCard(modifier = modifier.then(clickable)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${trip.emoji} ${trip.name}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                tripDateRange(trip.startDate, trip.endDate)?.let { dates ->
                    Text(
                        text = dates,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.trip_total_spent),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dollars(totalSpent),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.trip_my_balance),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val balanceColor = when {
                    myBalance > 0 -> MaterialTheme.colorScheme.primary
                    myBalance < 0 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Text(
                    text = when {
                        myBalance > 0 -> stringResource(R.string.trip_balance_owed_to_you, dollars(myBalance))
                        myBalance < 0 -> stringResource(R.string.trip_balance_you_owe, dollars(-myBalance))
                        else -> stringResource(R.string.trip_balance_settled)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = balanceColor
                )
            }
        }
    }
}

/**
 * Who owes whom card with suggested transfers.
 */
@Composable
internal fun TripBalancesCard(
    transfers: List<Transfer>,
    members: List<Member>,
    onSettleUp: () -> Unit,
    isArchived: Boolean,
    modifier: Modifier = Modifier,
    netBalances: Map<String, Long> = emptyMap(),
    currentUserMemberId: String? = null
) {
    PanelCard(modifier = modifier) {
        SectionTitle(stringResource(R.string.trip_who_owes_whom))
        Spacer(Modifier.height(8.dp))
        if (transfers.isEmpty()) {
            Text(
                text = stringResource(R.string.trip_all_settled),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            transfers.forEachIndexed { index, transfer ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                TransferRow(
                    transfer = transfer,
                    members = members
                )
            }
        }
        // Each member's net position: positive gets money back, negative owes.
        val activeBalances = members.filter { it.id in netBalances || it.status == com.sparkwave.walletatease.core.model.MemberStatus.ACTIVE }
        if (activeBalances.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.trip_balances_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val nameLimit = integerResource(R.integer.limit_display_name)
            activeBalances.forEach { member ->
                val net = netBalances[member.id] ?: 0L
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (if (member.id == currentUserMemberId) stringResource(R.string.editor_trip_you) else memberName(member)).clip(nameLimit),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        maxLines = 1,
                        softWrap = false,
                        text = when {
                            net > 0 -> stringResource(R.string.trip_member_gets_back, dollars(net))
                            net < 0 -> stringResource(R.string.trip_reports_owes, dollars(-net))
                            else -> stringResource(R.string.trip_balance_settled)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            net > 0 -> MaterialTheme.colorScheme.primary
                            net < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
        if (!isArchived && transfers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onSettleUp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.trip_settle_up))
            }
        }
    }
}

/** Display name, else the email's local part, else "Unknown" (invited rows can have neither yet). */
@Composable
private fun memberName(member: Member): String =
    member.displayName.ifBlank { member.emailLower.substringBefore("@") }
        .ifBlank { stringResource(R.string.trip_unknown_member) }

@Composable
private fun TransferRow(
    transfer: Transfer,
    members: List<Member>
) {
    val fromMember = members.find { it.id == transfer.fromMemberId }
    val toMember = members.find { it.id == transfer.toMemberId }
    val nameLimit = integerResource(R.integer.limit_display_name)
    val fromName = (fromMember?.let { memberName(it) } ?: stringResource(R.string.trip_unknown_member)).clip(nameLimit)
    val toName = (toMember?.let { memberName(it) } ?: stringResource(R.string.trip_unknown_member)).clip(nameLimit)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.trip_transfer_description, fromName, toName),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = integerResource(R.integer.limit_lines_summary),
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = dollars(transfer.cents),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
    }
}
