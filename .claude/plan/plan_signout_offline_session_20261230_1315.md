# Plan: Sign-out and the offline (passcode) session

Date: 2026-12-30 · Branch: `feature/onboarding` · Area: auth, sync, Settings

## 1. Reported scenario

Passcode set, signed in with Google, sync on.
1. Settings → Sign out.
2. Unlock again with the passcode.

Reported: (A) the Google account still looks active, (B) the ledgers are empty, (C) Sync now fails.

## 2. Findings (verified on the phone, RF8N704YYPA)

| # | Finding | Evidence | Verdict |
|---|---|---|---|
| A1 | Sign out does sign Firebase out. | `GoogleAuthenticator.signOut()` calls `auth.signOut()`; the Firebase auth store on the device is empty; logcat `RealtimeSyncCoordinator: auth state changed from <uid> to null`. | Works |
| A2 | Credential Manager state is never cleared. The next "Continue with Google" picks the same account silently (13:03:35 → signed in 13:03:38, no picker), so it feels like sign-out never happened. | `GoogleAuthenticator.kt:225` has no `clearCredentialState`. | **Bug** |
| A3 | After passcode unlock, Settings gives no sign that you are signed out: the Online sync switch still shows on (`sync_enabled=true`), nothing says "signed out". | `ProfileSection` just drops the email; sync row unchanged. | **UX gap** |
| B | Ledgers are empty because **Reset Data** ran on this device at 13:02, before the sign-out: 13:02:44 every entry tombstoned (Soft Reset), 13:02:56 budgets + recurring tombstoned and built-in categories restored (Hard Reset → Empty). All were synced (dirty = 0). Only the Personal ledger exists. Ledger lists are never filtered by uid (`LedgerStore.allLedgers`). | `expenses.db` timestamps, `updated_by` = bound uid. | **Not a sign-out bug** |
| C | Sync now fails with the generic "Sync failed. Try again later." The real reason is no Firebase user: `syncNow()` returns `AccountMismatchException` ("Signed-in account does not own this device's data"), which `SettingsViewModel.syncFailure` maps to the generic text. | logcat 13:07:32 `AccountMismatchException` at `SyncController.kt:281`. | **Bug (wrong message)** |

By design (keep): passcode / fingerprint unlock offline with **no Firebase session**. Data stays local; sync, invites, shared-ledger and trip online actions need a Firebase user.

## 3. Approaches

### Approach 1 — Keep the offline session, make it honest (recommended)
- `signOut()` also calls `CredentialManager.clearCredentialState()` (best-effort, fire-and-forget), so the next Google sign-in shows the account picker.
- `SyncController.syncNow()`: when `currentUid()` is null, fail with `"Not signed in"` before the account-match check; `SettingsViewModel.syncFailure` maps it to a new string "You're signed out. Sign in to sync." (`AccountMismatchException` keeps meaning "a different account").
- Settings shows the state: a "Signed out · working offline" line in the profile header when there is no Firebase user, and a **Sign in to sync** row in the sync area that locks the app to reach the sign-in screen (same as Sign out).
- Docs: new "Signed-out (offline) session" section in `docs/design/auth.md`.
- Pros: keeps the offline-unlock guarantee; small, low-risk. Cons: the user still has to understand two states (local unlock vs online sign-in), but the UI now says it.

### Approach 2 — Sign out disables passcode until the next online sign-in
- Pros: one simple state ("signed out = locked out until Google/email").
- Cons: breaks the hard rule "passcode and fingerprint unlock offline"; no offline access after a sign-out; more auth-table and test changes.

### Approach 3 — Passcode unlock tries to restore the Firebase session
- Not possible: after `auth.signOut()` the session token is gone; restoring needs a fresh interactive sign-in. Rejected.

## 4. Tasks (Approach 1)

1. `GoogleAuthenticator.signOut()`: clear Credential Manager state (coroutine on an app scope, errors swallowed and logged). Unit test via fake authenticator not needed; covered by code review.
2. `SyncController.syncNow()` / `enable()`: `currentUid() == null` → `Result.failure(Exception("Not signed in"))`. Test in `SyncControllerTest`.
3. `SettingsViewModel.syncFailure`: map `"Not signed in"` on Sync now to `settings_sync_error_signed_out_now`. Test in the Settings VM test.
4. Settings UI: signed-out line in `ProfileHeader`; "Sign in to sync" row (calls `LocalSignOut`). Strings in `strings.xml`. Compose test.
5. `docs/design/auth.md`: section "Sign out and the offline session" (what sign-out clears and keeps, what works offline, limits, how to get back online) + test table rows; `docs/design/sync.md` note on the signed-out error.
6. Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

## 5. Out of scope
- Background `SyncWorker` retrying while signed out (sync.md R5).
- Recovering the reset data: the deletions are already on the server; only a JSON backup can bring them back.

## 6. Follow-up (user request 13:20): tell the user which account their data syncs to

Gap: nothing in the UI says the Personal ledger is synced to the signed-in account. Note: only ledger data syncs; preferences, appearance, place reminders and the PIN stay on the device, so the wording must not claim "preferences are synced".

| Option | What the user sees | Effort |
|---|---|---|
| **A. Persistent status line (recommended with B)** | Under Online sync: "Synced to sa•••@gmail.com · 2 min ago" (masked `email_hint` from the binding). Ledger Details → Personal: "Backed up to sa•••@gmail.com". Signed out: "Sync paused · signed out". | Small: strings + `DataManagementSection` + Ledger Details |
| **B. One-time confirmation** | After the first successful sync of the Personal ledger for this account: snackbar/dialog "Your transactions, budgets and categories are now backed up to sa•••@gmail.com. Preferences stay on this device." Flag stored per uid hash. | Small–medium: flag in `app_lock`/sync prefs, MainRoute snackbar |
| C. Sync info sheet | Tap the status → sheet listing what syncs vs stays on device, account, last sync. | Medium |

Docs for the association, the move-to-a-different-account flow and this gap are in Task 3; the UI goes in a separate plan once an option is chosen.
