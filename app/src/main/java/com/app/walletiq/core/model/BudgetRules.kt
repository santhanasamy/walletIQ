package com.app.walletiq.core.model

internal const val OTHER_CHILD = "Other"

internal fun otherChildOf(parent: String): String = "$parent › $OTHER_CHILD"

internal fun parentsWithChildren(categories: List<String>): Set<String> {
    val parents = mutableSetOf<String>()
    for (category in categories) {
        if (" › " in category) {
            val parent = category.substringBefore(" › ")
            parents.add(parent)
        }
    }
    return parents
}

internal fun isBudgetable(name: String, categories: List<String>): Boolean {
    return name !in parentsWithChildren(categories)
}

internal fun effectiveBudgets(budgets: Map<String, Long>, categories: List<String>): Map<String, Long> {
    val parents = parentsWithChildren(categories)
    return budgets.filterKeys { it !in parents }
}

internal fun budgetSpending(spending: Map<String, Long>, categories: List<String>): Map<String, Long> {
    val parents = parentsWithChildren(categories)
    val result = spending.toMutableMap()

    for ((name, cents) in spending) {
        if (name in parents) {
            val otherKey = otherChildOf(name)
            if (otherKey in categories) {
                result[otherKey] = result.getOrDefault(otherKey, 0L) + cents
                result.remove(name)
            }
        }
    }

    return result
}

internal fun pickableCategories(categories: List<String>): List<String> {
    val parents = parentsWithChildren(categories)
    return categories.filterNot { it in parents }
}

internal fun selectorParents(categories: List<String>): List<String> =
    categories.map { it.substringBefore(" › ") }.distinct()

internal fun selectionForParent(parent: String, categories: List<String>): String {
    if (parent in categories) return parent
    val children = categories.filter { it.startsWith("$parent › ") }
    return children.firstOrNull { it == otherChildOf(parent) } ?: children.firstOrNull() ?: parent
}
