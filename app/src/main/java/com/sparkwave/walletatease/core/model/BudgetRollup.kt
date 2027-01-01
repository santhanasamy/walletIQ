package com.sparkwave.walletatease.core.model

/**
 * A child category within a parent budget group.
 *
 * @param name The short child name (without "Parent › " prefix), e.g. "Food" for "Groceries › Food"
 * @param limit The budget set for this child in cents
 * @param spent Amount spent in this child category in cents
 */
data class BudgetChild(
    val name: String,
    val limit: Long,
    val spent: Long
)

/**
 * A parent-level budget group that aggregates child budgets and spending.
 *
 * @param parent The parent category name, e.g. "Groceries" or "Housing"
 * @param limit The category budget (B): explicit parent budget if set, else sum of child budgets (A). Multiplied by months.
 * @param allocated The sum of all child budgets (A), multiplied by months
 * @param unallocated B - A: positive when under-allocated, negative when over-allocated
 * @param spent Sum of ALL spending in this category (all children + direct parent spending)
 * @param unbudgetedSpent Sum of spending in children that have no budget set
 * @param children List of ALL children with their budgets and spending (including unbudgeted children with limit 0), in order
 * @param overCount Number of children that have exceeded their individual budget
 * @param hasChildren True if this parent has sub-categories, false if it's a leaf parent
 */
data class BudgetGroup(
    val parent: String,
    val limit: Long,
    val allocated: Long,
    val unallocated: Long,
    val spent: Long,
    val unbudgetedSpent: Long,
    val children: List<BudgetChild>,
    val overCount: Int,
    val hasChildren: Boolean
)

/**
 * Builds parent-level budget groups from budgets and spending.
 *
 * Rules:
 * - A category budget (B) can be set on a parent, a sub-category, or both
 * - A parent's limit is its explicit budget if set, else the sum of child budgets (A)
 * - Allocated (A) is the sum of child budgets that are set
 * - Unallocated (U) is B - A: positive when under-allocated, negative when over-allocated
 * - A parent's spent is ALL spending in the category (all children + direct parent spending)
 * - Spending in unbudgeted children is tracked separately as unbudgetedSpent
 * - Parents without children appear as single-row groups with no children list
 * - Groups are ordered by the order of parents in the categories list
 *
 * @param budgets Map of category name to monthly budget in cents (can include parents and children)
 * @param spending Map of category name to spent amount in cents (should be remapped via budgetSpending)
 * @param categories List of all category names (should be pre-ordered if specific order is needed)
 * @param months Number of months to multiply limits by (for Reports range calculations)
 * @return List of BudgetGroup, one per parent, in category order
 */
fun budgetGroups(
    budgets: Map<String, Long>,
    spending: Map<String, Long>,
    categories: List<String>,
    months: Int = 1
): List<BudgetGroup> {
    // Group categories by parent
    val parentMap = mutableMapOf<String, MutableList<String>>()
    val leafParents = mutableSetOf<String>()

    for (category in categories) {
        if (" › " in category) {
            val parent = category.substringBefore(" › ")
            parentMap.getOrPut(parent) { mutableListOf() }.add(category)
        } else {
            // This is a potential leaf parent (might have children or might not)
            if (category !in parentMap) {
                leafParents.add(category)
            }
        }
    }

    // Build groups in order of first appearance in categories list
    val seen = mutableSetOf<String>()
    val groups = mutableListOf<BudgetGroup>()

    for (category in categories) {
        val parent = if (" › " in category) category.substringBefore(" › ") else category

        if (parent in seen) continue
        seen.add(parent)

        val children = parentMap[parent]

        if (children == null || children.isEmpty()) {
            // Leaf parent (no children)
            val limit = (budgets[parent] ?: 0L) * months
            val spent = spending[parent] ?: 0L
            groups.add(
                BudgetGroup(
                    parent = parent,
                    limit = limit,
                    allocated = 0L,
                    unallocated = limit,
                    spent = spent,
                    unbudgetedSpent = 0L,
                    children = emptyList(),
                    overCount = if (limit > 0 && spent > limit) 1 else 0,
                    hasChildren = false
                )
            )
        } else {
            // Parent with children: include ALL children (budgeted and unbudgeted)
            var allocated = 0L // Sum of child budgets (A)
            var totalSpent = 0L // ALL spending (budgeted + unbudgeted children)
            var unbudgetedSpent = 0L
            var overCount = 0
            val childList = mutableListOf<BudgetChild>()

            for (childCategory in children) {
                val childBudget = budgets[childCategory]
                val childSpent = spending[childCategory] ?: 0L
                val shortName = childCategory.substringAfter(" › ")

                // ALL spending counts toward parent spent
                totalSpent += childSpent

                if (childBudget != null && childBudget > 0) {
                    // This child has a budget
                    allocated += childBudget * months

                    childList.add(
                        BudgetChild(
                            name = shortName,
                            limit = childBudget * months,
                            spent = childSpent
                        )
                    )

                    if (childSpent > childBudget * months) {
                        overCount++
                    }
                } else {
                    // This child has no budget: add it with limit 0
                    childList.add(
                        BudgetChild(
                            name = shortName,
                            limit = 0L,
                            spent = childSpent
                        )
                    )
                    unbudgetedSpent += childSpent
                }
            }

            // Spending booked on the parent itself (left there when it has no "Other" child) also counts.
            val directSpent = spending[parent] ?: 0L
            totalSpent += directSpent
            unbudgetedSpent += directSpent

            // Check for explicit parent budget
            val explicitParentBudget = budgets[parent]
            val limit = if (explicitParentBudget != null && explicitParentBudget > 0) {
                explicitParentBudget * months // Use explicit parent budget (B)
            } else {
                allocated // Implicit: B = A (sum of children)
            }
            val unallocated = limit - allocated

            groups.add(
                BudgetGroup(
                    parent = parent,
                    limit = limit,
                    allocated = allocated,
                    unallocated = unallocated,
                    spent = totalSpent,
                    unbudgetedSpent = unbudgetedSpent,
                    children = childList,
                    overCount = overCount,
                    hasChildren = true
                )
            )
        }
    }

    return groups
}
