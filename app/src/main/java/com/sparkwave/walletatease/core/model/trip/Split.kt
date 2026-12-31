package com.sparkwave.walletatease.core.model.trip

/**
 * A participant's share in a split expense.
 * Always stored as integer cents to avoid rounding issues.
 */
internal data class Split(
    val memberId: String,
    val shareCents: Long,
    /** Weight or percentage value used for calculation (0 for EQUAL and EXACT modes) */
    val shareWeight: Int = 0
)

/**
 * Split specification input from UI.
 * @param memberId The participant id
 * @param value For EXACT: cents; for PERCENT: percentage (0-100); for SHARES: weight (≥1)
 */
internal data class SplitSpec(
    val memberId: String,
    val value: Long
)

/**
 * Result of calculating splits.
 */
internal sealed class SplitResult {
    data class Success(val splits: List<Split>) : SplitResult()

    sealed class ValidationError : SplitResult() {
        data object EmptyParticipants : ValidationError()
        data object ZeroAmount : ValidationError()
        data class ExactSumMismatch(val expected: Long, val actual: Long) : ValidationError()
        data class PercentSumInvalid(val sum: Long) : ValidationError()
        data class InvalidWeight(val memberId: String, val weight: Long) : ValidationError()
    }
}
