# Plan: Category + sub-category budgets (over-allocation allowed)

Date: 2026-12-25. Status: awaiting final approval (rules round 3).
Supersedes the storage rule in `plan_budget_parent_rollup_20261225_0020.md`. The grouped, expandable UI from that plan stays.

## Why
The user can't budget "Eat Out" directly: the app only allows budgets on sub-categories. The user wants to set a budget on a category and, optionally, on its sub-categories.

## Terms
- **B**: category budget, the amount the user set on the category (e.g. Eat Out).
- **A**: allocated, the sum of the sub-category budgets that are set.
- **U**: unallocated, B − A. A negative U means **over-allocated**.

## Rules (agreed with the user in round 3)
1. A budget can be set on any category and on any sub-category. Both are optional.
2. Nothing is changed automatically: no auto-raise and no blocking.
3. A save that leaves A > B shows a warning dialog first. This covers a sub-category going up and a category going down.
   - Text: "Eat Out will be over-allocated by $200. Sub-categories total $500 and the Eat Out budget is $300. Save anyway?"
   - Buttons: **Save anyway** / **Cancel**. Cancel saves nothing.
   - Shown only when the save creates or increases over-allocation. Changes that reduce it, or keep A ≤ B, save silently.
4. An over-allocated category shows "Over-allocated by $X" in red (error colour) in its expanded view and on the Budget tab row. Otherwise it shows "Unallocated: $X" (neutral) when X > 0.
5. Spending:
   - Category progress = all spending in the category (every sub-category, budgeted or not, plus spending booked on the category itself) against B.
   - Each sub-category with a budget also shows its own progress against its own limit.
6. If B isn't set but some sub-categories are, then B = A (implicit), U = 0, and there's no warning.
7. Removing the category budget falls back to rule 6. Removing or lowering a sub-category budget never changes B.
8. Alerts fire on the category: spent against B, using the threshold setting. Sub-categories over their own limit add to the red "n over" badge. Over-allocation is a planning state, not a spending alert: it doesn't trigger alerts or the top-bar badge.
9. Reports: B, A and the child limits are multiplied by the number of months in the range.
10. Home and Reports hide categories with no budget at all (no B and no A).

## Approaches considered
1. **Store budgets on any category; the VM checks for over-allocation before saving (chosen).** The repository allows parents. PlanViewModel computes A and B after the change and asks for confirmation when needed. The data is stored exactly as the user typed it.
2. Auto-raise or block (rounds 1–2). Rejected by the user: they prefer to see the shortfall, not have it fixed or forbidden.
3. Category budget only. Rejected: it loses the per-sub-category limits.

## Flow: saving a budget
1. The user taps a pill (category or sub-category) on the Budget tab, and the Set budget dialog opens.
2. The user enters an amount and taps Save.
3. The VM computes new A and B for that category.
4. If new A ≤ B, or the over-allocation didn't grow, save and close.
5. Otherwise, show the over-allocation warning dialog:
   - Save anyway: save, close, and the row shows "Over-allocated by $X" in red.
   - Cancel: go back to the Set budget dialog with the amount kept.

## Code changes
- `RoomLedgerRepository.budget()`: drop the leaf-only `isBudgetable` guard for budgets. Keep validation that the category exists and the amount is ≥ 0.
- Remove `moveParentBudgetToOther` on first-child creation, since a parent budget is now valid. This also fixes the known bug where the parent budget was lost.
- `budgetGroups()`:
  - explicit B, else A
  - A
  - U
  - spent (all category spending)
  - children (every sub-category with limit and spent)
  - overCount
  - `hasChildren`
- PlanViewModel: an over-allocation check returns a confirmation state with UiText. Save anyway → persist.
- Over-allocation warning: a new AlertDialog in `feature/transactioneditor/` (one file per dialog), with strings in strings.xml.
- Budget tab: a category pill plus sub-category pills when expanded, and the Unallocated or red Over-allocated line.
- Home and Reports: same groups, with the red over-allocated line in the expanded view.
- Skill `walletiq-budget-logic`: rewrite the rules to match.

## Tests
- Unit tests:
  - B explicit vs implicit
  - spent includes unbudgeted children and direct spending
  - U positive, zero and negative
  - months factor
  - lowering a child keeps B
- PlanViewModel tests:
  - a child raise past B returns a confirmation
  - lowering B below A returns a confirmation
  - a change that reduces over-allocation saves directly
  - Save anyway persists
  - Cancel doesn't
- UI tests:
  - the Eat Out category pill saves
  - the warning dialog appears and both buttons work
  - the red over-allocated line shows
- Update the 11 failing instrumented tests (BudgetCategoryListTest, ReorderableCategoryListTest, ManageCategoriesScreenTest), and replace the flaky drag tests with the reorder accessibility actions plus one real-gesture test.
- Screenshots of the Budget tab, Home and Reports, light and dark, including the over-allocated state.
