# Plan: Backlog quick wins (checked items in docs/backlogs.md)

- **Created:** 2026-12-25 23:20
- **Status:** Approved by user request ("plan and implement the straight forward backlog items checked")
- **Execution:** code first; one review + test pass at the end (user asked for quick turnaround).

## Items

### 1. Reports default range = "This month"
- **Today:** the Reports range chips (`SpendingReport`, `onRange(count)`) default to 3 months (see `ReportsScreen.kt`, `DataStoreChartPreferences`).
- **Change:** default to 1 month ("This month") when no preference is stored. A stored user choice still wins.
- **Approaches:** (a) change the default value in the preference store — chosen, one line, keeps persistence; (b) force reset on every open — rejected, loses the user's choice.

### 2. After creating an expense, go to Transactions
- **Change:** when a *new* entry (not an edit) saves successfully from the entry editor, call `navigate(1)` (Transactions tab). Edits keep the current screen. Duplicate-confirm save path behaves the same.
- **Approaches:** (a) navigate in `MainRoute` on save success callback — chosen; (b) a one-shot ViewModel event — heavier, not needed.

### 3. Tap a transaction → quick preview pop-up
- **Change:** `TransactionRow` gets an optional `onClick`. Tapping opens a `TransactionPreviewDialog` (new file in `feature/transactioneditor/`) showing category mark, amount, type, date, description, note, payment/recurring info if present, with **Edit**, **Delete** and **Close** actions (Edit/Delete only where the list already allows them).
- Wire it in Home, Transactions, Calendar lists and the calendar day dialog.
- Strings in `strings.xml` (`preview_*`).
- **Approaches:** (a) AlertDialog-based preview — chosen, matches app; (b) bottom sheet — nicer but new pattern.

## Tests
- Unit: preference default is 1 month.
- Compose UI test: tapping a row opens preview with amount + Edit.
- Run at the end with the rest of the work.
