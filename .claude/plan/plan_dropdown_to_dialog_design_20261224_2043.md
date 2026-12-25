# Design: in-field dropdowns → pop-up picker dialogs

**Date:** 2026-12-24 · **Size:** small change · **Status:** awaiting approval

## Intent
Picking a value from a dropdown that opens inside a form looks odd. Every field-style picker should open a pop-up dialog instead, and every picker trigger should look the same.

## Goals
- Swap the in-field `DropdownMenu` pickers for one shared picker dialog:
  - `CategorySelectors`, in `feature/categories/components/CategoryDisplayControls.kt`. It's used in four places:
    - Entry dialog
    - Plan dialog
    - Settings › Categories
    - the replacement category in the delete-category dialog
  - the "Under parent" picker in `feature/transactioneditor/AddCategoryDialog.kt`
  - the category picker in the Save Place dialog, in `feature/reminders/PlaceReminderPanel.kt`
- Give every picker trigger the same field-like look.

## Non-goals
- The ⋮ Edit/Delete menu in `TransactionRow.kt` stays a `DropdownMenu`. It's an action menu, not a field.
- No search box or other changes to how picking works. Each category row gets an icon (see Design). Category and Subcategory stay as two separate fields.
- No change to the frequency chips in the Plan dialog.

## Approaches
| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | One shared `SelectionDialog`. The fields stay as they are; each trigger opens its own dialog. | Smallest change, and one picker is used everywhere. Picking a category still takes two taps. |
| B | One combined category field. Its dialog drills down from parent to subcategory. | Tidier forms, but picking works differently, more code changes, and the UI tests need rewriting. |
| C (dropped) | Bottom sheet | You asked for a pop-up dialog. |

The user chose A.

## Design
- **`core/ui/components/SelectionDialog.kt`:**
  - `SelectionDialog(title, options: List<T>, selected: T?, label: (T) -> String, onSelect, onDismiss)`.
  - Built on an `AlertDialog`, with a scrollable list of full-width rows. Each row has a `RadioButton` and its label.
  - Tapping a row calls `onSelect` and closes the dialog. There's no confirm button, only a Cancel button.
  - Rows use `Modifier.selectable(role = Role.RadioButton)` so screen readers announce them correctly.
- **Category icons in the picker** (user request, 2026-12-24):
  - `SelectionDialog` takes an optional `leading: (@Composable (T) -> Unit)?` slot, drawn before the row label.
  - Category and subcategory rows use the existing `CategoryBadge(name, Modifier.size(32.dp))`. It shows the catalog glyph, such as Utilities › Electric, and falls back to `CategoryMark` for the colored mark or emoji, so the icons match the rest of the app.
  - "No subcategory" shows the parent's badge.
  - "Top-level category" in Add Category shows `AppIcon(AppGlyph.Category)` in a 32dp box.
  - The field that opens the picker stays text only. Only the pop-up shows icons.
- **`core/ui/components/SelectField.kt`:**
  - `SelectField(label, value, enabled, onClick)`.
  - An outlined, full-width row: a small label above the current value, with the `AppGlyph.Next` chevron at the end.
  - It replaces the `OutlinedButton`/`TextButton` triggers.
- **Call sites:** each `Box { Button; DropdownMenu }` pair becomes a `SelectField` plus a `SelectionDialog` shown with `if (open)`. The option lists and selection logic stay exactly as they are now: `selectorParents`, `selectionForParent`, the "No subcategory" and top-level entries, and the existing excludes.
- **Dialog on top of dialog:** a picker opened from the Entry, Plan, Add Category, Place or delete dialogs is a second dialog over the first. Compose supports this.
- **Strings:** picker titles go in `strings.xml`, for example `picker_title_category`, `picker_title_subcategory`, `picker_title_parent` and `picker_title_place_category`. Existing labels are reused where they fit.
- **Encoding:** keep each file's UTF-8 BOM and CRLF line endings.
- **Previews:** add `@Preview`s for `SelectionDialog` and `SelectField`.

## Tests
- Compose UI tests for:
  - **`SelectionDialog`:** it lists the options, marks the selected one, and tapping a row calls `onSelect` and closes the dialog.
  - **`CategorySelectors`:** tapping the Category field opens the dialog, and picking a parent updates the selection.
- The existing unit tests must still pass.

## Left to the builder
Exact padding and typography of `SelectField`, matched to the existing fields. The maximum list height of the dialog.
