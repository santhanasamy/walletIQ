# Phase 5 regression checks

## Results on 2026-12-23

Gradle sync and the debug app and Android test builds succeeded. The local JUnit XML reports show 20 passing tests with no failures, errors or skips. The API 37 emulator returned OK (5 tests) through direct ADB instrumentation. The emulator ran read-only and was shut down after validation.

| Suite | Passed | Coverage |
| --- | ---: | --- |
| ForecastRegressionTest | 8 | Anchored recurrence, leap years, inclusive cutoffs, pauses, removed postings, historical averages, income exclusion, parent budgets |
| ViewModelRegressionTest | 12 | Amount bounds, invalid dates, duplicate confirmation, one-shot events, save failure recovery, repeated entry, budgets, category validation, saved navigation state, PIN mismatch, cancellation |
| LedgerDatabaseTest | 5 | Room duplicate detection, edits, backup round-trip and rollback, posting idempotence, linked category reassignment, migration of all seven v9 tables and retained ID counters |

Android reported a successful cold launch. Digital Wellbeing and System UI became unresponsive on the emulator and covered the activity. Interactive startup and the dashboard remain unverified. No physical device, screenshot comparisons, production data or bank connections were used. Older migration paths were not rerun on Android. The navigation test reuses a SavedStateHandle and does not simulate full process death.

## Architecture review

The inspected Compose screens contain no direct LedgerStore, SQLite or ContentResolver operations. The seven ViewModels have no direct Android framework imports or Context, Activity, View or NavController parameters. Route-level transient UI state and preference presentation state still exist. The suite exercises selected business workflows, not full screen or branch coverage. In particular, the settings and reminder ViewModels, device authentication, actual document providers, and the location service need additional integration coverage.

## Test inventory

The app uses Compose, Hilt, Room, DataStore and SharedPreferences. The project initially declared JUnit 4, MockK, Turbine, coroutines-test and Room testing but had no test source sets. The local suite constructs ViewModels directly, replaces the main dispatcher for each test and uses controlled repository replies. The Android suite runs with AndroidJUnitRunner and HiltTestApplication. Each repository test gets a separate in-memory Room instance. The migration case uses a disposable, randomly named database with the original SQLite v9 DDL. No test should use expenses.db.

## Reproduce on Windows

Run from the project root in PowerShell with the configured Gradle JDK.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```

Run the following separately with only a disposable emulator connected. Gradle may uninstall the tested application. Never use a phone containing the only copy of financial records.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

Local results are under app/build/reports/tests/testDebugUnitTest. Connected Gradle results are under app/build/reports/androidTests/connected. Direct instrumentation runs report results to ADB.

## Manual acceptance checklist

Use synthetic records and a disposable emulator. These are open checks, independent of unit and database test results.

- [ ] Create a PIN, reject mismatched confirmation, reject a wrong PIN, then verify automatic entry with the correct PIN. Rotate while locked and verify that the screen never exposes the ledger.
- [ ] Change the PIN and restart. Verify the old PIN fails. Check biometric success, cancellation, unavailability and the disabled preference.
- [ ] Enter an expense, choose Save and add another, verify retained date/category, and retry after a simulated storage failure. Rotate during duplicate review, choose Back, then save anyway. Confirm deleting an edited duplicate removes only the selected ID.
- [ ] Add income on a selected calendar date. Check the day total excludes income, history search includes notes and descriptions, and month navigation across December and January retains the correct year.
- [ ] Add, rename, recolor, reorder and reassign a parent with children. Verify budgets, entry IDs, schedules, home and place notifications, and the fallback default category after deletion.
- [ ] Check warnings immediately below and at the configured threshold, at 100% and over budget. Verify combined parent totals, custom thresholds and report periods of 1, 3, 6 and 12 months.
- [ ] Pause and resume an income and an expense. Edit the cadence and end date, reopen twice, and check posted transactions and occurrence IDs. Verify forecasts omit zero estimates.
- [ ] Export CSV containing quotes, commas, newlines and Unicode. Check the currency label and amounts. Cancel document pickers, deny write access, and check feedback.
- [ ] Restore a known legacy backup, cancel replacement, then try a malformed backup. Compare all IDs, notes, balances, category icons and recurring links before and after. Never share unencrypted backups.
- [ ] Test all five palettes in light, dark and system mode. Change chart preferences and restart. Check large text, TalkBack, narrow and landscape windows, and keyboard visibility with a long description.
- [ ] Deny location and notification access, then grant them. Check home leave/return and a saved merchant. Verify the notification opens the intended category after PIN entry and removal stops alerts.
- [ ] In airplane mode, reopen the app and repeat entry, search, forecast and local backup. Verify no bank connection or network access is required.
