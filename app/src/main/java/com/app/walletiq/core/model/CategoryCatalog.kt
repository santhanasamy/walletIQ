package com.app.walletiq.core.model

import java.util.Locale

internal val defaultCategories = listOf("Groceries", "Housing", "Utilities", "Dining", "Transport", "Shopping", "Health", "Entertainment", "Other")
internal fun categoryKey(name: String) = name.lowercase(Locale.ROOT)
internal fun isCategoryNameValid(name: String) = name.isNotBlank() && name.none { it.isISOControl() || it == '\u2028' || it == '\u2029' }
internal val recurringIncomeFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Yearly")
internal val recurringExpenseFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Quarterly", "Yearly")

internal val financeIcons = listOf("Food", "Groceries", "Housing", "Mortgage", "Utilities", "Shopping",
    "Transportation", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Insurance", "Savings",
    "Gifts", "Pets", "Subscriptions")

internal val utilityCategories = listOf("Electric", "Gas", "Internet", "Mobile", "Water", "Trash").map { "Utilities › $it" }
private val builtInIcons = (listOf("Groceries", "Housing", "Utilities", "Dining", "Transport", "Shopping", "Health", "Entertainment", "Other") + utilityCategories)
    .zip(listOf("🛒", "🏠", "🔌", "🍽️", "🚗", "🛍️", "💊", "🎬", "🏷️", "⚡", "🔥", "🌐", "📱", "💧", "🗑️")).toMap()
internal fun defaultCategoryIcon(category: String): String = builtInIcons[category] ?: "🏷️"

internal val categoryGlyphs = (builtInIcons.values + listOf("⛽", "☕", "🎁", "🐾", "✈️", "📚", "💳") + financeIcons).distinct()
