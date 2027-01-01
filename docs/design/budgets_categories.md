# Budgets, categories, recurring, reminders and money

Part of the [Wallet@Ease design](README.md). Related: [database.md](database.md) (`budgets` and `categories` tables), [trips.md](trips.md) (trip budget). The skill `.claude/skills/walletiq-budget-logic/SKILL.md` holds the hard rules checklist and points here.

## HLD

### Purpose

Monthly budgets per category (parent, child or both), the category tree they hang on, recurring rules that post entries, place reminders, and the single money format used everywhere.

| Area | v12 behaviour |
|---|---|
| **Budgets** | Keyed by (`ledger_id`, `category_id`). The domain still uses `"Parent › Child"` names; `LedgerStore` maps names to ids on write and ids to names on read, so `BudgetRules` and `BudgetRollup` are unchanged. `trip:total` is the trip's overall limit. |
| **Categories** | One table per ledger. Hidden is `hidden = 1`, deleted is a tombstone, icons are in `icon`, built-ins keep `b:<key>`. A rename is a single-row update. Every ledger is seeded with the full catalog on first use. Colour and order are still in `finance_preferences` (global, not synced). |
| **Default category** | `ledgers.default_category_id` exists and syncs, but the app still reads `default_category` from `finance_preferences`. |
| **Recurring posting** | `generateDue(today)` (on resume and after restore) posts due occurrences with id `uuidv5(rule.id, date)`. A live or tombstoned id is skipped (a tombstone is revived only on restore). Every device posts the same ids, and the partial unique index prevents duplicates. Recurring is available in shared and trip ledgers. |
| **Place reminders** | `feature/reminders/PlaceReminders.kt`, `expense_places` SharedPreferences, geofences. Device-local, not synced, included in backups from format 10. |
| **Built-in catalog** | `app/src/main/assets/catelog_categories_default.json`, plus `icon_packs.json`. Installed in `WalletAtEaseApplication.onCreate` (and by `WalletAtEaseTheme` in Compose Preview). |
| **Money** | Integer cents everywhere; `expenseMoney` formats `"<symbol> <amount>"`. |

### Flow: spending attribution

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
        B1 ~~~ B2
    end
    subgraph S3["PARENT GROUPS : budgetGroups"]
        direction TB
        C1["`**Aggregate by parent**
        sum child budgets and spending`"]
        C2["`**Explicit parent budget**
        or implicit sum of children`"]
        C1 ~~~ C2
    end
    subgraph S4["CONSUMERS"]
        direction TB
        D1["`**All surfaces**
        Budget tab, Home, Reports, alerts`"]
        D2["`**Donuts**
        aggregate spending by parent`"]
        D1 ~~~ D2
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

### Screens

- **Budget tab**, **Home** budget progress and monthly balance, **Reports** budget versus actual, **Alerts**, **Set budget** dialog, Settings categories and recurring pages.

<img src="../images/add_transaction.png" alt="Add transaction" width="30%">

*New transaction editor with category picker*

<img src="../images/budget.png" alt="Budget" width="30%">

*Budget tab with expandable parent categories and progress bars*

<img src="../images/budget_set.png" alt="Set budget" width="30%">

*Set budget dialog for a category*

<img src="../images/reports.png" alt="Reports" width="30%">

*Reports with the period chips and the Category Spending donut and list*

<img src="../images/recurring.png" alt="Recurring" width="30%">

*Recurring payments list in Settings*

## LLD

### Data model and rules

- **Storage:** the `budgets` table (`BudgetRow` in `core/data/database/V12Entities.kt`) holds one row per ledger and category: primary key (`ledger_id`, `category_id`), `cents INTEGER`, plus the sync columns. It is a monthly limit in integer cents. `trip:total` (`TRIP_TOTAL_BUDGET_ID`) is a trip's overall limit.
- **Naming:** a sub-category is stored as `"Parent › Child"` (separator ` › `). Built-in names come from `assets/catelog_categories_default.json` and are persisted keys. Never rename or localize them.
- **Any category can have a budget.** A budget can be set on a parent, a child, or both. There is no "leaf-only" restriction.

**Budget terms**

- **B** (category budget): the explicit budget set on a parent category, if any.
- **A** (allocated): the sum of all sub-category budgets that are set.
- **U** (unallocated): B − A. Positive when under-allocated, negative when over-allocated.
- **Implicit parent budget:** when B is not set explicitly but sub-categories have budgets, B = A (implicit).
- **Over-allocation:** when A > B (U < 0).

**Core helpers (`core/model/BudgetRules.kt`)**

| Helper | What it does |
|---|---|
| `parentsWithChildren(categories)` | The set of `substringBefore(" › ")` for every name that contains ` › `. |
| `budgetSpending(spending, categories)` | Moves spending recorded directly on a parent to `"Parent › Other"`, but only if that child exists. Otherwise it stays on the parent. |
| `pickableCategories(categories)` | Categories minus parents with children. Used by the entry picker, the default category, and delete replacement candidates. |
| `otherChildOf(parent)` | Returns `"$parent › Other"`. |
| `selectionForParent` | Picking a parent with children selects its `Other` child, or else its first child. |

Removed helpers: `isBudgetable` (no longer restricts budgets) and `effectiveBudgets` (no longer filters parent budgets).

**Repository enforcement (`core/data/repository/RoomLedgerRepository.kt`)**

- `ledger`: budgets are **not** filtered. Parent budgets are allowed and flow through unchanged.
- `budget(category, cents)`: requires a non-blank category, `cents >= 0`, and that the category exists. The UI also rejects 0: `parseCents` needs a value above 0. (The old skill cited a test `zeroBudgetIsInvalidAndRemoveIsSeparate`; no test of that name exists at commit `c22dc36`.)
- `removeBudget(category)` soft-deletes the row (`LedgerStore.removeBudget` → `softDeleteBudget`: `deleted = 1`, `dirty = 1`), so the removal syncs.
- `saveCategory`: when a parent gets its **first** child that is not `Other`, `LedgerStore.ensureOtherChild(parent)` creates `Parent › Other` (icon 🏷️). Parent budgets **stay on the parent**.
- `deleteCategory(name, replacement)`: the replacement must be pickable. `LedgerStore.deleteCategory` deletes the category and all of its `name › *` children. With a replacement it re-points expense entries and recurring rules, and **sums** the deleted budgets into the replacement's existing budget (`Math.addExact`). Without a replacement it fails if anything is in use (entries, rules or budgets).
- Restore: format 11 budgets reference category ids directly; legacy formats (1–10) map budget keys through `mapCategory` (`migratedCategoryName`). The v10→v11 migration (`ExpenseDatabase.kt`) keeps the target's budget when both the old and the new name have one.

**Over-allocation check (`feature/transactioneditor/PlanViewModel.kt`)**

Before saving a budget, `checkOverAllocation()` computes new B and A and returns a warning when the change creates or increases over-allocation (new U < old U and new U < 0). The warning shows the parent name, over-by amount, allocated total and parent budget. The user can "Save anyway" (`confirmSave()`) or "Cancel" (`cancelOverAllocation()`, back to the Set budget dialog with the amount kept). Changes that reduce or eliminate over-allocation save without warning.

### Roll-up (`core/model/BudgetRollup.kt`)

`budgetGroups(budgets, spending, categories, months)` aggregates by parent:

- **limit**: explicit parent budget (B) if set, else sum of child budgets (A). Multiplied by months.
- **allocated**: sum of child budgets (A). Multiplied by months.
- **unallocated**: limit − allocated (U). Can be negative (over-allocated).
- **spent**: ALL spending in the category (all children, budgeted or not, plus direct parent spending).
- **unbudgetedSpent**: spending in children that have no budget.

`categoryBudgetSpending(category, spending)` (`feature/categories/CategoryFormatting.kt`) sums every key equal to `category` or starting with `"$category › "`. For a parent, this means **all** spending on its children. Still used for the Budget tab's old `used` map. Donuts (`feature/home/components/SpendingDonut.kt`, the Reports category donut) aggregate spending by parent before display.

### Derived values (`feature/main/LedgerViewModel.kt`)

`ScreenData`, for the selected `month`:

- `spending`: the month's expense cents by raw category.
- `used`: for each `ledger.categories + ledger.budgets.keys`, `categoryBudgetSpending(it, budgetSpending(spending, categories))`. Kept for backward compatibility.
- `warnings`: **parent-level** map from `budgetGroups`, filtering groups where `spent / limit >= threshold / 100`. `threshold` is a `MutableStateFlow(80)`, set from `prefs.threshold` in `MainRoute` (`LaunchedEffect`).
- `limits`: `ledger.budgets.values.sum()`. This sums ALL budgets (parents and children).
- `total`: `spending.values.sum()`, which is **all** expenses, budgeted or not.

`report(ledger, current, months)` covers the **current** month and the months before it in the Reports range (1/3/6/12). It does not use the selected month. `comparisons` are **parent-level** from `budgetGroups`, `BudgetComparison(parent, spent, limit)` with limit already multiplied by months; `limit` is a `BigDecimal`.

### Where budgets surface

| Surface | File | Data | Notes |
|---|---|---|---|
| Budget tab | `feature/budget/BudgetScreen.kt`, `components/BudgetCategoryList.kt` | `budgetGroups(budgets, spending, categories, 1)` | **Every category row has its own Set/Edit pill, including parents with children.** Expandable parent headers show "n over" badge and progress. Child rows show individual progress and pills. Expanded view shows "Unallocated: $ X" or "Over-allocated by $ X" (red). "Not budgeted" line when `unbudgetedSpent > 0`. |
| Home budget progress | `feature/home/HomeScreen.kt` | `budgetGroups(...)` filtered to `limit > 0` | Parent-level grouped display using `BudgetGroupRow`. Parents with no child budgets are hidden. Expandable to show child progress and unallocated/over-allocated line. |
| Home monthly balance | `feature/home/components/MonthlyBalance.kt` | `limits`, `total` | "Remaining" = `limits - total`. Spending in unbudgeted categories also lowers it. Hidden when `limits == 0`. |
| Reports budget vs actual | `feature/reports/components/SpendingReport.kt` | `report.comparisons` (already parent-level) | Parent-level rows using `BudgetGroupRow`. Single thin divider between rows. Parents with no budgets are hidden. |
| Donuts | `SpendingDonut.kt` | spending aggregated by parent | |
| Alerts | `feature/main/MainRoute.kt` (alerts dialog), `MainScaffold` badge | `warnings` (parent-level map) | Badge = `warnings.size`. Each row shows parent name, parent spent, parent limit. "n over" badge counts children over their own limit. Over-allocation does NOT trigger alerts. |
| Set budget dialog | `feature/transactioneditor/PlanDialog.kt`, `PlanViewModel.kt` | `openBudget(category, current)` | `income == null` means budget mode. `save()` checks over-allocation. The amount field shows the currency prefix once typed. |
| Over-allocation warning | `feature/transactioneditor/OverAllocationDialog.kt` | `OverAllocationWarning` | Parent, over-by amount, allocated, parent budget; "Save anyway" / "Cancel". |
| Shared row | `core/ui/components/BudgetGroupRow.kt` | `BudgetGroup` | Parent-level display with expandable children and the unallocated/over-allocated messages. |

### Money format

All money is integer cents (`Long`); only report limits become `BigDecimal`. `core/ui/Money.kt`:

| Function | Output | Used by |
|---|---|---|
| `expenseMoney(cents: BigDecimal)` | `"<symbol> <amount>"`: `$ 450.00`, `€ 12.00`; negative `-$ 5.00` (sign glued to the symbol). Implemented by setting the `DecimalFormat` positive and negative prefixes to `"<symbol> "` and `"-<symbol> "` (US locale grouping), not by string replace. | every displayed amount (about 65 call sites) |
| `signedMoney(cents, income)` | `+$ 12.00` / `−$ 12.00` (U+2212) | `TransactionRow`, `TransactionPreviewDialog` |
| `expenseMoneyShort(cents)` | `$ 45` below 1,000, else `$ 1.2k` (one decimal, `.0` dropped) | `CalendarMonth` day cells |
| `amountPrefix(value)` | `"<symbol> "` once the field is non-empty, else null | amount inputs (`FormInputs.AmountInput`, `EntryDialog`, `TripSplitSection`) as the `prefix`; the label stays "Amount (USD)" |
| `activeCurrency()` | `Currency` from `displaySettings.currency`, default USD | all of the above |

`currencyCodes` lists the supported currencies: USD, EUR, GBP, CAD, AUD, INR. `SettleUpDialog` seeds its input with a raw number, not a formatted amount.

### Invariants and pitfalls

- **Parent budgets are allowed.** Derive aggregate values in `budgetGroups`; never auto-change a budget.
- **Spent counts ALL children.** Unbudgeted children contribute to `unbudgetedSpent`, which is displayed separately.
- **Implicit parent budget.** When B is not set, `budgetGroups` uses A as the limit.
- **Direct parent spend without `Other`** stays on the parent key. The roll-up still counts it.
- **Money is integer cents** and is formatted only through `Money.kt`.
- **Built-in names are persisted keys.** The v11 renames live in `core/model/CategoryRenames.kt` (`migratedCategoryName`, `categoryRenamePairs`). Migration and restore both use them. Add to that file; never rename keys in place.
- `report()` always ends at the current month. Don't expect it to follow the Home or Budget month switcher.
- **Parents with no budgets are hidden from Home and Reports.** The Budget tab still shows them as "Not set".
- **Over-allocation is a planning state, not a spending alert.** It never triggers alerts or the top-bar badge.
- Stored frequency values ("Weekly", …) and the palette's enum `.name` are persisted keys too; map them to string resources only where displayed.

### Hard rules (how to change budget logic safely)

- Change `core/model/BudgetRules.kt` and its tests (`BudgetRulesTest`, `BudgetRollupTest`) first. Make them fail, then pass.
- If repository or `LedgerStore` behaviour changes, update `LedgerDatabaseTest`. A schema change needs a Room version bump and a migration.
- Update **every** surface in the table above, so the Budget tab, Home, Reports, alerts and `MonthlyBalance` stay consistent.
- Put user-visible text in `strings.xml` (with `<plurals>` for counts). Keep amounts in cents.

### Tests that encode the rules

- `BudgetRulesTest`: `budgetSpending`, `pickableCategories`, `selectionForParent`.
- `BudgetRollupTest`: `budgetGroups` grouping, explicit vs implicit parent budget, allocated, unallocated, over-allocation, spent including all children, unbudgeted spending, overCount, months factor.
- `ViewModelRegressionTest`: over-allocation warnings, `confirmSave`, `cancelOverAllocation`.
- `ForecastRegressionTest`: `parentBudgetIncludesChildrenOnlyOnce`.
- `MoneyFormatTest`: symbol spacing, negative and signed forms, short form, amount prefix.
- `LedgerDatabaseTest` (androidTest): parent budget allowed; first child creates `Other` but does not move the parent budget; second child, and a first child named `Other`; merging budgets on reassignment; v10→v11 migration.
- `BudgetCategoryListTest`, `BudgetGroupRowTest` (androidTest): parent pills, child pills, parent-level progress, "n over" badge, "Not budgeted" line, unallocated/over-allocated display, pill text with the spaced money format.
- Category catalog and renames: `CategoryCatalogTest`, `CategoryRenameMapTest`, `CategoryIdMappingTest`.

### Known limitations

- Category colour and order are global (`finance_preferences`), not per ledger and not synced.
- `ledgers.default_category_id` is not used yet.
- Recurring rules are not hidden in trip ledgers ([trips.md](trips.md)).
