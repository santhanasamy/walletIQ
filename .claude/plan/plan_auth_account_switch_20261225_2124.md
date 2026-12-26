# Plan: Sign-in fix, account switching and rescue backup

- **Created:** 2026-12-25 21:24
- **Status:** Approved by user 2026-12-25 21:34 (includes the builder-check revisions: rules 8–9, and format 10 carrying the preferences and places).
- **Order:** Plan 1 of 3. It ships first.
  - Plan 2 (`plan_sync_connected_accounts_20261225_2124.md`) builds on it.
  - Plan 3 (`plan_trip_management_20261225_2124.md`) builds on Plan 2.

## 1. Why

The user can't get into the app right now:

1. **Deleted account.** The Firebase user was deleted in the console. Signing in with the same Google account gives "This google account isn't linked to WalletIQ".
2. **Different Google account.** It shows the same error.
3. **Create account.** It shows "This device is already linked to an account. Sign in with that account".

**Root cause:**
- `GoogleAccountStore` binds the device to a salted hash of the first account's Firebase uid, and nothing can ever unbind it.
- Firebase gives a deleted-then-recreated user a new uid, so the hash never matches again.
- `SignInViewModel.kt:135-137` and `:150` block sign-up whenever a link exists.
- `SignInViewModel.kt:366-374` signs out any account whose uid doesn't match.
- The only way out today is clearing app data in Android Settings, and that loses the ledger.

## 2. Goals, non-goals, anti-goals

**Goals**
- Sign-in options are **Google** or **Firebase email/password**.
- After the first sign-in, **passcode** and **fingerprint** unlock the bound account quickly, including offline when the session has expired.
- **Switching accounts is supported.** Before the wipe, the user is told clearly that the local data will be erased. They must make the data safe first:
  - **After Plan 2:** by syncing.
  - **Today, or whenever sync is impossible:** with a **rescue backup file**.
- **Same verified email, new uid** (the deleted-and-recreated account): the device rebinds to the new uid and keeps its data. No wipe.
- The auth architecture is documented as a project skill and referenced from `CLAUDE.md`.
- Backup and import logic is documented as a project skill, including the **file-name schema**.

**Non-goals**
- No sync. That's Plan 2.
- No multiple local profiles. The user chose wipe-on-switch over one database per account.
- No password reset UI beyond Firebase's standard reset email (a possible small follow-up).

**Anti-goals** (failure even if it "works")
- A new account seeing the previous account's ledger.
- Any path that wipes data before a backup has been written **and verified**.
- Any path that permanently locks the user out again.

## 3. Approaches considered

| # | Approach | Trade-off | Decision |
|---|---|---|---|
| A | **Wipe on account change, guarded by a data-safety gate.** The device stays bound to one account. A different account triggers the Switch-account flow: warn, make the data safe (sync or rescue backup), wipe, rebind. | Simple, one database. Data is safe because the gate is mandatory. | **Chosen by user.** |
| B | One Room database file per account (`ledger_<uidhash>.db`) | Nothing wiped and switching is instant. But it means multiple databases, per-account prefs and a harder migration. | Rejected by user. |
| C | A "Reset device" button on the sign-in screen that wipes and unbinds | Simplest, but it's a destructive shortcut with weak data safety. | Rejected. A is the safe version of this. |

## 4. Design (HLD)

### 4.1 Unlock state machine

```mermaid
stateDiagram-v2
    [*] --> Launch
    Launch --> Unlocked: remembered session matches bound uid
    Launch --> Locked: otherwise
    Locked --> QuickUnlock: passcode or fingerprint
    QuickUnlock --> Unlocked: correct, works offline
    Locked --> AccountSignIn: Google or email
    AccountSignIn --> Bind: device not bound yet
    AccountSignIn --> Unlocked: uid matches bound uid
    AccountSignIn --> Rebind: new uid, same verified email
    AccountSignIn --> SwitchAccount: different account
    Bind --> Unlocked
    Rebind --> Unlocked: data kept, uid updated
    SwitchAccount --> SafetyGate
    SafetyGate --> Wipe: data made safe
    SafetyGate --> Locked: user cancels, signed out
    Wipe --> Bind
    Unlocked --> Locked: sign out or app lock
```

**Rules:**
1. **Binding.** The device is bound to one account. `GoogleAccountStore` stores:
   - a salted `uid_hash`
   - **new:** a salted `email_hash` of the lowercased email
   - `provider`
   - **new:** `email_hint`, the masked email (e.g. `sa•••@gmail.com`), used for messages
2. **Remembered session at launch.** It unlocks only if the uid matches. A mismatched session signs out to Locked, but **never blocks** a later sign-in.
3. **Quick unlock (passcode or fingerprint).**
   - It unlocks the bound account's local data. No network is needed.
   - It's available only when the device is bound and a PIN is configured.
   - Setting up a PIN requires a successful account sign-in first (as today).
4. **Create account** is never blocked. A new account that signs up on a bound device goes to SwitchAccount like any other different account.
5. **Rebind.** This applies when the uid differs **and** `email_hash` matches **and** Firebase reports `isEmailVerified == true`. Google accounts are always verified; email/password accounts need verification.
   - The device rebinds to the new uid and keeps its data.
   - It shows "Your account was re-created. Your data on this device is kept."
   - **Why verification:** without it, anyone could recreate an unverified email/password account under the victim's email and take over the data.
   - **Existing installs:** today's bindings have no `email_hash`. The first sign-in after the update recovers it only if the uid still matches. The user's current deleted-account device therefore goes through SwitchAccount with a rescue backup, and is unblocked either way.
6. **SwitchAccount flow.** This is a full-screen page, not a dialog, because it's destructive.
   - **Header:** "This device has WalletIQ data for sa•••@gmail.com. Signing in as jo•••@gmail.com erases it from this device."
   - **Step 1, data-safety gate (§4.2).**
   - **Step 2:** the user types `ERASE` to confirm.
   - **Then:** wipe the Room tables and the per-account prefs, clear the PIN and fingerprint, bind the new account, and prompt to set up a passcode.
   - **Cancel** signs the new account out and returns to Locked. Nothing is changed.
7. **Sign out** (Settings) only locks the app. The binding and the data stay.
8. **Two ways into SwitchAccount.** This follows a builder-check finding: Firebase keeps one `currentUser`, so once a different account has signed in, the old session is gone and sync can't run as the old account.
   - **Settings → Account → Switch account** (new, the recommended path): starts while the **old** session is still live. Sequence: gate (Plan 2 runs sync here) → sign out → sign-in screen → bind the new account → wipe. Plan 1 uses the backup gate.
   - **Login screen, a different account signs in:** the old session is already gone.
     - Plan 2's gate returns `Safe` only if **no row is dirty**.
     - Otherwise it returns `BackupRequired` (rescue backup).
     - The screen explains: "Use Settings → Switch account next time to sync first."
9. **Legacy `LinkConfirm` mode is kept and folded into Bind.** This covers a device that isn't bound but has a PIN from an older install: the user confirms with that PIN, then the device is bound. The existing tests for it stay.

### 4.2 Data-safety gate (pluggable)

```kotlin
// core/domain/account/DataSafetyGate.kt
interface DataSafetyGate {
    /** What must happen before local data can be erased. */
    suspend fun assess(): SafetyAssessment
}
sealed interface SafetyAssessment {
    data object NothingToLose : SafetyAssessment          // empty ledger
    data object Safe : SafetyAssessment                   // e.g. fully synced (Plan 2)
    data class SyncRequired(val pending: Int) : SafetyAssessment   // Plan 2, online
    data class BackupRequired(val reason: Reason) : SafetyAssessment
}
```

- **Plan 1 ships `BackupDataSafetyGate`.** If the ledger isn't empty, it always returns `BackupRequired`.
- **Plan 2 adds `SyncDataSafetyGate`**, which runs sync first and falls back to `BackupRequired` in two cases:
  - offline with pending changes
  - the bound account can no longer sync (deleted, disabled, signed out remotely)
- **Hilt binds one implementation**, so no screen changes when Plan 2 lands.

### 4.3 Rescue backup: the last line of defence

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : Prepare"]
        direction TB
        A1["`**Build JSON**
        current backup format + meta block`"]
        A2["`**Suggest file name**
        walletiq_rescue_...`"]
        A1 --> A2
    end
    subgraph S2["2 : Save"]
        direction TB
        B1["`**User picks location**
        system file picker`"]
        B2["`**Write file**
        LedgerDocuments`"]
        B1 --> B2
    end
    subgraph S3["3 : Verify"]
        direction TB
        C1["`**Read file back**
        parse JSON`"]
        C2["`**Compare counts**
        entries, rules, budgets, categories`"]
        C1 --> C2
    end
    subgraph S4["4 : Unlock erase"]
        direction TB
        D1["`**Enable ERASE**
        only after verify passes`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4
    classDef step fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef check fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class A1,A2,B1,B2 step
    class C1,C2,D1 check
    style S1 stroke:#1565c0
    style S2 stroke:#1565c0
    style S3 stroke:#2e7d32
    style S4 stroke:#2e7d32
```

- **Same feature as Settings → Backup/Restore.** It's the same JSON, the same `LedgerStore.backup()` and the same restore path, so the account owner can import it later from Settings → Restore.
- **Format bump 9 → 10.** Format 10 adds two things, and restore accepts formats 1–10:
  - **Everything the wipe erases** (builder-check finding: format 9 left these out). A `preferences` object holds currency, greeting name, default category, budget threshold, `category_color:*` and `category_order`. A `places` array holds the place reminders: name, category, lat, lon and the home flag. Restore re-registers the geofences once location permission is granted.
  - **A top-level `meta` object.** Older files have none.

```json
"meta": {
  "app": "WalletIQ", "appVersion": "1.4.0", "kind": "rescue",
  "exportedAt": "2026-12-25T21:24:05-05:00",
  "account": { "emailHint": "sa•••@gmail.com", "uidHash6": "3f9a1c", "provider": "google" },
  "scope": "all",
  "counts": { "entries": 412, "rules": 6, "budgets": 14, "categories": 38 }
}
```

- **Importing another account's backup.** If `meta.account.uidHash6` doesn't match the signed-in account, the user sees a warning ("This backup belongs to sa•••@gmail.com. Import into your account?") and can still go ahead.
- **Verify failure** (file unreadable or counts differ): show an error and keep ERASE disabled. Retry is offered.

### 4.4 Backup file-name schema

Manual backups, rescue backups and the CSV export all use one schema.

```
walletiq_<kind>_<account>_<scope>_<yyyyMMdd-HHmm>_f<format>.<ext>
```

| Part | Rule | Example |
|---|---|---|
| `kind` | `backup` (manual), `rescue` (account switch), `transactions` (CSV) | `rescue` |
| `account` | Email local part, lowercased. Characters outside `[a-z0-9]` become `-`, runs of `-` collapse, cut to 20 chars. Then `-` and the first 6 hex chars of SHA-256(uid). Uses `account` if there's no email. | `santhana-k-3f9a1c` |
| `scope` | `all` for every ledger. Plan 2 adds a ledger slug such as `personal`, `household-home` or `trip-goa-2027`. | `all` |
| timestamp | Device local time | `20261225-2124` |
| `format` | Backup JSON format number. Omitted for CSV. | `f10` |
| `ext` | `json` or `csv` | `json` |

- **Example:** `walletiq_rescue_santhana-k-3f9a1c_all_20261225-2124_f10.json`.
- **Informational only.** Import trusts the embedded `meta`, never the file name, because users rename files.
- **Implementation:** one pure function, `BackupFileName.build(kind, account, scope, now, format)`, unit-tested and used by `MainRoute` in place of `"expense-backup-" + LocalDate.now()`.

### 4.5 What the wipe clears

| Store | Cleared? | Why |
|---|---|---|
| Room: all 8 tables | Yes | Account data |
| `finance_preferences` (currency, greeting, default category, threshold, category colors/order, biometrics flag) | Yes | Account data |
| `expense_places` and their registered geofences | Yes | Account data (location) |
| `app_lock` PIN hash, salt and binding | Replaced | New account and new PIN |
| `appearance` (theme/palette), DataStore `chart_display` | No | Device preference |

## 5. LLD: code changes

| Area | File | Change |
|---|---|---|
| Binding store | `core/data/GoogleAccountStore.kt` | Add `email_hash`, `email_hint`, `rebind(uid)`, `unbind()` and `matchesEmail(email)`. Rename the class to `AccountBindingStore`, keeping the `app_lock` file and its keys. |
| Authenticator | `feature/authentication/GoogleAuthenticator.kt` | `Success` also carries `email` and `emailVerified`. Add `sendEmailVerification()` and `reloadUser()`. |
| ViewModel | `feature/authentication/SignInViewModel.kt` | Remove the sign-up block (135-137, 150). Replace the mismatch branch (366-374) with a decision over Bind, Rebind and SwitchAccount (a pure function, `decideAccount(binding, result)`, unit-tested on its own). Add the `SwitchAccount` mode. |
| Switch UI | `feature/authentication/SwitchAccountScreen.kt` (new) | Full-screen warning, gate status, a "Save rescue backup" button, the typed `ERASE` field, Cancel. |
| Settings entry | `feature/settings/sections/` (account section) | New "Switch account" row. It starts the switch flow while the current session is still live (rule 8). |
| Gate | `core/domain/account/DataSafetyGate.kt` (new), `core/data/account/BackupDataSafetyGate.kt` (new) | As in §4.2. |
| Wipe | `core/data/account/AccountDataEraser.kt` (new) | Clears the stores in §4.5 in one place, Room inside a transaction. |
| Backup | `core/data/database/LedgerStore.kt`, `core/data/LedgerDocuments.kt`, `core/data/backup/BackupFileName.kt` (new), `core/data/backup/BackupVerifier.kt` (new) | Format 10 with `meta`, restore accepts 1–10, verify-by-reread. |
| Strings | `res/values/strings.xml` | `signin_switch_*`, `signin_rebind_*`, `backup_rescue_*` and `backup_meta_*` strings, with plurals for counts. |
| DI | `di/DataModule.kt` | `@Binds DataSafetyGate ← BackupDataSafetyGate` |

## 6. Tests

- **Unit, `SignInViewModelTest`.**
  - Update: `linkedDeviceCannotSwitchToSignUp`, `linkedDeviceRejectsSignUpWithoutCallingFirebase`, `otherAccountRejected` and `launchWithMismatchedSessionSignsOutAndStaysLocked`. These now expect SwitchAccount or Locked-but-not-blocked.
  - Add cases for: deleted-and-recreated with a verified email rebinds; an unverified email does **not** rebind; Cancel leaves the data and the binding alone; sign-up is allowed on a bound device; passcode unlocks offline.
- **Unit, `decideAccount`:** a decision table over (bound?, uid match, email match, verified).
- **Unit, `BackupFileName`:** sanitisation, length limits, no email, unusual characters (`+`, `.`, unicode).
- **Unit, backup:** format 10 round-trip, format 9 files still restore, and `meta` counts match.
- **Unit, `BackupVerifier`:** a truncated file fails, mismatched counts fail.
- **Instrumented:**
  - The SwitchAccount screen keeps ERASE disabled until the backup has been verified.
  - `AccountDataEraser` clears Room and the prefs but keeps `appearance`.

## 7. Documentation deliverables

1. **`.claude/skills/walletiq-auth/SKILL.md`.** The auth architecture:
   - providers, binding, the unlock state machine (Mermaid), quick unlock
   - the rebind and switch rules, the security reasoning, and the stores and keys
   - the tests that pin each rule
2. **`.claude/skills/walletiq-backup-restore/SKILL.md`.** Backup and import:
   - format history 1–10 (and Plan 2's 11), the `meta` block, restore semantics (full replace)
   - category mapping, the rescue flow, verify-by-reread
   - **the file-name schema**, and how to add a new format version safely
3. **`CLAUDE.md`.** Add short pointers under Architecture and Domain conventions:
   - "Auth: read the `walletiq-auth` skill before changing sign-in, binding, passcode or biometrics."
   - "Backup/restore: read the `walletiq-backup-restore` skill before changing backup JSON, restore or export file names."

## 8. Tasks (subagent-driven, one reviewer per task)

1. `BackupFileName` and its tests. Switch `MainRoute` to use it for backup and CSV.
2. Backup format 10 (`meta`), restore 1–10, `BackupVerifier`, tests.
3. `AccountBindingStore` (email hash, hint, rebind, unbind), tests.
4. Authenticator `email`/`emailVerified`, `decideAccount`, tests.
5. `DataSafetyGate`, `BackupDataSafetyGate`, `AccountDataEraser`, tests.
6. `SignInViewModel` rewiring and `SwitchAccountScreen` (+ previews, strings), tests.
7. Instrumented tests (Switch flow, eraser).
8. Skills `walletiq-auth` and `walletiq-backup-restore`, plus the `CLAUDE.md` pointers.
9. Whole-branch review, then `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

## 9. Open items for the builder (minor, builder's call)

- Exact wording of the strings. Keep it plain and non-technical.
- Whether the rescue step also offers "Share" (the Android share sheet) as a save target in addition to the file picker. The default is the file picker only.
