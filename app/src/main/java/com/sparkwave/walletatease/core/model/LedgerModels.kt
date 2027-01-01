package com.sparkwave.walletatease.core.model

/**
 * Schema v12 ledger and member models for multi-ledger support.
 * Phase 2: local ledgers + switcher UI. Sync comes in Phase 3+.
 */

internal enum class LedgerType {
    PERSONAL,
    SHARED,
    TRIP
}

internal data class LedgerInfo(
    val id: String,
    val type: LedgerType,
    val name: String,
    val emoji: String,
    val color: String,
    val ownerUid: String,
    val members: List<Member>,
    val archived: Boolean = false,
    val startDate: String? = null,
    val endDate: String? = null,
    val currency: String = ""
)

internal data class Member(
    val id: String,
    val uid: String,
    val emailLower: String,
    val displayName: String,
    val role: MemberRole,
    val status: MemberStatus
)

internal enum class MemberRole {
    OWNER,
    EDITOR,
    VIEWER
}

internal enum class MemberStatus {
    INVITED,
    ACTIVE,
    REMOVED
}
