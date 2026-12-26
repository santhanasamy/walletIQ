---
name: walletiq-auth
description: WalletIQ authentication architecture. Use before any change that touches sign-in, account binding, passcode, biometric unlock, account switching, the unlock state machine, GoogleAuthenticator, SignInViewModel, AccountBindingStore, PinStore, the SwitchAccount flow, data wipes, the app_lock SharedPreferences, or the decideAccount decision table.
---

# WalletIQ authentication

Guards who may see the device's data: one device bound to one account, offline passcode unlock, rebind, Switch account with a safe wipe, and the one-time Terms gate after unlock.

**Read first:** `docs/design/auth.md` (binding keys, unlock state machine, `decideAccount` table, Switch account, wipe order, Terms gate, test table). Related: `docs/design/backup_restore.md` (rescue backup), `docs/design/sync.md` (account guard in `syncNow`).

## Hard rules

- [ ] Never change the binding key schema (`app_lock` keys) or the `decideAccount` table without updating the tests first. These are security-critical.
- [ ] Rebind only when the email matches **and** is verified; an unverified match goes to `VerifyEmail`. Google accounts are always verified.
- [ ] Passcode and fingerprint unlock offline, only when bound and a PIN is set, and are never remembered. Only a remembered Firebase session whose uid equals the bound uid unlocks at launch; a mismatched session is signed out.
- [ ] The PIN lives in `app_lock` next to the binding (`PinStore`). Never clear it outside `AccountDataEraser` or `PinStore.clear()`.
- [ ] `unbind()` clears the binding keys, `passcode_tip_shown`, `switch_clearance` and `terms_accepted_version`, never the PIN keys or `wipe_pending`. `rebind()` keeps `terms_accepted_version`.
- [ ] `wipe_pending` is set before the wipe and cleared after it (after `unbind()`). A failed wipe leaves it set; launch resumes the wipe in `WipePending`, where nothing unlocks.
- [ ] Wipe order: `markWipePending`, `LedgerRepository.eraseAll()` (all nine v12 tables, re-seed `local-personal`), `resetFinance`, places and geofences, `PinStore.clear()`, `unbind()`, `clearWipePending()`. Keep `appearance` and `chart_display`.
- [ ] The new account is bound right after `erase()` returns, before PIN setup. Dying in between leaves the device erased and unbound, which is safe.
- [ ] `switch_clearance` is set by Settings → Switch account and removed by `unbind()` and by `unlock()` (`clearSwitchClearance()`).
- [ ] On the sign-in path, never let a newly signed-in account save a rescue backup or erase without `ownerVerified` (Erase is allowed for `NothingToLose`). With no passcode on the device, `ownerVerified` starts true (deliberate user decision).
- [ ] `BackupDataSafetyGate` says `NothingToLose` only when `isEmpty()`, no places and default finance preferences; anything else or any failure is `BackupRequired`. Don't use `counts()`. `SyncDataSafetyGate` says `Safe` only when no dirty rows remain across all ledgers.
- [ ] Sign out only locks; the binding and data stay. Create account is never blocked.
- [ ] The Terms gate sits after unlock in `SecureApp`, reads and writes only `terms_accepted_version`, and never changes the `SignInViewModel` state. Bump `LegalDocuments.VERSION` when the legal text changes.
- [ ] Known gaps, don't rely on them: `isEmpty()` checks only the active ledger (R2); `erase()` leaves sync on (R3).

## Tests that encode the rules

- Unit: `AccountDecisionTest`, `SignInViewModelTest`, `SwitchStateTest`, `AccountBindingStoreTest`, `AccountDataEraserTest`, `BackupDataSafetyGateTest`, `SyncDataSafetyGateTest`, `TermsAcceptanceStoreTest`, `TermsViewModelTest`, `LegalDocumentsTest`.
- Instrumented: `AccountBindingStoreDeviceTest`, `AccountDataEraserDeviceTest`, `SwitchAccountScreenTest`, `TermsAcceptanceScreenTest`.
- Run `./gradlew :app:testDebugUnitTest` and the instrumented tests; read the XML results in `app/build/outputs/androidTest-results/connected/` ("BUILD SUCCESSFUL" alone is not enough).

## Keep the doc current

Update `docs/design/auth.md` (and its test table) in the same change whenever auth behaviour changes.
