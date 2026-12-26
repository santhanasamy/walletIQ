---
name: walletiq-budget-logic
description: WalletIQ budget rules and where they surface. Use before any change that touches budgets, budget progress, the Budget tab, Home budget progress, the Home monthly balance "remaining", Reports budget versus actual, budget alerts or the alert threshold, the Set budget dialog (PlanDialog / PlanViewModel), category parent/sub-category rules, over-allocation warnings, or the "Parent › Other" spending behavior.
---

# WalletIQ budget logic

Monthly budgets on any category (parent, child or both), rolled up per parent and shown on the Budget tab, Home, Reports and alerts.

**Read first:** `docs/design/budgets_categories.md` (data model, B/A/U terms, `BudgetRules` helpers, repository enforcement, `budgetGroups` roll-up, derived values, surfaces table, money format, test list). Related: `docs/design/database.md` (`budgets`, `categories`), `docs/design/trips.md` (`trip:total`).

## Hard rules

- [ ] Budgets are keyed by (`ledger_id`, `category_id`); the domain works with `"Parent › Child"` names and `LedgerStore` maps names to ids. `trip:total` is a trip's overall limit, not a category.
- [ ] Any category can have a budget (parent, child or both). Derive aggregates in `budgetGroups`; never auto-change or move a budget.
- [ ] Limit = explicit parent budget, else the sum of child budgets (implicit). Spent counts **all** children plus direct parent spend; unbudgeted children go to `unbudgetedSpent`.
- [ ] `budgetSpending` moves direct parent spend to `Parent › Other` only when that child exists; otherwise it stays on the parent.
- [ ] A parent's first non-`Other` child creates `Parent › Other`; the parent budget stays on the parent.
- [ ] `deleteCategory` with a replacement re-points entries and rules and sums budgets into the replacement (`Math.addExact`); without one it fails while anything is in use.
- [ ] `removeBudget` soft-deletes (`deleted = 1`, `dirty = 1`) so the removal syncs. Budgets need `cents >= 0` in the repository; the UI rejects 0.
- [ ] Over-allocation (A > B) is a planning warning in `PlanViewModel` ("Save anyway" / "Cancel"), never an alert or badge.
- [ ] Alerts and the badge are parent-level from `budgetGroups` at `spent / limit >= threshold / 100`. `limits` sums all budgets; `total` is all expenses. `report()` always ends at the current month.
- [ ] Parents with no budgets are hidden on Home and Reports and shown as "Not set" on the Budget tab.
- [ ] Update **every** surface together (Budget tab, Home progress, `MonthlyBalance`, Reports, alerts, Set budget dialog).
- [ ] Money is integer cents, formatted only through `core/ui/Money.kt` (`$ 450.00`, `-$ 5.00`, `+$ 12.00` / `−$ 12.00`, short `$ 1.2k`, amount prefix once typed).
- [ ] Built-in category names and stored frequency values are persisted keys; renames go through `core/model/CategoryRenames.kt` plus a Room version bump. A schema change needs a migration.
- [ ] User-visible text goes in `strings.xml` with `<plurals>` for counts.

## Tests that encode the rules

- Unit: `BudgetRulesTest`, `BudgetRollupTest` (change these first: make them fail, then pass), `ViewModelRegressionTest`, `ForecastRegressionTest`, `MoneyFormatTest`, `CategoryRenameMapTest`.
- Instrumented: `LedgerDatabaseTest`, `BudgetCategoryListTest`, `BudgetGroupRowTest`.
- Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`, then the budget instrumented tests (they wipe the dev app's data on the device); read the XML results.

## Keep the doc current

Update `docs/design/budgets_categories.md` (rules, surfaces table, tests) in the same change whenever budget or category behaviour changes.
