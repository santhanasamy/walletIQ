# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Wallet@Ease is an offline-first personal finance app for Android 8.0+ (minSdk 26, compileSdk 36, targetSdk 35). It's a single `:app` module, package `com.sparkwave.walletatease`.

**Stack:**
- Kotlin, Jetpack Compose and Material 3.
- Hilt and Room (KSP).
- kotlinx-serialization.
- Firebase Auth (Google sign-in through Credential Manager), Cloud Firestore (sync, shared ledgers and trips), Crashlytics and App Distribution.
- WorkManager (background sync).

Finance data stays on the device unless the user turns on cloud sync or uses shared ledgers or trips; those store ledger data in Firestore. Otherwise Firebase only confirms identity and collects crash reports.

## Commands

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest        # build + all unit tests (the standard check)
./gradlew :app:testDebugUnitTest --tests "com.sparkwave.walletatease.SignInViewModelTest"   # one test class
./gradlew :app:testDebugUnitTest --tests "com.sparkwave.walletatease.SignInViewModelTest.someTestName"  # one test
./gradlew :app:connectedDebugAndroidTest                    # instrumented tests (needs a device/emulator)
./gradlew :app:compileDebugAndroidTestKotlin                # compile-check instrumented tests without a device
./gradlew :app:lintDebug
./gradlew assembleDebug appDistributionUploadDebug          # uploads to testers; never run without explicit confirmation
./gradlew :app:bundleRelease                                # signed AAB for Play Console (requires signing config)
```

- **APK output:** the debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`.
- **AAB output:** the release bundle lands in `app/build/outputs/bundle/release/app-release.aab`.
- **Version code override:** add `-Pwalletatease.versionCode=<n>` to any build command to override the version code. CI uses this with `100 + github.run_number`. Optional: `-Pwalletatease.versionName="1.4.0"` to override the version name.
- **Instrumented tests** use the custom runner `com.sparkwave.walletatease.TrackerTestRunner`, which runs them with Hilt.
  - Compose UI tests use `createComposeRule()` (ui-test-junit4; espresso-core is pinned to 3.7.0, because 3.5.x breaks on API 35+).
  - Use JUnit assertions (`assertTrue`, `assertEquals`, …). Kotlin `assert()` is a no-op on Android, so a test built on it can never fail.
  - `connectedDebugAndroidTest` uninstalls the app when it finishes, which wipes the dev app's local data on the device.
  - Read the results from `app/build/outputs/androidTest-results/connected/**/*.xml`. "BUILD SUCCESSFUL" can appear even when no test ran.
- **CI/CD:** GitHub Actions workflows automate builds, tests and distribution. See `.github/workflows/` and `docs/deployment.md`.

## Build types and Firebase config

| Build | Application ID | Label | Config file |
|---|---|---|---|
| debug | `com.sparkwave.walletatease.dev` | "Wallet@Ease Dev" | `app/src/debug/google-services.json` |
| release | `com.sparkwave.walletatease` | — | `app/src/release/google-services.json` |

- Don't print, copy or edit the `google-services*.json` files.
- **Old name:** the app was WalletIQ (`com.app.walletiq`) until 2026-12-31. The Firebase project id stays `walletiq-46bf4`, and restore still accepts `walletiq_…` backups with `meta.app = "WalletIQ"`.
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
  - After unlock, a one-time Terms gate (`TermsAcceptanceScreen`, `TermsViewModel`) shows until the account has accepted `LegalDocuments.VERSION`; it never changes the unlock state.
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
- **Settings** is a full-screen page (`feature/settings/SettingsScreen.kt`) that opens from the top-bar icon. `settingsOpen` (key `settings`) and its sub-page int `page` (0 main, 2 categories, 3 recurring, 4 location reminders, 5 connected accounts, 6 privacy policy, 7 terms, 8 couldn't sync, 9 app toggles, 10 reset data) sit next to `tab` in the `SavedStateHandle`, with `categoryEditorOpen` (the full-screen category editor) and `tripDetailsOpen` (key `tripDetails`, the full-screen Trip details page shown while a trip is the active ledger), `ledgerDetails` (the ledger id shown on the full-screen Ledger Details page, or null) and the Transactions filter keys `txFilter`/`txFrom`/`txTo`.
  - The sections live in `feature/settings/sections/`, and the sub-pages in `feature/settings/{categories,recurring,reminders,connectedaccounts,syncissues}/`.
- **Navigation:** `navigate(tab)` (which also closes Settings), `openSettings(page)`, `closeSettings()`, `openCategoryEditor()`/`closeCategoryEditor()`, `openTripDetails()`/`closeTripDetails()`, `openLedgerDetails(id)`/`closeLedgerDetails()` and `back()` drive it; there is no Navigation-Compose.
- **Shared UI:**
  - `core/designsystem/` holds `WalletAtEaseTheme`, `ExpensePalette`, `AppIcon`/`AppGlyph` (hand-drawn canvas icons, no icon library), `ScreenContent`, `PanelCard`, `SectionTitle` and `MonthSwitcher`.
  - `core/ui/components/` holds `TransactionRow`, `BudgetLine` and the Settings list rows (`SettingsRow`, `SettingsSwitchRow`, `SettingsRowGroup`).
  - Category UI lives in `feature/categories/`.
  - The transaction dialogs live in `feature/transactioneditor/`, one file per dialog.
  - Place reminders live in `feature/reminders/`.
- **Root package:** only `MainActivity`, `WalletAtEaseApplication` and `TypeAliases.kt`. The aliases keep `Entry`/`RecurringRule` resolvable through `import com.sparkwave.walletatease.*`. Don't add `import com.sparkwave.walletatease.core.model.*` in the same file, because two star imports for the same name are ambiguous.
- **Nesting:** `ScreenContent` scrolls vertically. Call it once per screen; nesting it crashes at runtime.

**Data:**
- **Ledger data:** `LedgerRepository` (interface in `core/domain`) is implemented by `RoomLedgerRepository`. That delegates to `LedgerStore`, which runs raw SQL on Room's `ExpenseDatabase`. `LedgerStore` also handles the JSON backup and restore.
- **Preferences:** these are in SharedPreferences, not Room:
  - `SettingsRepository`: the `appearance` and `finance_preferences` files.
  - `PinStore` and `AccountBindingStore`: the `app_lock` file.
  - `feature/reminders/PlaceReminders.kt`: the `expense_places` file.
- **Chart preferences** use DataStore (`DataStoreChartPreferences`).
- **Built-in categories** come from `app/src/main/assets/catelog_categories_default.json` (`CategoryCatalogSource.ASSET_FILE`), the single source of truth for names, sub-categories, icons and default emoji.
  - `CategoryCatalogSource` (`core/model/CategoryCatalog.kt`) reads it once through `AssetManager`. `WalletAtEaseApplication.onCreate` installs it, and `WalletAtEaseTheme` installs it in Compose Preview, which never runs the Application.
  - Tests reach the same file through the class loader. JVM unit tests get it because `src/main/assets` is a `test` resource dir in `app/build.gradle.kts`.
  - Don't read it with `getResourceAsStream` from `src/main/resources` (Preview can't see Java resources), and don't compute catalog values in top-level initializers. Use getters or `by lazy`.
- **Sync** (`core/sync/`): `SyncController` (enable, disable, `syncNow()` serialized by a mutex, WorkManager scheduling) runs `SyncEngine` (push dirty rows, cursor pull, last writer wins per row) through `FirestoreSyncAdapter`. `RealtimeSyncCoordinator` attaches Firestore snapshot listeners to every local ledger while the app is in the foreground, sync is on and a user is signed in; a remote change triggers a debounced (800 ms), serialized `syncNow()`. In the background, `SyncWorker` runs a one-time job after writes and a 15-minute periodic job.
- **Docs** (read the topic doc before changing its area):
  - [`docs/design/README.md`](docs/design/README.md): start here. Core HLD: overview, layers, package map, DI, app start, navigation keys, plan versus code, links to every topic doc.
  - [`docs/design/architecture.html`](docs/design/architecture.html): interactive, code-backed architecture diagram (archify).
  - [`docs/design/database.md`](docs/design/database.md): Room v12 tables, sync columns, indexes, migrations, local stores, ledger seeding.
  - [`docs/design/sync.md`](docs/design/sync.md): sync contract, Firestore layout, sync cycle, realtime coordinator, triggers, conflicts, errors, rules summary.
  - [`docs/design/sync_failures_recovery.md`](docs/design/sync_failures_recovery.md): when sync fails: behaviour per failure, what the user should do, quarantine and the Couldn't sync page, conflict resolution, last resort (planned), developer troubleshooting.
  - [`docs/design/data_reset.md`](docs/design/data_reset.md): Reset Data (Settings page 10): soft reset of transactions with person scope, hard reset (Empty, Delete, Leave), RESET gate, network handling, known limits.
  - [`docs/design/feature_toggles.md`](docs/design/feature_toggles.md): app-level feature toggles: `feature_toggles.json` defaults, SharedPreferences overrides, `FeatureToggles` API, App Toggles page (Settings page 9).
  - [`docs/design/ledgers.md`](docs/design/ledgers.md): ledger types and roles, personal ledger id, Switch Ledger sheet, Ledger Details, invites and membership.
  - [`docs/design/trips.md`](docs/design/trips.md): trip ledgers, split rules, balances, settle-up, trip screens and sync.
  - [`docs/design/auth.md`](docs/design/auth.md): sign-in, binding, unlock state machine, Switch account, wipe, Terms gate.
  - [`docs/design/backup_restore.md`](docs/design/backup_restore.md): backup formats, `meta`, restore, rescue backup, file-name schema, CSV and range export.
  - [`docs/design/budgets_categories.md`](docs/design/budgets_categories.md): budget rules and surfaces, categories, recurring, reminders, money format.
  - [`docs/design/security.md`](docs/design/security.md): security model, legal pages and WebView hardening, data-safety summary.
  - [`docs/design/testing.md`](docs/design/testing.md): test layers, commands, runner, suites per area.
  - [`docs/deployment.md`](docs/deployment.md): build types, Firebase config, SHA registration, App Distribution, rules deploy, signing, versioning, Play Console.
  - [`docs/external_services.md`](docs/external_services.md): inventory of external services and config: Firebase project and apps, Firestore database, Auth, Crashlytics, App Distribution, Google Cloud, signing keys and local settings (no secret values).
- **DI wiring** is in `di/DataModule.kt`.

**Domain conventions:**
- Money is integer cents; `expenseMoney` handles currency formatting.
- Subcategories are stored as `"Parent › Child"`, with the `›` separator. The ordering and budget helpers depend on that format.
- Built-in category names (`assets/catelog_categories_default.json`), stored frequency values ("Weekly", …) and the palette's enum `.name` are **persisted data keys**. Never localize or rename them; map them to string resources only where they're displayed.
- **Budget logic:** read the `walletiq-budget-logic` skill (`.claude/skills/walletiq-budget-logic/SKILL.md`) before changing anything budget-related.
- **Backup/restore:** read the `walletiq-backup-restore` skill (`.claude/skills/walletiq-backup-restore/SKILL.md`) before changing backup JSON, restore or export file names.

**Room:**
- The schema is currently at version 13, with exported schemas in `app/schemas/`. Migrations live in `ExpenseDatabase.kt` and `MigrationV13.kt`.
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

- **Docs flow: Spec → Plan → Implement.** `docs/design/` holds the project's design docs only (how the app works). Feature specs, feature designs and implementation plans go in `.claude/plan/` as `plan_<feature>_<timestamp>.md` (a feature design as `plan_<feature>_design_<timestamp>.md`). Approved plans are run task by task; when a feature ships, describe its behaviour in the matching `docs/design/` topic doc.
- **Backlog:** `docs/backlogs.md`.
- **Workspaces:** subagent-driven workspaces live under `.superpowers/sdd/`, which is git-ignored scratch.
- **Git:**
  - Don't commit or push without explicit permission, and ask separately for each.
  - No AI attribution lines in commits or PRs.
- **Off limits unless asked:** `app/schemas/**`, `gradle/wrapper/gradle-wrapper.properties` and `gradle/gradle-daemon-jvm.properties`.
