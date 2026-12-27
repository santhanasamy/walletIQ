# WalletIQ — Google Play Store Listing

This document contains all text and metadata for the WalletIQ listing on Google Play.

> **Placeholder to fill before publishing:** `{{CONTACT_EMAIL}}` (Data Safety and Contact sections) stands for the developer support email. Replace every occurrence before you paste this text into the Play Console; Play rejects a listing without a contact email.

---

## Title

```
WalletIQ: Budget & Expenses
```

**Character limit:** 30  
**Current count:** 27 (verified with `wc -m`)

---

## Short description

```
Track expenses, set budgets, split trips — your finances, your way.
```

**Character limit:** 80  
**Current count:** 67 (verified with `wc -m`)

---

## Full description

```
Take control of your money with WalletIQ, an offline-first personal finance app built for privacy and flexibility. Track every expense, stay on budget, and share ledgers with family — all without ads or unnecessary data collection.

✓ Your finances, offline by default
All your transactions, categories, and budgets stay on your device. Turn on cloud sync only when you want to restore data across devices or share a ledger with others.

✓ See where your money goes
• Home: your month at a glance, with spending, income, and budget progress
• Transactions: filter by date range and export to CSV
• Calendar: every day, every expense, in one scrollable view
• Reports: spending breakdown by category, with charts and insights
• Budget: set category budgets and get alerts when you're close to the limit

✓ Shared ledgers and trip splits
Create a shared ledger for household expenses, or start a trip ledger to split costs fairly among friends. Choose from four split modes (equal, exact amounts, percentages or shares), track who paid what, and settle up with built-in balance calculations.

✓ Smart reminders and recurring payments
Set up place reminders so the app prompts you to log an expense when you arrive at a saved location (your location never leaves your device). Mark payments as recurring — daily, weekly, monthly, yearly and more — and WalletIQ tracks them automatically.

✓ Backup and restore
Export a full JSON backup of your active ledger or a CSV of any date range. Backups are yours to keep and restore whenever you need them.

✓ Passcode and biometric unlock
Protect your data with a passcode or fingerprint. Your finances stay private, even if someone else picks up your phone.

✓ No ads, no tracking, no selling your data
WalletIQ shows no ads and contains no advertising or analytics SDKs. Your financial data is not sold or shared with third parties. Only crash reports (device model, Android version, stack trace) are collected to fix bugs.

✓ Privacy you can trust
• Sign in with Google or email
• Finance data stays on your device unless you enable sync or join a shared ledger
• Place reminders use location on-device only; your location is never uploaded
• Cloud sync is optional and can be turned off anytime
• Delete your account and all cloud data on request

WalletIQ is built for people who want a powerful, private way to manage their money — without compromising on features or flexibility.

Download now and take your first step toward smarter spending.
```

**Character limit:** 4000  
**Current count:** 2490 (verified with `wc -m`)

---

## Data Safety

Google Play's Data Safety section requires answers to these questions. The answers below match `app/src/main/assets/legal/privacy_policy.html`.

### Does your app collect or share any of the required user data types?

**Yes.**

### Data collected

#### 1. Personal info

**Collected:**
- **Name:** Account management. User's display name from Google sign-in or email/password sign-in.
- **Email address:** Account management. Used for sign-in, verification, password reset, and invitations to shared ledgers and trips.
- **User IDs:** Account management. Firebase user ID (uid) for authentication and account binding.

**Not shared.** Firebase Authentication and Cloud Firestore process this data for WalletIQ as Google service providers, which Play does not count as sharing.  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}} to delete your account and all associated data.

#### 2. Financial info

**Collected:**
- **Other financial info:** App functionality. Transactions, categories, budgets, ledgers, and trips are stored locally and, when cloud sync or shared ledgers/trips are used, in Cloud Firestore.

**Not shared.** Cloud Firestore stores this data for WalletIQ as a Google service provider; members of a shared ledger or trip see it only because the user invited them.  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}} to delete your account and all cloud data. Local data is deleted when you uninstall the app or switch accounts.

#### 3. App info and performance

**Collected:**
- **Crash logs:** Analytics. Firebase Crashlytics collects device model, Android version, app version and stack trace when the app crashes or hits certain errors.
- **Diagnostics:** Analytics. Similar data collected for non-fatal errors.

**Not shared.** Google Firebase processes crash reports for WalletIQ as a service provider.  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}}.

#### 4. Device or other IDs

**Collected:**
- **Device or other IDs:** App functionality, Analytics. The Crashlytics installation identifier, which groups crash reports from the same app install.

**Not shared.** Google Firebase processes it for WalletIQ as a service provider.  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}}.

### Data not collected

#### Location

**Not collected.**

Place reminders use precise location, but only on your device. Android notifies the app when you arrive at a saved place so it can remind you to log an expense. Your location and saved places are never uploaded, synced, or shared. You can revoke the location permission at any time in Android settings.

---

## Assets

The following assets are required for the Play Store listing. Screenshots are taken from the WalletIQ app running on an Android emulator at 1080×1920 with demo data seeded.

| Asset | File | Description / Alt text |
|---|---|---|
| **Screenshots** (Phone) | | |
| 1 | `screenshots/01_home.png` | See your month at a glance |
| 2 | `screenshots/02_budgets.png` | Budgets that keep you on track |
| 3 | `screenshots/03_reports.png` | Know where your money goes |
| 4 | `screenshots/04_calendar.png` | Every day, every expense |
| 5 | `screenshots/05_trips.png` | Split trips, settle up fairly |
| 6 | `screenshots/06_shared_sync.png` | Share a ledger, sync everywhere |
| **Feature Graphic** | `feature_graphic_1024x500.png` | WalletIQ brand lockup on gradient background |
| **Hi-res Icon** | `icon_512.png` | WalletIQ app icon, 512×512 |

**To regenerate assets:** `docs/store/src/README.md` explains how to re-render the screenshots and the feature graphic. The 512×512 icon comes from the instrumented test `StoreArtworkCapture.icon512` (`app/src/androidTest/java/com/app/walletiq/StoreArtworkCapture.kt`); run it on the emulator, then pull the file with `adb -s emulator-5554 pull /sdcard/Android/data/com.app.walletiq.dev/files/walletiq_store/icon_512.png docs/store/icon_512.png`.

---

## Contact and support

- **Developer email:** {{CONTACT_EMAIL}}
- **Privacy Policy:** Included in the app at Settings › Privacy Policy and in `app/src/main/assets/legal/privacy_policy.html`.
- **Terms & Conditions:** Included in the app at Settings › Terms & Conditions and in `app/src/main/assets/legal/terms_and_conditions.html`.

---

**Last updated:** 2026-12-26  
**For deployment:** See `docs/deployment.md` for the full Play Console checklist.
