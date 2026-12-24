# Budget tab, Settings screen and theme section

**Status:** Implemented 2026-12-23 (not committed).
**Order:**
1. The text cleanup fix wave, which is running now and touches the same files.
2. This plan (the developer chose "this feature first").
3. The tab-structure refactor (`plan_tab_ui_structure_20261223_1820.md`), revised to the new tab list before it starts.

## 1. Request (developer, 2026-12-23 18:26)

- Keep the dark/light mode toggle. Move the theme (colour) into Settings, as a simple selection in its own section: tap a colour and the theme applies.
- Put Settings where the dark/light toggle is in the top bar.
- Add a new **Budget** tab that replaces the Settings tab.
- Move the budget information under this tab. Today it is the page that the "Manage budgets" button opens inside Settings.
- Tapping "Manage budgets" switches to the Budget tab.

## 2. Today

- **Top bar** (`LedgerScaffold`, `TrackerDesign.kt:199`), left to right:
  - Alerts.
  - A Settings icon, shown on the Home tab only (it opens tab 4).
  - `PalettePicker`, a "Theme" text button with a dropdown of colours.
  - A bulb button that switches dark and light.
- **Bottom tabs:** Home, Transactions, Calendar, Reports, Settings (index 4).
- **Budgets:** Settings sub-page 1 (`navigate(4, 1)`), written inline in `LedgerRoute.kt:162`. Three things open it:
  - Home "Manage budgets" (`LedgerRoute.kt:139`).
  - The alerts dialog's "View budgets" (`LedgerRoute.kt:195`).
  - The Settings "Manage budgets" button (`LedgerPages.kt:312`).
- **Settings → Appearance** (`AppearanceSettings`, `FinancePreferences.kt:119`): Light / Dark / System chips, plus the same `PalettePicker` dropdown.
- **Navigation state** (`LedgerViewModel`): `tab` and `page` live in the SavedStateHandle.
  - `back()`: on Settings with a sub-page open, it goes to the Settings main page; anywhere else, it goes to Home.

## 3. Decisions (developer, 2026-12-23 18:30)

- The dark/light choice moves **into Settings only**. The top bar keeps just Alerts and Settings.
- Settings opens **full screen with a back arrow** and no bottom bar. Back returns to the tab you came from.
- **This feature first**, then the refactor.

## 4. Approaches

| Approach | Trade-off | Picked |
|---|---|---|
| **A. Settings as a full-screen state in `LedgerViewModel`** (`settingsOpen` flag in SavedStateHandle; `MainRoute` shows the Settings screen instead of the scaffold) | Small change; reuses the current back handling and saved state. Survives process death. | **Yes** |
| B. Add Navigation-Compose with routes for the tabs and Settings | Proper back stack, but it means a new dependency and rewiring every tab, which is out of proportion here. The refactor plan also lists it as out of scope. | No |
| C. Settings as a modal bottom sheet or dialog | Little code, but long Settings sub-pages (categories, recurring) scroll badly in a sheet, and it isn't the "full screen" the developer chose. | No |

## 5. Design

### 5.1 Tabs and navigation

- **Tab list:** `Destination` becomes Home, Transactions, Calendar, Reports, **Budget** (index 4).
  - The new string is `nav_budget` = "Budget".
  - The icon is a new `TrackerGlyph.Budget`, drawn in the same style as the other glyphs. The implementer designs it (e.g. a wallet or a pie). Reports keeps its current glyph.
- **The Budget tab shows** the current budgets sub-page:
  - `MonthSwitcher`.
  - The "Category budgets" panel, with "Set budget" and the `BudgetLine` rows.
  - Not the "Back to settings" button.
- **`LedgerViewModel`:**
  - `val settingsOpen = saved.getStateFlow("settings", false)`. `page` now means only the Settings sub-page.
  - `fun openSettings(page: Int = 0)` sets `settings = true` and `page`. `fun closeSettings()` sets `settings = false` and `page = 0`.
  - `navigate(tab)` also closes Settings.
  - `back()`:
    - If Settings is open on a sub-page, go to the Settings main page.
    - Otherwise, if Settings is open, close it; the current tab stays the same.
    - Otherwise, if `tab != 0`, go to Home.
  - The `BackHandler` in the route is enabled when `tab != 0 || settingsOpen`.
- **Settings sub-page numbers:** 0 main, 2 categories, 3 recurring, 4 location reminders. Page 1 (budgets) is removed. The other ints keep their values so nothing else moves.
- **"Manage budgets" and "View budgets"** switch to tab 4 (`navigate(4)`). This applies to all three entry points.
  - The Settings button closes Settings and lands on the Budget tab.

### 5.1a Calendar, Reports and Budget as components (developer, 2026-12-23 18:34)

- The tab branches in `LedgerRoute` must not hold UI code inline. Each one becomes a single call to a screen composable, created straight in its final per-tab folder:
  - `feature/calendar/CalendarScreen.kt`: `CalendarScreen(...)`, the content of today's `2 ->` branch.
  - `feature/reports/ReportsScreen.kt`: `ReportsScreen(...)`, the content of today's `3 ->` branch.
  - `feature/budget/BudgetScreen.kt`: `BudgetScreen(...)`, the budgets content described in 5.1.
- **Inputs:** each screen takes plain values and callbacks, such as `insets`, the month, the screen data, `onSelectDay`, `onAddForDay`, `onEdit`, `onDelete`, `onSetBudget` and `onRange`. Screens never take `LedgerViewModel`.
- **Package names** match the folders, e.g. `com.app.walletiq.feature.calendar`.
- **Previews:** each new file ends with a `@Preview` that uses sample data.
- **Unchanged:** the layout and strings stay exactly as they are today. This is an extraction, not a redesign.

### 5.2 Settings screen

- **When open,** `LedgerRoute` draws a `SettingsScreen` instead of `LedgerScaffold`. It is its own `Scaffold` with:
  - A `TopAppBar` with the title `ledger_settings_title` and a back arrow. The arrow calls `vm.back()` and has the content description `desc_back` ("Back").
  - The snackbar host, so backup and restore messages still show.
  - No bottom bar and no FAB.
- **Body:** today's `ToolsPage` content, unchanged except:
  - The budgets sub-page is removed.
  - The "Back to settings" buttons on sub-pages stay.
- **Dialogs and launchers:** the dialogs (category editor, plan editor, deletes) and the backup / restore / export launchers stay in `LedgerRoute`, so they work over both screens.

### 5.3 Top bar

- Remove `PalettePicker` and the bulb button from `LedgerScaffold`.
- Show the Settings icon on **every** tab, in the spot where the bulb was (the last action). It calls `vm.openSettings()`.
- Alerts stays first.

### 5.4 Theme section in Settings

- **Appearance panel:** keeps the Light / Dark / System chips. Its `PalettePicker` dropdown is removed.
- **New Theme panel,** directly below Appearance. `SectionTitle(category_theme)` ("Theme"), then a `FlowRow` with one `FilterChip` per `ExpensePalette`:
  - The leading icon is a colour dot (`palette.primary`, `CircleShape`, about 16 dp).
  - The label comes from `palette.labelRes`.
  - `selected` = the current palette.
  - Tapping calls `appearance.selectPalette(palette)`, so the theme applies at once.
- **Deletions:** remove `PalettePicker` and the `category_theme_check` string, which are no longer used.

### 5.5 Strings and rules

- **New strings:** `nav_budget`, `desc_back`. Remove `nav_settings` and `category_theme_check` if nothing uses them.
- **Follow the text cleanup rules:** `<area>_<purpose>` names, positional args, BOM + CRLF in every .kt file.
- **Persistence:** the palette is still saved by enum `.name`, and the dark/system prefs keep their current keys.
- **Don't touch:** `app/schemas/**`, gradle wrapper and daemon files, `google-services*.json`.

## 6. Tasks (subagent-driven)

Each task ends with `./gradlew :app:assembleDebug :app:testDebugUnitTest` passing.

### Task 1: Budget tab and full-screen Settings

- **New files (5.1a):** `feature/calendar/CalendarScreen.kt`, `feature/reports/ReportsScreen.kt`, `feature/budget/BudgetScreen.kt`. Each is UTF-8 with a BOM and CRLF line endings.
- **Files:** `LedgerViewModel.kt`, `LedgerRoute.kt`, `LedgerPages.kt` (`ToolsPage` loses the budgets page; Home's `onBudgets`), `TrackerDesign.kt` (`Destination`, new glyph, Settings icon on every tab, `onSettings` wiring), `strings.xml`, `ViewModelRegressionTest.kt`.
- **Tests** (in `ViewModelRegressionTest`, replacing the current `navigate(4, 1)` test):
  - `openSettings(3)`, then `back()`: Settings is still open on page 0. A second `back()` closes Settings and keeps the tab that was open before.
  - On Settings page 0, `back()` closes Settings.
  - `navigate(4)` from an open Settings closes Settings and selects the Budget tab.
  - `settingsOpen`, `page` and `tab` survive a SavedStateHandle restore.
  - `back()` on tab 2 with Settings closed goes to tab 0.

### Task 2: Top bar cleanup and Theme section

- **Files:** `TrackerDesign.kt` (remove `PalettePicker` and the bulb), `FinancePreferences.kt` (`AppearanceSettings` without the dropdown; new `ThemeSettings` panel), `CategoryAppearance.kt` (delete `PalettePicker`), `LedgerPages.kt` (add `ThemeSettings()` after `AppearanceSettings()`), `strings.xml`.
- **Previews:** add a preview for `ThemeSettings` and update the scaffold preview.

### After Task 2

- A whole-branch review.
- Screenshots on `emulator-5554`:
  - the Home top bar
  - the Budget tab
  - Settings, opened from a non-Home tab, then back
  - picking a colour in the Theme panel, and Dark mode

## 7. Out of scope

- Navigation-Compose.
- Changing budget logic or how budgets are saved.
- New colours.
- Moving files into the per-tab folders (the refactor plan does that next).

## 8. Effect on the refactor plan

- The refactor plan's tab table and layout get revised before it starts:
  - `feature/budget/BudgetScreen.kt` replaces `feature/settings/budgets/BudgetSettingsScreen.kt`.
  - `SettingsScreen` becomes the full-screen Settings, not a tab.
  - `MainTab` lists Budget in place of Settings.
- I'll show the revised refactor plan for a quick look before it runs.
