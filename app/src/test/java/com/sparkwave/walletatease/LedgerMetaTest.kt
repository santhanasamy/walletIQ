package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.main.ledgerswitcher.activeMemberCount
import com.sparkwave.walletatease.feature.main.ledgerswitcher.memberInitials
import com.sparkwave.walletatease.feature.main.ledgerswitcher.tripMetaLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/**
 * Tests for ledger meta formatting helpers: [tripMetaLine], [activeMemberCount], [memberInitials].
 */
class LedgerMetaTest {

    @Test
    fun tripMetaLineWithBothDatesAndCurrencyGivesFormattedString() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = "2027-03-12",
            endDate = "2027-03-18",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val result = tripMetaLine(ledger, Locale.US)

        assertEquals("12 Mar – 18 Mar 2027 · USD · 1 person", result)
    }

    @Test
    fun tripMetaLineWithOnlyCurrencyGivesCurrency() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = emptyList(),
            archived = false,
        )

        val result = tripMetaLine(ledger, Locale.US)

        assertEquals("USD", result)
    }

    @Test
    fun tripMetaLineWithNothingGivesNull() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "",
            startDate = null,
            endDate = null,
            members = emptyList(),
            archived = false,
        )

        val result = tripMetaLine(ledger, Locale.US)

        assertNull(result)
    }

    @Test
    fun tripMetaLineWithDatesButNoCurrencyOmitsCurrency() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "",
            startDate = "2027-03-12",
            endDate = "2027-03-18",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val result = tripMetaLine(ledger, Locale.US)

        // Should not have dangling separator
        assertEquals("12 Mar – 18 Mar 2027 · 2 people", result)
    }

    @Test
    fun tripMetaLineWithMultiplePeopleShowsPeopleCount() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "EUR",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val result = tripMetaLine(ledger, Locale.US)

        assertEquals("EUR · 3 people", result)
    }

    @Test
    fun activeMemberCountCountsOnlyActiveMembers() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.INVITED),
                Member("m4", "user4", "user4@test.com", "Dave", MemberRole.EDITOR, MemberStatus.REMOVED)
            ),
            archived = false,
        )

        val count = activeMemberCount(ledger)

        assertEquals(2, count)
    }

    @Test
    fun memberInitialsTakesFirstLetterOfDisplayNameUppercased() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "user1@test.com", "alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "charlie", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val initials = memberInitials(ledger, max = 3)

        assertEquals(listOf("A", "B", "C"), initials)
    }

    @Test
    fun memberInitialsFallsBackToEmailWhenDisplayNameIsEmpty() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "alice@test.com", "", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "bob@test.com", "   ", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val initials = memberInitials(ledger, max = 3)

        assertEquals(listOf("A", "B"), initials)
    }

    @Test
    fun memberInitialsRespectsMaxLimit() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m4", "user4", "user4@test.com", "Dave", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val initials = memberInitials(ledger, max = 2)

        assertEquals(listOf("A", "B"), initials)
    }

    @Test
    fun memberInitialsSkipsInactiveMembers() {
        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Summer Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            startDate = null,
            endDate = null,
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.REMOVED),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val initials = memberInitials(ledger, max = 3)

        assertEquals(listOf("A", "C"), initials)
    }
}
