---
name: walletiq-budget-logic
description: WalletIQ budget rules and where they surface. Use before any change that touches budgets, budget progress, the Budget tab, Home budget progress, the Home monthly balance "remaining", Reports budget versus actual, budget alerts or the alert threshold, the Set budget dialog (PlanDialog / PlanViewModel), category parent/sub-category rules, over-allocation warnings, or the "Parent › Other" spending behavior.
---

# WalletIQ budget logic

Describes the **current** behavior (updated 2026-12-25). Paths are relative to `app/src/main/java/com/app/walletiq/`.

## 1. Data model and rules

- **Storage:** the `budgets` table holds one row per category: `category TEXT PRIMARY KEY, cents INTEGER`. It is a monthly limit in integer cents.
- **Naming:** a sub-category is stored as `"Parent › Child"` (separator ` › `). Built-in names come from `assets/categories.json` and are persisted keys. Never rename or localize them.
- **Any category can have a budget.** A budget can be set on a parent, a child, or both. There is no longer a "leaf-only" restriction.

### Budget terms

- **B** (category budget): the explicit budget set on a parent category, if any.
- **A** (allocated): the sum of all sub-category budgets that are set.
- **U** (unallocated): B − A. Positive when under-allocated, negative when over-allocated.
- **Implicit parent budget:** when B is not set explicitly but sub-categories have budgets, B = A (implicit).
- **Over-allocation:** when A > B (U < 0).

### Core helpers (`core/model/BudgetRules.kt`)

| Helper | What it does |
|---|---|
| `parentsWithChildren(categories)` | The set of `substringBefore(" › ")` for every name that contains ` › `. |
| `budgetSpending(spending, categories)` | Moves spending recorded directly on a parent to `"Parent › Other"`, but only if that child exists. Otherwise it stays on the parent. |
| `pickableCategories(categories)` | Categories minus parents with children. Used by the entry picker, the default category, and delete replacement candidates. |
| `otherChildOf(parent)` | Returns `"$parent › Other"`. |
| `selectionForParent` | Picking a parent with children selects its `Other` child, or else its first child. |

**Removed helpers:**
- `isBudgetable` — no longer used to restrict budgets
- `effectiveBudgets` — no longer filters parent budgets

### Repository enforcement (`core/data/repository/RoomLedgerRepository.kt`)

- `ledger`: budgets are **not** filtered. Parent budgets are allowed and flow through unchanged.
- `budget(category, cents)`: requires a non-blank category, `cents >= 0`, and that the category exists. The UI also rejects 0: `parseCents` needs a value above 0 (test `zeroBudgetIsInvalidAndRemoveIsSeparate`).
- `removeBudget(category)` deletes the row (`LedgerStore.removeBudget`).
- `saveCategory`: when a parent gets its **first** child:
  - If the child is not `Other`: `LedgerStore.ensureOtherChild(parent)` creates `Parent › Other` (icon 🏷️).
  - Parent budgets **stay on the parent** (no longer moved to Other).
- `deleteCategory(name, replacement)`: the replacement must be pickable. `LedgerStore.deleteCategory` deletes the category and all of its `name › *` children. With a replacement it re-points expense entries and recurring rules, and **sums** the deleted budgets into the replacement's existing budget (`Math.addExact`). Without a replacement it fails if anything is in use (entries, rules or budgets).
- Restore (`LedgerStore` import) maps budget keys through `mapCategory`. The v10→v11 migration (`ExpenseDatabase.kt`) keeps the target's budget when both the old and the new name have one.

### Over-allocation check (`feature/transactioneditor/PlanViewModel.kt`)

Before saving a budget, `checkOverAllocation()` computes new B and A and returns a warning if:
1. The change creates or increases over-allocation (new U < old U and new U < 0).
2. The warning shows: parent name, over-by amount, allocated total, and parent budget.
3. User can "Save anyway" (persists) or "Cancel" (returns to Set budget dialog with amount kept).
4. Changes that reduce or eliminate over-allocation save without warning.

## 2. Spending attribution

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["RAW : per entry category"]
        direction TB
        A1["`**spending map**
        expense cents by category`"]
    end
    subgraph S2["REMAP : budgetSpending"]
        direction TB
        B1["`**Direct parent spend**
        moved to Parent › Other`"]
        B2["`**No Other child**
        stays on parent`"]
    end
    subgraph S3["PARENT GROUPS : budgetGroups"]
        direction TB
        C1["`**Aggregate by parent**
        sum child budgets and spending`"]
        C2["`**Explicit parent budget**
        or implicit sum of children`"]
    end
    subgraph S4["CONSUMERS"]
        direction TB
        D1["`**All surfaces**
        Budget tab, Home, Reports, alerts`"]
        D2["`**Donuts**
        aggregate spending by parent`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4
    classDef raw fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class A1 raw
    class B1,B2,C1,C2 calc
    class D1,D2 out
    style S1 stroke:#1565c0
    style S2 stroke:#616161
    style S3 stroke:#616161
    style S4 stroke:#e65100
```

- `budgetGroups(budgets, spending, categories, months)` (`core/model/BudgetRollup.kt`) aggregates by parent:
  - **limit**: explicit parent budget (B) if set, else sum of child budgets (A). Multiplied by months.
  - **allocated**: sum of child budgets (A). Multiplied by months.
  - **unallocated**: limit − allocated (U). Can be negative (over-allocated).
  - **spent**: ALL spending in the category (all children, budgeted or not, plus direct parent spending).
  - **unbudgetedSpent**: spending in children that have no budget.
- `categoryBudgetSpending(category, spending)` (`feature/categories/CategoryFormatting.kt`) sums every key equal to `category` or starting with `"$category › "`. For a parent, this means **all** spending on its children, budgeted or not. Still used for the Budget tab's old `used` map (backward compatibility).
- Donuts (`feature/home/components/SpendingDonut.kt`, the Reports category donut) aggregate spending by parent before display.

## 3. Derived values (`feature/main/LedgerViewModel.kt`)

`ScreenData`, for the selected `month`:
- `spending`: the month's expense cents by raw category.
- `used`: for each `ledger.categories + ledger.budgets.keys`, `categoryBudgetSpending(it, budgetSpending(spending, categories))`. Kept for backward compatibility.
- `warnings`: **parent-level** map from `budgetGroups`, filtering groups where `spent / limit >= threshold / 100`. `threshold` is a `MutableStateFlow(80)`, set from `prefs.threshold` in `MainRoute` (`LaunchedEffect`).
- `limits`: `ledger.budgets.values.sum()`. This sums ALL budgets (parents and children).
- `total`: `spending.values.sum()`, which is **all** expenses, budgeted or not.

`report(ledger, current, months)` covers the **current** month and the months before it in the Reports range (1/3/6/12). It does not use the selected month.
- `comparisons`: **parent-level** from `budgetGroups`, with `BudgetComparison(parent, spent, limit)` where limit is already multiplied by months.
- `limit` is a `BigDecimal`.

## 4. Where budgets surface

| Surface | File | Data | Notes |
|---|---|---|---|
| Budget tab | `feature/budget/BudgetScreen.kt`, `components/BudgetCategoryList.kt` | `budgetGroups(budgets, spending, categories, 1)` | **Every category row has its own Set/Edit pill, including parents with children.** Expandable parent headers show "n over" badge and progress. Child rows show individual progress and pills. Expanded view shows "Unallocated: $X" or "Over-allocated by $X" (red). "Not budgeted" line when `unbudgetedSpent > 0`. |
| Home budget progress | `feature/home/HomeScreen.kt` | `budgetGroups(...)` filtered to `limit > 0` | **Parent-level grouped display using BudgetGroupRow.** Parents with no child budgets are hidden. Expandable to show child progress and unallocated/over-allocated line. |
| Home monthly balance | `feature/home/components/MonthlyBalance.kt` | `limits`, `total` | "Remaining" = `limits - total`. Spending in unbudgeted categories also lowers it. Hidden when `limits == 0`. |
| Reports budget vs actual | `feature/reports/components/SpendingReport.kt` | `report.comparisons` (already parent-level) | **Parent-level rows using BudgetGroupRow.** Each comparison is rendered as a BudgetGroup. Single thin divider between rows. Parents with no budgets are hidden. |
| Donuts | `SpendingDonut.kt` | spending aggregated by parent | **Spending is aggregated by parent before display.** |
| Alerts | `feature/main/MainRoute.kt` (alerts dialog), `MainScaffold` badge | `warnings` (parent-level map) | **Parent-level alerts.** Badge = `warnings.size`. Each row shows parent name, parent spent, parent limit. "n over" badge counts children over their own limit. Over-allocation does NOT trigger alerts. |
| Set budget dialog | `feature/transactioneditor/PlanDialog.kt`, `PlanViewModel.kt` | `openBudget(category, current)` | `income == null` means budget mode. `save()` checks over-allocation. `confirmSave()` saves after warning. `cancelOverAllocation()` returns to dialog. |
| Over-allocation warning | `feature/transactioneditor/OverAllocationDialog.kt` | `OverAllocationWarning` | Shows parent, over-by amount, allocated, and parent budget. "Save anyway" / "Cancel" buttons. |
| Shared row | `core/ui/components/BudgetGroupRow.kt` | BudgetGroup | **Shared component for parent-level display with expandable children.** Shows unallocated/over-allocated messages in expanded view. |

## 5. Invariants and pitfalls

- **Parent budgets are allowed.** The old `isBudgetable` guard and `effectiveBudgets` filter are removed.
- **Spent counts ALL children.** `budgetGroups` sums spending in all children, budgeted or not. Unbudgeted children contribute to `unbudgetedSpent`, which is displayed separately.
- **Implicit parent budget.** When B is not set, `budgetGroups` uses A as the limit.
- **Direct parent spend without `Other`** stays on the parent key. The roll-up still counts it.
- **Money is integer cents** (`Long`). Only report limits become `BigDecimal`. Format with `dollars` / `expenseMoney`.
- **Built-in names are persisted keys.** The v11 renames (`Dining` → `Eat Out` with its children, `Utilities › Gas` → `Utilities › Home Gas`) live in `core/model/CategoryRenames.kt` (`migratedCategoryName`, `categoryRenamePairs`). Migration and restore both use them. Add to that file; never rename keys in place.
- `report()` always ends at the current month. Don't expect it to follow the Home or Budget month switcher.
- **Parents with no budgets are hidden from Home and Reports.** The Budget tab still shows them as "Not set".
- **Over-allocation is a planning state, not a spending alert.** It never triggers alerts or the top-bar badge.

## 6. Tests that encode the rules

- `app/src/test/.../BudgetRulesTest.kt`: `budgetSpending`, `pickableCategories`, `selectionForParent`.
- `app/src/test/.../BudgetRollupTest.kt`: `budgetGroups` grouping, explicit vs implicit parent budget, allocated, unallocated, over-allocation, spent including all children, unbudgeted spending, overCount, months factor.
- `app/src/test/.../ViewModelRegressionTest.kt`: over-allocation warnings, confirmSave, cancelOverAllocation.
- `app/src/test/.../ForecastRegressionTest.kt`: `parentBudgetIncludesChildrenOnlyOnce`.
- `app/src/androidTest/.../LedgerDatabaseTest.kt`:
  - parent budget allowed (new behavior)
  - first child creates `Other` but does not move parent budget (new behavior)
  - second child, and a first child named `Other`
  - merging budgets on reassignment
  - v10→v11 migration
- `app/src/androidTest/.../BudgetCategoryListTest.kt`: parent pills, child pills, parent-level progress, "n over" badge, "Not budgeted" line, unallocated/over-allocated display.

## 7. How to change budget logic safely

- [ ] Change `core/model/BudgetRules.kt` and its tests (`BudgetRulesTest`, `BudgetRollupTest`) first. Make them fail, then pass.
- [ ] Parent budgets are allowed in storage now. Derive aggregate values in `budgetGroups`; never auto-change a budget.
- [ ] If repository or `LedgerStore` behavior changes, update `LedgerDatabaseTest`. A schema change needs a Room version bump and a migration.
- [ ] Update **every** surface in the table in section 4, so the Budget tab, Home, Reports, alerts and `MonthlyBalance` stay consistent.
- [ ] Put user-visible text in `strings.xml` (with `<plurals>` for counts). Keep amounts in cents.
- [ ] Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`, then the budget instrumented tests. That task wipes the dev app's data on the device. Check the XML results.
- [ ] Update this skill when the behavior changes.
