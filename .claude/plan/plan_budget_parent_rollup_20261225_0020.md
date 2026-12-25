# Plan: Parent-level budget roll-up everywhere

The user approved this approach on 2026-12-25 by choosing "go with your recommendations".

## Rule
- **Storage stays leaf-only.** Budgets are stored on sub-categories, or on parents that have no children. This is unchanged in `BudgetRules`, the repository, `PlanDialog` and the DB.
- **Every display and calculation works on the parent.** A parent's limit is the sum of the budgets set on its children, and its spent amount is the spending of those budgeted children only.
- **Unbudgeted spending is shown separately.** Spending in children with no budget appears in the expanded view as "Not budgeted: $X". It is excluded from the parent's progress bar.
- **Spending recorded directly on a parent** is still counted under "Parent › Other", as `budgetSpending` does today.

## Approaches considered
1. **Shared roll-up model and shared expandable UI (chosen).** One pure helper builds the parent groups, and one composable displays them; Home, Reports and the Budget tab all use both. This gives a single source of truth.
2. **Compute per screen.** Quicker to write, but the numbers can drift between screens. Rejected.
3. **Let parents store their own budget.** This brings back double counting and conflicts with `isBudgetable` and the move-to-Other logic. Rejected.

## Decisions (recommended, approved)
1. **What a parent's progress counts:** only children that have a budget. Unbudgeted spending is listed separately in the expanded view.
2. **Alerts:**
   - Alerts fire at the parent level, based on the threshold of the parent aggregate.
   - A collapsed parent row shows a red "n over" badge when any child is over its own budget.
   - An over-budget child is shown in red when the row is expanded.
   - Child-level alerts never duplicate parent alerts.
3. **Parents with children but no child budgets** are hidden from Home → Budget progress and from Reports → Budget versus actual. The Budget tab still shows them as "Not set".

## Tasks
1. **Model:** add `core/model/BudgetRollup.kt`.
   - `BudgetGroup(parent, limit, spent, unbudgetedSpent, children: List<BudgetChild>, overChildren)`
   - `budgetGroups(budgets, spending, categories, months = 1)`
   - Write JVM tests first, covering: parents without children, partial budgets, direct-parent spending, the months factor, and the no-child-budget case.
2. **ViewModel:** in `LedgerViewModel`, derive `warnings`, `report()` comparisons and Home data from `budgetGroups`. `limits` must stay equal to the sum of leaf budgets. Update `ViewModelRegressionTest`.
3. **Shared UI:** move the expandable parent row out of `feature/budget/components/BudgetCategoryList.kt` into `core/ui/components/BudgetGroupRow.kt`. It contains:
   - a header with the parent icon, name, progress and the "n over" badge
   - expandable child rows with short names
   - the "Not budgeted" line
   Then:
   - The Budget tab reuses it, keeping its pills.
   - Home → Budget progress is grouped, with one bar per parent and children shown on expand.
   - Reports → Budget versus actual is grouped, uses the months factor, and keeps the new clean bar style.
4. **Charts:** the Home and Reports spending donuts aggregate by parent.
5. **Alerts:** the alert dialog and badge count use parent-level warnings.
6. **Docs and tests:**
   - Update `.claude/skills/walletiq-budget-logic/SKILL.md` so the planned change is marked as implemented.
   - Add UI tests for expand and collapse on Home and Reports, and for the over badge.
   - Run the full unit and instrumented suites on the emulator only (never the physical phone).
