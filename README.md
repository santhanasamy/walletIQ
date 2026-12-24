# PSRP Expense Tracker

An offline personal finance app for Android 8.0 and newer, built with Kotlin, Jetpack Compose, Material 3, and SQLite.

## Screens

- **Home** shows month-to-month spending, cash flow, quick entry, an interactive spending donut, recent activity, and budget progress.
- **Transactions** supports search, expense and income entry, editing, duplicate review, and CSV export.
- **Calendar** shows daily expense totals and a selected day's transactions. Start an expense from any selected date.
- **Reports** offers one-, three-, six-, and twelve-month ranges, category distribution, monthly bars and trends, cash flow, budget versus actual, and the existing spending forecast.
- **Budget** sets monthly limits that repeat every month. A limit is set either on a category or, for categories with subcategories, on each subcategory individually; spending booked directly to such a parent counts under its *Other* subcategory.
- **Settings** groups appearance, security, data tools, budget and category management, recurring payments, and optional location reminders.

Built-in categories, their subcategories, icons, and default emoji are defined in `app/src/main/assets/categories.json`. Edit that file to change the built-in list. The names are stored with each transaction and budget, so don't rename an existing entry: records keep the old name and lose its built-in icon.

The currency preference changes formatting without converting stored amounts. Monetary values use integer cents. Currency, colors, ordering, and appearance preferences are local to the installation. A JSON backup contains transactions, budgets, recurring schedules, and category definitions. It is readable plaintext. Restoring it replaces the stored financial data.

## Authentication

Sign in with a passcode or with Google. Google sign-in uses Firebase Authentication to confirm your identity only. Your finance data never leaves the device. Google sign-in needs internet. Passcode login works offline.

Firebase Authentication keeps a user record (email, name, photo and uid) in the developer's Firebase project. Your finance data is not part of it.

The first Google account you link is the only one that can unlock WalletIQ. A different account is refused. The only way to change the linked account is to clear the app's data.

If a passcode already exists when you first sign in with Google, WalletIQ asks for the passcode once to confirm the link.

If you linked Google but never set a passcode, "Passcode login" asks you to sign in with Google first, then lets you set one. You can also set a passcode from Settings, under Security.

A Google sign-in is remembered until you tap "Sign out" in Settings → Security. After a successful Google sign-in, the app opens straight to the home screen on subsequent launches. Passcode and biometric unlocks are not remembered, so the app still asks for the passcode every time if you don't use Google.

While a Google session is remembered, anyone holding your unlocked phone can open WalletIQ without the account picker or your passcode. Tap "Sign out" in Settings → Security before handing the phone over, and use a device screen lock. Google sign-in confirms which Google account is on the phone using Google's account picker; it does not ask for your Google password.

## Existing installations

The application ID is unchanged. SQLite schema 9 adds a description to each transaction and an effective date for edited recurring schedules. Older rows retain their existing amounts, dates, descriptions in the notes field, and IDs. Backup format 8 supports the new fields and reads prior backup formats. Recurring payments post when the app returns to the foreground. Updating a schedule does not rewrite past payments. Category deletion offers reassignment when linked records exist.

**Development builds:** This build changed the database schema without a version bump (the project is in development). Any device with an earlier build must uninstall the app or clear its data before installing, otherwise it crashes on launch.

Existing installations keep their PIN, now behind "Passcode login" on the sign-in screen. PIN and biometric authentication use the existing local lock. Location reminders use Android location and notification permissions only when configured. Financial features work offline. Bank synchronization is not supported.

## Build

Open this directory in Android Studio with Android SDK 35 and a compatible Gradle JDK, such as JDK 17. Sync Gradle. From PowerShell, run:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Build types and Firebase

WalletIQ has two build types:

- **Debug** builds use application ID `com.app.walletiq.dev` and are labeled "WalletIQ Dev". They can be installed alongside the release build. Configuration: `app/src/debug/google-services.json`.
- **Release** builds use application ID `com.app.walletiq`. Configuration: `app/src/release/google-services.json`.

Crash reports (stack traces, device model, OS and app version) are sent to Firebase Crashlytics. No finance data is included.

Release builds need a release signing key, which is not configured in this repository. The release key's SHA-1 must be registered in Firebase before Google sign-in works in release builds.

## Google sign-in setup

To enable Google sign-in, Firebase must be configured for each build type. This is typically done once per Firebase project (dev and prod).

**Per Firebase project setup:**

1. Create or choose a Firebase project (separate projects for dev and prod are recommended).
2. Add an Android app:
   - For debug: use package `com.app.walletiq.dev`
   - For release: use package `com.app.walletiq`
3. Add the SHA-1 and SHA-256 of the signing key:
   - For debug: use the debug keystore (`~/.android/debug.keystore` on macOS/Linux, `%USERPROFILE%\.android\debug.keystore` on Windows)
   - For release: use your release signing key (not configured in this repository)
   - Run `./gradlew signingReport` to print the SHA-1 and SHA-256 values
4. Under Authentication, then Sign-in method, enable **Google**.
5. Enable **Crashlytics** in the Firebase console.
6. Download `google-services.json` **after** completing the above steps:
   - For debug builds: save to `app/src/debug/google-services.json`
   - For release builds: save to `app/src/release/google-services.json`

A file downloaded before enabling the Google provider has no web client ID, and the Google button stays disabled. Without any config file, the build still passes and the sign-in screen shows "Google sign-in not configured".

## Distributing test builds

Firebase App Distribution sends debug and release builds to testers via email or the Firebase tester app.

**One-time setup, per Firebase project:**

1. Open App Distribution in the Firebase console and accept the terms.
2. Create a tester group with the alias `qa` and add testers.
3. In Google Cloud, go to IAM, then Service accounts, and create a service account with the **Firebase App Distribution Admin** role. Download the JSON key to a path outside this repository.
4. Add `firebase.distribution.credentials=/absolute/path/key.json` to `local.properties`. On CI, set the `FIREBASE_DISTRIBUTION_CREDENTIALS` environment variable to the key path instead.

**Tester groups:**

Builds go to the `qa` group by default. To send to several groups, list their aliases in `local.properties`, separated by commas with no spaces:

```properties
firebase.distribution.groups=qa,beta,internal-testers
```

- Use each group's **alias**, not its display name. The alias is shown under the group name in Firebase console, App Distribution, Testers & Groups.
- Every listed group must exist. If one is missing, the upload fails with `[404] Requested entity was not found`.

To override the groups for a single upload, or to send to individual testers, pass them on the command line:

```bash
./gradlew assembleDebug appDistributionUploadDebug --groups="qa,beta"
./gradlew assembleDebug appDistributionUploadDebug --testers="a@example.com,b@example.com"
```

**Each upload:**

1. Edit `distribution/release-notes.txt` with a description of this build.
2. Bump `versionCode` in `app/build.gradle.kts`, if needed.
3. Run `./gradlew assembleDebug appDistributionUploadDebug`.

Release builds cannot be uploaded until a release signing configuration exists, because App Distribution rejects unsigned APKs.

**Troubleshooting:**

| Error | Cause and fix |
|---|---|
| `Could not find credentials` | No service account key is configured. Set `firebase.distribution.credentials` in `local.properties` or the `FIREBASE_DISTRIBUTION_CREDENTIALS` environment variable. |
| `[404] Requested entity was not found` when adding testers or groups | A group alias in `firebase.distribution.groups` (default `qa`) does not exist. Create the group or correct the alias. |
| `403` or permission denied | The service account lacks the **Firebase App Distribution Admin** role, or belongs to a different Firebase project. |

## Launcher artwork

The adaptive icon combines a navy background layer with an original ImageGen wallet foreground. The bitmap is stored in `app/src/main/res/drawable-nodpi/wallet_icon_art.png`.
