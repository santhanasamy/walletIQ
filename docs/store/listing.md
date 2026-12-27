# WalletIQ — Google Play Store Listing

This document contains all text and metadata for the WalletIQ listing on Google Play.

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
Create a shared ledger for household expenses, or start a trip ledger to split costs fairly among friends. Choose from five split modes (equal, by share, percentage, exact amounts, or custom per person), track who paid what, and settle up with built-in balance calculations.

✓ Smart reminders and recurring payments
Set up place reminders so the app prompts you to log an expense when you arrive at a saved location (your location never leaves your device). Mark payments as recurring — weekly, monthly, yearly — and WalletIQ tracks them automatically.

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
**Current count:** 2495 (verified with `wc -m`)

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

**Not shared with third parties.**  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}} to delete your account and all associated data.

#### 2. Financial info

**Collected:**
- **User payment info, purchase history, credit info, or other financial info:** App functionality. Transactions, categories, budgets, ledgers, and trips are stored locally and, when cloud sync or shared ledgers/trips are used, in Cloud Firestore.

**Not shared with third parties.**  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}} to delete your account and all cloud data. Local data is deleted when you uninstall the app or switch accounts.

#### 3. App info and performance

**Collected:**
- **Crash logs:** Analytics. Firebase Crashlytics collects device model, Android version, app version, stack trace, and a Crashlytics installation identifier when the app crashes or hits certain errors.
- **Diagnostics:** Analytics. Similar data collected for non-fatal errors.

**Shared with Firebase (Google):** Crash reports are processed by Google Firebase.  
**Not sold.**  
**Encrypted in transit.**  
**Can be deleted:** Contact {{CONTACT_EMAIL}}.

### Data not collected

#### Location

**Not collected.**

Place reminders use precise location, but only on your device. Android notifies the app when you arrive at a saved place so it can remind you to log an expense. Your location and saved places are never uploaded, synced, or shared. You can revoke the location permission at any time in Android settings.

---

## Assets

The following assets are required for the Play Store listing. Screenshots are taken from the WalletIQ app running on a Pixel 6 emulator with demo data seeded.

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

**To regenerate assets:** see `docs/store/src/README.md` for instructions on re-rendering the feature graphic and icon from source.

---

## Contact and support

- **Developer email:** {{CONTACT_EMAIL}}
- **Privacy Policy:** Included in the app at Settings › Privacy Policy and in `app/src/main/assets/legal/privacy_policy.html`.
- **Terms & Conditions:** Included in the app at Settings › Terms & Conditions and in `app/src/main/assets/legal/terms_and_conditions.html`.

---

**Last updated:** 2026-12-26  
**For deployment:** See `docs/deployment.md` for the full Play Console checklist.
