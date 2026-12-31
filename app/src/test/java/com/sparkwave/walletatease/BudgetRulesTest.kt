package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.*
import org.junit.Assert.*
import org.junit.Test

class BudgetRulesTest {
    private val cats = listOf("Groceries", "Utilities", "Utilities › Electric", "Utilities › Other")

    @Test fun parentsWithChildrenFindsUtilitiesOnly() {
        assertEquals(setOf("Utilities"), parentsWithChildren(cats))
    }

    @Test fun effectiveBudgetsDropsParentWithChildren() {
        val budgets = mapOf("Utilities" to 100L, "Groceries" to 50L, "Utilities › Electric" to 20L)
        val effective = effectiveBudgets(budgets, cats)
        assertEquals(mapOf("Groceries" to 50L, "Utilities › Electric" to 20L), effective)
    }

    @Test fun directParentSpendCountsAsOther() {
        val spending = mapOf("Utilities" to 30L, "Utilities › Other" to 5L, "Groceries" to 7L)
        val remapped = budgetSpending(spending, cats)
        assertEquals(mapOf("Utilities › Other" to 35L, "Groceries" to 7L), remapped)
    }

    @Test fun directParentSpendStaysOnParentWhenOtherMissing() {
        val catsWithoutOther = listOf("Groceries", "Utilities", "Utilities › Electric")
        val spending = mapOf("Utilities" to 30L, "Utilities › Other" to 5L, "Groceries" to 7L)
        val remapped = budgetSpending(spending, catsWithoutOther)
        assertEquals(spending, remapped)
    }

    @Test fun pickableExcludesParentsWithChildren() {
        assertEquals(listOf("Groceries", "Utilities › Electric", "Utilities › Other"), pickableCategories(cats))
    }

    @Test fun leafParentIsBudgetableAgainWhenChildrenGone() {
        assertTrue(isBudgetable("Utilities", listOf("Utilities")))
    }

    @Test fun parentWithChildrenIsNotBudgetable() {
        assertFalse(isBudgetable("Utilities", cats))
    }

    @Test fun childIsBudgetable() {
        assertTrue(isBudgetable("Utilities › Electric", cats))
    }

    @Test fun otherChildOfUtilities() {
        assertEquals("Utilities › Other", otherChildOf("Utilities"))
    }

    @Test fun selectorParentsIncludeParentsOnlyReachableThroughChildren() {
        assertEquals(listOf("Groceries", "Utilities"), selectorParents(pickableCategories(cats)))
    }

    @Test fun choosingParentWithChildrenPicksItsOtherChild() {
        assertEquals("Utilities › Other", selectionForParent("Utilities", pickableCategories(cats)))
    }

    @Test fun choosingParentWithoutOtherPicksFirstChild() {
        val picks = listOf("Groceries", "Pets › Dog", "Pets › Cat")
        assertEquals("Pets › Dog", selectionForParent("Pets", picks))
    }

    @Test fun choosingLeafParentPicksItself() {
        assertEquals("Groceries", selectionForParent("Groceries", pickableCategories(cats)))
    }
}
