package com.sparkwave.walletatease.trip

import com.sparkwave.walletatease.core.model.trip.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive tests for SplitRules.
 * Covers all split modes, edge cases, rounding, and validation.
 */
class SplitRulesTest {

    // ========== EQUAL SPLIT ==========

    @Test
    fun `splitEqually - basic case`() {
        val result = SplitRules.splitEqually(300, listOf("alice", "bob", "charlie"))

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        assertEquals(3, splits.size)
        assertEquals(300L, splits.sumOf { it.shareCents })
        assertEquals(100L, splits[0].shareCents)
        assertEquals(100L, splits[1].shareCents)
        assertEquals(100L, splits[2].shareCents)
    }

    @Test
    fun `splitEqually - remainder distribution (1 cent across 3 people)`() {
        val result = SplitRules.splitEqually(100, listOf("charlie", "alice", "bob"))

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // Sorted order: alice, bob, charlie
        // 100 / 3 = 33 base, 1 remainder
        // alice gets 34 (first after sort)
        assertEquals(34L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(100L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitEqually - remainder distribution (2 cents across 3 people)`() {
        val result = SplitRules.splitEqually(101, listOf("charlie", "alice", "bob"))

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // 101 / 3 = 33 base, 2 remainder
        // alice and bob get 34 each (first two after sort)
        assertEquals(34L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(34L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(101L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitEqually - single person`() {
        val result = SplitRules.splitEqually(500, listOf("alice"))

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        assertEquals(1, splits.size)
        assertEquals(500L, splits[0].shareCents)
    }

    @Test
    fun `splitEqually - two people`() {
        val result = SplitRules.splitEqually(1001, listOf("bob", "alice"))

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // 1001 / 2 = 500 base, 1 remainder
        // alice gets 501 (first after sort)
        assertEquals(501L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(500L, splits.find { it.memberId == "bob" }?.shareCents)
    }

    @Test
    fun `splitEqually - empty participants returns error`() {
        val result = SplitRules.splitEqually(100, emptyList())

        assertTrue(result is SplitResult.ValidationError.EmptyParticipants)
    }

    @Test
    fun `splitEqually - zero amount returns error`() {
        val result = SplitRules.splitEqually(0, listOf("alice", "bob"))

        assertTrue(result is SplitResult.ValidationError.ZeroAmount)
    }

    @Test
    fun `splitEqually - negative amount returns error`() {
        val result = SplitRules.splitEqually(-100, listOf("alice", "bob"))

        assertTrue(result is SplitResult.ValidationError.ZeroAmount)
    }

    // ========== EXACT SPLIT ==========

    @Test
    fun `splitExact - valid exact amounts`() {
        val specs = listOf(
            SplitSpec("alice", 150),
            SplitSpec("bob", 100),
            SplitSpec("charlie", 50)
        )

        val result = SplitRules.splitExact(300, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        assertEquals(3, splits.size)
        assertEquals(150L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(100L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(50L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(300L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitExact - sum exceeds total returns error`() {
        val specs = listOf(
            SplitSpec("alice", 200),
            SplitSpec("bob", 150)
        )

        val result = SplitRules.splitExact(300, specs)

        assertTrue(result is SplitResult.ValidationError.ExactSumMismatch)
        val error = result as SplitResult.ValidationError.ExactSumMismatch
        assertEquals(300, error.expected)
        assertEquals(350, error.actual)
    }

    @Test
    fun `splitExact - sum less than total returns error`() {
        val specs = listOf(
            SplitSpec("alice", 100),
            SplitSpec("bob", 50)
        )

        val result = SplitRules.splitExact(300, specs)

        assertTrue(result is SplitResult.ValidationError.ExactSumMismatch)
        val error = result as SplitResult.ValidationError.ExactSumMismatch
        assertEquals(300, error.expected)
        assertEquals(150, error.actual)
    }

    @Test
    fun `splitExact - single person exact amount`() {
        val specs = listOf(SplitSpec("alice", 500))

        val result = SplitRules.splitExact(500, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits
        assertEquals(1, splits.size)
        assertEquals(500L, splits[0].shareCents)
    }

    // ========== PERCENT SPLIT ==========

    @Test
    fun `splitByPercent - valid percentages`() {
        val specs = listOf(
            SplitSpec("alice", 50),
            SplitSpec("bob", 30),
            SplitSpec("charlie", 20)
        )

        val result = SplitRules.splitByPercent(1000, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        assertEquals(500L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(300L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(200L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(1000L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitByPercent - rounding with remainder`() {
        val specs = listOf(
            SplitSpec("alice", 33),
            SplitSpec("bob", 33),
            SplitSpec("charlie", 34)
        )

        val result = SplitRules.splitByPercent(100, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // 100 * 33 / 100 = 33 for alice
        // 100 * 33 / 100 = 33 for bob
        // 100 * 34 / 100 = 34 for charlie
        // Sum = 100, no remainder in this case
        assertEquals(33L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(34L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(100L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitByPercent - rounding with 1 cent remainder`() {
        val specs = listOf(
            SplitSpec("charlie", 33),
            SplitSpec("alice", 33),
            SplitSpec("bob", 34)
        )

        val result = SplitRules.splitByPercent(101, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // 101 * 33 / 100 = 33 for each
        // 101 * 34 / 100 = 34
        // Base sum = 33 + 33 + 34 = 100, 1 cent remainder
        // Remainder goes to alice (first in sort order)
        val aliceShare = splits.find { it.memberId == "alice" }?.shareCents
        val bobShare = splits.find { it.memberId == "bob" }?.shareCents
        val charlieShare = splits.find { it.memberId == "charlie" }?.shareCents

        assertEquals(101, aliceShare!! + bobShare!! + charlieShare!!)
        assertTrue(aliceShare >= 33) // alice gets at least base + possibly remainder
    }

    @Test
    fun `splitByPercent - percentages not 100 returns error`() {
        val specs = listOf(
            SplitSpec("alice", 50),
            SplitSpec("bob", 30)
        )

        val result = SplitRules.splitByPercent(100, specs)

        assertTrue(result is SplitResult.ValidationError.PercentSumInvalid)
        val error = result as SplitResult.ValidationError.PercentSumInvalid
        assertEquals(80, error.sum)
    }

    @Test
    fun `splitByPercent - percentages exceed 100 returns error`() {
        val specs = listOf(
            SplitSpec("alice", 60),
            SplitSpec("bob", 50)
        )

        val result = SplitRules.splitByPercent(100, specs)

        assertTrue(result is SplitResult.ValidationError.PercentSumInvalid)
        val error = result as SplitResult.ValidationError.PercentSumInvalid
        assertEquals(110, error.sum)
    }

    @Test
    fun `splitByPercent - 100 percent to single person`() {
        val specs = listOf(SplitSpec("alice", 100))

        val result = SplitRules.splitByPercent(500, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits
        assertEquals(500L, splits[0].shareCents)
    }

    // ========== SHARES SPLIT ==========

    @Test
    fun `splitByShares - equal weights 1-1-1`() {
        val specs = listOf(
            SplitSpec("alice", 1),
            SplitSpec("bob", 1),
            SplitSpec("charlie", 1)
        )

        val result = SplitRules.splitByShares(300, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        assertEquals(100L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(100L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(100L, splits.find { it.memberId == "charlie" }?.shareCents)
    }

    @Test
    fun `splitByShares - weighted 2-1-1`() {
        val specs = listOf(
            SplitSpec("alice", 2),
            SplitSpec("bob", 1),
            SplitSpec("charlie", 1)
        )

        val result = SplitRules.splitByShares(400, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // Total weight = 4
        // alice: 400 * 2 / 4 = 200
        // bob: 400 * 1 / 4 = 100
        // charlie: 400 * 1 / 4 = 100
        assertEquals(200L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(100L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(100L, splits.find { it.memberId == "charlie" }?.shareCents)
    }

    @Test
    fun `splitByShares - weighted with remainder`() {
        val specs = listOf(
            SplitSpec("charlie", 1),
            SplitSpec("alice", 1),
            SplitSpec("bob", 1)
        )

        val result = SplitRules.splitByShares(100, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // 100 / 3 = 33 base, 1 remainder
        // alice gets 34 (first in sort order)
        assertEquals(34L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(33L, splits.find { it.memberId == "charlie" }?.shareCents)
        assertEquals(100L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `splitByShares - large weights`() {
        val specs = listOf(
            SplitSpec("alice", 50),
            SplitSpec("bob", 30),
            SplitSpec("charlie", 20)
        )

        val result = SplitRules.splitByShares(1000, specs)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits

        // Total weight = 100
        assertEquals(500L, splits.find { it.memberId == "alice" }?.shareCents)
        assertEquals(300L, splits.find { it.memberId == "bob" }?.shareCents)
        assertEquals(200L, splits.find { it.memberId == "charlie" }?.shareCents)
    }

    @Test
    fun `splitByShares - zero weight returns error`() {
        val specs = listOf(
            SplitSpec("alice", 1),
            SplitSpec("bob", 0)
        )

        val result = SplitRules.splitByShares(100, specs)

        assertTrue(result is SplitResult.ValidationError.InvalidWeight)
        val error = result as SplitResult.ValidationError.InvalidWeight
        assertEquals("bob", error.memberId)
        assertEquals(0, error.weight)
    }

    @Test
    fun `splitByShares - negative weight returns error`() {
        val specs = listOf(
            SplitSpec("alice", 1),
            SplitSpec("bob", -1)
        )

        val result = SplitRules.splitByShares(100, specs)

        assertTrue(result is SplitResult.ValidationError.InvalidWeight)
    }

    // ========== INTEGRATION & EDGE CASES ==========

    @Test
    fun `calculateSplits - NONE mode returns empty splits`() {
        val result = SplitRules.calculateSplits(SplitMode.NONE, 100)

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits
        assertTrue(splits.isEmpty())
    }

    @Test
    fun `calculateSplits - EQUAL mode`() {
        val result = SplitRules.calculateSplits(
            SplitMode.EQUAL,
            300,
            memberIds = listOf("alice", "bob", "charlie")
        )

        assertTrue(result is SplitResult.Success)
        val splits = (result as SplitResult.Success).splits
        assertEquals(3, splits.size)
        assertEquals(300L, splits.sumOf { it.shareCents })
    }

    @Test
    fun `calculateSplits - EXACT mode`() {
        val result = SplitRules.calculateSplits(
            SplitMode.EXACT,
            300,
            specs = listOf(
                SplitSpec("alice", 200),
                SplitSpec("bob", 100)
            )
        )

        assertTrue(result is SplitResult.Success)
    }

    @Test
    fun `all split modes preserve sum exactly`() {
        val amounts = listOf(1L, 10L, 100L, 999L, 1000L, 10001L)
        val memberIds = listOf("alice", "bob", "charlie")

        amounts.forEach { amount ->
            // EQUAL
            val equalResult = SplitRules.splitEqually(amount, memberIds)
            assertTrue(equalResult is SplitResult.Success)
            assertEquals(amount, (equalResult as SplitResult.Success).splits.sumOf { it.shareCents })

            // PERCENT
            val percentSpecs = listOf(
                SplitSpec("alice", 50),
                SplitSpec("bob", 30),
                SplitSpec("charlie", 20)
            )
            val percentResult = SplitRules.splitByPercent(amount, percentSpecs)
            assertTrue(percentResult is SplitResult.Success)
            assertEquals(amount, (percentResult as SplitResult.Success).splits.sumOf { it.shareCents })

            // SHARES
            val shareSpecs = listOf(
                SplitSpec("alice", 2),
                SplitSpec("bob", 1),
                SplitSpec("charlie", 1)
            )
            val sharesResult = SplitRules.splitByShares(amount, shareSpecs)
            assertTrue(sharesResult is SplitResult.Success)
            assertEquals(amount, (sharesResult as SplitResult.Success).splits.sumOf { it.shareCents })
        }
    }

    @Test
    fun `deterministic remainder distribution - same input produces same output`() {
        val memberIds = listOf("charlie", "alice", "bob")

        val result1 = SplitRules.splitEqually(100, memberIds)
        val result2 = SplitRules.splitEqually(100, memberIds)

        assertTrue(result1 is SplitResult.Success)
        assertTrue(result2 is SplitResult.Success)

        val splits1 = (result1 as SplitResult.Success).splits
        val splits2 = (result2 as SplitResult.Success).splits

        assertEquals(splits1, splits2)
    }
}
