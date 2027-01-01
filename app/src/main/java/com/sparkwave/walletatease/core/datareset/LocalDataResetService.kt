package com.sparkwave.walletatease.core.datareset

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.sync.SyncController
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local implementation of DataResetService.
 * Coordinates SQL tombstoning (LedgerRepository) and remote operations (CollaborationService).
 */
@Singleton
internal class LocalDataResetService @Inject constructor(
	@ApplicationContext private val context: Context,
	private val database: ExpenseDatabase,
	private val repository: LedgerRepository,
	private val collaboration: CollaborationService,
	private val activeLedgerStore: ActiveLedgerStore,
	private val syncController: SyncController
) : DataResetService {

	override suspend fun previewSoft(targets: List<SoftTarget>): List<ResetCount> {
		return targets.map { target ->
			val memberIds = when (target.scope) {
				PersonScope.EVERYONE -> emptySet()
				PersonScope.ONLY_ME -> target.people.filter { it.isMe }.map { it.memberId }.toSet()
				PersonScope.SELECTED -> target.selected
			}
			val uids = when {
				target.matchByLastEditor -> target.people.filter {
					target.scope == PersonScope.EVERYONE ||
					(target.scope == PersonScope.ONLY_ME && it.isMe) ||
					(target.scope == PersonScope.SELECTED && it.memberId in target.selected)
				}.map { it.uid }.toSet()
				else -> emptySet()
			}

			val result = repository.countSoftReset(target.ledger.id, target.scope, memberIds, uids).getOrThrow()

			val peopleNames = when (target.scope) {
				PersonScope.EVERYONE -> emptyList()
				PersonScope.ONLY_ME -> target.people.filter { it.isMe }
				PersonScope.SELECTED -> target.people.filter { it.memberId in target.selected }
			}

			val membersAffected = if (target.ledger.type != com.sparkwave.walletatease.core.model.LedgerType.PERSONAL &&
				target.scope != PersonScope.ONLY_ME) {
				target.ledger.members.count { member ->
					val affectsThis = when (target.scope) {
						PersonScope.EVERYONE -> true
						PersonScope.SELECTED -> target.people.any { p -> p.memberId == member.id && p.memberId in target.selected }
						else -> false
					}
					affectsThis && !target.people.any { it.memberId == member.id && it.isMe }
				}
			} else {
				0
			}

			val hasUnsynced = repository.hasUnsyncedChanges(target.ledger.id).getOrElse { false }

			result.copy(
				people = peopleNames,
				othersAffected = membersAffected,
				unsynced = hasUnsynced
			)
		}
	}

	override suspend fun previewHard(targets: List<HardTarget>): List<ResetCount> {
		return targets.filter { it.selected }.map { target ->
			ResetCount(
				ledgerName = target.ledger.name,
				people = emptyList(),
				entries = 0,
				settlements = 0,
				action = target.action,
				othersAffected = target.membersAffected,
				unsynced = target.hasUnsyncedChanges
			)
		}
	}

	override suspend fun softReset(
		targets: List<SoftTarget>,
		onProgress: (ResetProgress) -> Unit
	): List<LedgerResetOutcome> {
		val results = mutableListOf<LedgerResetOutcome>()
		targets.forEachIndexed { index, target ->
			val outcome = try {
				val memberIds = when (target.scope) {
					PersonScope.EVERYONE -> emptySet()
					PersonScope.ONLY_ME -> target.people.filter { it.isMe }.map { it.memberId }.toSet()
					PersonScope.SELECTED -> target.selected
				}
				val uids = when {
					target.matchByLastEditor -> target.people.filter {
						target.scope == PersonScope.EVERYONE ||
						(target.scope == PersonScope.ONLY_ME && it.isMe) ||
						(target.scope == PersonScope.SELECTED && it.memberId in target.selected)
					}.map { it.uid }.toSet()
					else -> emptySet()
				}

				val result = repository.tombstoneTransactions(target.ledger.id, target.scope, memberIds, uids).getOrThrow()
				LedgerResetOutcome.Done(result.ledgerName, result.entries, result.settlements)
			} catch (e: kotlinx.coroutines.CancellationException) {
				throw e
			} catch (e: Exception) {
				LedgerResetOutcome.Failed(target.ledger.name, FailReason.UNKNOWN)
			}
			results.add(outcome)
			onProgress(ResetProgress(index + 1, targets.size))
		}

		// If sync is on, schedule expedited sync
		if (syncController.isEnabled) {
			syncController.scheduleExpeditedSync()
		}

		// If active ledger was reset and no longer exists (shouldn't happen for soft), select Personal
		ensureActiveLedgerExists()

		return results
	}

	override suspend fun hardReset(
		targets: List<HardTarget>,
		onProgress: (ResetProgress) -> Unit
	): List<LedgerResetOutcome> {
		val selected = targets.filter { it.selected }
		val results = mutableListOf<LedgerResetOutcome>()

		selected.forEachIndexed { index, target ->
			val outcome = when (target.action) {
				HardAction.EMPTY -> executeEmpty(target)
				HardAction.DELETE -> executeDelete(target)
				HardAction.LEAVE -> executeLeave(target)
				HardAction.SKIP_VIEWER -> LedgerResetOutcome.Failed(target.ledger.name, FailReason.PERMISSION)
			}
			results.add(outcome)
			onProgress(ResetProgress(index + 1, selected.size))
		}

		// If sync is on, schedule expedited sync
		if (syncController.isEnabled) {
			syncController.scheduleExpeditedSync()
		}

		// If active ledger was deleted or left, select Personal
		ensureActiveLedgerExists()

		return results
	}

	private suspend fun executeEmpty(target: HardTarget): LedgerResetOutcome {
		return try {
			val result = repository.emptyLedger(target.ledger.id).getOrThrow()
			LedgerResetOutcome.Done(result.ledgerName, result.entries, result.settlements, result.action)
		} catch (e: kotlinx.coroutines.CancellationException) {
			throw e
		} catch (e: Exception) {
			LedgerResetOutcome.Failed(target.ledger.name, FailReason.UNKNOWN)
		}
	}

	private suspend fun executeDelete(target: HardTarget): LedgerResetOutcome {
		if (!isNetworkAvailable()) {
			return LedgerResetOutcome.Failed(target.ledger.name, FailReason.OFFLINE)
		}

		return try {
			withTimeout(20_000) {
				collaboration.deleteLedger(target.ledger.id).getOrThrow()
			}
			LedgerResetOutcome.Done(target.ledger.name, 0, 0, HardAction.DELETE)
		} catch (e: kotlinx.coroutines.TimeoutCancellationException) {
			LedgerResetOutcome.Failed(target.ledger.name, FailReason.NOT_CONFIRMED)
		} catch (e: kotlinx.coroutines.CancellationException) {
			throw e
		} catch (e: Exception) {
			val reason = (e as? FirebaseFirestoreException)?.code?.let { code ->
				when (code) {
					FirebaseFirestoreException.Code.UNAVAILABLE -> FailReason.OFFLINE
					FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FailReason.NOT_CONFIRMED
					FirebaseFirestoreException.Code.PERMISSION_DENIED -> FailReason.PERMISSION
					else -> FailReason.UNKNOWN
				}
			} ?: FailReason.UNKNOWN
			LedgerResetOutcome.Failed(target.ledger.name, reason)
		}
	}

	private suspend fun executeLeave(target: HardTarget): LedgerResetOutcome {
		if (!isNetworkAvailable()) {
			return LedgerResetOutcome.Failed(target.ledger.name, FailReason.OFFLINE)
		}

		return try {
			withTimeout(20_000) {
				val result = collaboration.leave(target.ledger.id)
				// Leave fallback: if NOT_FOUND or PERMISSION_DENIED, remove local copy
				if (result.isFailure) {
					val exception = result.exceptionOrNull()
					if (exception is FirebaseFirestoreException) {
						when (exception.code) {
							FirebaseFirestoreException.Code.NOT_FOUND,
							FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
								// Remove local copy (deleteLocalLedger is called by leave on success, but we need to do it manually here)
								com.sparkwave.walletatease.core.sync.firestore.FirestoreCollaborationService.deleteLocalLedger(
									database,
									target.ledger.id
								)
								return@withTimeout
							}
							else -> throw exception
						}
					} else {
						throw exception ?: Exception("Leave failed")
					}
				}
				result.getOrThrow()
			}
			LedgerResetOutcome.Done(target.ledger.name, 0, 0, HardAction.LEAVE)
		} catch (e: kotlinx.coroutines.TimeoutCancellationException) {
			LedgerResetOutcome.Failed(target.ledger.name, FailReason.NOT_CONFIRMED)
		} catch (e: kotlinx.coroutines.CancellationException) {
			throw e
		} catch (e: Exception) {
			val reason = (e as? FirebaseFirestoreException)?.code?.let { code ->
				when (code) {
					FirebaseFirestoreException.Code.UNAVAILABLE -> FailReason.OFFLINE
					FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FailReason.NOT_CONFIRMED
					FirebaseFirestoreException.Code.PERMISSION_DENIED -> FailReason.PERMISSION
					FirebaseFirestoreException.Code.NOT_FOUND -> FailReason.PERMISSION  // Already removed, treat as permission issue
					else -> FailReason.UNKNOWN
				}
			} ?: FailReason.UNKNOWN
			LedgerResetOutcome.Failed(target.ledger.name, reason)
		}
	}

	private fun isNetworkAvailable(): Boolean {
		val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
		val network = connectivityManager.activeNetwork ?: return false
		val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
		return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
				capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
	}

	private suspend fun ensureActiveLedgerExists() {
		val currentId = activeLedgerStore.activeLedgerId.value
		val ledgers = repository.ledgers.first().getOrElse { emptyList() }
		val exists = ledgers.any { it.id == currentId }
		if (!exists) {
			// Select Personal (id may be "local-personal" or the uid)
			val personal = ledgers.find { it.type == com.sparkwave.walletatease.core.model.LedgerType.PERSONAL }
			if (personal != null) {
				repository.selectLedger(personal.id)
			}
		}
	}
}
