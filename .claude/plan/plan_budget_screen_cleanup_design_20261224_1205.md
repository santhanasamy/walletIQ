# Design: Budget screen cleanup + JSON category catalog

Spec: `.claude/spec/spec_budget_screen_cleanup.md` (incl. "Answers" section).
Status: draft, awaiting user approval.

## Intent

Setting a budget today means pressing one "Set budget" button, then picking a category inside a dialog. It is indirect, and the
parent/sub-category relationship is unclear (both `Utilities` and `Utilities › Electric` can hold a budget, so the parent's
"used" double-counts and Home's total limits double-count). The user wants:

- budgets set by tapping the category they belong to;
- sub-categories collapsed by default;
- a clear rule: a category **with** sub-categories is never budgeted itself, only its sub-categories are;
- the built-in category tree (names, children, icons) defined in a static JSON file, not hardcoded in Kotlin, with an `Other` fallback.

## Goals

1. Budget tab: remove the "Set budget" button; each budgetable row has a tappable amount pill (✎ when set, "+ Set" when not).
2. Parents with children are expandable headers (collapsed by default) showing the roll-up of child budgets/spend; no pill.
3. Set-monthly-budget dialog: no category picker; shows the tapped category (icon + `Parent › Child` path); amount field;
   helper text "Applies to every month."; "Remove budget" when a budget already exists.
4. "Add category or subcategory" text button replaced everywhere it appears (`CategoryPicker`) by two full-width pill buttons
   "Add new Category" / "Add new Sub-Category", each with a leading icon. Same two pills at the bottom of the Budget tab.
5. `app/src/main/assets/categories.json` is the single source of truth for built-in categories, sub-categories and their icons.
6. README documents: budgets are monthly limits that repeat every month; set on a category, or on its individual sub-categories.

## Non-goals

- No data migration or cleanup of existing rows (app is in development).
- No per-month budgets (a budget is one amount per category that applies to every month; unchanged).
- No change to the Room schema version unless strictly required by "Remove budget" (it is not: a `DELETE` on the existing budgets table suffices).
- No localisation of category names (they are persisted keys).

## Anti-goals

- Renaming any built-in category key (`Groceries`, `Utilities › Electric`, …): would orphan stored data.
- A save that silently changes other rows.
- Two sources of truth for built-in categories (JSON + leftover Kotlin lists).

## Rules

- **Budgetable** = a category with no sub-categories (top-level leaf) or any sub-category. The UI offers no way to budget a
  parent that has sub-categories, and `LedgerRepository.budget(category, cents)` rejects it (`Result.failure`).
- **"Has sub-categories"** is judged on the visible category list (hidden/deleted removed), i.e. the list the Budget tab already receives.
- **`Parent › Other` sub-category (user decision, name "Other" = my call):** every parent with sub-categories has an `Other` child.
  - Built-in parents: the JSON lists `Other` as a child (e.g. `Utilities › Other`).
  - Custom parents: when a parent gets its **first** sub-category, `Parent › Other` is created in the same transaction
    (`LedgerStore` create-category path), and if the parent had a budget it is **moved** to `Parent › Other` (user decision).
  - Spending booked directly to a parent that has sub-categories counts as `Parent › Other` spending (display-time aggregation in
    `used`; no entry rewrite). Covers old data without a migration.
  - Pickers (`EntryDialog`, recurring `CategoryPicker`) stop offering parents that have sub-categories; they offer `Parent › Other` instead.
- Any other stored budget on a parent that has sub-categories (e.g. old dev data on `Utilities`) is **ignored**: not shown, not counted
  in Home totals, warnings, or Reports. No cleanup code.
- When a parent loses all sub-categories (deleted/hidden) it becomes budgetable again; no data movement.
- Parent header roll-up: limit = sum of child budgets that are set; used = `categoryBudgetSpending(parent, …)` (already includes
  children and direct parent spend). Header shows "N of M set". If no child has a budget, header shows "Not set" and no progress bar.
- **Fallback:** a stored category name that is neither in the JSON catalog nor a user custom category gets the `Other` icon
  (icon fallback only; its spending is not re-grouped). Unknown icon keys in the JSON fall back to the `Other` icon.

## Approaches considered (JSON catalog)

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | `assets/categories.json`, parsed at runtime with kotlinx-serialization into a `CategoryCatalog` (built as a process-wide holder, `CategoryCatalogSource`, rather than a Hilt singleton) used by data layer and UI; customs merged on top | Simplest; one source of truth; malformed JSON only caught at runtime (mitigated by a unit test that parses the real file) |
| B | Gradle task generates Kotlin from JSON at build time | Compile-time safety, but adds build machinery for ~15 entries |
| C | Only the Budget screen reads the JSON | Smallest, but leaves Kotlin lists as a second source of truth |

User picked **A**.

UI approach for sub-categories: compact rows with progress bar inside an expandable section (chosen) vs. chips/pills in a FlowRow
(rejected: no room for progress bars, which carry the screen's main information).

## JSON catalog (proposed shape)

```json
{
  "fallback": "Other",
  "categories": [
    { "name": "Groceries", "icon": "Groceries", "emoji": "🛒" },
    { "name": "Utilities", "icon": "Utilities", "emoji": "🔌",
      "children": [
        { "name": "Electric", "icon": "Electric", "emoji": "⚡" },
        { "name": "Gas", "icon": "Gas", "emoji": "🔥" },
        { "name": "Other", "icon": "Other", "emoji": "🏷️" }
      ] },
    { "name": "Other", "icon": "Other", "emoji": "🏷️" }
  ]
}
```

- Order in the file = default display order (today's `defaultCategories` order, then `utilityCategories`).
- Child keys are built as `"Parent › Child"` (real `›` U+203A); names must equal today's persisted keys exactly.
- `icon` resolves to a drawable icon: an `AppGlyph` name if one exists (Utilities, Electric, Gas, Internet, Mobile, Water, Trash),
  otherwise a `CategoryMark` icon key. `emoji` is the default icon value stored/edited for categories (today's `builtInIcons`).
- `CategoryCatalog` exposes: `builtInNames` (replaces `defaultCategories + utilityCategories`), `defaultIcon(name)`
  (replaces `defaultCategoryIcon`), `iconFor(name)` (replaces `utilityGlyph` + `CategoryMark` alias lookup for built-ins), `fallback`.
- Previews/tests get a catalog built from the same JSON: `WalletIQTheme` installs it from assets in Preview, and unit tests read `src/main/assets` as a test resource dir. No in-code sample.

## Dialog changes

- `PlanDialog` with `income == null` (budget mode): header row = category icon + `categoryTitle` path; `AmountInput`;
  helper "Applies to every month."; confirm Save; dismiss Cancel; extra "Remove budget" text button when the category already has a budget.
- Recurring-expense mode keeps `CategoryPicker`; its text button becomes the two pills.
- `PlanViewModel.open` for budgets no longer falls back to "first category"; Budget tab passes the tapped name.
- "Remove budget" → new `LedgerRepository.removeBudget(category)` (DELETE from budgets).

## Strings (new, `strings.xml`)

`budget_monthly_subtitle`, `budget_set_pill`, `budget_edit_desc` (content description), `budget_children_set` (plurals or `%1$d of %2$d set`),
`budget_expand_desc` / `budget_collapse_desc`, `plan_budget_applies_monthly`, `plan_remove_budget`, `editor_add_new_category`,
`editor_add_new_subcategory`. Remove `ledger_set_budget` and `editor_add_category_subcategory` if unused afterwards.

## Constraints

- Follow CLAUDE.md: UTF-8 BOM + CRLF kept per file; real `›`; strings in `strings.xml`; `UiText` in VMs; previews at bottom;
  no nested `ScreenContent`; JUnit assertions in instrumented tests.
- Built-in category names, frequency keys and palette names are persisted data keys.
- Do not touch `app/schemas/**`.

## Testing

- Unit: catalog parses the real `categories.json`; names equal the old hardcoded list plus `Utilities › Other`; unknown → `Other` icon;
  repository rejects parent-with-children budget; ignored parent budgets excluded from `ScreenData` totals/warnings; `removeBudget`;
  first sub-category on a budgeted custom parent creates `Parent › Other` and moves the budget; direct parent spend counted under `Parent › Other`;
  pickers exclude parents with sub-categories.
- UI (instrumented): pill opens dialog for that category with no picker; parent collapsed by default, expands on tap; Remove budget visible only when set;
  add-new pills present.

## Left to the builder

Exact visual sizing, animation of expand/collapse and test-tag naming.

Resolved: the catalog is loaded through `CategoryCatalogSource` (not a `DataModule` provider). `WalletIQApplication` installs it from assets at start, and `WalletIQTheme` installs it for Compose Preview. See "Location" in `plan_budget_screen_cleanup_20261224_1209.md`.
