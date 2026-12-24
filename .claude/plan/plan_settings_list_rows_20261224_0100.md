# Settings list rows: implementation plan

**Status:** Implemented 2026-12-24 (not committed). Approved 2026-12-24 with Revisions 2–4 (Budget cleanup §4.5 / Task 3, Home actions §4.6 / Task 4, UI tests moved to Task 5). Deviations during execution: user-kept Lucide-style glyphs (notice in THIRD_PARTY_NOTICES.md); sub-item dividers bleed to the card's end edge (user feedback); badge glyphs use onPrimaryContainer rather than primary; biometric row is a `SettingsSwitchRow` (toggleable, Role.Switch).
**Date:** 2026-12-24

## 1. Request

1. Save the user's theme choice locally.
2. In Settings, change the pill buttons in Security, Data Management and Preferences to a different style. The picker chips (budget alert threshold 70/80/90/100 %) stay as they are.
3. **(Revision 2)** Budget screen cleanup:
   - Create a subsection for Utilities.
   - List Electric, Gas and the other utilities under it as items with icons.
   - Create consistent icons for all the utilities and use them.
   - Use end-to-end dividers between sections and partial dividers between sub-items.
   - Icon scope (user's choice): **Budget screen only**.
4. **(Revision 3)** Home screen action buttons:
   - Add Expense: replace the up arrow with a plus.
   - Add Income: replace the down arrow with a plus.
   - View reports: add an eye icon.
   - Manage budgets: add a meaningful leading icon.
   - The buttons should size themselves to the screen width.

## 2. Findings and decisions

- **Theme persistence: no work needed.**
  - `SettingsRepository.update()` already writes `dark`, `follow_system` and `palette` to the `appearance` SharedPreferences file.
  - Checked on emulator-5554: set Amber, force-stopped, relaunched. Amber was applied, sign-in screen included.
  - User: "Good, If it persist". Nothing is planned for item 1.
  - Known limit (unchanged): an uninstall wipes the choice.
- **Style: Settings list rows** (user's choice). Full-width rows with a leading icon, a label, and a trailing value or chevron. Thin dividers separate the rows, as in Android system Settings.

## 3. Approaches considered

| Approach | Trade-off | Outcome |
|---|---|---|
| Settings list rows | Most familiar Settings look, and pickers can show their current value. Needs new icons. | **Chosen by user** |
| Full-width rounded-rectangle buttons | Smallest change, but still reads as a stack of buttons. | Rejected |
| Tonal tiles | Heavy visual weight for nine actions. | Rejected |

**Icon sourcing.** This is my call; you can override it.

| Option | Trade-off |
|---|---|
| **New `AppGlyph` canvas glyphs (recommended)** | Matches the app's existing hand-drawn 24 dp icon style, with no new dependency. About 8 small glyphs to draw. |
| Add `material-icons-extended` | Quick, but adds a large dependency and a second icon style next to the custom glyphs. |
| No leading icons | Least work, but the rows are harder to scan. |

## 4. Design

### 4.1 Shared component: `core/ui/components/SettingsRow.kt`

```kotlin
@Composable
internal fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    glyph: AppGlyph? = null,
    value: String? = null,          // trailing secondary text, e.g. "USD"
    enabled: Boolean = true,
    destructive: Boolean = false,   // title and icon in colorScheme.error
    trailing: (@Composable () -> Unit)? = null,  // replaces the chevron, e.g. a Switch
)
```

- It's built on M3 `ListItem` with a transparent container, so the card background shows through. The whole row is clickable, and the minimum height is 56 dp.
- **Trailing slot:**
  - If `trailing` is given, it's shown.
  - Otherwise the row shows `value` in `bodyMedium` / `onSurfaceVariant`, followed by an `AppGlyph.Next` chevron.
  - Rows that open a dropdown show no chevron.
- **Disabled rows** draw at 38 % alpha and ignore clicks.
- **`SettingsRowGroup { … }`** places a `HorizontalDivider` between its children, but not after the last one.
- **Previews:** light, dark, disabled, with a value, and with a Switch.

### 4.2 Rows per section

| Section | Row | Glyph | Trailing |
|---|---|---|---|
| Security | Change PIN / Set passcode | `Lock` (new) | chevron |
| Security | Biometric authentication | `Fingerprint` (new) | `Switch` (moved into the row) |
| Security | Sign out | `SignOut` (new) | none, `destructive = true` |
| Security (debug only) | Send test crash | `Alerts` | none |
| Data Management | Save JSON backup | `Backup` (new) | chevron |
| Data Management | Restore JSON backup | `Restore` (new) | chevron |
| Data Management | Export CSV | `Export` (new) | chevron |
| Preferences | Display currency | `Currency` (new) | value `USD`; anchors the existing `DropdownMenu` |
| Preferences | Default expense category | `Category` (new) | value (category or "First available"); anchors the existing `DropdownMenu` |
| Preferences | Manage budgets | `Budget` | chevron (switches to the Budget tab, unchanged) |
| Preferences | Category management | `Category` | chevron |
| Preferences | Recurring payments | `Calendar` | chevron |
| Preferences | Location reminders | `Location` (new) | chevron |

**Unchanged:**
- the "Your name" text field
- the currency notice text
- the budget threshold `FilterChip`s
- Appearance (Light / Dark / System chips)
- the Theme colour chips
- the PIN-change dialog and every callback

**Order inside Preferences:**
1. Name field.
2. Currency row, then the notice.
3. Default category row.
4. Threshold label and chips.
5. Navigation row group: Budgets, Categories, Recurring, Reminders.

### 4.3 Strings

`settings_display_currency` and `settings_default_category` embed the value (`Display currency · %1$s`). The row needs the label and the value separately. Changes to `strings.xml`:

- **Add** `settings_display_currency_label` "Display currency" and `settings_default_category_label` "Default expense category".
- **Remove** the two `· %1$s` strings if nothing else uses them. The implementer greps for other uses first.
- All other labels reuse their existing resources.

### 4.4 Files touched

The refactor has to finish first (§5), so these are the post-refactor paths:

- **New:** `core/ui/components/SettingsRow.kt`
- **Edited:**
  - `core/designsystem/AppIcon.kt`: 8 new glyphs.
  - `feature/settings/sections/SecuritySection.kt`
  - `feature/settings/sections/DataManagementSection.kt`
  - `feature/settings/sections/PreferencesSection.kt`
  - `strings.xml`

**Rules:**
- No ViewModel, repository or navigation changes.
- Keep each file's BOM and CRLF style.

### 4.5 Budget screen: grouped list (Revision 2)

The current screen is a flat list in which subcategories repeat their parent ("Utilities › Electric", "Utilities › Gas", …), with no icons and no dividers.

**New structure** inside the "Category budgets" card:
- The "Set budget" button stays at the top.
- Each **top-level category is a section**.
  - It has a row with a leading 40 dp icon badge, the name, the amount or "Not set", and the progress bar and caption when a budget exists. This is the `BudgetLine` content with a leading slot.
- A category that has subcategories (Utilities, and also any user-made parent) becomes a **subsection**.
  - The parent row comes first, then its children.
  - Children are indented 16 dp and labelled with the child name only ("Electric", not "Utilities › Electric").
  - Each child keeps its own budget, spend and progress.
- **Dividers:**
  - A full-width, end-to-end `HorizontalDivider` sits between top-level sections. It spans the whole card width and ignores the card's inner padding.
  - A partial, inset divider sits between items inside a subsection. It starts at the label column, after the icon, and runs to the end.
  - No divider follows the last item of a subsection; the next section's full divider takes its place.

**Icons (Budget screen only):**
- **New `AppGlyph` line icons** in the same 24-unit canvas style with 1.8 stroke:

  | Glyph | Draws | Used for |
  |---|---|---|
  | `Utilities` | plug | parent row |
  | `Electric` | bolt | `Utilities › Electric` |
  | `Gas` | flame | `Utilities › Gas` |
  | `Internet` | globe | `Utilities › Internet` |
  | `Mobile` | phone | `Utilities › Mobile` |
  | `Water` | drop | `Utilities › Water` |
  | `Trash` | bin | `Utilities › Trash` |

  The glyph is drawn in `primary` inside a `primaryContainer` circle badge.
- Map: `utilityGlyph(category: String): AppGlyph?`, keyed by the persisted names in `utilityCategories` and `"Utilities"`. The keys stay data keys and are never localized.
- Every other row, including a user's custom subcategories, keeps its existing category mark (emoji/colour via `CategoryMark`), in the same 40 dp badge size so the rows line up.
- Transactions, Home, the category picker and stored icon choices are **unchanged**.

**Code:**
- **Pure grouping function:** `budgetSections(names: List<String>): List<BudgetSection>`, where `data class BudgetSection(val parent: String, val children: List<String>)`.
  - It's built on the existing `orderedCategories` order.
  - A child whose parent isn't in the list still forms a section under that parent name.
- **New file `feature/budget/components/BudgetCategoryList.kt`:** the grouped list, the dividers and the badge. `BudgetScreen` calls it.
- **`BudgetLine` gains `leading: (@Composable () -> Unit)? = null` and `title: String? = null`.** Both default to null, so Home's usage is unchanged.
- **Previews:** light, dark, and Utilities with one child over budget.

### 4.6 Home action buttons (Revision 3)

**Today** (`DashboardActions`, which the refactor moves into `feature/home/components/`): a `FlowRow` with four buttons. Only the first two have icons (`Outflow`/`Inflow` arrows). The buttons wrap at their natural widths, leaving a ragged right edge.

**New:**

| Button | Style (unchanged) | Leading icon |
|---|---|---|
| Add expense | `Button` | `AppGlyph.Add` (plus) |
| Add income | `FilledTonalButton` | `AppGlyph.Add` (plus) |
| View reports | `OutlinedButton` | `AppGlyph.Eye` (new: eye outline + pupil) |
| Manage budgets | `OutlinedButton` | `AppGlyph.Budget` (existing wallet glyph, same as the Budget tab) |

**Layout:**
- On phones the buttons form a 2 × 2 grid: Expense and Income on row 1, Reports and Budgets on row 2.
- Each button takes `Modifier.weight(1f)`, so the two in a row share the full width equally, with 8 dp gaps horizontally and vertically.
- When the available width is 600 dp or more, all four sit in one row with equal weights.
- Labels are a single line with ellipsis, so long translations can't break the grid.

**Other details:**
- Icons are 18 dp, with a 6 dp spacer before the label, as today.
- Icons are decorative (`description = null`), because the label names the action.
- The Settings "Manage budgets" row (Task 2) is unaffected.

## 5. Sequencing

The tab-structure refactor (`plan_tab_ui_structure_20261223_1820.md`) is halfway through: Task 1 is done and awaiting review, and Tasks 2 and 3 are left. Its Task 3 moves exactly these Settings sections into `feature/settings/sections/`.

**Plan:** finish the refactor first, then run this plan on the new file layout. Doing this first would make the refactor's move-only review compare changed code, and would cause merge churn.

## 6. Tasks (subagent-driven)

### Task 1: `SettingsRow` + glyphs

**Build:**
- `SettingsRow` and `SettingsRowGroup`, with previews.
- The 8 new `AppGlyph` entries, drawn in the existing 24-unit canvas style with 1.8 stroke.

**Tests:**
- A Compose UI test (androidTest) checks that:
  - a click on an enabled row fires `onClick`
  - a disabled row ignores clicks
  - the value text renders
- Compile and unit tests pass.

### Task 2: Apply rows to the three sections

**Build:**
- Security, Data Management and Preferences use the rows from §4.2.
- The two `_label` strings, plus cleanup of the old strings.

**Tests:**
- `./gradlew :app:assembleDebug :app:testDebugUnitTest` passes.
- `:app:compileDebugAndroidTestKotlin` passes.

### Task 3: Budget grouped list + utility glyphs (Revision 2)

**Build:** everything in §4.5.

**Tests:**
- Unit tests for `budgetSections`:
  - Utilities children group under Utilities, in catalog order.
  - A top-level category with no children is a section of its own.
  - A child whose parent is missing still groups.
  - A custom parent with custom children groups.
  - The overall order matches `orderedCategories`.
- Unit test: `utilityGlyph` maps all 6 utility subcategories plus "Utilities", and returns null for others.
- Build passes, plus androidTest compile.

### Task 4: Home action buttons (Revision 3)

**Build:**
- Everything in §4.6.
- The `Eye` glyph.
- Previews at 360 dp, 411 dp and 700 dp widths, in light and dark mode.

**Tests:**
- Compose UI test (androidTest):
  - At 360 dp the four buttons have equal widths per row, and each row spans the full width (±1 dp).
  - Clicking each button fires its callback.
- Build passes, plus androidTest compile.

### Task 5: Compose UI tests (Revision 4, developer: "hold the UITest, complete all the assigned task and finally cover the UI test")

Tasks 1–4 skip their Compose UI test steps. Their unit tests still run: `budgetSections` and `utilityGlyph`.

**Setup:**
- Add `androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))` and `androidTestImplementation("androidx.compose.ui:ui-test-junit4")`.
- Add `debugImplementation("androidx.compose.ui:ui-test-manifest")`.

**Tests:**
- `SettingsRowTest`:
  - Clicking an enabled row fires `onClick`.
  - A disabled row ignores clicks.
  - The value text renders.
  - The Switch slot toggles.
- `HomeQuickActionsTest`:
  - At 360 dp, the buttons in each row are the same width and the row spans the full width (±1 dp).
  - At 700 dp, all four buttons sit in one row.
  - Each button fires its callback.
- `BudgetCategoryListTest`:
  - The Utilities children render under the Utilities parent with short labels.
  - Each utility row shows its icon badge.

**Run:** `./gradlew :app:connectedDebugAndroidTest` on emulator-5554, plus compile, build and unit tests.

### After tasks

1. A whole-change review.
2. Emulator screenshots of Settings in light and dark mode, plus these checks:
   - The currency and category dropdowns open and apply.
   - Manage budgets switches to the Budget tab.
   - Sub-pages open.
   - The biometric switch toggles.
3. Home screenshots in light and dark mode: plus icons on Add expense and Add income, the eye on View reports, the wallet on Manage budgets, and the 2 × 2 grid filling the width.
4. Budget tab screenshots in light and dark mode:
   - The Utilities subsection shows the new icons.
   - Full dividers sit between sections, and inset dividers between utility items.
   - Setting a budget on "Electric" shows its progress under the Utilities subsection.

## 7. Out of scope

- Restyling Appearance or Theme chips, or the budget threshold chips.
- Theme backup or restore across reinstalls.
- Utility line icons outside the Budget screen (user chose Budget-only).
