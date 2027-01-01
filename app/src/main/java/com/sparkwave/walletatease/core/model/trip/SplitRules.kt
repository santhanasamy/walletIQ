package com.sparkwave.walletatease.core.model.trip

/**
 * Pure-function split calculator for trip expenses.
 *
 * Rules:
 * - All amounts are integer cents
 * - Splits always sum exactly to the total (no rounding loss)
 * - Remainder cents are distributed one at a time, in member id sort order
 * - Every device computes the same result (deterministic)
 *
 * Example: 100 cents split 3 ways → 34, 33, 33 (first member gets remainder)
 */
internal object SplitRules {
    /**
     * Calculate equal split among all participants.
     * @param totalCents The expense amount in cents
     * @param memberIds Participant ids (must be non-empty)
     * @return Splits that sum exactly to totalCents
     */
    fun splitEqually(totalCents: Long, memberIds: List<String>): SplitResult {
        if (memberIds.isEmpty()) return SplitResult.ValidationError.EmptyParticipants
        if (totalCents <= 0) return SplitResult.ValidationError.ZeroAmount

        val sorted = memberIds.sorted()
        val baseShare = totalCents / sorted.size
        val remainder = (totalCents % sorted.size).toInt()

        val splits = sorted.mapIndexed { index, memberId ->
            val shareCents = baseShare + if (index < remainder) 1 else 0
            Split(memberId, shareCents, shareWeight = 0)
        }

        return SplitResult.Success(splits)
    }

    /**
     * Calculate exact amount splits.
     * @param totalCents The expense amount in cents
     * @param specs Each participant's exact share in cents
     * @return Success if specs sum exactly to total, ValidationError otherwise
     */
    fun splitExact(totalCents: Long, specs: List<SplitSpec>): SplitResult {
        if (specs.isEmpty()) return SplitResult.ValidationError.EmptyParticipants
        if (totalCents <= 0) return SplitResult.ValidationError.ZeroAmount

        val sum = specs.sumOf { it.value }
        if (sum != totalCents) {
            return SplitResult.ValidationError.ExactSumMismatch(
                expected = totalCents,
                actual = sum
            )
        }

        val splits = specs.map { spec ->
            Split(spec.memberId, spec.value, shareWeight = 0)
        }

        return SplitResult.Success(splits)
    }

    /**
     * Calculate percentage-based splits.
     * @param totalCents The expense amount in cents
     * @param specs Each participant's percentage (0-100)
     * @return Splits calculated from percentages, with remainder distributed deterministically
     */
    fun splitByPercent(totalCents: Long, specs: List<SplitSpec>): SplitResult {
        if (specs.isEmpty()) return SplitResult.ValidationError.EmptyParticipants
        if (totalCents <= 0) return SplitResult.ValidationError.ZeroAmount

        val percentSum = specs.sumOf { it.value }
        if (percentSum != 100L) {
            return SplitResult.ValidationError.PercentSumInvalid(percentSum)
        }

        // Validate percentages are in valid range
        specs.forEach { spec ->
            if (spec.value < 0 || spec.value > 100) {
                return SplitResult.ValidationError.InvalidWeight(spec.memberId, spec.value)
            }
        }

        // Calculate base shares from percentages
        val baseShares = specs.map { spec ->
            val shareCents = (totalCents * spec.value) / 100
            spec.memberId to shareCents
        }

        // Distribute remainder in member id sort order
        val allocated = baseShares.sumOf { it.second }
        val remainder = (totalCents - allocated).toInt()

        val sorted = specs.sortedBy { it.memberId }
        val adjustedShares = mutableMapOf<String, Long>()

        // Set base shares
        baseShares.forEach { (memberId, share) ->
            adjustedShares[memberId] = share
        }

        // Add remainder cents one by one
        for (i in 0 until remainder) {
            val memberId = sorted[i % sorted.size].memberId
            adjustedShares[memberId] = adjustedShares.getValue(memberId) + 1
        }

        val splits = specs.map { spec ->
            Split(
                memberId = spec.memberId,
                shareCents = adjustedShares.getValue(spec.memberId),
                shareWeight = spec.value.toInt()
            )
        }

        return SplitResult.Success(splits)
    }

    /**
     * Calculate shares/weights-based splits (e.g., 2:1:1 means first person pays double).
     * @param totalCents The expense amount in cents
     * @param specs Each participant's weight (must be ≥ 1)
     * @return Splits calculated from weights, with remainder distributed deterministically
     */
    fun splitByShares(totalCents: Long, specs: List<SplitSpec>): SplitResult {
        if (specs.isEmpty()) return SplitResult.ValidationError.EmptyParticipants
        if (totalCents <= 0) return SplitResult.ValidationError.ZeroAmount

        // Validate all weights are positive
        specs.forEach { spec ->
            if (spec.value <= 0) {
                return SplitResult.ValidationError.InvalidWeight(spec.memberId, spec.value)
            }
        }

        val totalWeight = specs.sumOf { it.value }

        // Calculate base shares proportional to weights
        val baseShares = specs.map { spec ->
            val shareCents = (totalCents * spec.value) / totalWeight
            spec.memberId to shareCents
        }

        // Distribute remainder in member id sort order
        val allocated = baseShares.sumOf { it.second }
        val remainder = (totalCents - allocated).toInt()

        val sorted = specs.sortedBy { it.memberId }
        val adjustedShares = mutableMapOf<String, Long>()

        // Set base shares
        baseShares.forEach { (memberId, share) ->
            adjustedShares[memberId] = share
        }

        // Add remainder cents one by one
        for (i in 0 until remainder) {
            val memberId = sorted[i % sorted.size].memberId
            adjustedShares[memberId] = adjustedShares.getValue(memberId) + 1
        }

        val splits = specs.map { spec ->
            Split(
                memberId = spec.memberId,
                shareCents = adjustedShares.getValue(spec.memberId),
                shareWeight = spec.value.toInt()
            )
        }

        return SplitResult.Success(splits)
    }

    /**
     * Main entry point: calculate splits based on mode.
     */
    fun calculateSplits(
        mode: SplitMode,
        totalCents: Long,
        memberIds: List<String> = emptyList(),
        specs: List<SplitSpec> = emptyList()
    ): SplitResult {
        return when (mode) {
            SplitMode.NONE -> SplitResult.Success(emptyList())
            SplitMode.EQUAL -> splitEqually(totalCents, memberIds)
            SplitMode.EXACT -> splitExact(totalCents, specs)
            SplitMode.PERCENT -> splitByPercent(totalCents, specs)
            SplitMode.SHARES -> splitByShares(totalCents, specs)
        }
    }
}
