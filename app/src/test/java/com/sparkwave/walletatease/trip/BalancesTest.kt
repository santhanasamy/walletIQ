package com.sparkwave.walletatease.trip

import com.sparkwave.walletatease.core.model.Entry
import com.sparkwave.walletatease.core.model.trip.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive tests for Balances calculator.
 * Covers net balance calculation, settlement effects, and debt simplification.
 */
class BalancesTest {

    // ========== NET BALANCE CALCULATION ==========

    @Test
    fun `calculateNetBalances - single entry split equally`() {
        val memberIds = listOf("alice", "bob", "charlie")

        val entry = Entry(
            id = "e1",
            cents = 300,
            category = "Food",
            note = "Dinner",
            date = "2026-01-01",
            income = false
        )

        val entryData = EntryWithSplits(
            entryId = "e1",
            paidByMemberId = "alice",
            splitMode = SplitMode.EQUAL,
            splits = listOf(
                Split("alice", 100),
                Split("bob", 100),
                Split("charlie", 100)
            )
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            emptyList()
        )

        // alice paid 300, owes 100 → net +200
        // bob paid 0, owes 100 → net -100
        // charlie paid 0, owes 100 → net -100
        assertEquals(200L, balances["alice"])
        assertEquals(-100L, balances["bob"])
        assertEquals(-100L, balances["charlie"])

        // Sum must be zero
        assertEquals(0L, balances.values.sum())
    }

    @Test
    fun `calculateNetBalances - multiple entries`() {
        val memberIds = listOf("alice", "bob")

        val entry1 = Entry("e1", 100, "Food", "", "2026-01-01", false)
        val entry2 = Entry("e2", 50, "Transport", "", "2026-01-02", false)

        val entryData1 = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(Split("alice", 50), Split("bob", 50))
        )

        val entryData2 = EntryWithSplits(
            "e2",
            "bob",
            SplitMode.EQUAL,
            listOf(Split("alice", 25), Split("bob", 25))
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry1 to entryData1, entry2 to entryData2),
            emptyList()
        )

        // alice: paid 100, owes (50 + 25) = 75 → net +25
        // bob: paid 50, owes (50 + 25) = 75 → net -25
        assertEquals(25L, balances["alice"])
        assertEquals(-25L, balances["bob"])
        assertEquals(0L, balances.values.sum())
    }

    @Test
    fun `calculateNetBalances - unequal split`() {
        val memberIds = listOf("alice", "bob", "charlie")

        val entry = Entry("e1", 500, "Hotel", "", "2026-01-01", false)

        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EXACT,
            listOf(
                Split("alice", 200),
                Split("bob", 150),
                Split("charlie", 150)
            )
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            emptyList()
        )

        // alice paid 500, owes 200 → net +300
        // bob paid 0, owes 150 → net -150
        // charlie paid 0, owes 150 → net -150
        assertEquals(300L, balances["alice"])
        assertEquals(-150L, balances["bob"])
        assertEquals(-150L, balances["charlie"])
        assertEquals(0L, balances.values.sum())
    }

    @Test
    fun `calculateNetBalances - with settlement`() {
        val memberIds = listOf("alice", "bob")

        val entry = Entry("e1", 100, "Food", "", "2026-01-01", false)

        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(Split("alice", 50), Split("bob", 50))
        )

        val settlement = Settlement(
            id = "s1",
            fromMemberId = "bob",
            toMemberId = "alice",
            cents = 50,
            date = "2026-01-02",
            note = "Paid back"
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            listOf(settlement)
        )

        // Before settlement: alice +50, bob -50
        // After bob pays alice 50: bob's balance increases by 50, alice's decreases by 50
        // alice: 50 - 50 = 0
        // bob: -50 + 50 = 0
        assertEquals(0L, balances["alice"])
        assertEquals(0L, balances["bob"])
    }

    @Test
    fun `calculateNetBalances - multiple settlements`() {
        val memberIds = listOf("alice", "bob", "charlie")

        val entry = Entry("e1", 300, "Food", "", "2026-01-01", false)

        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(
                Split("alice", 100),
                Split("bob", 100),
                Split("charlie", 100)
            )
        )

        val settlements = listOf(
            Settlement("s1", "bob", "alice", 100, "2026-01-02"),
            Settlement("s2", "charlie", "alice", 50, "2026-01-03")
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            settlements
        )

        // Before: alice +200, bob -100, charlie -100
        // bob pays alice 100: alice +200-100=+100, bob -100+100=0
        // charlie pays alice 50: alice +100-50=+50, charlie -100+50=-50
        assertEquals(50L, balances["alice"])
        assertEquals(0L, balances["bob"])
        assertEquals(-50L, balances["charlie"])
        assertEquals(0L, balances.values.sum())
    }

    @Test
    fun `calculateNetBalances - no entries returns zero balances`() {
        val memberIds = listOf("alice", "bob")

        val balances = Balances.calculateNetBalances(
            memberIds,
            emptyList(),
            emptyList()
        )

        assertEquals(0L, balances["alice"])
        assertEquals(0L, balances["bob"])
    }

    @Test
    fun `calculateNetBalances - entry with no payer is ignored`() {
        val memberIds = listOf("alice", "bob")

        val entry = Entry("e1", 100, "Food", "", "2026-01-01", false)
        val entryData = EntryWithSplits(
            "e1",
            paidByMemberId = null,
            SplitMode.EQUAL,
            listOf(Split("alice", 50), Split("bob", 50))
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            emptyList()
        )

        // No one paid, but splits are recorded → both owe 50
        assertEquals(-50L, balances["alice"])
        assertEquals(-50L, balances["bob"])

        // This violates zero-sum, which is expected for invalid data
        assertEquals(-100L, balances.values.sum())
    }

    // ========== DEBT SIMPLIFICATION ==========

    @Test
    fun `simplifyDebts - two people simple case`() {
        val balances = mapOf(
            "alice" to 100L,
            "bob" to -100L
        )

        val transfers = Balances.simplifyDebts(balances)

        assertEquals(1, transfers.size)
        assertEquals("bob", transfers[0].fromMemberId)
        assertEquals("alice", transfers[0].toMemberId)
        assertEquals(100L, transfers[0].cents)
    }

    @Test
    fun `simplifyDebts - three people one creditor`() {
        val balances = mapOf(
            "alice" to 200L,
            "bob" to -100L,
            "charlie" to -100L
        )

        val transfers = Balances.simplifyDebts(balances)

        // Two transfers: bob→alice 100, charlie→alice 100
        assertEquals(2, transfers.size)
        assertTrue(transfers.any { it.fromMemberId == "bob" && it.toMemberId == "alice" && it.cents == 100L })
        assertTrue(transfers.any { it.fromMemberId == "charlie" && it.toMemberId == "alice" && it.cents == 100L })
    }

    @Test
    fun `simplifyDebts - three people chain`() {
        val balances = mapOf(
            "alice" to 150L,
            "bob" to -50L,
            "charlie" to -100L
        )

        val transfers = Balances.simplifyDebts(balances)

        // Optimal: charlie→alice 100, bob→alice 50
        // Or: charlie→alice 100, then remaining alice +50, bob -50 → bob→alice 50
        assertEquals(2, transfers.size)

        // Verify sum of transfers settles all debts
        val aliceReceived = transfers.filter { it.toMemberId == "alice" }.sumOf { it.cents }
        assertEquals(150L, aliceReceived)
    }

    @Test
    fun `simplifyDebts - complex case`() {
        val balances = mapOf(
            "alice" to 100L,
            "bob" to 50L,
            "charlie" to -60L,
            "dave" to -90L
        )

        val transfers = Balances.simplifyDebts(balances)

        // At most n-1 = 3 transfers
        assertTrue(transfers.size <= 3)

        // Verify all debts are settled
        val netAfterTransfers = balances.toMutableMap()
        transfers.forEach { transfer ->
            netAfterTransfers[transfer.fromMemberId] =
                netAfterTransfers.getValue(transfer.fromMemberId) + transfer.cents
            netAfterTransfers[transfer.toMemberId] =
                netAfterTransfers.getValue(transfer.toMemberId) - transfer.cents
        }

        // All balances should be zero (or very close due to rounding)
        netAfterTransfers.values.forEach { assertEquals(0L, it) }
    }

    @Test
    fun `simplifyDebts - all settled returns no transfers`() {
        val balances = mapOf(
            "alice" to 0L,
            "bob" to 0L,
            "charlie" to 0L
        )

        val transfers = Balances.simplifyDebts(balances)

        assertTrue(transfers.isEmpty())
    }

    @Test
    fun `simplifyDebts - single creditor single debtor`() {
        val balances = mapOf(
            "alice" to 500L,
            "bob" to -500L
        )

        val transfers = Balances.simplifyDebts(balances)

        assertEquals(1, transfers.size)
        assertEquals(500L, transfers[0].cents)
    }

    @Test
    fun `simplifyDebts - greedy algorithm picks largest amounts`() {
        val balances = mapOf(
            "alice" to 1000L,
            "bob" to -600L,
            "charlie" to -400L
        )

        val transfers = Balances.simplifyDebts(balances)

        // First transfer should be from largest debtor (bob) to largest creditor (alice)
        assertEquals("bob", transfers[0].fromMemberId)
        assertEquals("alice", transfers[0].toMemberId)
        assertEquals(600L, transfers[0].cents)

        // Second transfer: charlie to alice
        assertEquals("charlie", transfers[1].fromMemberId)
        assertEquals("alice", transfers[1].toMemberId)
        assertEquals(400L, transfers[1].cents)
    }

    @Test
    fun `simplifyDebts - maximum n-1 transfers property`() {
        val testCases = listOf(
            // 3 people
            mapOf("a" to 50L, "b" to 30L, "c" to -80L),
            // 4 people
            mapOf("a" to 100L, "b" to 50L, "c" to -60L, "d" to -90L),
            // 5 people
            mapOf("a" to 100L, "b" to 50L, "c" to 25L, "d" to -75L, "e" to -100L)
        )

        testCases.forEach { balances ->
            val transfers = Balances.simplifyDebts(balances)
            assertTrue(
                "Expected at most ${balances.size - 1} transfers, got ${transfers.size}",
                transfers.size <= balances.size - 1
            )
        }
    }

    // ========== INTEGRATION TESTS ==========

    @Test
    fun `calculate - full workflow with entries and settlements`() {
        val memberIds = listOf("alice", "bob", "charlie")

        val entry1 = Entry("e1", 300, "Food", "", "2026-01-01", false)
        val entryData1 = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(
                Split("alice", 100),
                Split("bob", 100),
                Split("charlie", 100)
            )
        )

        val (balances, transfers) = Balances.calculate(
            memberIds,
            listOf(entry1 to entryData1),
            emptyList()
        )

        assertEquals(200L, balances["alice"])
        assertEquals(-100L, balances["bob"])
        assertEquals(-100L, balances["charlie"])

        // Two transfers needed
        assertEquals(2, transfers.size)
    }

    @Test
    fun `calculate - settled up returns no transfers`() {
        val memberIds = listOf("alice", "bob")

        val entry = Entry("e1", 100, "Food", "", "2026-01-01", false)
        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(Split("alice", 50), Split("bob", 50))
        )

        val settlement = Settlement("s1", "bob", "alice", 50, "2026-01-02")

        val (balances, transfers) = Balances.calculate(
            memberIds,
            listOf(entry to entryData),
            listOf(settlement)
        )

        assertEquals(0L, balances["alice"])
        assertEquals(0L, balances["bob"])
        assertTrue(transfers.isEmpty())
    }

    @Test
    fun `calculate - balances always sum to zero property test`() {
        val testScenarios = listOf(
            Triple(
                listOf("alice", "bob", "charlie"),
                listOf(
                    Entry("e1", 300, "Food", "", "2026-01-01", false) to
                    EntryWithSplits("e1", "alice", SplitMode.EQUAL,
                        listOf(Split("alice", 100), Split("bob", 100), Split("charlie", 100)))
                ),
                emptyList<Settlement>()
            ),
            Triple(
                listOf("alice", "bob"),
                listOf(
                    Entry("e1", 100, "Food", "", "2026-01-01", false) to
                    EntryWithSplits("e1", "alice", SplitMode.EQUAL,
                        listOf(Split("alice", 50), Split("bob", 50))),
                    Entry("e2", 150, "Transport", "", "2026-01-02", false) to
                    EntryWithSplits("e2", "bob", SplitMode.EQUAL,
                        listOf(Split("alice", 75), Split("bob", 75)))
                ),
                listOf(Settlement("s1", "bob", "alice", 25, "2026-01-03"))
            )
        )

        testScenarios.forEach { (memberIds, entries, settlements) ->
            val (balances, _) = Balances.calculate(memberIds, entries, settlements)
            assertEquals("Balances must sum to zero", 0L, balances.values.sum())
        }
    }

    @Test
    fun `edge case - 1 cent split across 3 people`() {
        val memberIds = listOf("alice", "bob", "charlie")

        val entry = Entry("e1", 1, "Food", "", "2026-01-01", false)
        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(
                Split("alice", 1),  // First in sort order gets remainder
                Split("bob", 0),
                Split("charlie", 0)
            )
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            emptyList()
        )

        // alice paid 1, owes 1 → net 0
        // bob paid 0, owes 0 → net 0
        // charlie paid 0, owes 0 → net 0
        assertEquals(0L, balances["alice"])
        assertEquals(0L, balances["bob"])
        assertEquals(0L, balances["charlie"])
    }

    @Test
    fun `edge case - member with LEFT status still in history`() {
        // This tests that removed members (LEFT) can still appear in entries
        val memberIds = listOf("alice", "bob", "charlie-left")

        val entry = Entry("e1", 300, "Food", "", "2026-01-01", false)
        val entryData = EntryWithSplits(
            "e1",
            "alice",
            SplitMode.EQUAL,
            listOf(
                Split("alice", 100),
                Split("bob", 100),
                Split("charlie-left", 100)
            )
        )

        val balances = Balances.calculateNetBalances(
            memberIds,
            listOf(entry to entryData),
            emptyList()
        )

        assertEquals(200L, balances["alice"])
        assertEquals(-100L, balances["bob"])
        assertEquals(-100L, balances["charlie-left"])
    }
}
