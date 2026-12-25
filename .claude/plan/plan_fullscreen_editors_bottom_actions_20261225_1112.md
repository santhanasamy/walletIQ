# Full-screen editors, bottom action bar, category pills, recurring logic

Quick-turnaround plan (user asked: implement first, then one review + test pass at the end).

## Shared
- `core/ui/components/BottomActionBar.kt` (`BottomActionBar` + `BottomAction`) (done): docked bottom action bar, same look as the category editor's bar (full-width surfaceContainer, 8dp shadow, Outlined Cancel + filled Save, above nav bar/IME). User clarified: "floating" means this bottom bar, not a floating pill. `primary` (filled), `secondary` (outlined), `cancel` (outlined).
- `CategoryActionChips` (new, `feature/categories/components/`): chip row at the TOP of a category list, same look as Manage Categories (FilterChip + 16dp AppIcon + label): `Reorder` (optional), `+ Category`, `+ Sub-category`, Search (icon chip that expands into a search field with close). Replaces `AddCategoryPills` at the bottom.
- Category editor screen bottom bar switches to `BottomActionBar`.

## Track A: Budget + New Transaction
- Budget: chips row at the top of the budget card (Reorder → `ReorderableCategoryList` with Done, Add, Add sub, Search filters the list). Remove the bottom pills card.
- New Transaction: full-screen Scaffold; TopAppBar with back arrow, title "New transaction" / "Edit transaction".
  - Expense | Income as full-width tabs (`PrimaryTabRow` / `TabRow`).
  - Category chips row above the category grid; search filters the grid.
  - BottomActionBar: Cancel, Add another (new only), Save.

## Track B: Recurring payments
- List page: tabs Recurring expenses | Recurring income; floating "Add recurring expense/income" at the bottom.
- Editor: full-screen page (back, title, BottomActionBar Cancel/Save) replacing the `PlanDialog` for recurring rules. Budget dialog stays a dialog.

### Recurring business logic: findings and fixes
| # | Today | Problem | Fix |
|---|---|---|---|
| 1 | Pause then resume: `generateDue` walks dates from `LocalDate.MIN` | Resuming backfills every payment missed while paused | On resume set `effective_on = today` |
| 2 | Edit amount/category/note: only future posts change | User is not told; posted ones keep old values silently | Editor shows "N payments already posted" and a switch "Also update the N posted transactions" (amount, category, note) |
| 3 | Edit start/frequency/end: `effective_on = today` | Not explained | Editor note: "Schedule changes apply from today; past payments are not re-created or removed" |
| 4 | Delete rule: entries kept, occurrence links kept | Dialog does not say what happens to posted transactions | Delete dialog: "N posted transactions stay in your history" with an option "Also delete the N posted transactions" |

Recommended model: a schedule edit is forward-only by default (history is a record of what happened); updating or deleting the posted transactions is an explicit opt-in that shows the count.

## Verification (single pass at the end)
- `./gradlew :app:assembleDebug :app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin`, then instrumented tests on a device if available.
- One code review over the whole diff.
