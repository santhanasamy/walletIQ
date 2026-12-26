package com.app.walletiq.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.app.walletiq.Entry
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.ScreenContent
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.model.LedgerInfo
import com.app.walletiq.core.model.Member
import com.app.walletiq.core.ui.components.EmptyState
import com.app.walletiq.core.ui.components.TransactionRow
import com.app.walletiq.feature.trips.TripBalancesCard
import com.app.walletiq.feature.trips.TripHeaderCard

/**
 * Phase 3: Home screen for trip ledgers.
 * Shows trip header, balances, and recent expenses.
 */
@Composable
internal fun TripHomeScreen(
    insets: PaddingValues,
    trip: LedgerInfo?,
    members: List<Member>,
    balances: com.app.walletiq.core.domain.repository.TripBalances?,
    entries: List<Entry>,
    onSettleUp: () -> Unit,
    onViewAll: () -> Unit,
    onPreviewTransaction: (Entry) -> Unit,
    isArchived: Boolean,
    currentUserMemberId: String?,
    splitSummary: (Entry) -> String? = { null },
    inviteBanner: @Composable () -> Unit = {},
    onOpenDetails: () -> Unit = {}
) {
    if (trip == null) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.ledger_error_load_title))
        }
        return
    }

    val totalSpent = entries.filterNot(Entry::income).sumOf(Entry::cents)
    val myBalance = currentUserMemberId?.let { memberId ->
        balances?.netBalances?.get(memberId) ?: 0L
    } ?: 0L

    ScreenContent(insets) {
        inviteBanner()

        // Trip header card
        TripHeaderCard(
            trip = trip,
            totalSpent = totalSpent,
            myBalance = myBalance,
            currentUserMemberId = currentUserMemberId,
            onClick = onOpenDetails
        )

        Spacer(Modifier.height(8.dp))

        // Balances card
        // Always shown: a failed or pending balance load reads as settled instead of hiding the card.
        TripBalancesCard(
            transfers = balances?.suggestedTransfers.orEmpty(),
            members = members,
            onSettleUp = onSettleUp,
            isArchived = isArchived,
            netBalances = balances?.netBalances.orEmpty(),
            currentUserMemberId = currentUserMemberId
        )
        Spacer(Modifier.height(8.dp))

        // Recent transactions
        PanelCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle(stringResource(R.string.ledger_recent_transactions)) }
                TextButton(onClick = onViewAll) { Text(stringResource(R.string.ledger_view_all)) }
            }
            if (entries.isEmpty()) {
                EmptyState(
                    glyph = AppGlyph.History,
                    title = stringResource(R.string.ledger_no_transactions),
                    message = stringResource(R.string.ledger_no_transactions_hint)
                )
            }
            entries.take(5).forEachIndexed { index, entry ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TransactionRow(entry, onClick = { onPreviewTransaction(entry) }, tripSplitSummary = splitSummary(entry))
            }
        }

        // Archived notice
        if (isArchived) {
            Spacer(Modifier.height(8.dp))
            PanelCard {
                Text(
                    text = stringResource(R.string.trip_archived_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
