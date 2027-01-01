# Wallet@Ease — Google Play Store Listing

All text and metadata for the Wallet@Ease listing on Google Play.

> **Before publishing:** replace every `{{CONTACT_EMAIL}}` with the developer support email. Play rejects a listing without a contact email.

| Section | Use it for |
|---|---|
| [Title](#title), [Short description](#short-description), [Full description](#full-description) | Paste into **Main store listing** |
| [Data Safety](#data-safety) | Answers for the **Data safety** form |
| [Assets](#assets) | Screenshots, feature graphic and icon |
| [Contact and support](#contact-and-support) | Store contact details and legal pages |

---

## Title

```
Wallet@Ease: Budget & Expenses
```

**Limit:** 30 · **Count:** 27 (`wc -m`)

---

## Short description

```
Track expenses, set budgets, split trips — your finances, your way.
```

**Limit:** 80 · **Count:** 67 (`wc -m`)

---

## Full description

```
Take control of your money with Wallet@Ease, an offline-first personal finance app built for privacy and flexibility. Track every expense, stay on budget, and share ledgers with family — all without ads or unnecessary data collection.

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
Set up place reminders so the app prompts you to log an expense when you arrive at a saved location (your location never leaves your device). Mark payments as recurring — daily, weekly, monthly, yearly and more — and Wallet@Ease tracks them automatically.

✓ Backup and restore
Export a full JSON backup of your active ledger or a CSV of any date range. Backups are yours to keep and restore whenever you need them.

✓ Passcode and biometric unlock
Protect your data with a passcode or fingerprint. Your finances stay private, even if someone else picks up your phone.

✓ No ads, no tracking, no selling your data
Wallet@Ease shows no ads and contains no advertising or analytics SDKs. Your financial data is not sold or shared with third parties. Only crash reports (device model, Android version, stack trace) are collected to fix bugs.

✓ Privacy you can trust
• Sign in with Google or email
• Finance data stays on your device unless you enable sync or join a shared ledger
• Place reminders use location on-device only; your location is never uploaded
• Cloud sync is optional and can be turned off anytime
• Clear transactions or delete whole ledgers anytime in Settings → Reset Data
• Delete your account and all cloud data on request

Wallet@Ease is built for people who want a powerful, private way to manage their money — without compromising on features or flexibility.

Download now and take your first step toward smarter spending.
```

**Limit:** 4000 · **Count:** 2568 (`wc -m`)

---

## Data Safety

Answers for Google Play's Data safety form. They match `app/src/main/assets/legal/privacy_policy.html`.

**Does your app collect or share any of the required user data types?** Yes.

### Summary

All four data types are **not shared**, **not sold** and **encrypted in transit**. Google Firebase processes them for Wallet@Ease as a service provider, which Play does not count as sharing.

| # | Data type | Purpose | Deletion |
|---|---|---|---|
| 1 | Personal info | Account management | On request |
| 2 | Financial info | App functionality | In the app (Reset Data), or on request |
| 3 | App info and performance | Analytics | On request |
| 4 | Device or other IDs | App functionality, Analytics | On request |

### 1. Personal info

| Data | Purpose | Details |
|---|---|---|
| Name | Account management | Display name from Google sign-in or email/password sign-in |
| Email address | Account management | Sign-in, verification, password reset, and invitations to shared ledgers and trips |
| User IDs | Account management | Firebase user ID (uid) for authentication and account binding |

- **Processed by:** Firebase Authentication and Cloud Firestore.
- **Can be deleted:** contact {{CONTACT_EMAIL}} to delete your account and all associated data.

### 2. Financial info

| Data | Purpose | Details |
|---|---|---|
| Other financial info | App functionality | Transactions, categories, budgets, ledgers and trips. Stored on the device, and in Cloud Firestore when cloud sync or shared ledgers and trips are used |

- **Processed by:** Cloud Firestore. Members of a shared ledger or trip see its data only because the user invited them.
- **Can be deleted:**
  - **In the app:** Settings → Data management → Reset Data.
    - **Soft Reset** removes transactions and settle-ups from the ledgers you own.
    - **Hard Reset** empties your Personal ledger, deletes the shared ledgers and trips you own for every member, and leaves the ones you joined.
    - With sync on, the deletions also reach the cloud copy.
  - **On request:** contact {{CONTACT_EMAIL}} to delete your account and all cloud data.
  - **On the device:** local data is deleted when you uninstall the app or switch accounts.

### 3. App info and performance

| Data | Purpose | Details |
|---|---|---|
| Crash logs | Analytics | Firebase Crashlytics collects device model, Android version, app version and stack trace when the app crashes or hits certain errors |
| Diagnostics | Analytics | The same data for non-fatal errors |

- **Processed by:** Firebase Crashlytics.
- **Can be deleted:** contact {{CONTACT_EMAIL}}.

### 4. Device or other IDs

| Data | Purpose | Details |
|---|---|---|
| Device or other IDs | App functionality, Analytics | The Crashlytics installation identifier, which groups crash reports from the same app install |

- **Processed by:** Firebase Crashlytics.
- **Can be deleted:** contact {{CONTACT_EMAIL}}.

### Data not collected: Location

Place reminders use precise location, but only on the device.

- Android notifies the app when you arrive at a saved place, so it can remind you to log an expense.
- Your location and saved places are never uploaded, synced or shared.
- You can revoke the location permission at any time in Android settings.

---

## Assets

Screenshots are 1080×1920 renders of portrait app captures (1080 px wide) with demo data.

### Phone screenshots

| # | File | Alt text |
|---|---|---|
| 1 | `screenshots/01_home.png` | See your month at a glance |
| 2 | `screenshots/02_budgets.png` | Budgets that keep you on track |
| 3 | `screenshots/03_reports.png` | Know where your money goes |
| 4 | `screenshots/04_calendar.png` | Every day, every expense |
| 5 | `screenshots/05_trips.png` | Split trips, settle up fairly |
| 6 | `screenshots/06_shared_sync.png` | Personal, shared and trip ledgers |

### Graphics

| Asset | File | Alt text |
|---|---|---|
| Feature graphic | `feature_graphic_1024x500.png` | Wallet@Ease brand lockup on gradient background |
| Hi-res icon | `icon_512.png` | Wallet@Ease app icon, 512×512 |

### Regenerating

- **Screenshots and feature graphic:** follow [README.md](README.md) (capture on a device) and [src/README.md](src/README.md) (render pipeline).
- **512×512 icon:** run the instrumented test `StoreArtworkCapture.icon512` (`app/src/androidTest/java/com/sparkwave/walletatease/StoreArtworkCapture.kt`) on the emulator, then pull the file:

  ```bash
  adb -s emulator-5554 pull /sdcard/Android/data/com.sparkwave.walletatease.dev/files/walletatease_store/icon_512.png docs/store/icon_512.png
  ```

---

## Contact and support

| Item | Where |
|---|---|
| Developer email | {{CONTACT_EMAIL}} |
| Privacy Policy | In the app at Settings → Privacy Policy, and `app/src/main/assets/legal/privacy_policy.html` |
| Terms & Conditions | In the app at Settings → Terms & Conditions, and `app/src/main/assets/legal/terms_and_conditions.html` |

---

**Last updated:** 2026-12-28 · **Play Console checklist:** [`docs/deployment.md`](../deployment.md)
