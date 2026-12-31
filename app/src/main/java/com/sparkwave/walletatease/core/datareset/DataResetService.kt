package com.sparkwave.walletatease.core.datareset

/**
 * Service for executing soft and hard resets.
 * Coordinates between LedgerRepository (for soft reset SQL) and CollaborationService (for Delete/Leave).
 */
internal interface DataResetService {
	/**
	 * Preview counts for a soft reset (non-destructive).
	 * Returns a list of ResetCount, one per target ledger.
	 */
	suspend fun previewSoft(targets: List<SoftTarget>): List<ResetCount>

	/**
	 * Preview counts for a hard reset (non-destructive).
	 * Returns a list of ResetCount, one per target ledger.
	 */
	suspend fun previewHard(targets: List<HardTarget>): List<ResetCount>

	/**
	 * Execute a soft reset.
	 * Runs ledger-by-ledger; a failure in one doesn't stop the rest.
	 * Calls onProgress after each ledger completes.
	 */
	suspend fun softReset(
		targets: List<SoftTarget>,
		onProgress: (ResetProgress) -> Unit
	): List<LedgerResetOutcome>

	/**
	 * Execute a hard reset.
	 * Runs ledger-by-ledger; a failure in one doesn't stop the rest.
	 * Calls onProgress after each ledger completes.
	 */
	suspend fun hardReset(
		targets: List<HardTarget>,
		onProgress: (ResetProgress) -> Unit
	): List<LedgerResetOutcome>
}
