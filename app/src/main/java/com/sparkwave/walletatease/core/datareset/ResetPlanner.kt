package com.sparkwave.walletatease.core.datareset

import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.MemberRole

/**
 * Pure planning logic for Reset Data feature.
 * Maps ledgers to soft/hard targets based on ownership and viewer role.
 */
internal object ResetPlanner {
	/**
	 * Build soft reset targets: owned ledgers where the user is not a viewer.
	 * When signed out (currentUid is null), only Personal is eligible.
	 */
	fun softTargets(ledgers: List<LedgerInfo>, currentUid: String?): List<SoftTarget> {
		return ledgers
			.filter { ledger ->
				// Must be owned
				val isOwner = ledger.ownerUid == currentUid || (ledger.type == LedgerType.PERSONAL && currentUid == null)
				// Not a viewer
				val role = ledger.members.find { it.uid == currentUid }?.role
				val notViewer = role != MemberRole.VIEWER
				isOwner && notViewer
			}
			.map { ledger ->
				val people = when (ledger.type) {
					LedgerType.PERSONAL -> emptyList()
					LedgerType.TRIP, LedgerType.SHARED -> ledger.members
						.filter { it.status == com.sparkwave.walletatease.core.model.MemberStatus.ACTIVE }
						.map { member ->
							ResetPerson(
								memberId = member.id,
								uid = member.uid,
								name = member.displayName,
								isMe = member.uid == currentUid
							)
						}
				}
				SoftTarget(
					ledger = ledger,
					people = people,
					scope = PersonScope.EVERYONE,
					selected = emptySet(),
					matchByLastEditor = ledger.type == LedgerType.SHARED
				)
			}
	}

	/**
	 * Build hard reset targets: all ledgers with their actions.
	 * - Personal → EMPTY
	 * - Owned shared/trip → DELETE
	 * - Joined shared/trip → LEAVE
	 * - Viewer → SKIP_VIEWER (disabled)
	 */
	fun hardTargets(
		ledgers: List<LedgerInfo>,
		currentUid: String?,
		unsynced: Set<String>
	): List<HardTarget> {
		return ledgers.map { ledger ->
			val role = ledger.members.find { it.uid == currentUid }?.role
			val isOwner = ledger.ownerUid == currentUid || (ledger.type == LedgerType.PERSONAL && currentUid == null)
			val isViewer = role == MemberRole.VIEWER

			val action = when {
				isViewer -> HardAction.SKIP_VIEWER
				ledger.type == LedgerType.PERSONAL -> HardAction.EMPTY
				isOwner -> HardAction.DELETE
				else -> HardAction.LEAVE
			}

			val membersAffected = when (action) {
				HardAction.DELETE -> ledger.members.count { it.uid != currentUid && it.status == com.sparkwave.walletatease.core.model.MemberStatus.ACTIVE }
				else -> 0
			}

			HardTarget(
				ledger = ledger,
				action = action,
				selected = false,
				membersAffected = membersAffected,
				hasUnsyncedChanges = ledger.id in unsynced
			)
		}
	}
}
