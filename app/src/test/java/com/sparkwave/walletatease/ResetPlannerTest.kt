package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.PersonScope
import com.sparkwave.walletatease.core.datareset.ResetPlanner
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [ResetPlanner]: soft and hard target mapping based on ledger type, ownership and role.
 */
class ResetPlannerTest {

    @Test
    fun softTargets_ownerPersonalIncluded() {
        val personal = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "user1",
            members = emptyList(),
            archived = false,
            currency = "USD"
        )

        val targets = ResetPlanner.softTargets(listOf(personal), "user1")

        assertEquals(1, targets.size)
        assertEquals("personal", targets[0].ledger.id)
        assertEquals(PersonScope.EVERYONE, targets[0].scope)
        assertTrue(targets[0].people.isEmpty())
        assertFalse(targets[0].matchByLastEditor)
    }

    @Test
    fun softTargets_signedOutOnlyIncludesPersonal() {
        val personal = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "",
            members = emptyList(),
            archived = false,
            currency = "USD"
        )
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "👥",
            color = "green",
            ownerUid = "",
            members = emptyList(),
            archived = false,
            currency = "USD"
        )

        val targets = ResetPlanner.softTargets(listOf(personal, shared), null)

        assertEquals(1, targets.size)
        assertEquals("personal", targets[0].ledger.id)
    }

    @Test
    fun softTargets_ownerSharedIncludedWithMembers() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared Ledger",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.REMOVED)
            ),
            archived = false,
        )

        val targets = ResetPlanner.softTargets(listOf(shared), "user1")

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("shared-1", target.ledger.id)
        assertEquals(2, target.people.size) // Only active members
        assertTrue(target.people.any { it.uid == "user1" && it.isMe })
        assertTrue(target.people.any { it.uid == "user2" && !it.isMe })
        assertTrue(target.matchByLastEditor)
    }

    @Test
    fun softTargets_ownerTripIncludedWithMembers() {
        val trip = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.softTargets(listOf(trip), "user1")

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("trip-1", target.ledger.id)
        assertEquals(2, target.people.size)
        assertFalse(target.matchByLastEditor) // Trip uses paid_by, not updated_by
    }

    @Test
    fun softTargets_memberNotIncluded() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared Ledger",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.softTargets(listOf(shared), "user2")

        assertEquals(0, targets.size)
    }

    @Test
    fun softTargets_viewerNotIncluded() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared Ledger",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.VIEWER, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.softTargets(listOf(shared), "user2")

        assertEquals(0, targets.size)
    }

    @Test
    fun hardTargets_personalActionIsEmpty() {
        val personal = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            members = emptyList(),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(personal), "user1", emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("personal", target.ledger.id)
        assertEquals(HardAction.EMPTY, target.action)
        assertFalse(target.selected)
        assertEquals(0, target.membersAffected)
    }

    @Test
    fun hardTargets_ownerSharedActionIsDelete() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE),
                Member("m3", "user3", "user3@test.com", "Carol", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(shared), "user1", emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("shared-1", target.ledger.id)
        assertEquals(HardAction.DELETE, target.action)
        assertEquals(2, target.membersAffected) // 2 others affected
    }

    @Test
    fun hardTargets_ownerTripActionIsDelete() {
        val trip = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "🏖️",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(trip), "user1", emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("trip-1", target.ledger.id)
        assertEquals(HardAction.DELETE, target.action)
        assertEquals(1, target.membersAffected)
    }

    @Test
    fun hardTargets_memberSharedActionIsLeave() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.EDITOR, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(shared), "user2", emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("shared-1", target.ledger.id)
        assertEquals(HardAction.LEAVE, target.action)
        assertEquals(0, target.membersAffected)
    }

    @Test
    fun hardTargets_viewerActionIsSkipViewer() {
        val shared = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "👥",
            color = "green",
            ownerUid = "user1",
            currency = "USD",
            members = listOf(
                Member("m1", "user1", "user1@test.com", "Alice", MemberRole.OWNER, MemberStatus.ACTIVE),
                Member("m2", "user2", "user2@test.com", "Bob", MemberRole.VIEWER, MemberStatus.ACTIVE)
            ),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(shared), "user2", emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals("shared-1", target.ledger.id)
        assertEquals(HardAction.SKIP_VIEWER, target.action)
    }

    @Test
    fun hardTargets_unsyncedLedgerMarked() {
        val personal = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "user1",
            currency = "USD",
            members = emptyList(),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(personal), "user1", setOf("personal"))

        assertEquals(1, targets.size)
        assertTrue(targets[0].hasUnsyncedChanges)
    }

    @Test
    fun hardTargets_signedOutPersonalActionIsEmpty() {
        val personal = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "",
            currency = "USD",
            members = emptyList(),
            archived = false,
        )

        val targets = ResetPlanner.hardTargets(listOf(personal), null, emptySet())

        assertEquals(1, targets.size)
        val target = targets[0]
        assertEquals(HardAction.EMPTY, target.action)
    }
}
