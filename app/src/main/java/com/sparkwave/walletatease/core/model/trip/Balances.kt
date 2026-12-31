package com.sparkwave.walletatease.core.model.trip

import com.sparkwave.walletatease.core.model.Entry

/**
 * Trip balance calculator.
 *
 * Calculates each member's net balance (paid − owed) and suggests minimum transfers
 * to settle all debts.
 *
 * Rules:
 * - Balance formula: net = Σ(paid by member) − Σ(member's shares) + Σ(settlements paid) − Σ(settlements received)
 * - Net balances always sum to zero (mathematical property)
 * - Debt simplification uses greedy algorithm: match largest creditor with largest debtor
 * - Maximum transfers = n − 1 (where n = number of members)
 */
internal object Balances {
    /**
     * Calculate net balance for each member.
     * @param memberIds All trip participants
     * @param entries All trip entries with payer and splits
     * @param settlements All recorded settlement payments
     * @return Map of memberId to net balance in cents (positive = owed to member, negative = member owes)
     */
    fun calculateNetBalances(
        memberIds: List<String>,
        entries: List<Pair<Entry, EntryWithSplits>>,
        settlements: List<Settlement>
    ): Map<String, Long> {
        val balances = memberIds.associateWith { 0L }.toMutableMap()

        // Add what each member paid
        entries.forEach { (entry, entryData) ->
            val payerId = entryData.paidByMemberId ?: return@forEach
            val currentBalance = balances[payerId] ?: 0L
            balances[payerId] = currentBalance + entry.cents
        }

        // Subtract what each member owes (their shares)
        entries.forEach { (_, entryData) ->
            entryData.splits.forEach { split ->
                val currentBalance = balances[split.memberId] ?: 0L
                balances[split.memberId] = currentBalance - split.shareCents
            }
        }

        // Apply settlements: fromMember paid, toMember received
        settlements.forEach { settlement ->
            val fromBalance = balances[settlement.fromMemberId] ?: 0L
            val toBalance = balances[settlement.toMemberId] ?: 0L
            balances[settlement.fromMemberId] = fromBalance + settlement.cents
            balances[settlement.toMemberId] = toBalance - settlement.cents
        }

        return balances
    }

    /**
     * Simplify debts into minimum transfers using greedy algorithm.
     *
     * Algorithm:
     * 1. Separate members into creditors (positive balance) and debtors (negative balance)
     * 2. Repeatedly match largest creditor with largest debtor
     * 3. Transfer settles the smaller of the two amounts
     * 4. Continue until all balances are zero
     *
     * @param balances Net balance per member (must sum to zero)
     * @return List of suggested transfers (at most n-1 transfers)
     */
    fun simplifyDebts(balances: Map<String, Long>): List<Transfer> {
        // Work with mutable copies
        val remainingBalances = balances.toMutableMap()
        val transfers = mutableListOf<Transfer>()

        while (true) {
            // Find largest creditor (most positive balance)
            val creditor = remainingBalances.maxByOrNull { it.value }
            if (creditor == null || creditor.value <= 0) break

            // Find largest debtor (most negative balance)
            val debtor = remainingBalances.minByOrNull { it.value }
            if (debtor == null || debtor.value >= 0) break

            // Calculate transfer amount (minimum of creditor's credit and debtor's debt)
            val amount = minOf(creditor.value, -debtor.value)

            transfers.add(
                Transfer(
                    fromMemberId = debtor.key,
                    toMemberId = creditor.key,
                    cents = amount
                )
            )

            // Update balances
            remainingBalances[creditor.key] = creditor.value - amount
            remainingBalances[debtor.key] = debtor.value + amount
        }

        return transfers
    }

    /**
     * Calculate who owes whom with simplified transfers.
     * @return Pair of (net balances, suggested transfers)
     */
    fun calculate(
        memberIds: List<String>,
        entries: List<Pair<Entry, EntryWithSplits>>,
        settlements: List<Settlement>
    ): Pair<Map<String, Long>, List<Transfer>> {
        val netBalances = calculateNetBalances(memberIds, entries, settlements)
        val transfers = simplifyDebts(netBalances)
        return netBalances to transfers
    }
}

/**
 * Entry with its trip-specific data (payer and splits).
 * Separate from Entry to keep Entry model simple.
 */
internal data class EntryWithSplits(
    val entryId: String,
    val paidByMemberId: String?,
    val splitMode: SplitMode,
    val splits: List<Split>
)
