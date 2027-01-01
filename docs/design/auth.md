# Authentication, account binding and the Terms gate

Part of the [Wallet@Ease design](README.md). Related: [backup_restore.md](backup_restore.md) (rescue backup), [sync.md](sync.md) (account guard), [security.md](security.md) (legal pages). The skill `.claude/skills/walletiq-auth/SKILL.md` holds the hard rules checklist and points here.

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
        G2["`**Onboarding**
        one-time intro screens`"]
        G3["`**Account-link notice**
        S1, once per bound account`"]
        G4["`**MainRoute**
        the app shell`"]
        G1 --> G2
        G2 --> G3
        G3 --> G4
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
    class G1,G2,G3,G4 out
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
| `AccountNoticeStore`, `SharedPrefsAccountNoticeStore` | `core/data/account/AccountNoticeStore.kt` |
| `PinStore` | `core/data/SettingsRepository.kt` |
| `AccountDataEraser` | `core/data/account/AccountDataEraser.kt` |
| `BackupDataSafetyGate`, `SyncDataSafetyGate` | `core/data/account/` |
| `TermsAcceptanceStore` | `core/legal/TermsAcceptanceStore.kt` |
| `LegalDocuments`, `needsTermsAcceptance` | `core/legal/LegalDocuments.kt` |
| `TermsViewModel`, `TermsAcceptanceScreen`, `LegalDocumentScreen` | `feature/legal/` |
| `AccountNoticeViewModel`, `AccountLinkNoticeScreen`, `FirstSyncDialog` | `feature/accountlink/` |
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
- **Never remembered.** Wallet@Ease itself never stores the Firebase session; Firebase keeps its own. That remembered Firebase session is the only thing that can unlock at launch, and only when its uid matches the bound uid (`checkRememberedSession`). A Firebase user that doesn't match is signed out. Otherwise the user sees the sign-in screen, and passcode/fingerprint is offered.
- **Create account** is never blocked. A new account on a bound device goes to SwitchAccount.
- **Sign out** (Settings, through `LocalSignOut`) only locks the app. The binding and the data stay. While the app is locked, `SecureApp` resets navigation (`LedgerViewModel.navigate(0)`), so the next unlock always opens Home. What a passcode unlock after sign-out can and can't do is in [Sign out and the offline session](#sign-out-and-the-offline-session).

### Sign out and the offline session

**Two separate things.** Wallet@Ease keeps two kinds of "signed in" apart:

| | **Local unlock** | **Online session** |
|---|---|---|
| What it is | The app is open on this device's data (`SignInState.unlocked`) | A Firebase user exists (`GoogleAuthenticator.currentUid() != null`) |
| Opened by | Passcode, fingerprint, a remembered Firebase session, or an account sign-in | An account sign-in (Google or email), or a remembered Firebase session at launch |
| Needed for | Reading and changing local data | Sync, invites, creating shared ledgers and trips, and the other online collaboration actions |

A passcode or fingerprint unlock never creates an online session: `checkPin` calls `unlock()` directly and never touches Firebase. So after a sign-out, a passcode unlock opens an **offline session**: the data is all there, but nothing can reach the cloud until the user signs in with an account again. Without a PIN (the passcode tip was skipped) there is no offline session; the user must sign in with the account.

**What Sign out clears** (`SignInViewModel.signOut()` → `GoogleAuthenticator.signOut()`):

- the Firebase session (`FirebaseAuth.signOut()`);
- Credential Manager's saved account choice (`clearCredentialState`, fire-and-forget on an IO scope; a failure is only logged), so the next Google sign-in shows the account picker instead of signing straight back in;
- in-flight sign-in, switch and passcode jobs;
- the realtime listeners: `RealtimeSyncCoordinator` sees `authStateFlow()` emit null and stops (it is active only while a user is signed in).

**What Sign out keeps:** the binding (`app_lock`), the PIN, all local data (Room, preferences, places), `sync_enabled`, the active ledger (`active_ledger` file) and the Terms acceptance. Navigation resets to Home while the app is locked.

**What works in the offline session** (passcode unlock after a sign-out, or any unlock while no Firebase user exists):

| Feature | Behaviour while signed out |
|---|---|
| Add, edit, delete transactions; budgets, categories, recurring rules | Work. Rows are written locally with `dirty = 1` and wait for the next sync. `updated_by` is stored empty (`LedgerStore.currentUid()` falls back to `""`). |
| Home, Transactions, Calendar, Reports, Budget | Work (local reads). |
| Backup, Restore, Export CSV | Work. They are local; the backup's `meta.account` and file name come from the binding, not from Firebase. |
| Settings → Online sync | The switch still shows its saved state. While sync is on, the hint "Sync is paused while you're signed out. Your changes stay on this device and sync when you sign in again." shows. Signed out, the **Sync now** row and status line are hidden and a **Sign in to sync** row is shown instead (with sync on or off). Turning sync on fails "Not signed in" → "Sign in with your account to turn on online sync." |
| Sync now | `SyncController.syncNow()` fails `"Not signed in"` before the account-match check, and Settings maps it to "You're signed out. Sign in to sync." (`ledger_sync_error_signed_out_now`). With the row hidden, this shows only when the session is lost after the Settings profile was read. |
| Background sync (`SyncWorker`) | Each run fails "Not signed in" and is retried with backoff (falls in the "anything else" row, [sync.md](sync.md) R5). Nothing is pushed or pulled. |
| Realtime sync | Off: the coordinator needs a signed-in user. |
| Profile header | Shows "Signed out · Working offline" instead of the email (`LocalProfile` is null). |
| Shared ledgers and trips | Viewable and editable locally; edits sync later. The viewer guard (`isActiveLedgerReadOnly`) is off while no uid exists, so a viewer can edit locally; the server rejects those rows on the next sync and they are quarantined ([sync_failures_recovery.md](sync_failures_recovery.md)). |
| Invites (Home banner, accept, decline, send) | Not available. `CollaborationViewModel` shows no pending invites without a uid, and `FirestoreCollaborationService` returns "Not signed in" for invite, decline and the other online actions. |
| Create a shared ledger or trip | Fails "Not signed in" (`createLedger`). How the dialog shows it: not verified. With sync off the create actions are disabled anyway. |
| Connected accounts (Settings page 5): rename, edit, archive, remove member, leave, delete | Fail "Not signed in" (each `FirestoreCollaborationService` call checks the uid first). |
| Reset Data: soft reset, Empty Personal | Work (local writes). Signed out, only Personal is listed for soft reset (`ResetPlanner.softTargets`). |
| Reset Data: Delete and Leave | Do not work. Signed out, ownership can't be matched, so shared ledgers and trips are listed as **Leave**; Leave needs a signed-in user and ends as a generic failure (offline ends as "Try again when online"). |
| Switch account | Starts. With sync on, the safety step's `syncNow` fails "Not signed in", so the gate asks for a rescue backup (`BackupRequired(AccountUnavailable)`); with sync off it uses the backup gate as usual. |

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
stateDiagram-v2
    [*] --> UnlockedOnline: remembered session matches bound uid
    UnlockedOnline --> Locked: Sign out
    Locked --> UnlockedOffline: passcode or fingerprint
    UnlockedOffline --> Locked: Sign in to sync, or Sign out
    Locked --> UnlockedOnline: sign in with the bound account
    Locked --> SwitchAccount: sign in with a different account
    UnlockedOnline: Unlocked, online
    UnlockedOffline: Unlocked, offline
    Locked: Locked, sign-in screen
    SwitchAccount: Switch account
```

**How to get back online.** Settings → Data Management → **Sign in to sync** (or Settings → Sign out; both call `LocalSignOut`, which locks the app) → sign in with the **bound** account (Google or email) → `decideAccount` returns Unlock → `postUnlock` → unlocked online. The realtime coordinator starts again (it requests one sync at once while the app is in the foreground), and the waiting dirty rows are pushed.

#### Is my Personal ledger still tied to my account?

Yes. Signing out doesn't change who the Personal ledger belongs to.

- **The binding ties the device to one account.** `AccountBindingStore` (`app_lock`) keeps a salted hash of the uid, a salted hash of the lowercased email, the provider, `email_hint`, `uid_hash6` and `file_tag`. It survives sign-out.
- **The Personal ledger id becomes the Firebase uid.** Before the first account sign-in (a fresh install, or right after a wipe) the row is `local-personal`. `LedgerOwnership.adopt(uid)` re-keys it to the uid at the first account sign-in (`SignInViewModel.postUnlock`) and when sync is turned on (`SyncController.enable`). It also sets `owner_uid` to the uid. A passcode or fingerprint unlock never adopts. The app can't be unlocked before a first account sign-in (passcode needs a binding), so in practice the id is the uid from the first sign-in on.
- **The cloud copy belongs to that Firebase account.** It lives at `ledgers/{uid}`. The rules allow creating a PERSONAL ledger only when the document id equals `request.auth.uid` and `memberUids == [request.auth.uid]`, and keep it single-member. The email is only how the user signs in to that uid.
- **Offline edits catch up.** Edits made in the offline session are stored with `dirty = 1` and pushed on the next sync after signing in with the **same** account.
- **A different account never gets the data.** Signing in with a different email goes to Switch account (warn, sync or rescue backup, type `ERASE`, wipe), never to a silent merge. **Rebind** is the one exception: same verified email, new uid (account deleted and recreated) keeps the data and re-keys the ledger to the new uid.

**What syncs and what stays on the device:**

| Synced to the account (Firestore, per ledger) | Device only |
|---|---|
| The ledger row, entries (with their splits), categories, budgets, recurring rules, members, settlements (the `core/sync/tables/` adapters) | `finance_preferences`: currency, greeting name, default category, budget threshold, category colours and order, biometrics flag (`SettingsRepository`) |
| | `appearance`: theme and palette (`SettingsRepository`) |
| | Place reminders, `expense_places` (`PlaceReminders.kt`) |
| | The PIN and binding (`app_lock`), `sync_prefs`, `active_ledger`, feature toggle overrides (`feature_toggles`), onboarding state |
| | Chart preferences (DataStore) |

Preferences and places travel only in JSON backups (format 10 and later, [backup_restore.md](backup_restore.md)). A second device that signs in to the same account gets the ledgers, but not the currency, greeting name or reminders.

#### Moving the Personal ledger to a different account

There is no "change email" or "transfer ledger" feature: the Personal ledger's cloud id is the uid, and a new email means a new Firebase account with a new uid. The supported manual flow:

1. **Back up, signed in to the old account.** Make the Personal ledger active (a manual backup covers only the active ledger), then Settings → Data Management → **Save JSON backup**. The file includes preferences and places.
2. **Switch account.** Settings → **Switch account**. With sync on, the safety step syncs; otherwise it asks for a rescue backup. Continue signs out. Sign in with the new account, read the warning and type `ERASE`. The device is wiped and bound to the new account, and `postUnlock` adopts the fresh `local-personal` to the new uid. The Terms gate shows again (`unbind()` cleared the acceptance).
3. **Restore.** With Personal active (the wipe selects it), Settings → Data Management → **Restore JSON backup**. The dialog warns "This backup belongs to sa•••@gmail.com. Import it into your account?" (`BackupService.foreignOwner`). Import it.
4. **Sync.** Online sync is usually still on, because the wipe keeps `sync_enabled` (R3); otherwise turn it on (the first-sync merge question can appear if the new account already has cloud data, [sync.md](sync.md)). The restored rows are dirty, so the next sync pushes them into `ledgers/{newUid}`.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph OLD["1 : OLD ACCOUNT"]
        direction TB
        O1["`**Personal active**
backup covers the active ledger`"]
        O2["`**Save JSON backup**
with preferences and places`"]
        O1 --> O2
    end
    subgraph SW["2 : SWITCH ACCOUNT"]
        direction TB
        W1["`**Safety step**
sync, or rescue backup`"]
        W2["`**Sign in**
with the new account`"]
        W3["`**Type ERASE**
wipe, bind new uid`"]
        W1 --> W2
        W2 --> W3
    end
    subgraph RES["3 : RESTORE"]
        direction TB
        R1["`**Restore JSON backup**
Personal is active`"]
        R2["`**Foreign-owner warning**
This backup belongs to ...`"]
        R3["`**Import**
rows marked dirty`"]
        R1 --> R2
        R2 --> R3
    end
    subgraph SYNC["4 : SYNC"]
        direction TB
        S1["`**Online sync on**
kept across the wipe, or turn on`"]
        S2["`**Push**
into ledgers/newUid`"]
        S1 --> S2
    end
    OLD --> SW
    SW --> RES
    RES --> SYNC
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef sec fill:#fce4ec,stroke:#ad1457,color:#880e4f
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class O1,O2 inp
    class W1,W2,W3 sec
    class R1,R2,R3 calc
    class S1,S2 out
    style OLD stroke:#1565c0
    style SW stroke:#ad1457
    style RES stroke:#616161
    style SYNC stroke:#e65100
```

**Effects and limits of the move:**

- **The old cloud copy stays.** `ledgers/{oldUid}` is not deleted and not linked to the new account. To clear it, sign in to the old account (for example on another device) and run Reset Data → Empty on its Personal ledger.
- **Shared ledgers and trips don't move.** Membership is per uid (`memberUids`), so the new account must be invited again. Their local copies are wiped in step 2.
- **Restore replaces by id, into the active ledger** (backup_restore R7). Restore while Personal is active, or the rows land in another ledger.
- **Restore replaces what is there.** Existing rows of the active ledger are soft-deleted (tombstones, dirty) before the backup's rows are written, so anything already in the new account's Personal ledger on this device is deleted on the next sync.
- **Budgets, recurring rules and categories** come from the backup, together with preferences and places (format 10 and later).

#### Limitations of the offline session

- **Remote deletes still arrive.** Data deleted on another device, or by Reset Data, syncs down on the next sign-in. Signing out doesn't undo or block that.
- **Background retries.** While signed out with sync on, every `SyncWorker` run fails "Not signed in" and retries with backoff ([sync.md](sync.md) R5).
- **Google access isn't revoked.** Sign out ends the Firebase session and clears Credential Manager's saved choice; it doesn't revoke Wallet@Ease's access in the user's Google account.
- **The passcode protects only local data.** It never proves identity to Firebase and can't open an online session.
- **Shared-ledger edits made offline can conflict.** They are pushed later and resolved by last writer wins per row ([sync.md](sync.md#conflict-resolution-last-writer-wins-per-row)).
- **Viewer edits offline.** The viewer guard needs a uid, so a viewer's offline edits are rejected on the next sync and quarantined.

#### Which account is my Personal ledger linked to?

The app shows this in four places (Phase 1, shipped):

| # | Surface | Where | When |
|---|---|---|---|
| **S1** | **Account-link notice** (full-screen card, same pattern as Terms) | `SecureApp`, a gate after Onboarding and before `MainRoute` | The bound account's `uid_hash6` differs from the stored "notice acknowledged" value |
| **S2** | **Status line under Online sync** | Settings → Data Management, replacing the old status text | Always, while the device is bound |
| **S3** | **Linked account row** | Ledger Details page for the Personal ledger, below Owner | Always |
| **S4** | **First-sync confirmation** (dialog) | `MainRoute` level, over any tab | Sync is on, the Personal ledger has `last_success_at > 0`, and the stored "first sync confirmed" value differs from `uid_hash6` |

**S1: Account-link notice**

- **Gate order:** Terms → Onboarding → S1 → MainRoute. The notice shows after a successful sign-in that unlocks the device (Bind, Unlock, Rebind or the ERASE step of Switch account) and once per binding: when the bound `uid_hash6` differs from the stored `link_notice_uid6` acknowledgement.
- **Wording:** three title variants (`account_link_title` for bind, `account_link_title_rebind` for rebind, `account_link_title_move` for move), all with the masked email hint (e.g. `sa•••@gmail.com`). Rebind also shows `account_link_rebind_note` ("Shared ledgers and trips from the old account need a new invite.").
- **Sync off:** shows `account_link_sync_off` ("Online sync is off, so your data is only on this phone for now.") plus a "Turn on sync" button that enables sync and acknowledges the notice. With sync on: `account_link_sync_on`, no button.
- **No Firebase user** (passcode unlock after sign-out, or an expired session): the notice still shows (it reads only the binding), but the button is hidden and `account_sync_signed_out` shows instead.
- **Old links without `email_hint`:** the account label falls back to the provider string resource: `account_link_fallback_google` ("your Google account") or `account_link_fallback_email` ("your email account").
- **Existing installs:** a device that already has a binding but no `link_notice_uid6` sees S1 once after the update (Q2).

**S2: Status line under Online sync**

A status line "Linked to [email] · [state]" replaces the old status text. It recomposes every minute so the relative time stays current. The conditions are first-match-wins:

| Condition | Text (masked email `%1$s`, relative time `%2$s`, dirty count `%1$d`) |
|---|---|
| Not bound | (hidden) |
| Bound, no Firebase user | Linked to %1$s · Sign in to sync |
| `enabled == false` | Linked to %1$s · Online sync is off |
| `SYNCING` | Syncing to %1$s… |
| `OFFLINE` | Offline · syncs to %1$s when online |
| `ERROR` | Couldn't sync to %1$s |
| `dirtyCount > 0` | %1$d changes waiting to sync to %2$s (plurals) |
| `personalLastSyncAt != null` | Synced to %1$s · %2$s (e.g. "2 minutes ago") |
| enabled, never synced | Linked to %1$s · Not synced yet |

- **ATTENTION** (quarantined rows): keeps its own "N changes couldn't sync" row that opens the Couldn't sync page. The status line itself uses the `personalLastSyncAt` row.
- **Raw error** (`sync_error_text`) stays in the signed-in + enabled branch.
- **`personalLastSyncAt`** is per **Personal** ledger, not per active ledger (`SyncStatus`), so an active trip doesn't show the trip's time. See [sync.md](sync.md#classes-and-files).
- **Limitation:** "N changes waiting" counts the **active** ledger, not the Personal ledger. With a trip active, it shows the trip's unsynced count.

**S3: Linked account row in Ledger Details**

The Personal Ledger Details page shows a "Linked account" row in the Details card, below Owner, with:

- **Value:** the masked email (`%1$s`)
- **Second line:** the S2 status without the email (e.g. "Synced 2 minutes ago", "Online sync is off", "Sign in to sync")

The existing "can't be shared" note stays.

**S4: First-sync confirmation**

After the Personal ledger's first successful sync, a dialog shows once per binding: "Your Personal ledger is in the cloud · It's synced to [email]. Sign in with this account on another phone to get it back. Preferences and place reminders stay on this phone; use a JSON backup to move them."

- **Trigger:** sync is on, `personalLastSyncAt > 0`, and `first_sync_uid6 != uid_hash6`. It's a level check, not an event, so a background sync still triggers the dialog the next time the app is in the foreground.
- **Ordering:** suppressed until S1 is acknowledged (`link_notice_uid6 == uid_hash6`) and while the first-sync merge question (`mergeChoice`) is pending.
- **Rebind or move:** `rekey` deletes the old `sync_state`, so `last_success_at` is empty until the new uid's first push. The new `uid_hash6` makes S4 due again.

**Flags: `account_notices` file**

A new SharedPreferences file `account_notices` (outside `app_lock`) keeps three keys:

| Key | Value | Meaning |
|---|---|---|
| `link_notice_uid6` | `uid_hash6` of the account last shown S1 | S1 is due when `binding.uidHash6() != link_notice_uid6` |
| `first_sync_uid6` | `uid_hash6` of the account last shown S4 | S4 is due when the condition above holds and `binding.uidHash6() != first_sync_uid6` |
| `link_notice_kind` | `bind`, `rebind` or `move` (written before unlock by `SignInViewModel`) | Chooses the S1 wording. If it is missing, `bind` is used |

- **Why a separate file:** the `app_lock` key schema and `unbind()` clear list stay as they are (walletiq-auth hard rules). A switch, rebind or move gives a new uid and a new `uid_hash6`, so the notice comes back by itself; no clear calls are needed. It works offline and in a passcode session, because `uid_hash6` is in the binding. `AccountDataEraser` doesn't need to know about it.

**Edge cases**

| Case | S1 | S2 / S3 | S4 |
|---|---|---|---|
| Sync off forever | Once, with "Turn on sync" | "Online sync is off" | Never |
| Rebind | Once, rebind wording | New hint, "Not synced yet" until the push | Once, after the first push to the new uid |
| Switch account (ERASE, then bind) | Once for the new account | New hint | Once, if the new account syncs |
| Passcode unlock, no Firebase session | If due, without the button | "Sign in to sync" | Not due (no new sync) |
| Old link with no `email_hint` | Provider fallback text | Provider fallback | Provider fallback |
| Process death on S1 | Shows again (flag not written) | n/a | n/a |
| Toggle `ACCOUNT_LINK_NOTICE` off | Hidden | S2 and S3 still shown | Hidden |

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
| **Passcode unlock with an expired session** | Local use works. If the remembered Firebase session is gone, `currentUid()` is null and `syncNow` fails "Not signed in" (worker retries); with an expired token it fails "Sign in again to sync". |
| **Wrong account signed in** (during SwitchAccount) | `syncNow` refuses (`AccountMismatchException`) so the new account's discovery and membership checks never touch the old data. |
| **Sign out (Settings)** | Locks the app only. Binding, data and `sync_enabled` stay. With no Firebase user, sync refuses to run ("Not signed in"); see [Sign out and the offline session](#sign-out-and-the-offline-session). |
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
| fails with "Session expired", "Sign in", or exactly "Not signed in" | `BackupRequired(AccountUnavailable)` |
| any other failure (for example one shared ledger errored) | `BackupRequired(SyncUnavailable)` |
| success, dirty count across all ledgers is 0 | `Safe` |
| success, dirty rows left | `SyncRequired(count)` |

**`BackupDataSafetyGate.assess()`** (`core/data/account/BackupDataSafetyGate.kt`): `NothingToLose` only when the wipe would erase nothing: `LedgerRepository.isEmpty()` is true, there are no places, and `SettingsRepository.financeSnapshot()` equals `SettingsRepository.DEFAULT_FINANCE`. Anything else, or any failure while checking, is `BackupRequired(SyncUnavailable)`. Don't use `counts()` for this check. **Known gap (R2):** `LedgerStore.isEmpty()` checks only the **active** ledger (live entries, recurring rules, budgets and custom categories); it ignores other ledgers and built-in customisations (hidden, deleted, icon overrides).

**Owner check on the sign-in path (`SwitchState.ownerVerified`):** a newly signed-in account must not be able to export or erase the old account's data just by signing in. So the rescue backup (`canSaveRescue`) and Erase (`canErase`) need `ownerVerified`, except that Erase is allowed without it when the gate says `NothingToLose`.

- `ownerVerified` is true for the Settings origin and when `switch_clearance` is set.
- On the sign-in path with a passcode on the device, it starts false. The rescue step shows a passcode field (`switch_owner_pin_field`, button `switch_owner_pin_button`). `SignInViewModel.verifySwitchPin(pin)` checks it with `PinStore.verify` and sets `ownerVerified`, or shows `signin_error_incorrect_pin`.
- **Deliberate user decision (2026-12-25):** on the sign-in path with **no** passcode on the device, `ownerVerified` is true from the start, and the rescue backup works as normal (save, verify, then type ERASE). This means anyone holding an unlocked phone can save a backup of the Wallet@Ease data. Setting a passcode protects against that.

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
| Signed out: `syncNow` fails "Not signed in" and never syncs | `SyncAccountGuardTest` | `signedOutNeverSyncs` |
| Signed out: "Not signed in" comes before the account-match check; a different uid still fails `AccountMismatchException` | `SyncControllerStatusTest` | `syncNow fails with Not signed in when currentUid is null`, `syncNow fails with AccountMismatchException when different uid` |
| Signed out: Sync now shows "You're signed out. Sign in to sync.", the toggle keeps its own message | `SettingsViewModelTest` | `syncNowFailingWithNotSignedInMapsToSignedOutNowError`, `toggleSyncFailingWithNotSignedInMapsToSignedOutError` |
| Signed out: profile header shows "Signed out · Working offline" only without a profile | `SettingsProfileTest` (androidTest) | `signedOutStateShowsWhenProfileIsNull`, `signedOutStateDoesNotShowWhenProfileIsPresent` |
| Sign-in path rescue needs the device passcode | `SignInViewModelTest` | `loginPathRescueRequiresDevicePin` |
| No passcode on device: rescue allowed without proof (user decision) | `SignInViewModelTest` | `loginPathWithoutPinAllowsRescueWithoutProof` |
| `ownerVerified` gates rescue and Erase (Erase allowed for NothingToLose) | `SwitchStateTest` | `rescueNeedsOwnerVerified`, `eraseNeedsOwnerVerifiedUnlessNothingToLose` |
| Passcode field shown before the rescue button | `SwitchAccountScreenTest` (androidTest) | `loginPathAsksForPasscodeBeforeRescue` |
| Failed pending wipe blocks PIN, biometric and sign-in | `SignInViewModelTest` | `launchWithPendingWipeFailureBlocksPinBiometricAndSignIn` |
| Retry finishes the pending wipe | `SignInViewModelTest` | `retryPendingWipeSucceedsThenShowsChoice` |
| Gate: NothingToLose only for an untouched device | `BackupDataSafetyGateTest` | `hiddenCategoryNeedsBackup`, `iconOverrideNeedsBackup`, `changedPreferencesNeedBackup`, `placesAloneNeedBackup` |
| Gate with sync: Safe only when nothing is dirty | `SyncDataSafetyGateTest` | |
| Gate with sync: "Not signed in" → `BackupRequired(AccountUnavailable)` | `SyncDataSafetyGateTest` | `notSignedInMapsToAccountUnavailable` |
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
| Account notice: bind/rebind/move wording, acknowledgement per `uid_hash6` | `AccountNoticeStoreTest` | `emptyStoreHasNoAcknowledgementsAndBindKind`, `acknowledgementsAreStoredPerUidHash6WithCommit`, `kindRoundTripsAndUnknownValuesFallBackToBind`, `usesItsOwnFileNotAppLock` |
| Account notice: link notice due, got it acknowledges, rebind kind, old link uses provider fallback, toggle hides S1/S4 only, first sync suppressed until link acknowledged | `AccountNoticeViewModelTest` | `boundAccountNotYetShownIsDueWithBindWording`, `gotItAcknowledgesForThisUidHash6Only`, `rebindKindPicksTheRebindWording`, `syncStateFollowsTheController`, `noFirebaseUserStillShowsTheNoticeButSignedOut`, `notBoundShowsNothing`, `oldLinkWithoutHintUsesTheProviderFallback`, `toggleOffHidesBothNoticesButKeepsTheLabel`, `toggleChangeIsPickedUpWithoutRefresh`, `firstSyncIsSuppressedWhileTheLinkNoticeIsDue`, `firstSyncNeedsSyncOnAndAPersonalSync`, `okAcknowledgesTheFirstSyncForThisAccount` |
| Account sync line: not bound is hidden, signed out wins, sync states, plurals, Personal time not active | `AccountSyncLineTest` | `notBoundIsHidden`, `noFirebaseUserWinsOverEverything`, `syncOff`, `syncing`, `offline`, `error`, `waitingUsesPlurals`, `syncedUsesThePersonalLedgerTimeNotTheActiveOne`, `attentionFallsThroughToTheSyncedRow`, `enabledNeverSynced`, `ledgerDetailsLineDropsTheEmail`, `accountLabelUsesTheHintElseTheProviderFallback` |
| Account notice screen: sync off offers Turn on, sync on shows no button, no Firebase user hides button, rebind title and note | `AccountLinkNoticeScreenTest` (androidTest) | `syncOffSignedInOffersTurnOnSync`, `syncOnShowsNoTurnOnButton`, `noFirebaseUserHidesTurnOnAndShowsSignedOutHint`, `rebindUsesRebindTitleAndInviteNote` |
| SignInViewModel writes bind/rebind notice kinds | `SignInViewModelTest` | `rebindWritesRebindNoticeKindBeforeRebound`, `linkConfirmWritesBindNoticeKind`, `switchEraseWritesBindNoticeKind` |
| `personalLastSyncAt` is the Personal ledger's time | `SyncControllerStatusTest` | `personalLastSyncAt is the Personal ledger's time even while another ledger is active`, `personalLastSyncAt is null until the Personal ledger has synced` |

### Known limitations

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R2** | High | The Switch account gate can call a non-empty device `NothingToLose`, because `isEmpty()` checks only the active ledger and ignores hidden or deleted built-ins and icon overrides. With an empty trip active and default preferences, a device holding a full personal ledger can be judged `NothingToLose`, and ERASE is then allowed without a backup. | `LedgerStore.isEmpty`, `BackupDataSafetyGate` | Count across all ledgers and include built-in customisations. |
| **R3** | Medium | Sync stays on across an account wipe. The next account starts with `sync_enabled = true`, skips the opt-in and merge question, and its first sync pushes fresh defaults over its own cloud built-ins (L6). | `AccountDataEraser.erase`, `LedgerStore.clearAll` | Call `syncController.disable()` and cancel work inside `erase()`. |

Tests that would pin these: `isEmpty` across all ledgers in the gate (R2); `erase()` disables sync (R3).
