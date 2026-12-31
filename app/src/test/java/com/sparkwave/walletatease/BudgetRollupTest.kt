package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.BudgetChild
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.core.model.budgetGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetRollupTest {
    @Test
    fun parentWithoutChildren_singleRow() {
        val budgets = mapOf("Housing" to 150000L)
        val spending = mapOf("Housing" to 120000L)
        val categories = listOf("Housing")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Housing", group.parent)
        assertEquals(150000L, group.limit)
        assertEquals(120000L, group.spent)
        assertEquals(0L, group.unbudgetedSpent)
        assertTrue(group.children.isEmpty())
        assertEquals(0, group.overCount)
        assertFalse(group.hasChildren)
    }

    @Test
    fun parentWithChildren_sumsChildBudgets() {
        val budgets = mapOf(
            "Groceries › Food" to 30000L,
            "Groceries › Drinks" to 10000L
        )
        val spending = mapOf(
            "Groceries › Food" to 25000L,
            "Groceries › Drinks" to 8000L
        )
        val categories = listOf("Groceries › Food", "Groceries › Drinks")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Groceries", group.parent)
        assertEquals(40000L, group.limit) // Implicit: sum of child budgets
        assertEquals(40000L, group.allocated)
        assertEquals(0L, group.unallocated)
        assertEquals(33000L, group.spent)
        assertEquals(0L, group.unbudgetedSpent)
        assertEquals(2, group.children.size)
        assertTrue(group.hasChildren)
        assertEquals("Food", group.children[0].name)
        assertEquals(30000L, group.children[0].limit)
        assertEquals(25000L, group.children[0].spent)
    }

    @Test
    fun partialChildBudgets_countsAllSpendingInParent() {
        val budgets = mapOf(
            "Groceries › Food" to 30000L
            // Drinks has no budget
        )
        val spending = mapOf(
            "Groceries › Food" to 25000L,
            "Groceries › Drinks" to 5000L
        )
        val categories = listOf("Groceries › Food", "Groceries › Drinks")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Groceries", group.parent)
        assertEquals(30000L, group.limit) // Implicit: sum of child budgets
        assertEquals(30000L, group.allocated) // Only Food has a budget
        assertEquals(0L, group.unallocated) // No over-allocation
        assertEquals(30000L, group.spent) // ALL spending (Food + Drinks)
        assertEquals(5000L, group.unbudgetedSpent) // Drinks spending
        assertEquals(2, group.children.size) // Includes all children (budgeted and unbudgeted)
        assertTrue(group.hasChildren)
        assertEquals("Food", group.children[0].name)
        assertEquals(30000L, group.children[0].limit)
        assertEquals("Drinks", group.children[1].name)
        assertEquals(0L, group.children[1].limit) // Drinks has no budget
    }

    @Test
    fun directParentSpendToOther() {
        // Spending recorded on parent should count under "Parent › Other" if Other has a budget
        val budgets = mapOf(
            "Groceries › Other" to 10000L,
            "Groceries › Food" to 30000L
        )
        val spending = mapOf(
            "Groceries" to 5000L, // Direct parent spend (budgetSpending moves to Other)
            "Groceries › Food" to 25000L
        )
        val categories = listOf("Groceries › Other", "Groceries › Food")

        // Note: budgetGroups expects spending already remapped via budgetSpending
        val remappedSpending = mapOf(
            "Groceries › Other" to 5000L, // Moved from parent
            "Groceries › Food" to 25000L
        )

        val groups = budgetGroups(budgets, remappedSpending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Groceries", group.parent)
        assertEquals(40000L, group.limit) // Implicit: sum of child budgets
        assertEquals(40000L, group.allocated) // Other + Food
        assertEquals(0L, group.unallocated) // No over-allocation
        assertEquals(30000L, group.spent) // Other 5k + Food 25k
        assertEquals(0L, group.unbudgetedSpent)
        assertEquals(2, group.children.size)
    }

    @Test
    fun monthsFactor_multipliesLimits() {
        val budgets = mapOf("Housing" to 150000L)
        val spending = mapOf("Housing" to 450000L)
        val categories = listOf("Housing")

        val groups = budgetGroups(budgets, spending, categories, months = 3)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(450000L, group.limit) // 150000 × 3
        assertEquals(450000L, group.spent)
    }

    @Test
    fun noChildBudgets_excludedFlagTrue() {
        val budgets = emptyMap<String, Long>()
        val spending = mapOf(
            "Groceries › Food" to 10000L,
            "Groceries › Drinks" to 5000L
        )
        val categories = listOf("Groceries › Food", "Groceries › Drinks")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        // Parent with children but no child budgets should be hidden from Home/Reports
        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Groceries", group.parent)
        assertEquals(0L, group.limit)
        assertEquals(2, group.children.size) // Now includes all children with limit 0
        assertTrue(group.hasChildren)
        assertEquals(15000L, group.unbudgetedSpent) // Food + Drinks
        // Check that this group should be excluded in UI
        assertTrue(group.limit == 0L && spending.any { it.key.startsWith("Groceries › ") })
    }

    @Test
    fun overChildCount_countsChildrenExceedingTheirBudget() {
        val budgets = mapOf(
            "Groceries › Food" to 30000L,
            "Groceries › Drinks" to 10000L,
            "Groceries › Snacks" to 5000L
        )
        val spending = mapOf(
            "Groceries › Food" to 35000L, // Over
            "Groceries › Drinks" to 15000L, // Over
            "Groceries › Snacks" to 3000L // Under
        )
        val categories = listOf("Groceries › Food", "Groceries › Drinks", "Groceries › Snacks")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Groceries", group.parent)
        assertEquals(45000L, group.limit)
        assertEquals(53000L, group.spent)
        assertEquals(2, group.overCount) // Food and Drinks
    }

    @Test
    fun limitsSum_equalsLeafSum() {
        val budgets = mapOf(
            "Housing" to 150000L,
            "Groceries › Food" to 30000L,
            "Groceries › Drinks" to 10000L,
            "Transport › Gas" to 20000L
        )
        val spending = emptyMap<String, Long>()
        val categories = listOf(
            "Housing",
            "Groceries › Food",
            "Groceries › Drinks",
            "Transport › Gas"
        )

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        val totalFromGroups = groups.sumOf { it.limit }
        val totalFromLeaves = budgets.values.sum()
        assertEquals(totalFromLeaves, totalFromGroups)
    }

    @Test
    fun ordering_followsOrderedCategories() {
        val budgets = mapOf(
            "Transport › Gas" to 20000L,
            "Housing" to 150000L,
            "Groceries › Food" to 30000L
        )
        val spending = emptyMap<String, Long>()
        // Ordered: Housing, Groceries, Transport
        val categories = listOf(
            "Housing",
            "Groceries › Food",
            "Groceries › Drinks",
            "Transport › Gas",
            "Transport › Public"
        )

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(3, groups.size)
        assertEquals("Housing", groups[0].parent)
        assertEquals("Groceries", groups[1].parent)
        assertEquals("Transport", groups[2].parent)
    }

    @Test
    fun explicitParentBudget_usedAsLimit() {
        // Parent has explicit budget, children have their own budgets
        val budgets = mapOf(
            "Eat Out" to 30000L, // Parent explicit budget
            "Eat Out › Lunch" to 20000L,
            "Eat Out › Dinner" to 15000L
        )
        val spending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L
        )
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Eat Out", group.parent)
        assertEquals(30000L, group.limit) // Explicit parent budget, not sum (35000L)
        assertEquals(35000L, group.allocated) // Sum of child budgets
        assertEquals(-5000L, group.unallocated) // Over-allocated by 5000
        assertEquals(30000L, group.spent) // All spending counts toward parent
        assertTrue(group.hasChildren)
    }

    @Test
    fun implicitParentBudget_sumOfChildren() {
        // Parent has no explicit budget, children do
        val budgets = mapOf(
            "Eat Out › Lunch" to 20000L,
            "Eat Out › Dinner" to 15000L
        )
        val spending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L
        )
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Eat Out", group.parent)
        assertEquals(35000L, group.limit) // Implicit = sum of children
        assertEquals(35000L, group.allocated)
        assertEquals(0L, group.unallocated) // No over-allocation
        assertEquals(30000L, group.spent)
    }

    @Test
    fun unallocated_positiveWhenChildrenUnderParentBudget() {
        val budgets = mapOf(
            "Eat Out" to 50000L,
            "Eat Out › Lunch" to 20000L,
            "Eat Out › Dinner" to 15000L
        )
        val spending = emptyMap<String, Long>()
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(50000L, group.limit)
        assertEquals(35000L, group.allocated)
        assertEquals(15000L, group.unallocated) // 50000 - 35000
    }

    @Test
    fun spentIncludesAllChildren_budgetedAndUnbudgeted() {
        // Spent for parent should include ALL child spending, not just budgeted
        val budgets = mapOf(
            "Eat Out" to 50000L,
            "Eat Out › Lunch" to 20000L
            // Dinner has no budget
        )
        val spending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L // Unbudgeted child
        )
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(50000L, group.limit)
        assertEquals(20000L, group.allocated)
        assertEquals(30000L, group.unallocated)
        assertEquals(30000L, group.spent) // All spending (Lunch + Dinner)
        assertEquals(12000L, group.unbudgetedSpent) // Dinner only
    }

    @Test
    fun spentIncludesDirectParentSpending() {
        // Direct parent spending should count after budgetSpending remap to Other
        val budgets = mapOf(
            "Eat Out" to 50000L,
            "Eat Out › Lunch" to 20000L
        )
        val rawSpending = mapOf(
            "Eat Out" to 5000L, // Direct parent spending
            "Eat Out › Lunch" to 18000L
        )
        val categories = listOf("Eat Out › Lunch", "Eat Out › Other")

        // budgetGroups expects spending already remapped via budgetSpending
        val remappedSpending = mapOf(
            "Eat Out › Other" to 5000L, // Moved from parent
            "Eat Out › Lunch" to 18000L
        )

        val groups = budgetGroups(budgets, remappedSpending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(50000L, group.limit) // Explicit parent budget
        assertEquals(20000L, group.allocated) // Only Lunch has a budget
        assertEquals(30000L, group.unallocated) // 50000 - 20000
        assertEquals(23000L, group.spent) // 18000 (Lunch) + 5000 (Other)
    }

    @Test
    fun monthsFactor_appliedToExplicitParentBudget() {
        val budgets = mapOf(
            "Eat Out" to 30000L,
            "Eat Out › Lunch" to 20000L
        )
        val spending = mapOf("Eat Out › Lunch" to 60000L)
        val categories = listOf("Eat Out › Lunch")

        val groups = budgetGroups(budgets, spending, categories, months = 3)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(90000L, group.limit) // 30000 × 3
        assertEquals(60000L, group.allocated) // 20000 × 3
        assertEquals(30000L, group.unallocated) // 90000 - 60000
    }

    @Test
    fun loweringChildBudget_doesNotChangeParentBudget() {
        // This is more of a repository test, but we ensure the data model supports it
        val budgets = mapOf(
            "Eat Out" to 50000L,
            "Eat Out › Lunch" to 15000L // Was 20000, now lowered
        )
        val spending = emptyMap<String, Long>()
        val categories = listOf("Eat Out › Lunch")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(50000L, group.limit) // Parent budget unchanged
        assertEquals(15000L, group.allocated)
        assertEquals(35000L, group.unallocated)
    }

    @Test
    fun parentBudgetOnly_noChildren() {
        // Parent has budget but no children have budgets
        val budgets = mapOf("Eat Out" to 30000L)
        val spending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L
        )
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")

        val groups = budgetGroups(budgets, spending, categories, months = 1)

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals(30000L, group.limit)
        assertEquals(0L, group.allocated) // No child budgets
        assertEquals(30000L, group.unallocated) // All unallocated
        assertEquals(30000L, group.spent)
        assertEquals(30000L, group.unbudgetedSpent) // All spending is unbudgeted
    }

    @Test
    fun directParentSpending_countsWhenNoOtherChild() {
        val groups = budgetGroups(
            budgets = mapOf("Eat Out" to 30000L, "Eat Out › Lunch" to 10000L),
            spending = mapOf("Eat Out" to 4000L, "Eat Out › Lunch" to 6000L),
            categories = listOf("Eat Out", "Eat Out › Lunch")
        )
        val eatOut = groups.single { it.parent == "Eat Out" }
        assertEquals(10000L, eatOut.spent)
        assertEquals(4000L, eatOut.unbudgetedSpent)
    }
}
