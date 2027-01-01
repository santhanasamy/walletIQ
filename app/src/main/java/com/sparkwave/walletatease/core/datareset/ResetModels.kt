package com.sparkwave.walletatease.core.datareset

import com.sparkwave.walletatease.core.model.LedgerInfo

/**
 * UI-facing models for the Reset Data feature.
 * These types define the state, selections and outcomes visible to the user.
 */

/** How to scope a soft reset in a multi-person ledger. */
internal enum class PersonScope {
	EVERYONE,
	ONLY_ME,
	SELECTED
}

/** What action a hard reset will take on a ledger. */
internal enum class HardAction {
	EMPTY,     // Personal: tombstone entries, settlements, budgets, recurring, custom categories
	DELETE,    // Owner of shared/trip: delete everywhere (Firestore + local)
	LEAVE,     // Member of shared/trip: leave the ledger
	SKIP_VIEWER  // Can't edit, row is disabled
}

/** A person who can be selected in a trip soft reset. */
internal data class ResetPerson(
	val memberId: String,
	val uid: String,
	val name: String,
	val isMe: Boolean
)

/** A ledger eligible for soft reset, with its people and chosen scope. */
internal data class SoftTarget(
	val ledger: LedgerInfo,
	val people: List<ResetPerson>,  // empty for Personal
	val scope: PersonScope,
	val selected: Set<String>,      // member IDs selected when scope is SELECTED
	val matchByLastEditor: Boolean  // true for SHARED (shows caption), false for TRIP
)

/** A ledger in the hard reset checklist. */
internal data class HardTarget(
	val ledger: LedgerInfo,
	val action: HardAction,
	val selected: Boolean,
	val membersAffected: Int,  // how many others lose this ledger (for owned shared/trip)
	val hasUnsyncedChanges: Boolean
)

/** Exact counts shown in the warning dialog, per ledger. */
internal data class ResetCount(
	val ledgerName: String,
	val people: List<ResetPerson>,   // people whose data is removed
	val entries: Int,
	val settlements: Int,
	val action: HardAction? = null,  // null for soft, non-null for hard
	val othersAffected: Int = 0,
	val unsynced: Boolean = false
)

/** The result of resetting one ledger. */
internal sealed interface LedgerResetOutcome {
	val ledgerName: String

	data class Done(
		override val ledgerName: String,
		val entries: Int,
		val settlements: Int,
		val action: HardAction? = null
	) : LedgerResetOutcome

	data class Failed(
		override val ledgerName: String,
		val reason: FailReason
	) : LedgerResetOutcome
}

internal enum class FailReason {
	OFFLINE,
	NOT_CONFIRMED,
	PERMISSION,
	UNKNOWN
}

/** Progress during a reset operation. */
internal data class ResetProgress(
	val done: Int,
	val total: Int
)

/** What kind of reset was previewed (determines dialog behavior). */
internal enum class ResetKind {
	SOFT,
	HARD
}

/** The full UI state for the Reset Data screen. */
internal data class ResetUiState(
	val soft: List<SoftTarget>,
	val hard: List<HardTarget>,
	val syncEnabled: Boolean,
	val busy: ResetProgress? = null,
	val warning: List<ResetCount>? = null,
	val warningKind: ResetKind? = null,
	val results: List<LedgerResetOutcome>? = null,
	val error: com.sparkwave.walletatease.core.ui.UiText? = null
)
