# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

WalletIQ is an offline personal finance app for Android 8.0+ (minSdk 26, compileSdk 36, targetSdk 35). It's a single `:app` module, package `com.app.walletiq`.

**Stack:**
- Kotlin, Jetpack Compose and Material 3.
- Hilt and Room (KSP).
- kotlinx-serialization.
- Firebase Auth (Google sign-in through Credential Manager), Crashlytics and App Distribution.

Finance data never leaves the device. Firebase only confirms identity and collects crash reports.

## Commands

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest        # build + all unit tests (the standard check)
./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.SignInViewModelTest"   # one test class
./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.SignInViewModelTest.someTestName"  # one test
./gradlew :app:connectedDebugAndroidTest                    # instrumented tests (needs a device/emulator)
./gradlew :app:compileDebugAndroidTestKotlin                # compile-check instrumented tests without a device
./gradlew :app:lintDebug
./gradlew assembleDebug appDistributionUploadDebug          # uploads to testers; never run without explicit confirmation
```

- **APK output:** the debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`.
- **Instrumented tests** use the custom runner `com.app.walletiq.TrackerTestRunner`, which runs them with Hilt.
  - Compose UI tests use `createComposeRule()` (ui-test-junit4; espresso-core is pinned to 3.7.0, because 3.5.x breaks on API 35+).
  - Use JUnit assertions (`assertTrue`, `assertEquals`, …). Kotlin `assert()` is a no-op on Android, so a test built on it can never fail.
  - `connectedDebugAndroidTest` uninstalls the app when it finishes, which wipes the dev app's local data on the device.
  - Read the results from `app/build/outputs/androidTest-results/connected/**/*.xml`. "BUILD SUCCESSFUL" can appear even when no test ran.

## Build types and Firebase config

| Build | Application ID | Label | Config file |
|---|---|---|---|
| debug | `com.app.walletiq.dev` | "WalletIQ Dev" | `app/src/debug/google-services.json` |
| release | `com.app.walletiq` | — | `app/src/release/google-services.json` |

- Don't print, copy or edit the `google-services*.json` files.
- **Signing:** there is no release signing key in the repo.
- **Google sign-in** only works when the signing SHA-1 and SHA-256 are registered in Firebase.
- **App Distribution** reads two settings, from `local.properties` or from environment variables:
  - Credentials: `firebase.distribution.credentials` in `local.properties`, or the `FIREBASE_DISTRIBUTION_CREDENTIALS` environment variable.
  - Tester groups: `firebase.distribution.groups` in `local.properties`, default `qa`.
- **Release notes** come from `distribution/release-notes.txt`.
- **More detail and troubleshooting:** the README covers these.

## Architecture

**App start:**
- `MainActivity` sets up the theme through `CompositionLocal`s: `LocalAppearance` (palette and dark mode) and `LocalSettings` (`SettingsViewModel`).
- It then hands over to `SecureApp` (`feature/authentication/SignInScreen.kt`). That is the gate: it shows `SignInScreen` until the user is unlocked, then `MainRoute`.
- **Unlock rules** (`SignInViewModel`):
  - A remembered Firebase session unlocks at launch only if the uid matches the bound uid. A mismatched session signs out to Locked, but never blocks a later sign-in.
  - Passcode and fingerprint unlock the bound account's local data offline. Available only when the device is bound and a PIN is configured.
  - Create account is never blocked. A new account on a bound device goes to SwitchAccount.
  - Rebind: when a Firebase account is deleted and recreated, the new uid differs but the email is the same. If the email is verified, the device rebinds to the new uid and keeps its data. Email/password accounts need verification; Google accounts are always verified.
  - SwitchAccount: when signing in as a different account, the user is warned, makes the data safe (rescue backup or sync), types `ERASE`, and the device wipes its data before binding the new account.
  - Sign out (Settings) only locks the app. The binding and the data stay.
- **Auth:** read the `walletiq-auth` skill (`.claude/skills/walletiq-auth/SKILL.md`) before changing sign-in, binding, passcode or biometrics.
- **Sign out** reaches Settings through `LocalSignOut`.

**Main UI:** `feature/main/MainRoute.kt` is the shell.
- It owns:
  - the single `LedgerViewModel` (`feature/main/`), which serves every tab
  - all dialogs (entry, plan, category editor and deletes)
  - the activity-result launchers for backup, restore and CSV export
- `MainScaffold` (`feature/main/MainScaffold.kt`) draws the top bar (Alerts, Settings) and the bottom bar (`MainTab`).
- **Tabs** are plain ints: 0 Home, 1 Transactions, 2 Calendar, 3 Reports, 4 Budget. Each one is a `<Tab>Screen` in `feature/<tab>/`, with its components in `feature/<tab>/components/`. Screens take plain values and callbacks, never the ViewModel.
- **Settings** is a full-screen page (`feature/settings/SettingsScreen.kt`) that opens from the top-bar icon. `settingsOpen` and its sub-page int `page` (0 main, 2 categories, 3 recurring, 4 location reminders) sit next to `tab` in the `SavedStateHandle`.
  - The sections live in `feature/settings/sections/`, and the sub-pages in `feature/settings/{categories,recurring,reminders}/`.
- **Navigation:** `navigate(tab)` (which also closes Settings), `openSettings(page)`, `closeSettings()` and `back()` drive it; there is no Navigation-Compose.
- **Shared UI:**
  - `core/designsystem/` holds `WalletIQTheme`, `ExpensePalette`, `AppIcon`/`AppGlyph` (hand-drawn canvas icons, no icon library), `ScreenContent`, `PanelCard`, `SectionTitle` and `MonthSwitcher`.
  - `core/ui/components/` holds `TransactionRow`, `BudgetLine` and the Settings list rows (`SettingsRow`, `SettingsSwitchRow`, `SettingsRowGroup`).
  - Category UI lives in `feature/categories/`.
  - The transaction dialogs live in `feature/transactioneditor/`, one file per dialog.
  - Place reminders live in `feature/reminders/`.
- **Root package:** only `MainActivity`, `WalletIQApplication` and `TypeAliases.kt`. The aliases keep `Entry`/`RecurringRule` resolvable through `import com.app.walletiq.*`. Don't add `import com.app.walletiq.core.model.*` in the same file, because two star imports for the same name are ambiguous.
- **Nesting:** `ScreenContent` scrolls vertically. Call it once per screen; nesting it crashes at runtime.

**Data:**
- **Ledger data:** `LedgerRepository` (interface in `core/domain`) is implemented by `RoomLedgerRepository`. That delegates to `LedgerStore`, which runs raw SQL on Room's `ExpenseDatabase`. `LedgerStore` also handles the JSON backup and restore.
- **Preferences:** these are in SharedPreferences, not Room:
  - `SettingsRepository`: the `appearance` and `finance_preferences` files.
  - `PinStore` and `AccountBindingStore`: the `app_lock` file.
  - `feature/reminders/PlaceReminders.kt`: the `expense_places` file.
- **Chart preferences** use DataStore (`DataStoreChartPreferences`).
- **Built-in categories** come from `app/src/main/assets/categories.json`, the single source of truth for names, sub-categories, icons and default emoji.
  - `CategoryCatalogSource` (`core/model/CategoryCatalog.kt`) reads it once through `AssetManager`. `WalletIQApplication.onCreate` installs it, and `WalletIQTheme` installs it in Compose Preview, which never runs the Application.
  - Tests reach the same file through the class loader. JVM unit tests get it because `src/main/assets` is a `test` resource dir in `app/build.gradle.kts`.
  - Don't read it with `getResourceAsStream` from `src/main/resources` (Preview can't see Java resources), and don't compute catalog values in top-level initializers. Use getters or `by lazy`.
- **DI wiring** is in `di/DataModule.kt`.

**Domain conventions:**
- Money is integer cents; `expenseMoney` handles currency formatting.
- Subcategories are stored as `"Parent › Child"`, with the `›` separator. The ordering and budget helpers depend on that format.
- Built-in category names (`assets/categories.json`), stored frequency values ("Weekly", …) and the palette's enum `.name` are **persisted data keys**. Never localize or rename them; map them to string resources only where they're displayed.
- **Budget logic:** read the `walletiq-budget-logic` skill (`.claude/skills/walletiq-budget-logic/SKILL.md`) before changing anything budget-related.
- **Backup/restore:** read the `walletiq-backup-restore` skill (`.claude/skills/walletiq-backup-restore/SKILL.md`) before changing backup JSON, restore or export file names.

**Room:**
- The schema is currently at version 11, with exported schemas in `app/schemas/`. Migrations live in `ExpenseDatabase.kt`.
- The project is in development. A schema change made without a version bump crashes old installs on launch until the app is uninstalled or its data is cleared.

## Code conventions

- **User-visible text** lives in `app/src/main/res/values/strings.xml`.
  - Names follow `<area>_<purpose>`, e.g. `signin_passcode_login` or `ledger_error_load`.
  - Format args are positional: `%1$s`, `%1$d`.
  - Counts use `<plurals>`.
  - Composables call `stringResource` / `pluralStringResource`. Code that isn't composable calls `context.getString`.
- **ViewModel messages** use `UiText` (`core/ui/UiText.kt`), not raw strings, and tests assert `UiText.Res(R.string.…)`.
- **Encoding:**
  - Most `.kt` files are UTF-8 with a BOM and CRLF line endings. Keep both when editing, and match a file's existing style.
  - The text has been mojibake-damaged once before (UTF-8 read as Windows-1252). Write real characters such as `›`, `·` and emoji, never escaped or re-encoded sequences.
- **Previews:** `@Preview` functions sit at the bottom of each UI file, next to the components they show.

## Working agreements

- **Plans and design docs** go in `.claude/plan/` as `plan_<feature>_<timestamp>.md`. Approved plans are run task by task.
- **Workspaces:** subagent-driven workspaces live under `.superpowers/sdd/`, which is git-ignored scratch.
- **Git:**
  - Don't commit or push without explicit permission, and ask separately for each.
  - No AI attribution lines in commits or PRs.
- **Off limits unless asked:** `app/schemas/**`, `gradle/wrapper/gradle-wrapper.properties` and `gradle/gradle-daemon-jvm.properties`.
