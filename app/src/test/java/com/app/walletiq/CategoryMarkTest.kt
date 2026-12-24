package com.app.walletiq

import com.app.walletiq.feature.categories.components.markIconKey
import org.junit.Assert.*
import org.junit.Test

class CategoryMarkTest {

    @Test
    fun customCategoryWithCoffeeEmojiMapsToTravel() {
        // Custom "Travel" category with coffee emoji "☕" should resolve to "Travel" icon
        val result = markIconKey(assigned = "☕", override = null, category = "Travel")
        assertEquals("Travel", result)
    }

    @Test
    fun overrideOtherIsRespected() {
        // Explicit override "Other" should be used directly
        val result = markIconKey(assigned = null, override = "Other", category = "SomeCategory")
        assertEquals("Other", result)
    }

    @Test
    fun customCategoryWithOldDiningEmojiMapsToFood() {
        // Custom category with old emoji "🍽️" (index 0 in oldIcons) should map to "Food" (index 0 in financeIcons)
        val result = markIconKey(assigned = "🍽️", override = null, category = "CustomDining")
        assertEquals("Food", result)
    }

    @Test
    fun customCategoryWithGroceriesEmojiMapsToGroceries() {
        // Custom category with "🛒" (index 1 in oldIcons) should map to "Groceries" (index 1 in financeIcons)
        val result = markIconKey(assigned = "🛒", override = null, category = "CustomGrocery")
        assertEquals("Groceries", result)
    }

    @Test
    fun assignedInFinanceIconsIsUsedDirectly() {
        // If assigned is already in financeIcons, use it directly
        val result = markIconKey(assigned = "Food", override = null, category = "Dining")
        assertEquals("Food", result)
    }

    @Test
    fun leafNameUsedWhenNoAssignedOrOverride() {
        // When no assigned or override, use leaf name
        val result = markIconKey(assigned = null, override = null, category = "Parent › Child")
        assertEquals("Child", result)
    }

    @Test
    fun aliasedLeafNameIsRespected() {
        // "Dining" alias should map to "Food"
        val result = markIconKey(assigned = null, override = null, category = "Dining")
        assertEquals("Food", result)
    }

    @Test
    fun overrideTakesPrecedenceOverAlias() {
        // Override should be used even when leaf has an alias
        val result = markIconKey(assigned = null, override = "Utilities", category = "Dining")
        assertEquals("Utilities", result)
    }
}
