# PSRP Expense Tracker

An offline personal finance app for Android 8.0 and newer, built with Kotlin, Jetpack Compose, Material 3, and SQLite.

## Screens

- **Home** shows month-to-month spending, cash flow, quick entry, an interactive spending donut, recent activity, and budget progress.
- **Transactions** supports search, expense and income entry, editing, duplicate review, and CSV export.
- **Calendar** shows daily expense totals and a selected day's transactions. Start an expense from any selected date.
- **Reports** offers one-, three-, six-, and twelve-month ranges, category distribution, monthly bars and trends, cash flow, budget versus actual, and the existing spending forecast.
- **Settings** groups appearance, security, data tools, budget and category management, recurring payments, and optional location reminders.

The currency preference changes formatting without converting stored amounts. Monetary values use integer cents. Currency, colors, ordering, and appearance preferences are local to the installation. A JSON backup contains transactions, budgets, recurring schedules, and category definitions. It is readable plaintext. Restoring it replaces the stored financial data.

## Existing installations

The application ID is unchanged. SQLite schema 9 adds a description to each transaction and an effective date for edited recurring schedules. Older rows retain their existing amounts, dates, descriptions in the notes field, and IDs. Backup format 8 supports the new fields and reads prior backup formats. Recurring payments post when the app returns to the foreground. Updating a schedule does not rewrite past payments. Category deletion offers reassignment when linked records exist.

PIN and biometric authentication use the existing local lock. Location reminders use Android location and notification permissions only when configured. Financial features work offline without an account, network permission, or bank synchronization.

## Build

Open this directory in Android Studio with Android SDK 35 and a compatible Gradle JDK, such as JDK 17. Sync Gradle. From PowerShell, run:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Launcher artwork

The adaptive icon combines a navy background layer with an original ImageGen wallet foreground. The bitmap is stored in `app/src/main/res/drawable-nodpi/wallet_icon_art.png`.
