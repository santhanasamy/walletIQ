# Wallet@Ease

An offline-first personal finance app for Android 8.0+ with optional cloud sync, shared ledgers, trip expense tracking, and split settlement. Built with Kotlin, Jetpack Compose, Material 3, Room, Firebase Auth and Cloud Firestore.

## Features

- **Home:** Monthly balance, spending donut, budget progress and recent activity
- **Transactions:** Search, range filters (This Month, Previous Month, All Time, Custom Range), CSV export
- **Calendar:** Daily expense totals with transaction details
- **Reports:** Multi-month spending trends, category distribution, budget versus actual
- **Budget:** Monthly limits per category with over-allocation warnings
- **Shared Ledgers:** Invite members and sync household expenses
- **Trips:** Participants, split rules (Equal, Exact, Percent, Shares), balances and settle-up
- **Sync:** Optional cloud sync with local-first editing
- **Legal:** Privacy Policy and Terms & Conditions with one-time acceptance

## Screenshots

| Home & Transactions | Calendar & Reports | Budget & Shared |
|---|---|---|
| ![Home](docs/images/home.png) | ![Calendar](docs/images/calendar_expanded.png) | ![Budget](docs/images/budget.png) |
| ![Transactions](docs/images/transactions.png) | ![Reports](docs/images/reports.png) | ![Switch Ledger](docs/images/switch_ledger.png) |
| ![Add Transaction](docs/images/add_transaction.png) | ![Calendar Week](docs/images/calendar_collapsed.png) | ![Ledger Details](docs/images/ledger_details.png) |

| Trips | Settings & Backup | Sign-in, Budget & Recurring |
|---|---|---|
| ![New Trip](docs/images/new_trip.png) | ![Settings](docs/images/settings.png) | ![Sign-in](docs/images/signin.png) |
| ![Trip Home](docs/images/trip_home.png) | ![Connected Accounts](docs/images/connected_accounts.png) | ![Terms](docs/images/terms_acceptance.png) |
| ![Trip Details](docs/images/trip_detail.png) | ![Backup](docs/images/backup.png) | ![Set Budget](docs/images/budget_set.png) |
| ![Settle Up](docs/images/settle_up.png) | ![Export Confirm](docs/images/export_confirm.png) | ![Recurring](docs/images/recurring.png) |

## Documentation

- **[Design docs](docs/design/README.md)**: Core HLD, topic docs for every area (auth, ledgers, trips, sync, budgets, backup, security)
- **[Deployment guide](docs/deployment.md)**: Build types, Firebase config, App Distribution, Play Console, CI/CD with GitHub Actions
- **[CI/CD workflows](.github/workflows/)**: Automated pipelines for testing, distribution and Play uploads
- **[Play Store assets](docs/store/listing.md)**: Store listing, data safety form, screenshots
- **[Store screenshots](docs/store/README.md)**: How to retake the Play Store screenshots on a device
- **[Store rendering](docs/store/src/README.md)**: How the Play Store images are built

## Build

Open this directory in Android Studio with Android SDK 35 and a compatible Gradle JDK, such as JDK 17. Sync Gradle, then run:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

The debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

**Run all tests:**

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

The instrumented tests require a device or emulator and use the custom Hilt runner `TrackerTestRunner`. **Warning:** `connectedDebugAndroidTest` uninstalls the app when it finishes, which wipes the dev app's local data on that device. To keep the data, install with `./gradlew :app:installDebug :app:installDebugAndroidTest` and run a class with `adb shell am instrument -w -e class com.sparkwave.walletatease.<TestClass> com.sparkwave.walletatease.dev.test/com.sparkwave.walletatease.TrackerTestRunner`.

**Build types:**

- **Debug:** application ID `com.sparkwave.walletatease.dev`, label "Wallet@Ease Dev", config `app/src/debug/google-services.json`
- **Release:** application ID `com.sparkwave.walletatease`, config `app/src/release/google-services.json`

## Distribution

See **[docs/deployment.md](docs/deployment.md)** for Firebase App Distribution setup, SHA registration, rules deployment, signing and Play Console checklist.
