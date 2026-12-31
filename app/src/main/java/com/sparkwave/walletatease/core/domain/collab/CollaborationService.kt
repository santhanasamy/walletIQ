package com.sparkwave.walletatease.core.domain.collab

import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.MemberRole
import kotlinx.coroutines.flow.Flow

/**
 * Phase 5: Collaboration service for connected accounts.
 * Handles ledger membership, invites, and member management.
 * Only the Firestore implementation may import firestore packages.
 */
internal interface CollaborationService {
    /**
     * Create a new shared or trip ledger.
     * @param startDate Optional start date for trip ledgers (ISO format)
     * @param endDate Optional end date for trip ledgers (ISO format)
     * @param currency Currency code (defaults to user's preference)
     * @return The new ledger id
     */
    suspend fun createLedger(
        type: LedgerType,
        name: String,
        emoji: String,
        color: String = "blue",
        startDate: String? = null,
        endDate: String? = null,
        currency: String? = null
    ): Result<String>

    /**
     * Invite a user by email to a ledger.
     * Creates an invite document and an INVITED member row with a generated memberId.
     * [displayName] is how the member shows up in the ledger; blank means the email prefix.
     */
    suspend fun invite(ledgerId: String, email: String, role: MemberRole, displayName: String = ""): Result<Unit>

    /**
     * Flow of pending invites for the current user's verified email.
     */
    fun pendingInvites(): Flow<List<Invite>>

    /**
     * Accept an invite.
     * Updates the ledger (adds self to memberUids + roles) and sets the invite to ACCEPTED.
     * Fills in uid on the INVITED member row and sets it to ACTIVE.
     */
    suspend fun accept(invite: Invite): Result<Unit>

    /**
     * Decline an invite.
     * Sets the invite status to DECLINED.
     */
    suspend fun decline(invite: Invite): Result<Unit>

    /**
     * Remove a member from a ledger (owner only).
     */
    suspend fun removeMember(ledgerId: String, memberId: String): Result<Unit>

    /**
     * Leave a shared or trip ledger (non-owner).
     * Removes self from memberUids and deletes the local copy.
     */
    suspend fun leave(ledgerId: String): Result<Unit>

    /**
     * Rename a ledger (owner only).
     */
    suspend fun renameLedger(ledgerId: String, newName: String): Result<Unit>

    /**
     * Change a ledger's name and emoji (owner only). Saved locally and pushed by sync.
     */
    suspend fun editLedger(ledgerId: String, name: String, emoji: String): Result<Unit> =
        renameLedger(ledgerId, name)

    /**
     * Edit trip details: name, emoji, start/end dates, and currency (owner only).
     * Local-first: updates locally and schedules sync.
     */
    suspend fun editTrip(
        ledgerId: String,
        name: String,
        emoji: String,
        startDate: String,
        endDate: String,
        currency: String
    ): Result<Unit>

    /**
     * Archive or unarchive a ledger (owner only, non-PERSONAL only).
     * Local-first: updates locally and schedules sync.
     */
    suspend fun setArchived(ledgerId: String, archived: Boolean): Result<Unit>

    /**
     * Rename a member's display name.
     * Allowed for: (1) the ledger owner (any member), or (2) the member editing their own row.
     * Local-first: updates locally and schedules sync.
     */
    suspend fun renameMember(ledgerId: String, memberId: String, displayName: String): Result<Unit>

    /**
     * Delete a shared or trip ledger (owner only).
     * Personal ledgers cannot be deleted.
     */
    suspend fun deleteLedger(ledgerId: String): Result<Unit>
}

internal data class Invite(
    val id: String,
    val ledgerId: String,
    val ledgerName: String,
    val ledgerEmoji: String,
    val inviterName: String,
    val emailLower: String,
    val role: MemberRole,
    val status: InviteStatus,
    val memberId: String,  // The member row id created by the owner
    val memberName: String = ""  // The name the owner gave this member, if any
)

/** A member's display name: the given name, or the email prefix before `@` when blank. */
internal fun memberDisplayName(name: String, email: String): String =
    name.trim().ifBlank { email.trim().substringBefore('@') }

internal enum class InviteStatus {
    PENDING,
    ACCEPTED,
    DECLINED
}
