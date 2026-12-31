package com.sparkwave.walletatease.feature.trips

import android.content.Context
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.trip.SplitMode
import com.sparkwave.walletatease.dollars

/**
 * Build a split summary string for a trip transaction.
 * Example: "Paid by You · Equal · 4 people"
 *
 * @param paidByMemberId The member who paid
 * @param splitMode How the expense was split
 * @param participantCount Number of people in the split
 * @param currentUserMemberId The current user's member ID (to show "You" instead of their name)
 * @param members All trip members (to look up payer's display name)
 * @param context Android context for string resources
 * @return Formatted split summary string
 */
internal fun buildSplitSummary(
    paidByMemberId: String?,
    splitMode: SplitMode,
    participantCount: Int,
    currentUserMemberId: String?,
    members: List<Member>,
    context: Context
): String {
    if (paidByMemberId == null) return ""

    val payerMember = members.find { it.id == paidByMemberId }
    val payerName = when {
        paidByMemberId == currentUserMemberId -> context.getString(R.string.editor_trip_you)
        payerMember != null -> payerMember.displayName
        else -> context.getString(R.string.trip_unknown_member)
    }

    val paidByPart = context.getString(R.string.trip_transaction_paid_by, payerName)

    val splitPart = when (splitMode) {
        SplitMode.EQUAL -> context.getString(R.string.trip_transaction_split_equal_count, participantCount)
        SplitMode.EXACT -> context.getString(R.string.trip_transaction_split_exact_count, participantCount)
        SplitMode.PERCENT -> context.getString(R.string.trip_transaction_split_percent_count, participantCount)
        SplitMode.SHARES -> context.getString(R.string.trip_transaction_split_shares_count, participantCount)
        SplitMode.NONE -> ""
    }

    return if (splitPart.isNotEmpty()) "$paidByPart · $splitPart" else paidByPart
}

/**
 * Build a split summary with the current user's share amount.
 * Example: "Paid by Alice · Equal · 4 people · Your share: $25.00"
 *
 * @param userShareCents The current user's share in cents
 * @param context Android context for string resources
 * @return Formatted summary with user's share
 */
internal fun buildSplitSummaryWithShare(
    paidByMemberId: String?,
    splitMode: SplitMode,
    participantCount: Int,
    currentUserMemberId: String?,
    userShareCents: Long?,
    members: List<Member>,
    context: Context
): String {
    val baseSummary = buildSplitSummary(
        paidByMemberId, splitMode, participantCount,
        currentUserMemberId, members, context
    )

    return if (userShareCents != null && userShareCents > 0) {
        val sharePart = context.getString(R.string.trip_transaction_your_share, dollars(userShareCents))
        "$baseSummary · $sharePart"
    } else {
        baseSummary
    }
}
