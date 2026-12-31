package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.migratedCategoryName
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryRenameMapTest {
    @Test
    fun diningIsMappedToEatOut() {
        assertEquals("Eat Out", migratedCategoryName("Dining"))
    }

    @Test
    fun diningBreakfastIsMappedToEatOutBreakfast() {
        assertEquals("Eat Out › Breakfast", migratedCategoryName("Dining › Breakfast"))
    }

    @Test
    fun utilitiesGasIsMappedToUtilitiesHomeGas() {
        assertEquals("Utilities › Home Gas", migratedCategoryName("Utilities › Gas"))
    }

    @Test
    fun unmappedCategoryStaysTheSame() {
        assertEquals("Groceries", migratedCategoryName("Groceries"))
        assertEquals("Housing", migratedCategoryName("Housing"))
        assertEquals("Other", migratedCategoryName("Other"))
    }

    @Test
    fun allDiningChildrenAreMapped() {
        val diningChildren = listOf(
            "Dining › Breakfast",
            "Dining › Lunch",
            "Dining › Dinner",
            "Dining › Snack",
            "Dining › Tea/Coffee",
            "Dining › Dessert",
            "Dining › Fast Food",
            "Dining › Takeout",
            "Dining › Other"
        )

        diningChildren.forEach { child ->
            val mapped = migratedCategoryName(child)
            assertEquals("Should start with 'Eat Out ›'", true, mapped.startsWith("Eat Out › "))
        }
    }

    @Test
    fun customDiningChildrenAreMapped() {
        // Test that any "Dining › X" child is mapped even if not in the predefined list
        assertEquals("Eat Out › Custom", migratedCategoryName("Dining › Custom"))
        assertEquals("Eat Out › Pizza", migratedCategoryName("Dining › Pizza"))
    }
}
