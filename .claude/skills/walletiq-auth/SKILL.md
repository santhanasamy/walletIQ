---
name: walletiq-auth
description: WalletIQ authentication architecture. Use before any change that touches sign-in, account binding, passcode, biometric unlock, account switching, the unlock state machine, GoogleAuthenticator, SignInViewModel, AccountBindingStore, PinStore, the SwitchAccount flow, data wipes, the app_lock SharedPreferences, or the decideAccount decision table.
---

# WalletIQ authentication architecture

Describes the **current** behavior (updated 2026-12-25). Paths are relative to `app/src/main/java/com/app/walletiq/`.

## 1. Providers and sign-in methods

WalletIQ supports two Firebase Auth providers:

| Provider | Implementation | Identifier constant |
|---|---|---|
| **Google** | Credential Manager (`CredentialManager.getCredential`, then `GoogleIdTokenCredential`) signs in and returns a Google ID token. That token is passed to `FirebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken))`. | `AccountBindingStore.PROVIDER_GOOGLE` |
| **Email/password** | Firebase `createUserWithEmailAndPassword` for sign-up, `signInWithEmailAndPassword` for login, `sendEmailVerification`, and `sendPasswordResetEmail`. | `AccountBindingStore.PROVIDER_EMAIL` |

- **Email verification:** Google accounts are always verified. Email/password accounts need the user to click the Firebase verification link. `GoogleAuthenticator.reloadUser()` refreshes `isEmailVerified`.
- Implemented in `feature/authentication/GoogleAuthenticator.kt` (`GoogleSignInResult`; `GoogleAuthenticator.signIn`, `signInWithEmail(email, password, create)` for both sign-in and sign-up, `sendPasswordReset`, `sendEmailVerification`, `reloadUser`, `currentUid`, `signOut`).

## 2. Binding: one device, one account

A device is **bound** to one account. The binding stores:
- a salted SHA-256 hash of the Firebase uid (`google_uid_hash`)
- a salted SHA-256 hash of the lowercased email (`email_hash`)
- the provider (`account_provider`: `google` or `password`)
- a masked email hint (`email_hint`, e.g. `sa•••@gmail.com`)
- a 6-character hex UID hash for file names (`uid_hash6`)
- an account tag for backup file names (`file_tag`, e.g. `santhana-k-3f9a1c`)

**Store:** `core/data/AccountBindingStore.kt` (`app_lock` SharedPreferences file, the same file that holds the PIN).

**Keys:** the binding uses these keys in `app_lock`:
- `google_uid_salt`, `google_uid_hash`, `email_hash`, `email_hint`, `account_provider`, `uid_hash6`, `file_tag`
- `passcode_tip_shown` (the passcode tip was dismissed once)
- `switch_clearance` (Settings → Switch account saved data and signed out, so the rescue step can be skipped)
- `wipe_pending` (a wipe started but didn't finish, so it must resume at launch)

**PinStore keys** (also in `app_lock`, `core/data/SettingsRepository.kt`):
- `hash`, `salt` (the PIN, PBKDF2)

**Biometric flag:** `biometrics` in the `finance_preferences` file (`SettingsRepository`), not in `app_lock`. It defaults to on.

**What `unbind()` clears:** all binding keys and `passcode_tip_shown` and `switch_clearance`, but **not** the PIN keys or `wipe_pending`.

**Order at the end of a wipe:** `AccountDataEraser.erase()` runs `unbind()` and then `clearWipePending()`. Only after `erase()` returns does `SignInViewModel.confirmErase()` call `link()` for the new account. So `wipe_pending` is cleared **before** the new account is bound, not together with it.

**Legacy bindings:** installs from before this change have `google_uid_hash` but no `email_hash`. `recordIdentity(uid, email)` backfills the email hash **only** when the uid matches, so the first sign-in after the update recovers the email identity if the user signs in as the same account. Otherwise the device treats the binding as incomplete and goes to SwitchAccount with a rescue backup.

## 3. Unlock state machine

```mermaid
stateDiagram-v2
    [*] --> Launch
    Launch --> WipePending: wipe_pending is set
    WipePending --> WipePending: erase failed, retry
    WipePending --> Locked: erase finished
    Launch --> Unlocked: remembered session matches bound uid
    Launch --> Locked: otherwise
    Locked --> QuickUnlock: passcode or fingerprint
    QuickUnlock --> Unlocked: correct, works offline
    Locked --> AccountSignIn: Google or email
    AccountSignIn --> Bind: device not bound yet
    AccountSignIn --> LinkConfirm: device not bound, PIN exists (rule 9)
    AccountSignIn --> Unlocked: uid matches bound uid
    AccountSignIn --> Rebound: new uid, same verified email
    AccountSignIn --> VerifyEmail: new uid, same email, not verified
    AccountSignIn --> SwitchAccount: different account
    Bind --> Unlocked
    LinkConfirm --> Unlocked: correct PIN
    Rebound --> Unlocked: data kept, uid updated
    VerifyEmail --> Rebound: after verification
    SwitchAccount --> OwnerCheck: passcode set on device
    SwitchAccount --> SafetyGate: no passcode on device
    OwnerCheck --> SafetyGate: correct passcode
    SafetyGate --> Wipe: data made safe
    SafetyGate --> Locked: user cancels, signed out
    Wipe --> Bind
    Unlocked --> Locked: sign out or app lock
```

**Implementation:** `feature/authentication/SignInViewModel.kt` (`SignInMode` enum), `feature/authentication/AccountDecision.kt` (`decideAccount`).

## 4. Quick unlock (passcode or biometric)

- **Offline.** A PIN or fingerprint unlocks the bound account's local data without calling Firebase. The session may have expired, but the data is still usable offline.
- **Availability:** only when the device is bound and a PIN is configured. Setting up a PIN requires a successful account sign-in first.
- **Never remembered.** A PIN or fingerprint unlock is never remembered: the next launch asks again. WalletIQ itself never stores the Firebase session; Firebase keeps its own. That remembered Firebase session is the only thing that can unlock at launch, and only when Google is linked and its uid matches the bound uid (`checkRememberedSession`). A Firebase user that doesn't match is signed out. Otherwise the user sees the sign-in screen, and passcode/fingerprint is offered.

## 5. The `decideAccount` decision table

After a Google or email sign-in, `decideAccount(binding, result)` decides what happens next. It is a pure function, unit-tested in `AccountDecisionTest.kt`.

| Bound? | PIN? | UID matches? | Email matches? | Email verified? | Decision |
|---|---|---|---|---|---|
| No | No | — | — | — | **Bind** |
| No | Yes | — | — | — | **LinkConfirm** (rule 9: legacy) |
| Yes | — | Yes | — | — | **Unlock** |
| Yes | — | No | Yes | Yes | **Rebind** |
| Yes | — | No | Yes | No | **VerifyEmail** |
| Yes | — | No | No | — | **SwitchAccount** |
| Yes | — | No | Yes (but no email in result) | — | **SwitchAccount** |

**Rebind:** when a Firebase account is deleted and recreated, the new uid differs but the email is the same. If the email is verified, the device rebinds to the new uid and keeps its data. This protects against permanent lockout when a user recreates their account.

**Why verification is required:** without it, an attacker could recreate an email/password account under the victim's email (Firebase allows this if the account is unverified or deleted) and take over the data. Google accounts are always verified. Email/password accounts show `VerifyEmail` mode, which prompts the user to click the Firebase link, then `reloadUser()` and try again.

## 6. SwitchAccount: two entry paths

**SwitchAccount** is a full-screen flow that warns the user, makes the data safe, and wipes the device before binding the new account.

| Entry path | Where | Sequence | Note |
|---|---|---|---|
| **Settings → Switch account** (recommended) | `feature/settings/sections/SecuritySection.kt` | The old session is still live → assess safety (Plan 2 runs sync here, Plan 1 uses the backup gate) → sign out → sign-in screen → new account signs in → wipe → bind | **Plan 1 behavior:** the gate returns `BackupRequired` unless the device is untouched (see the gate rule below), so the user saves a rescue backup before continuing. |
| **Sign-in screen, different account** | The new account signed in through `AccountSignIn` mode | The old session is gone → the gate checks if any row is dirty (Plan 2) or if the ledger is non-empty (Plan 1) → if unsafe, show `BackupRequired` and explain "Use Settings → Switch account next time to sync first" | Firebase keeps one `currentUser`, so once a different account has signed in, the old session is replaced and sync (Plan 2) can't run as the old account. |

**Switch clearance flag:** when Settings → Switch account finishes the safety step, it sets `switch_clearance` in `app_lock`. The sign-in screen checks that flag: if set, the data is already safe (backed up or synced) and the user signed out deliberately, so the wipe can proceed without re-checking safety. The flag is removed by `unbind()` (inside the wipe) and by `clearSwitchClearance()`, which `SignInViewModel.unlock()` calls and which also runs when the app starts unlocked from a remembered session. Any way back into the bound account's data voids the clearance.

**Safety gate rule (Plan 1, `core/data/account/BackupDataSafetyGate.kt`):** the gate says `NothingToLose` only when the wipe would erase nothing: `LedgerRepository.isEmpty()` is true (every one of the 8 Room tables is empty, including `hidden_categories`, `deleted_categories` and `category_icons`, which the backup counts skip), there are no places, and `SettingsRepository.financeSnapshot()` equals `SettingsRepository.DEFAULT_FINANCE`. Anything else, or any failure while checking, is `BackupRequired`.

**Owner check on the sign-in path (`SwitchState.ownerVerified`):** a newly signed-in account must not be able to export or erase the old account's data just by signing in. So the rescue backup (`canSaveRescue`) and Erase (`canErase`) need `ownerVerified`, except that Erase is allowed without it when the gate says `NothingToLose`.
- `ownerVerified` is true for the Settings origin and when `switch_clearance` is set.
- On the sign-in path with a passcode on the device, it starts false. The rescue step shows a passcode field (`switch_owner_pin_field`, button `switch_owner_pin_button`). `SignInViewModel.verifySwitchPin(pin)` checks it with `PinStore.verify` and sets `ownerVerified`, or shows `signin_error_incorrect_pin`.
- **Deliberate user decision (2026-12-25):** on the sign-in path with **no** passcode on the device, `ownerVerified` is true from the start, and the rescue backup works as normal (save, verify, then type ERASE). This means anyone holding an unlocked phone can save a backup of the WalletIQ data. Setting a passcode protects against that.

**UI:** `feature/authentication/SwitchAccountScreen.kt` (`SwitchState`, `SwitchOrigin` enum). Shows the from/to email hints, the safety assessment, the passcode step when the owner isn't verified yet, a "Save rescue backup" button (disabled once verified), the typed `ERASE` confirmation field (enabled only when data is safe), and Cancel (hidden once the wipe starts).

## 7. Wipe order and the `wipe_pending` marker

When the user confirms the wipe, `AccountDataEraser.erase()` is called. It clears the stores in this order. Only step 1 is transactional (`LedgerRepository.eraseAll()` runs in one Room transaction); the SharedPreferences steps after it are separate writes, and `wipe_pending` covers a failure between them:

1. **Room tables** (8 tables: entries, budgets, recurring, recurring_occurrences, custom_categories, hidden_categories, deleted_categories, category_icons).
2. **`finance_preferences`** (currency, greeting name, default category, budget threshold, category colors and order, biometrics flag).
3. **`expense_places`** and their registered geofences.
4. **PIN and binding:** `PinStore.clear()`, then `unbind()`, then `clearWipePending()`. The new account binds after `erase()` returns, and the user sets a new PIN from the passcode tip.

**Before the wipe starts,** `markWipePending()` is called, which sets `wipe_pending` in `app_lock`. **After the wipe completes,** `clearWipePending()` clears it.

**Resume on failure (`SignInMode.WipePending`):** when `wipe_pending` is true at launch, the ViewModel starts in `WipePending` with `busy = true` and finishes the wipe before anything else. A remembered session never unlocks in this state.
- If the erase fails, the mode stays `WipePending`, `busy` goes false, and `signin_switch_error_erase` is shown. `SignInScreen` draws `WipePendingCard`: a spinner while busy, the error, and a "Try again" button (`retryPendingWipe()`). No sign-in options and no email card are shown.
- `unlock()` returns at once while `eraser.pending()` is true, so a biometric success can't unlock either. `enter`, `checkPin`, `showPasscode`, the Google and email sign-ins, `resetPassword` and `back` do nothing in `WipePending`.
- When the erase succeeds, the app signs out of Firebase and shows the normal sign-in choice.

This ensures that a device is never left in a half-wiped state where anyone could see fragments of the old account's data.

**What is kept:** `appearance` (theme, palette) and DataStore `chart_display` preferences. These are device settings, not account data.

| Store | Cleared? | Why |
|---|---|---|
| Room: all 8 tables | Yes | Account data |
| `finance_preferences` (currency, greeting, default category, threshold, category colors/order, biometrics flag) | Yes | Account data |
| `expense_places` and their registered geofences | Yes | Account data (location) |
| `app_lock` PIN `hash`, `salt` and binding | Removed, then the new account binds | New account and new PIN |
| `appearance` (theme/palette), DataStore `chart_display` | No | Device preference |

**Implementation:** `core/data/account/AccountDataEraser.kt`.

## 8. Tests that encode each rule

| Rule | Test class | Test method |
|---|---|---|
| Binding stores uid hash, email hash, hint and provider | `AccountBindingStoreDeviceTest` (androidTest) | `linkStoresEmailIdentity` |
| `rebind(uid, provider, email)` updates the uid but keeps the PIN | `AccountBindingStoreDeviceTest` (androidTest) | `rebindKeepsEmailAndPin` |
| `rebind` stores the new provider and commits | `AccountBindingStoreTest` | `rebindStoresNewProvider` |
| `unbind()` clears binding keys but keeps PIN and `wipe_pending` | `AccountBindingStoreDeviceTest` (androidTest) | `unbindKeepsPinKeysAndWipeMarker` |
| Legacy binding backfills email only on uid match | `AccountBindingStoreDeviceTest` (androidTest) | `legacyBindingBackfillsOnlyOnUidMatch` |
| Legacy backfill also stores `uid_hash6` | `AccountBindingStoreTest` | `recordIdentityBackfillsUidHash6` |
| Unbound device without PIN → Bind | `AccountDecisionTest` | `unboundWithoutPinBinds` |
| Unbound device with PIN → LinkConfirm (rule 9) | `AccountDecisionTest` | `unboundWithPinNeedsLinkConfirm` |
| UID matches → Unlock | `AccountDecisionTest` | `sameUidUnlocks` |
| Email matches and verified → Rebind | `AccountDecisionTest` | `verifiedEmailMatchRebinds` |
| Email matches but not verified → VerifyEmail | `AccountDecisionTest` | `unverifiedEmailMatchNeverRebinds` |
| Different account → SwitchAccount | `AccountDecisionTest` | `differentAccountSwitches` |
| No email on mismatch → SwitchAccount | `AccountDecisionTest` | `noEmailOnBoundMismatchSwitches` |
| First Google sign-in without PIN shows passcode tip | `SignInViewModelTest` | `firstGoogleSignInWithoutPinShowsTip` |
| First Google sign-in with PIN requires LinkConfirm | `SignInViewModelTest` | `firstGoogleSignInWithPinRequiresLinkConfirm` |
| Same account unlocks | `SignInViewModelTest` | `sameAccountUnlocks` |
| Other account goes to SwitchAccount | `SignInViewModelTest` | `otherAccountGoesToSwitchAccount` |
| LinkConfirm: correct PIN links and unlocks | `SignInViewModelTest` | `linkConfirmCorrectPinLinksAndUnlocks` |
| LinkConfirm: wrong PIN does not link | `SignInViewModelTest` | `linkConfirmWrongPinDoesNotLink` |
| LinkConfirm: back discards pending link | `SignInViewModelTest` | `linkConfirmBackDiscardsPendingLink` |
| Launch with matching session starts unlocked | `SignInViewModelTest` | `launchWithMatchingSessionStartsUnlocked` |
| Passcode unlocks offline | `SignInViewModelTest` | `existingPinStillUnlocks`, `correctPinUnlockCompletesWithoutSelfCancel` |
| Wrong PIN keeps passcode mode | `SignInViewModelTest` | `wrongPinKeepsPasscodeMode` |
| Sign-in path rescue needs the device passcode | `SignInViewModelTest` | `loginPathRescueRequiresDevicePin` |
| No passcode on device: rescue allowed without proof (user decision) | `SignInViewModelTest` | `loginPathWithoutPinAllowsRescueWithoutProof` |
| `ownerVerified` gates rescue and Erase (Erase allowed for NothingToLose) | `SwitchStateTest` | `rescueNeedsOwnerVerified`, `eraseNeedsOwnerVerifiedUnlessNothingToLose` |
| Passcode field shown before the rescue button | `SwitchAccountScreenTest` (androidTest) | `loginPathAsksForPasscodeBeforeRescue` |
| Failed pending wipe blocks PIN, biometric and sign-in | `SignInViewModelTest` | `launchWithPendingWipeFailureBlocksPinBiometricAndSignIn` |
| Retry finishes the pending wipe | `SignInViewModelTest` | `retryPendingWipeSucceedsThenShowsChoice` |
| Gate: NothingToLose only for an untouched device | `BackupDataSafetyGateTest` | `hiddenCategoryNeedsBackup`, `iconOverrideNeedsBackup`, `changedPreferencesNeedBackup`, `placesAloneNeedBackup` |
| SwitchAccount: ERASE disabled until backup verified | `SwitchAccountScreenTest` (androidTest) | `eraseDisabledUntilBackupVerified` |
| SwitchAccount: wrong word keeps ERASE disabled | `SwitchAccountScreenTest` (androidTest) | `wrongWordKeepsEraseDisabled` |
| SwitchAccount: Cancel hidden after wipe started | `SwitchAccountScreenTest` (androidTest) | `cancelHiddenAfterWipeStarted` |
| SwitchAccount: Settings origin shows Continue, not ERASE | `SwitchAccountScreenTest` (androidTest) | `settingsOriginShowsContinueNotErase` |
| Wipe clears every Room table (including hidden categories and icons) and prefs but keeps appearance | `AccountDataEraserDeviceTest` (androidTest) | `erasesAccountDataButKeepsAppearance` |

## 9. How to change auth logic safely

- [ ] Read this skill before touching sign-in, binding, passcode, biometric, switching, or wipes.
- [ ] Never change the binding key schema or the `decideAccount` table without updating the tests first. These are security-critical.
- [ ] The PIN lives in `app_lock` next to the binding. `PinStore.kt` manages it. Never clear the PIN outside `AccountDataEraser` or `PinStore.clear()`.
- [ ] The `wipe_pending` marker must be set before the wipe and cleared after. If a wipe fails, the marker stays set and the wipe resumes at launch.
- [ ] The new account is bound right after `erase()` returns, before the PIN setup. If the process dies between the erase and `link()`, the device is left erased and **unbound**, which is safe: the next sign-in binds like a fresh install.
- [ ] The `switch_clearance` flag is set by Settings → Switch account and removed by `unbind()` and by `unlock()` (`clearSwitchClearance()`). It tells the sign-in screen that the data is already safe.
- [ ] On the sign-in path, never let a newly signed-in account save a rescue backup or erase without `ownerVerified` (see section 6).
- [ ] Run `./gradlew :app:testDebugUnitTest` (all unit tests including `SignInViewModelTest`, `AccountDecisionTest`, `AccountBindingStoreTest`) and `:app:connectedDebugAndroidTest` (the instrumented tests including `SwitchAccountScreenTest`, `AccountDataEraserDeviceTest`, `AccountBindingStoreDeviceTest`). Check the XML results in `app/build/outputs/androidTest-results/connected/`; "BUILD SUCCESSFUL" alone is not enough.
- [ ] Update this skill when the behavior changes.
