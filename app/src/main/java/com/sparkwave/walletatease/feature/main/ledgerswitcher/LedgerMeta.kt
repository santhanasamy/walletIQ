package com.sparkwave.walletatease.feature.main.ledgerswitcher

import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.MemberStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Returns the count of active members in the ledger.
 */
internal fun activeMemberCount(ledger: LedgerInfo): Int =
    ledger.members.count { it.status == MemberStatus.ACTIVE }

/**
 * Returns the first letter (uppercased) of each active member's display name or email,
 * limited to [max] entries.
 */
internal fun memberInitials(ledger: LedgerInfo, max: Int = 3): List<String> {
    return ledger.members
        .filter { it.status == MemberStatus.ACTIVE }
        .take(max)
        .map { member ->
            val name = member.displayName.trim().takeIf { it.isNotBlank() }
                ?: member.emailLower.trim().takeIf { it.isNotBlank() }
                ?: "?"
            name.first().uppercaseChar().toString()
        }
}

/**
 * Formats the trip meta line: "12 Mar – 18 Mar 2027 · USD · 3 people".
 * Returns null if no dates, currency, and people count are present.
 * Skips missing parts without leaving a dangling separator.
 */
internal fun tripMetaLine(ledger: LedgerInfo, locale: Locale = Locale.getDefault()): String? {
    val dateFormatter = DateTimeFormatter.ofPattern("d MMM", locale)
    val yearFormatter = DateTimeFormatter.ofPattern("yyyy", locale)

    val datePart = if (ledger.startDate != null && ledger.endDate != null) {
        try {
            val start = LocalDate.parse(ledger.startDate)
            val end = LocalDate.parse(ledger.endDate)
            val startFormatted = start.format(dateFormatter)
            val endFormatted = end.format(dateFormatter)
            val year = end.format(yearFormatter)
            "$startFormatted – $endFormatted $year"
        } catch (e: Exception) {
            null
        }
    } else null

    val currencyPart = ledger.currency.takeIf { it.isNotBlank() }

    val peopleCount = activeMemberCount(ledger)
    val peoplePart = if (peopleCount > 0) "$peopleCount ${if (peopleCount == 1) "person" else "people"}" else null

    val parts = listOfNotNull(datePart, currencyPart, peoplePart)
    return if (parts.isNotEmpty()) parts.joinToString(" · ") else null
}
