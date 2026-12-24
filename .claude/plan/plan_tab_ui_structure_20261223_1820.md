# Tab-based UI naming and file structure

**Status:** Implemented 2026-12-24 (not committed). All 3 tasks reviewed clean, final review fixes applied, verified on emulator. Approved (developer, 2026-12-23 18:19). Revision 2 (2026-12-23 19:05) brings in the Budget-tab plan; the developer approved running it without a further check-in (18:58).
**Runs after:** `plan_budget_tab_settings_screen_20261223_1835.md` finishes. Both plans edit the same screen files.

## 1. Problem

After the Budget-tab plan, the bottom bar has five tabs: Home, Transactions, Calendar, Reports and **Budget**. Settings is a full-screen page opened from the top bar. The code still doesn't follow this:

| Screen | Today | Where |
|---|---|---|
| Home | `OverviewPage` | `feature/home/LedgerPages.kt` |
| Transactions | `HistoryPage` | `feature/home/LedgerPages.kt` |
| Calendar | `CalendarScreen` (already a component; uses `CalendarMonth` from `LedgerPages.kt`) | `feature/calendar/CalendarScreen.kt` |
| Reports | `ReportsScreen` (already a component; uses `FinanceReports` and `MonthlyForecastPanel` from the root) | `feature/reports/ReportsScreen.kt` |
| Budget | `BudgetScreen` (already a component; uses `BudgetLine` from `LedgerPages.kt`) | `feature/budget/BudgetScreen.kt` |
| Settings (full screen) | private `SettingsScreen` scaffold in `LedgerRoute.kt`, its body in `ToolsPage`, with sub-pages 2 to 4 | `LedgerRoute.kt`, `LedgerPages.kt`, plus `FinancePreferences.kt`, `CategoryAppearance.kt`, `CategoryDisplayControls.kt` and `PlaceReminders.kt` in the package root |

Shared building blocks (`LedgerPanel`, `SectionTitle`, `MonthSwitcher`, `LedgerScaffold`, `LedgerIcon`, theme) sit together in `TrackerDesign.kt`. Ten files sit in the root package `com.app.walletiq` with no folder.

## 2. Decisions (developer, 2026-12-23 18:15)

- **Naming:** uniform `<Tab>Screen`: `HomeScreen`, `TransactionsScreen`, `CalendarScreen`, `ReportsScreen`, `BudgetScreen`, plus `SettingsScreen` for the full-screen Settings page.
- **Layout:** one folder per tab, with package names that match the folders. Shared building blocks go to a common design folder.
- **ViewModel:** keep the single `LedgerViewModel`. Don't split it per tab.

## 3. Approaches

| Approach | Trade-off | Picked |
|---|---|---|
| **A. Folder per tab, single ViewModel** | Easy to find every tab's UI; no behaviour change; the import changes are mechanical. | **Yes** |
| B. Folder per tab and split `LedgerViewModel` per tab | Clearer state ownership, but it changes state handling and the regression tests, so behaviour can change. | No |
| C. Rename only, keep the current files | Smallest diff, but doesn't solve "can't find the Settings components in one place". | No |

## 4. Design

### 4.1 Target layout (under `app/src/main/java/com/app/walletiq/`)

- `MainActivity.kt`, `WalletIQApplication.kt`: stay in the root.
- `core/designsystem/`: building blocks used by every screen.
  - `Theme.kt`: `TrackerTheme` → `WalletIQTheme`, the colour scheme and typography, plus `themedColors` and `nightColors` from `CategoryAppearance.kt`.
  - `Palette.kt`: `ExpensePalette`, `Appearance` and `LocalAppearance`.
  - `AppIcon.kt`: `TrackerGlyph` → `AppGlyph`, `LedgerIcon` → `AppIcon`.
  - `Layout.kt`: `LedgerPage` → `ScreenContent`, `LedgerPanel` → `PanelCard`, `SectionTitle`, `MonthSwitcher`.
- `core/ui/`: `UiText.kt` (exists); `Money.kt` (`currencyCodes`, `activeCurrency`, `expenseMoney`, moved out of `FinancePreferences.kt`).
- `core/ui/components/`: domain components used by more than one screen.
  - `TransactionRow.kt` (Home, Transactions, Calendar).
  - `BudgetLine.kt` (Home, Budget).
- `core/model/CategoryCatalog.kt`: moved from the root (category data, no UI).
- `feature/main/`: the app shell.
  - `MainRoute.kt`: `LedgerRoute` → `MainRoute`. It keeps the dialogs, launchers and state wiring. Each tab branch is a single call to a `<Tab>Screen`, and the Settings branch is a single call to `SettingsScreen`.
  - `MainScaffold.kt`: `LedgerScaffold` → `MainScaffold`, `Destination` → `MainTab`.
  - `LedgerViewModel.kt`: moved here from `feature/home` (it serves every tab). The name stays the same to keep test churn small.
- `feature/home/`
  - `HomeScreen.kt`: `OverviewPage` → `HomeScreen`.
  - `components/HomeHeader.kt`: `DashboardGreeting` → `HomeGreeting`, `DashboardActions` → `HomeQuickActions`.
  - `components/SpendingDonut.kt`, `components/MonthlyBalance.kt`.
- `feature/transactions/`
  - `TransactionsScreen.kt`: `HistoryPage` → `TransactionsScreen`.
- `feature/calendar/`
  - `CalendarScreen.kt`: exists; stays.
  - `components/CalendarMonth.kt`: moved out of `LedgerPages.kt`.
- `feature/reports/`
  - `ReportsScreen.kt`: exists; stays.
  - `components/SpendingReport.kt`: `FinanceReports` → `SpendingReport`, plus `MonthlySeriesChart`.
  - `components/MonthlyForecastPanel.kt`.
  - `ExpenseForecast.kt`: the forecast logic, moved from the root.
- `feature/budget/`
  - `BudgetScreen.kt`: exists; stays.
- `feature/settings/`: everything on the Settings page, in one place.
  - `SettingsScreen.kt`: the full-screen scaffold, now the private `SettingsScreen` in `LedgerRoute.kt`, made `internal`, plus the main-page body from `ToolsPage`, with routing to the sub-screens. Page numbers stay the same ints (0, 2, 3, 4), as named private constants.
  - `sections/AppearanceSection.kt`: `AppearanceSettings` → `AppearanceSection`.
  - `sections/ThemeSection.kt`: `ThemeSettings` → `ThemeSection`.
  - `sections/SecuritySection.kt`: `SecuritySettings` → `SecuritySection`.
  - `sections/PreferencesSection.kt`: `FinancePreferences` → `PreferencesSection`.
  - `sections/DataManagementSection.kt`: new; the backup, restore and export buttons taken out of `ToolsPage`.
  - `categories/CategorySettingsScreen.kt`: sub-page 2.
  - `recurring/RecurringPaymentsScreen.kt`: sub-page 3, with `RecurringSection`.
  - `reminders/LocationRemindersScreen.kt`: sub-page 4, wrapping `PlaceReminderPanel`.
  - `SettingsViewModel.kt`: stays.
- `feature/categories/`: category UI used by several screens.
  - `components/CategoryMark.kt` (`CategoryMark` plus its private alias and icon tables).
  - `components/CategoryGrid.kt`, `components/CategoryIconChoices.kt`.
  - `components/CategoryDisplayControls.kt` (`CategorySelectors`, `DisplayChart`).
  - `components/CategoryPresentationSettings.kt`.
  - `CategoryFormatting.kt`: `categoryTitle`, `orderedCategories`, `categoryBudgetSpending`, `categoryPosition`, `LocalCategoryIcons`.
  - `CategoryViewModel.kt`: stays.
- `feature/reminders/`
  - `PlaceReminderPanel.kt`: the UI half of `PlaceReminders.kt`.
  - `PlaceReminders.kt`: the logic half (storage, geofence registration, `PlaceReminderReceiver`, `ReminderRepository`).
  - `ReminderViewModel.kt`: stays.
- `feature/transactioneditor/`: `TransactionForms.kt` is split into one file per dialog.
  - `EntryDialog.kt`, `PlanDialog.kt`, `DuplicateDialog.kt` and `AddCategoryDialog.kt`.
  - `FormInputs.kt` (`DateInput`, `AmountInput`, `CategoryPicker`).
- `feature/authentication/`: already fine; no change.

The implementer may place a small helper somewhere else that fits better. The report must list every placement that differs from this layout.

### 4.2 Rules

- **Move and rename only.** Don't change behaviour, layout, string resources or wording. Each composable's body stays as it is, except for renamed calls and imports.
- **Previews:** move each preview with its component and rename it to match, e.g. `HomeScreenPreview`.
- **Visibility:** keep `internal` / `private` as it is today. A `private` helper used by two new files becomes `internal` in the file that owns it.
- **Encoding:** every `.kt` file keeps its UTF-8 BOM and CRLF line endings. New files also get a BOM and CRLF. Move files with plain `mv` (not `git mv`), so the git index stays untouched. Test files that are LF without a BOM keep that style.
- **Manifest:** `.PlaceReminderReceiver` becomes `.feature.reminders.PlaceReminderReceiver`. Alerts registered by an older build point to the old class name. `restorePlaceAlerts` registers them again at app start, so reinstalling is enough on dev devices.
- **Tests:** update only imports and renamed calls in `app/src/test` and `app/src/androidTest`.
- **Don't touch:** `app/schemas/**`, gradle wrapper and daemon files, `google-services*.json`.

## 5. Tasks (subagent-driven)

Each task ends with `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` passing (70 unit tests at the start).

### Task 1: Design system and app shell

- Create `core/designsystem/*`, `core/ui/Money.kt`, `core/ui/components/*` and `core/model/CategoryCatalog.kt`.
- Create `feature/main/*` (`MainRoute`, `MainScaffold`, `MainTab`, and the moved `LedgerViewModel`).
- Update `MainActivity.kt`, `SignInScreen.kt` and every caller.

### Task 2: Home, Transactions, Calendar and Reports

- Create `HomeScreen` and `TransactionsScreen` with their components.
- Move `CalendarMonth` into `feature/calendar/components/`.
- Move `FinanceInsights.kt`, `MonthlyForecastPanel.kt` and `ExpenseForecast.kt` into their new homes, and update `ForecastRegressionTest` imports.

### Task 3: Settings, categories, reminders and editor dialogs

- Move the `SettingsScreen` scaffold and split `ToolsPage` into it, plus its sections and sub-screens.
- Move the category components and helpers into `feature/categories/`.
- Split `PlaceReminders.kt` into logic and panel, and update the manifest receiver name.
- Split `TransactionForms.kt` into one file per dialog.
- Delete the emptied files: `LedgerPages.kt`, `TrackerDesign.kt`, `FinanceInsights.kt`, `FinancePreferences.kt`, `CategoryAppearance.kt`, `CategoryDisplayControls.kt` and `TransactionForms.kt`.

### After Task 3

- A whole-branch review checks that nothing changed except names and locations. It compares each moved function body against the original.
- Screenshots on `emulator-5554` of every tab, the Settings page and every Settings sub-page. They are checked against the screenshots taken at the end of the Budget-tab plan.

## 6. Out of scope

- Splitting `LedgerViewModel`.
- Changing the Settings page ints into a type-safe route.
- Navigation-Compose or any other navigation library.
- Any visual or wording change.

## 7. Note on commits

The text cleanup and Budget-tab work are still uncommitted, so this refactor's diff will sit on top of them. The review uses snapshot diffs, so it still sees only this plan's changes. Committing first stays the developer's call.
