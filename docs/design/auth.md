# Authentication, account binding and the Terms gate

Part of the [WalletIQ design](README.md). Related: [backup_restore.md](backup_restore.md) (rescue backup), [sync.md](sync.md) (account guard), [security.md](security.md) (legal pages). The skill `.claude/skills/walletiq-auth/SKILL.md` holds the hard rules checklist and points here.

## HLD

### Purpose

Decide who may see the device's data. One device is bound to one account; sign-in either unlocks that account's data, rebinds after the account was recreated, or starts a Switch account flow that makes the old data safe and wipes it. After unlock, each account accepts the current Terms & Conditions and Privacy Policy once.

| Item | Implementation |
|---|---|
| **Google** | Credential Manager (`CredentialManager.getCredential`, then `GoogleIdTokenCredential`) returns a Google ID token, then `FirebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken))`. Always verified. Provider constant `AccountBindingStore.PROVIDER_GOOGLE`. |
| **Email/password** | `createUserWithEmailAndPassword` (sign-up), `signInWithEmailAndPassword` (login), `sendEmailVerification`, `sendPasswordResetEmail` (`FirebaseGoogleAuthenticator`). `reloadUser()` reloads the user and, once verified, forces an ID token refresh (`getIdToken(true)`) so the rules see `email_verified`. Provider constant `AccountBindingStore.PROVIDER_EMAIL`. |
| **Binding** | `AccountBindingStore` (`app_lock`): salted SHA-256 of the uid and of the lowercased email, provider, masked email hint, `uid_hash6`, `file_tag`. One device, one account. |
| **Passcode and fingerprint** | `PinStore` (PBKDF2, salt). Unlock the bound account's local data **offline**. Only when bound and a PIN is set. Never remembered: the next launch asks again. |
| **Remembered session** | `checkRememberedSession`: unlocks at launch only when the Firebase uid matches the bound uid. A mismatched Firebase user is signed out. |
| **Terms gate** | After unlock, `SecureApp` shows `TermsAcceptanceScreen` until the account's `terms_accepted_version` reaches `LegalDocuments.VERSION`. |

`GoogleAuthenticator` (`feature/authentication/GoogleAuthenticator.kt`): `GoogleSignInResult`; `signIn`, `signInWithEmail(email, password, create)` for both sign-in and sign-up, `sendPasswordReset`, `sendEmailVerification`, `reloadUser`, `currentUid`, `authStateFlow`, `signOut`.

### Flow: from launch to the main shell

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph LAUNCH["LAUNCH"]
        direction TB
        L1["`**wipe_pending?**
        finish the wipe first`"]
        L2["`**Remembered session**
        uid equals bound uid`"]
        L1 --> L2
    end
    subgraph SIGNIN["SIGN-IN SCREEN"]
        direction TB
        S1["`**Passcode or fingerprint**
        offline, bound and PIN set`"]
        S2["`**Google or email**
        Firebase Auth`"]
        S3["`**decideAccount**
        Bind, Unlock, Rebind, Switch`"]
        S2 --> S3
        S1 ~~~ S2
    end
    subgraph SWITCH["SWITCH ACCOUNT"]
        direction TB
        W1["`**Owner check**
        device passcode`"]
        W2["`**Safety gate**
        sync clean or rescue verified`"]
        W3["`**Type ERASE**
        wipe, then bind new account`"]
        W1 --> W2
        W2 --> W3
    end
    subgraph GATE["AFTER UNLOCK"]
        direction TB
        G1["`**Terms gate**
        accepted version below current`"]
        G2["`**MainRoute**
        the app shell`"]
        G1 --> G2
    end
    LAUNCH --> SIGNIN
    SIGNIN --> SWITCH
    SWITCH --> GATE
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef sec fill:#fce4ec,stroke:#ad1457,color:#880e4f
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class L1,L2 inp
    class S1,S2,S3 calc
    class W1,W2,W3 sec
    class G1,G2 out
    style LAUNCH stroke:#1565c0
    style SIGNIN stroke:#616161
    style SWITCH stroke:#ad1457
    style GATE stroke:#e65100
```

A sign-in that unlocks the same account (Unlock, Bind, Rebind) goes straight to the Terms gate; only a different account goes through Switch account.

### Screens

- **Sign-in** (`SignInScreen`): choice, passcode, passcode tip, link confirm, verify email, wipe pending card.
- **Switch account** (`SwitchAccountScreen`): from/to hints, safety assessment, passcode step, rescue backup, typed `ERASE`.
- **Terms acceptance** (`TermsAcceptanceScreen`): title "Before You Continue", summary, links to both documents, agree checkbox, Continue (enabled only when checked), Sign out.

<img src="../images/signin.png" alt="Sign-in" width="30%">

*The sign-in screen with the email and password form, Forgot password and Create account*

<img src="../images/terms_acceptance.png" alt="Terms acceptance" width="30%">

*Terms acceptance gate with links to Privacy Policy and Terms & Conditions*

## LLD

### Classes and files

| Class | File |
|---|---|
| `SecureApp` (the gate composable) | `feature/authentication/SignInScreen.kt` |
| `SignInViewModel`, `SignInMode` | `feature/authentication/SignInViewModel.kt` |
| `decideAccount` | `feature/authentication/AccountDecision.kt` |
| `SwitchAccountScreen`, `SwitchState`, `SwitchOrigin` | `feature/authentication/SwitchAccountScreen.kt` |
| `GoogleAuthenticator`, `FirebaseGoogleAuthenticator` | `feature/authentication/GoogleAuthenticator.kt` |
| `AccountBindingStore` | `core/data/AccountBindingStore.kt` |
| `PinStore` | `core/data/SettingsRepository.kt` |
| `AccountDataEraser` | `core/data/account/AccountDataEraser.kt` |
| `BackupDataSafetyGate`, `SyncDataSafetyGate` | `core/data/account/` |
| `TermsAcceptanceStore` | `core/legal/TermsAcceptanceStore.kt` |
| `LegalDocuments`, `needsTermsAcceptance` | `core/legal/LegalDocuments.kt` |
| `TermsViewModel`, `TermsAcceptanceScreen`, `LegalDocumentScreen` | `feature/legal/` |
| Switch account entry from Settings | `feature/settings/sections/SecuritySection.kt` |

### Binding: one device, one account

The binding stores:

- a salted SHA-256 hash of the Firebase uid (`google_uid_hash`)
- a salted SHA-256 hash of the lowercased email (`email_hash`)
- the provider (`account_provider`: `google` or `password`)
- a masked email hint (`email_hint`, e.g. `sa•••@gmail.com`)
- a 6-character hex UID hash for file names (`uid_hash6`)
- an account tag for backup file names (`file_tag`, e.g. `santhana-k-3f9a1c`)

**Keys in `app_lock`:**

- Binding: `google_uid_salt`, `google_uid_hash`, `email_hash`, `email_hint`, `account_provider`, `uid_hash6`, `file_tag`
- `passcode_tip_shown` (the passcode tip was dismissed once)
- `switch_clearance` (Settings → Switch account saved data and signed out, so the rescue step can be skipped)
- `wipe_pending` (a wipe started but didn't finish, so it must resume at launch)
- `terms_accepted_version` (Int, the legal-document version this account accepted; written by `TermsAcceptanceStore`, read by the post-unlock Terms gate in `SecureApp`)
- PIN (`PinStore`): `hash`, `salt` (PBKDF2)

**Biometric flag:** `biometrics` in the `finance_preferences` file (`SettingsRepository`), not in `app_lock`. It defaults to on.

**What `unbind()` clears:** all binding keys and `passcode_tip_shown`, `switch_clearance` and `terms_accepted_version` (so a new account accepts the Terms again; `rebind()` keeps it), but **not** the PIN keys or `wipe_pending`.

**Order at the end of a wipe:** `AccountDataEraser.erase()` runs `unbind()` and then `clearWipePending()`. Only after `erase()` returns does `SignInViewModel.confirmErase()` call `link()` for the new account. So `wipe_pending` is cleared **before** the new account is bound, not together with it.

**Legacy bindings:** installs from before the email binding have `google_uid_hash` but no `email_hash`. `recordIdentity(uid, email)` backfills the email hash **only** when the uid matches, so the first sign-in after the update recovers the email identity if the user signs in as the same account. Otherwise the device treats the binding as incomplete and goes to SwitchAccount with a rescue backup.

### Unlock state machine

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
stateDiagram-v2
    [*] --> Launch
    Launch --> WipePending: wipe_pending is set
    WipePending --> WipePending: erase failed, retry offered
    WipePending --> Choice: erase finished, signed out
    Launch --> Unlocked: remembered session matches bound uid
    Launch --> Choice: otherwise
    Choice --> Passcode: passcode or fingerprint
    Passcode --> Unlocked: correct, offline
    Choice --> AccountSignIn: Google or email
    AccountSignIn --> PasscodeTip: Bind, first account on device
    AccountSignIn --> LinkConfirm: unbound device with a PIN
    AccountSignIn --> Unlocked: uid matches
    AccountSignIn --> Rebound: new uid, same verified email
    AccountSignIn --> VerifyEmail: new uid, same email, unverified
    AccountSignIn --> SwitchAccount: different account
    LinkConfirm --> Unlocked: correct PIN, link
    VerifyEmail --> Rebound: verified after reload
    Rebound --> Unlocked: data kept, ledger re-keyed
    PasscodeTip --> Unlocked: set PIN or skip
    SwitchAccount --> OwnerCheck: passcode set on device
    SwitchAccount --> SafetyGate: no passcode on device
    OwnerCheck --> SafetyGate: correct passcode
    SafetyGate --> Wipe: synced clean or rescue verified, ERASE typed
    SafetyGate --> Choice: cancel, signed out
    Wipe --> PasscodeTip: bind new account
    Unlocked --> Choice: sign out locks only
```

`SignInMode` (`SignInViewModel.kt`): `Choice`, `Passcode`, `PasscodeTip`, `LinkConfirm`, `Rebound`, `VerifyEmail`, `SwitchAccount`, `WipePending`. The Terms gate sits after `Unlocked` and is not a `SignInMode`.

### Quick unlock (passcode or biometric)

- **Offline.** A PIN or fingerprint unlocks the bound account's local data without calling Firebase. The session may have expired, but the data is still usable offline.
- **Availability:** only when the device is bound and a PIN is configured. Setting up a PIN requires a successful account sign-in first.
- **Never remembered.** WalletIQ itself never stores the Firebase session; Firebase keeps its own. That remembered Firebase session is the only thing that can unlock at launch, and only when its uid matches the bound uid (`checkRememberedSession`). A Firebase user that doesn't match is signed out. Otherwise the user sees the sign-in screen, and passcode/fingerprint is offered.
- **Create account** is never blocked. A new account on a bound device goes to SwitchAccount.
- **Sign out** (Settings, through `LocalSignOut`) only locks the app. The binding and the data stay.

### The `decideAccount` decision table

After a Google or email sign-in, `decideAccount(binding, result)` decides what happens next. It is a pure function.

| Bound? | PIN? | UID matches? | Email matches? | Email verified? | Decision |
|---|---|---|---|---|---|
| No | No | — | — | — | **Bind** |
| No | Yes | — | — | — | **LinkConfirm** (rule 9: legacy) |
| Yes | — | Yes | — | — | **Unlock** |
| Yes | — | No | Yes | Yes | **Rebind** |
| Yes | — | No | Yes | No | **VerifyEmail** |
| Yes | — | No | No | — | **SwitchAccount** |
| Yes | — | No | Yes (but no email in result) | — | **SwitchAccount** |

- **Rebind:** when a Firebase account is deleted and recreated, the new uid differs but the email is the same. If the email is verified, the device rebinds to the new uid and keeps its data. This protects against permanent lockout when a user recreates their account.
- **Why verification is required:** without it, an attacker could recreate an email/password account under the victim's email (Firebase allows this if the account is unverified or deleted) and take over the data. Google accounts are always verified. Email/password accounts show `VerifyEmail` mode, which prompts the user to click the Firebase link, then `reloadUser()` and try again.

### How sign-in events affect sync data

```mermaid
sequenceDiagram
    participant U as User
    participant V as SignInViewModel
    participant B as AccountBindingStore
    participant O as LedgerOwnership
    participant C as SyncController
    U->>V: sign in with Google or email
    V->>V: decideAccount
    alt Bind or Unlock
        V->>B: link uid, provider, email hash
        V->>O: postUnlock adopt uid
        Note over O: local-personal becomes uid, all rows dirty
    else Rebind
        V->>O: rebind old uid to new uid
        V->>B: rebind, PIN kept
        Note over O: personal ledger re-keyed and dirty
    else SwitchAccount
        V->>V: SwitchAccount flow
    end
    V-->>U: unlocked
    U->>C: later, any sync trigger
    C->>C: syncNow only if current uid matches binding and no wipe pending
```

| Event | Effect on synced data |
|---|---|
| **Account sign-in (Bind or Unlock)** | `adopt(uid)` re-keys `local-personal` to the uid; every row becomes dirty. Nothing is uploaded until sync is on. |
| **Rebind** (account deleted and recreated, same verified email) | `rebind(oldUid, newUid)` re-keys the personal ledger and marks it dirty. The next sync uploads it as a new `ledgers/<newUid>`. **Lost:** the old server copy (orphaned) and every shared or trip membership held by the old uid; the old uid stays in those ledgers' `memberUids`, and the user must be re-invited (which then hits L13 if an old invite exists). |
| **Passcode unlock with an expired session** | Local use works. If the remembered Firebase session is gone, `currentUid()` is null and `syncNow` fails `AccountMismatchException` (worker retries); with an expired token it fails "Sign in again to sync". |
| **Wrong account signed in** (during SwitchAccount) | `syncNow` refuses (`AccountMismatchException`) so the new account's discovery and membership checks never touch the old data. |
| **Sign out (Settings)** | Locks the app only. Binding, data and `sync_enabled` stay. With no Firebase user, sync refuses to run. |
| **Wipe** | See below. `sync_enabled` stays on (R3). |

### SwitchAccount: two entry paths

**SwitchAccount** is a full-screen flow that warns the user, makes the data safe, and wipes the device before binding the new account.

| Entry path | Where | Sequence | Note |
|---|---|---|---|
| **Settings → Switch account** (recommended) | `feature/settings/sections/SecuritySection.kt` | The old session is still live → assess safety (sync when on, otherwise the backup gate) → sign out → sign-in screen → new account signs in → wipe → bind | With sync off, the gate returns `BackupRequired` unless the device is untouched, so the user saves a rescue backup before continuing. |
| **Sign-in screen, different account** | The new account signed in through `AccountSignIn` mode | The old session is gone → the gate checks the data → if unsafe, show `BackupRequired` and explain "Use Settings → Switch account next time to sync first" | Firebase keeps one `currentUser`, so once a different account has signed in, the old session is replaced and sync can't run as the old account. |

```mermaid
sequenceDiagram
    participant U as User
    participant S as Settings
    participant G as SyncDataSafetyGate
    participant C as SyncController
    participant V as SignInViewModel
    participant E as AccountDataEraser
    U->>S: Switch account
    S->>G: assess
    alt sync on
        G->>C: syncNow, all ledgers
        C-->>G: result
        Note over G: Safe only if dirty count is 0 across all ledgers
    else sync off or sync failed
        G-->>S: BackupRequired, or NothingToLose for an untouched device
        U->>S: save rescue backup, verified by re-read
    end
    S->>S: set switch_clearance, sign out
    U->>V: sign in as the new account
    V->>U: warning and type ERASE
    V->>E: erase
    Note over E: wipe_pending, clearAll, finance prefs, places, PIN, unbind, clear wipe_pending
    V->>V: link the new account, postUnlock adopts local-personal
```

**Switch clearance flag:** when Settings → Switch account finishes the safety step, it sets `switch_clearance` in `app_lock`. The sign-in screen checks that flag: if set, the data is already safe (backed up or synced) and the user signed out deliberately, so the wipe can proceed without re-checking safety. The flag is removed by `unbind()` (inside the wipe) and by `clearSwitchClearance()`, which `SignInViewModel.unlock()` calls and which also runs when the app starts unlocked from a remembered session. Any way back into the bound account's data voids the clearance.

**`SyncDataSafetyGate.assess()`** (bound in `di/DataModule.kt`):

| Condition | Result |
|---|---|
| Sync off | delegate to `BackupDataSafetyGate` |
| `syncNow` fails with `AccountMismatchException` | `BackupRequired(AccountUnavailable)` |
| fails with "Network unavailable" or "offline" | `BackupRequired(Offline)` |
| fails with "Session expired" or "Sign in" | `BackupRequired(AccountUnavailable)` |
| any other failure (for example one shared ledger errored) | `BackupRequired(SyncUnavailable)` |
| success, dirty count across all ledgers is 0 | `Safe` |
| success, dirty rows left | `SyncRequired(count)` |

**`BackupDataSafetyGate.assess()`** (`core/data/account/BackupDataSafetyGate.kt`): `NothingToLose` only when the wipe would erase nothing: `LedgerRepository.isEmpty()` is true, there are no places, and `SettingsRepository.financeSnapshot()` equals `SettingsRepository.DEFAULT_FINANCE`. Anything else, or any failure while checking, is `BackupRequired(SyncUnavailable)`. Don't use `counts()` for this check. **Known gap (R2):** `LedgerStore.isEmpty()` checks only the **active** ledger (live entries, recurring rules, budgets and custom categories); it ignores other ledgers and built-in customisations (hidden, deleted, icon overrides).

**Owner check on the sign-in path (`SwitchState.ownerVerified`):** a newly signed-in account must not be able to export or erase the old account's data just by signing in. So the rescue backup (`canSaveRescue`) and Erase (`canErase`) need `ownerVerified`, except that Erase is allowed without it when the gate says `NothingToLose`.

- `ownerVerified` is true for the Settings origin and when `switch_clearance` is set.
- On the sign-in path with a passcode on the device, it starts false. The rescue step shows a passcode field (`switch_owner_pin_field`, button `switch_owner_pin_button`). `SignInViewModel.verifySwitchPin(pin)` checks it with `PinStore.verify` and sets `ownerVerified`, or shows `signin_error_incorrect_pin`.
- **Deliberate user decision (2026-12-25):** on the sign-in path with **no** passcode on the device, `ownerVerified` is true from the start, and the rescue backup works as normal (save, verify, then type ERASE). This means anyone holding an unlocked phone can save a backup of the WalletIQ data. Setting a passcode protects against that.

**UI:** `SwitchAccountScreen` shows the from/to email hints, the safety assessment, the passcode step when the owner isn't verified yet, a "Save rescue backup" button (disabled once verified), the typed `ERASE` confirmation field (enabled only when data is safe), and Cancel (hidden once the wipe starts). The Settings origin shows Continue instead of ERASE.

### Wipe order and the `wipe_pending` marker

When the user confirms the wipe, `AccountDataEraser.erase()` runs. **Before the wipe starts,** `markWipePending()` sets `wipe_pending` in `app_lock`. Then, in order (only step 1 is transactional; `LedgerRepository.eraseAll()` runs in one Room transaction; the SharedPreferences steps are separate writes, and `wipe_pending` covers a failure between them):

1. **Room tables** (`LedgerStore.clearAll`): hard-deletes all nine v12 tables (`entry_splits`, `entries`, `recurring`, `budgets`, `settlements`, `categories`, `ledger_members`, `ledgers`, `sync_state`), re-seeds an empty `local-personal` ledger and selects it as the active ledger. **Sync stays on:** neither `clearAll` nor `erase()` resets `sync_enabled` or cancels the sync jobs, so the next account starts with sync enabled (R3).
2. **`finance_preferences`** (`resetFinance`: currency, greeting name, default category, budget threshold, category colors and order, biometrics flag).
3. **`expense_places`** and their registered geofences (`places.removeAll`).
4. **PIN and binding:** `PinStore.clear()`, then `unbind()` (also removes `terms_accepted_version`), then `clearWipePending()`. The new account binds after `erase()` returns, and the user sets a new PIN from the passcode tip.

**Resume on failure (`SignInMode.WipePending`):** when `wipe_pending` is true at launch, the ViewModel starts in `WipePending` with `busy = true` and finishes the wipe before anything else. A remembered session never unlocks in this state.

- If the erase fails, the mode stays `WipePending`, `busy` goes false, and `signin_switch_error_erase` is shown. `SignInScreen` draws `WipePendingCard`: a spinner while busy, the error, and a "Try again" button (`retryPendingWipe()`). No sign-in options and no email card are shown.
- `unlock()` returns at once while `eraser.pending()` is true, so a biometric success can't unlock either. `enter`, `checkPin`, `showPasscode`, the Google and email sign-ins, `resetPassword` and `back` do nothing in `WipePending`.
- When the erase succeeds, the app signs out of Firebase and shows the normal sign-in choice.

This ensures that a device is never left in a half-wiped state where anyone could see fragments of the old account's data.

| Store | Cleared? | Why |
|---|---|---|
| Room: all nine v12 tables | Yes | Account data |
| `finance_preferences` (currency, greeting, default category, threshold, category colors/order, biometrics flag) | Yes | Account data |
| `expense_places` and their registered geofences | Yes | Account data (location) |
| `app_lock` PIN `hash`, `salt`, binding and `terms_accepted_version` | Removed, then the new account binds | New account, new PIN, new acceptance |
| `appearance` (theme/palette), DataStore `chart_display` | No | Device preference |
| `sync_prefs` `sync_enabled` | No | Gap R3 |

### Terms acceptance gate

- **Where:** `SecureApp`, after `state.unlocked`. It creates `TermsViewModel` (Hilt), calls `terms.refresh()` in a `LaunchedEffect` on every unlock (an erase or account switch may have cleared the version), and while `needsAcceptance` is true it shows `TermsAcceptanceScreen` and **returns before** `MainRoute`.
- **Decision:** `needsTermsAcceptance(acceptedVersion, LegalDocuments.VERSION)` is `acceptedVersion < currentVersion`; 0 means never accepted. Existing users see the gate once after updating.
- **Accept:** `TermsViewModel.accept()` → `TermsAcceptanceStore.accept(LegalDocuments.VERSION)`, written with `commit()` so it is on disk before the app opens past the gate.
- **Read the documents:** the screen's links set a saveable `legalDoc` URL and show `LegalDocumentScreen` over the gate; Back returns to the gate.
- **Sign out** on the gate calls `lock::signOut` (locks only).
- **Never touches the unlock state:** the gate reads and writes only `terms_accepted_version`; `SignInViewModel` doesn't know about it.
- **Re-prompt:** bump `LegalDocuments.VERSION` whenever the text changes. Switching the documents to remote URLs is described in [security.md](security.md#legal-pages).

### Hard rules (how to change auth safely)

- Never change the binding key schema or the `decideAccount` table without updating the tests first. These are security-critical.
- The PIN lives in `app_lock` next to the binding. `PinStore` manages it. Never clear the PIN outside `AccountDataEraser` or `PinStore.clear()`.
- The `wipe_pending` marker must be set before the wipe and cleared after. If a wipe fails, the marker stays set and the wipe resumes at launch.
- The new account is bound right after `erase()` returns, before the PIN setup. If the process dies between the erase and `link()`, the device is left erased and **unbound**, which is safe: the next sign-in binds like a fresh install.
- The `switch_clearance` flag is set by Settings → Switch account and removed by `unbind()` and by `unlock()` (`clearSwitchClearance()`).
- On the sign-in path, never let a newly signed-in account save a rescue backup or erase without `ownerVerified`.
- The Terms gate must not alter unlock state; `unbind()` clears `terms_accepted_version`, `rebind()` keeps it.
- Run `./gradlew :app:testDebugUnitTest` and the instrumented auth tests, and read the XML results ([testing.md](testing.md)).

### Tests that encode each rule

| Rule | Test class | Test method |
|---|---|---|
| Binding stores uid hash, email hash, hint and provider | `AccountBindingStoreDeviceTest` (androidTest) | `linkStoresEmailIdentity` |
| `rebind(uid, provider, email)` updates the uid but keeps the PIN | `AccountBindingStoreDeviceTest` (androidTest) | `rebindKeepsEmailAndPin` |
| `rebind` stores the new provider and commits | `AccountBindingStoreTest` | `rebindStoresNewProvider` |
| `unbind()` clears binding keys but keeps PIN and `wipe_pending` | `AccountBindingStoreDeviceTest` (androidTest) | `unbindKeepsPinKeysAndWipeMarker` |
| `unbind()` clears the Terms acceptance, `rebind()` keeps it | `AccountBindingStoreTest` | `unbindClearsTermsAcceptance`, `rebindKeepsTermsAcceptance` |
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
| Gate with sync: Safe only when nothing is dirty | `SyncDataSafetyGateTest` | |
| SwitchAccount: ERASE disabled until backup verified | `SwitchAccountScreenTest` (androidTest) | `eraseDisabledUntilBackupVerified` |
| SwitchAccount: wrong word keeps ERASE disabled | `SwitchAccountScreenTest` (androidTest) | `wrongWordKeepsEraseDisabled` |
| SwitchAccount: Cancel hidden after wipe started | `SwitchAccountScreenTest` (androidTest) | `cancelHiddenAfterWipeStarted` |
| SwitchAccount: Settings origin shows Continue, not ERASE | `SwitchAccountScreenTest` (androidTest) | `settingsOriginShowsContinueNotErase` |
| Wipe clears every Room table (including hidden categories and icons) and prefs but keeps appearance | `AccountDataEraserDeviceTest` (androidTest) | `erasesAccountDataButKeepsAppearance` |
| Eraser order and pending marker | `AccountDataEraserTest` | |
| Terms: accepted version below current needs acceptance | `LegalDocumentsTest` | |
| Terms store default 0, accept persists | `TermsAcceptanceStoreTest` | |
| Terms ViewModel refresh and accept | `TermsViewModelTest` | |
| Terms screen: Continue disabled until the box is checked | `TermsAcceptanceScreenTest` (androidTest) | |

### Known limitations

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R2** | High | The Switch account gate can call a non-empty device `NothingToLose`, because `isEmpty()` checks only the active ledger and ignores hidden or deleted built-ins and icon overrides. With an empty trip active and default preferences, a device holding a full personal ledger can be judged `NothingToLose`, and ERASE is then allowed without a backup. | `LedgerStore.isEmpty`, `BackupDataSafetyGate` | Count across all ledgers and include built-in customisations. |
| **R3** | Medium | Sync stays on across an account wipe. The next account starts with `sync_enabled = true`, skips the opt-in and merge question, and its first sync pushes fresh defaults over its own cloud built-ins (L6). | `AccountDataEraser.erase`, `LedgerStore.clearAll` | Call `syncController.disable()` and cancel work inside `erase()`. |

Tests that would pin these: `isEmpty` across all ledgers in the gate (R2); `erase()` disables sync (R3).
