package com.app.walletiq

import java.util.Locale

internal val defaultCategories = listOf("Groceries", "Housing", "Utilities", "Dining", "Transport", "Shopping", "Health", "Entertainment", "Other")
internal fun categoryKey(name: String) = name.lowercase(Locale.ROOT)
internal fun isCategoryNameValid(name: String) = name.isNotBlank() && name.none { it.isISOControl() || it == '\u2028' || it == '\u2029' }
internal val recurringIncomeFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Yearly")
internal val recurringExpenseFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Quarterly", "Yearly")

internal val financeIcons = listOf("Food", "Groceries", "Housing", "Mortgage", "Utilities", "Shopping",
    "Transportation", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Insurance", "Savings",
    "Gifts", "Pets", "Subscriptions")

internal val utilityCategories = listOf("Electric", "Gas", "Internet", "Mobile", "Water", "Trash").map { "Utilities â€º $it" }
private val builtInIcons = (listOf("Groceries", "Housing", "Utilities", "Dining", "Transport", "Shopping", "Health", "Entertainment", "Other") + utilityCategories)
    .zip(listOf("ðŸ›’", "ðŸ ", "ðŸ”Œ", "ðŸ½ï¸", "ðŸš—", "ðŸ›ï¸", "ðŸ’Š", "ðŸŽ¬", "ðŸ·ï¸", "âš¡", "ðŸ”¥", "ðŸŒ", "ðŸ“±", "ðŸ’§", "ðŸ—‘ï¸")).toMap()
internal fun defaultCategoryIcon(category: String): String = builtInIcons[category] ?: "ðŸ·ï¸"

internal val categoryGlyphs = (builtInIcons.values + listOf("â›½", "â˜•", "ðŸŽ", "ðŸ¾", "âœˆï¸", "ðŸ“š", "ðŸ’³") + financeIcons).distinct()
