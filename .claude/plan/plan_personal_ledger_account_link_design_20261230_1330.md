# Plan: Personal ledger account link (notice, status line, move to another account)

**Created**: 2026-12-30
**Status**: Draft (design only, waiting for approval)
**Author**: Architecture & Feature Planner Agent
**Related**: `docs/design/auth.md`, `docs/design/ledgers.md`, `docs/design/sync.md`, `docs/design/backup_restore.md`, `.claude/skills/walletiq-auth/SKILL.md`, `.claude/plan/plan_signout_offline_session_20261230_1315.md`

---

## 1. Context

The Personal ledger is tied to the signed-in Firebase account, but nothing in the app says so.

- **Binding:** one device is bound to one account (`AccountBindingStore`, `app_lock` file). The store keeps a salted uid hash, an email hash, the masked email `email_hint` (for example `sa•••@gmail.com`), `uid_hash6`, `file_tag` and `account_provider`.
- **Personal ledger id:** the ledger is created as `local-personal`. `LedgerOwnership.adopt(uid)` re-keys it to the Firebase uid at the first unlock with an account (`SignInViewModel.postUnlock`) and when sync is turned on (`SyncController.enableOnIo`).
  - The re-key changes `ledgers.id` and `owner_uid`, moves `ledger_id` in six scoped tables, marks every row dirty, and drops `sync_state` and `sync_quarantine` rows for the old id. It refuses when the target id already exists.
  - In the cloud the ledger is `ledgers/{uid}`. `firestore.rules` require a PERSONAL ledger to have `id == uid`, owner == caller and `memberUids == [uid]`. Owners may **not** delete a PERSONAL ledger doc, and no one may delete sub-collection docs.
- **What syncs:** only ledger tables (ledger row, entries, categories, budgets, recurring, members, settlements). These stay on the device: `finance_preferences`, `appearance`, place reminders (`expense_places`), the PIN, feature toggles and chart preferences. JSON backups (format 10 and later) carry preferences and places as well.
- **Rebind** (same verified email, new uid) re-keys old uid to new uid and keeps the data. **Switch account** goes warn, then sync or rescue backup, then sign in the new account, type `ERASE`, wipe, and bind the new account.
- **Moving Personal data to a different email today** takes five manual steps: JSON backup, Switch account (ERASE), sign in the new account, restore (with the foreign-owner warning), and turn on sync. The old cloud copy stays. Shared ledgers and trips don't move, because membership is per uid.

## 2. Goals and non-goals

### Goals
- **G1.** After the first sign-in that binds the device (or rebinds it, or binds it after a switch), tell the user once and in plain words which account their Personal ledger is linked to, and what syncs versus what stays on the device. The wording must stay true when sync is off.
- **G2.** Show a persistent status line, "Synced to sa•••@gmail.com · 2 min ago", under Online sync and in Personal Ledger Details.
- **G3.** Show a one-time confirmation after the first successful sync of the Personal ledger for a binding.
- **G4.** Design the best way to move the Personal ledger to a different syncable account, without data loss, crash-safe, and with proof that the user owns both accounts.

### Non-goals
- Syncing preferences, PIN, places, toggles or chart preferences to the cloud.
- Changing the owner of a shared ledger or trip. The rules make `owner` immutable.
- Merging two Personal ledgers on one device, or holding several bound accounts on one device.
- Account deletion and GDPR erase, beyond noting that the old-copy delete needs the same rules change.
- Changing the `decideAccount` table.

## 3. Current behaviour (verified in code)

| Area | Today | Evidence |
|---|---|---|
| Account email available offline | `binding.emailHint()` returns the masked email (`maskEmail`: first 2 chars + `•••@domain`). It is null for old links made before `recordIdentity`. | `AccountBindingStore.kt` |
| Bind events | `AccountDecision.Bind` calls `binding.link`, then `postUnlock`. `LinkConfirm` calls `checkPin`, then `binding.link`. `confirmErase` (switch) calls `binding.link`. `rebindTo` calls `LedgerOwnership.rebind`, then `binding.rebind`, then mode `Rebound`. | `SignInViewModel.kt` |
| Gates after unlock | `SecureApp`: the Terms gate (per account: `terms_accepted_version` in `app_lock`, cleared by `unbind`), then onboarding (per install: `onboarding` file, survives unbind), then `MainRoute`. | `SignInScreen.kt`, `OnboardingStore.kt` |
| Sync status | `SyncStatus(enabled, state, lastSyncAt, dirtyCount, error, quarantinedCount)`. `lastSyncAt` = `MAX(last_success_at)` of the **active** ledger's `sync_state`. The UI shows "Synced %1$s" with a clock time. | `SyncController.kt`, `DataManagementSection.kt`, `strings.xml` |
| Sync guard | `signedInAsBoundAccount()`: current uid matches the binding and no wipe is pending. | `SyncController.kt` |
| First-sync merge | If both the device and the cloud have Personal data: `mergeChoice` (Merge both, Use cloud data, Cancel). Kept in memory only. | `SyncController.enableOnIo` |
| Delete of an old cloud copy | Not possible from the client: the rules deny delete on a PERSONAL ledger and on every sub-collection. | `firestore.rules`, sync.md L10 |
| Shared or trip after a uid change | The next sync's membership check finds the new uid isn't a member. With nothing unsynced, the local copy is hard-deleted. With unsynced rows, they are quarantined as `REMOVED`. | sync.md error table |

## 4. Clarifying questions and answers

| Question | Answer | Status |
|---|---|---|
| Show the notice after the first bind? | Yes (approved direction). | Answered |
| Show the persistent status line and the first-sync confirmation? | Yes (approved direction). | Answered |
| Full or masked email on these surfaces? | Masked `email_hint` assumed, because it is the only value available offline. | Open (Q1) |
| Show the notice once to existing installs on upgrade? | Assumed yes, once. | Open (Q2) |
| Is a rules change to delete the old cloud copy acceptable? | Unknown. | Open (Q3) |
| Must the new account accept the Terms again after a move? | Assumed yes. | Open (Q4) |

---

## 5. Part 1: account-link notice and status line

### 5.1 Surfaces

| # | Surface | Where | When | Dismiss |
|---|---|---|---|---|
| S1 | **Account-link notice** (full-screen card, same pattern as `TermsAcceptanceScreen`) | `SecureApp`, a new gate **after onboarding**, before `MainRoute` | The bound account's `uid_hash6` differs from the stored "notice acknowledged" value | "Got it". With sync off, also "Turn on sync" |
| S2 | **Status line under Online sync** | `DataManagementSection`, replacing the current status text | Always, while the device is bound | n/a |
| S3 | **Account row in Personal Ledger Details** | Details card of the Ledger Details page for `type == PERSONAL` | Always | n/a |
| S4 | **First-sync confirmation** (dialog) | `MainRoute` level, over any tab | Sync is on, the Personal ledger has `last_success_at > 0`, and the stored "first sync confirmed" value differs from `uid_hash6` | "OK" |

### 5.2 Flags: per binding, outside `app_lock`

A new `AccountNoticeStore` keeps its own SharedPreferences file, `account_notices`:

| Key | Value | Meaning |
|---|---|---|
| `link_notice_uid6` | `uid_hash6` of the account last shown S1 | S1 is due when `binding.uidHash6() != link_notice_uid6` |
| `first_sync_uid6` | `uid_hash6` of the account last shown S4 | S4 is due when the condition in 5.1 holds and `binding.uidHash6() != first_sync_uid6` |
| `link_notice_kind` | `bind`, `rebind` or `move` (written before unlock by `SignInViewModel` or `AccountMoveCoordinator`) | Chooses the S1 wording. If it is missing, `bind` is used |

Why a separate file keyed by `uid_hash6`, and not a boolean in `app_lock`:
- The `app_lock` key schema and the `unbind()` clear list stay as they are. Both are walletiq-auth hard rules.
- A switch, a rebind or a move gives a new uid, so a new `uid_hash6`, and the notice comes back by itself. No clear calls are needed on any path.
- It works offline and in a passcode session, because `uid_hash6` is in the binding.
- `AccountDataEraser` doesn't need to know about it. A stale value can only point at an old account, which simply makes the notice due again.

### 5.3 Flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph E["BIND EVENT : sign-in path"]
        direction TB
        E1["`**Bind or LinkConfirm**
first account on device`"]
        E2["`**Rebind**
same email, new uid`"]
        E3["`**Switch then ERASE**
new account bound`"]
        E4["`**Move**
Part 2, new uid`"]
    end
    subgraph G["GATES : SecureApp"]
        direction TB
        G1["`**Terms**
per account`"] --> G2["`**Onboarding**
per install`"]
        G2 --> G3["`**Link notice S1**
uid6 differs`"]
    end
    subgraph M["MAIN : persistent"]
        direction TB
        M1["`**Online sync line S2**
Settings, Data management`"]
        M2["`**Account row S3**
Personal Ledger Details`"]
    end
    subgraph F["FIRST SYNC : one time"]
        direction TB
        F1["`**Personal synced**
last_success_at set`"] --> F2["`**Confirmation S4**
store first_sync_uid6`"]
    end
    E --> G
    G --> M
    M --> F
    classDef ev fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef gate fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef main fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef done fill:#f3e5f5,stroke:#6a1b9a,color:#4a148c
    class E1,E2,E3,E4 ev
    class G1,G2,G3 gate
    class M1,M2 main
    class F1,F2 done
    style E stroke:#1565c0
    style G stroke:#ef6c00
    style M stroke:#2e7d32
    style F stroke:#6a1b9a
```

### 5.4 S1: account-link notice

**Wording** (masked email `%1$s`; when the email is unknown, use "your Google account" or "your email account" from `binding.provider()`):

| String key | Text |
|---|---|
| `account_link_title` | Your Personal ledger is linked to %1$s |
| `account_link_title_rebind` | Your Personal ledger moved to the new %1$s account |
| `account_link_title_move` | Your Personal ledger now syncs to %1$s |
| `account_link_owner` | Only this account can sync it, or bring it back on another phone. Shared ledgers and trips use this account too. |
| `account_link_syncs_title` | Goes to the cloud when Online sync is on |
| `account_link_syncs_body` | Transactions, categories, budgets, recurring rules, shared ledgers and trips |
| `account_link_device_title` | Stays on this phone |
| `account_link_device_body` | Passcode, appearance, preferences, place reminders and app toggles. A JSON backup includes them. |
| `account_link_sync_off` | Online sync is off, so your data is only on this phone for now. |
| `account_link_sync_on` | Online sync is on. Your Personal ledger syncs to this account. |
| `account_link_turn_on` | Turn on sync |
| `account_link_got_it` | Got it |

**Rules**
- The body never says "synced" or "backed up". That wording belongs to S4, after a real successful sync.
- **Sync off:** show `account_link_sync_off` plus the "Turn on sync" button. The button calls the existing `SettingsViewModel` enable path, so the first-sync merge question still applies. Pressing it also acknowledges the notice.
- **Sync on** (for example R3, where sync stays on across a wipe): show `account_link_sync_on`, with no button.
- **Rebind:** `rebindTo` writes `link_notice_kind = rebind` before it sets `Rebound`. S1 uses the rebind title and adds: "Shared ledgers and trips from the old account need a new invite." This is true today, see auth.md.
- **Passcode or offline session:** S1 still shows when due, because it reads only the binding. "Turn on sync" with no Firebase user fails as "Not signed in". Hide the button when `authenticator.currentUid() == null` and show the signed-out hint from 5.5.
- **Wipe pending:** nothing unlocks, so S1 never shows.
- **Upgrade of an existing bound install:** `link_notice_uid6` is empty, so S1 shows once (Q2).

### 5.5 S2: status line under Online sync

A pure function `accountSyncLine(status, emailHint, signedIn, now)` returns `UiText`, so it can be unit-tested. The line recomposes once a minute (a `LaunchedEffect` ticker). The relative time comes from `DateUtils.getRelativeTimeSpanString(lastSyncAt, now, MINUTE_IN_MILLIS)`.

| Condition (first match wins) | String key | Text |
|---|---|---|
| Not bound | none | (hidden) |
| Bound, no Firebase user (signed out or passcode session) | `account_sync_signed_out` | Linked to %1$s · Sign in to sync |
| `enabled == false` | `account_sync_off` | Linked to %1$s · Online sync is off |
| `SYNCING` | `account_sync_syncing` | Syncing to %1$s… |
| `OFFLINE` | `account_sync_offline` | Offline · syncs to %1$s when online |
| `ERROR` | `account_sync_error` | Couldn't sync to %1$s |
| `dirtyCount > 0` | `account_sync_waiting` (plurals) | %1$d changes waiting to sync to %2$s |
| `lastSyncAt != null` | `account_sync_synced` | Synced to %1$s · %2$s |
| enabled, never synced | `account_sync_never` | Linked to %1$s · Not synced yet |

**Notes**
- `ATTENTION` keeps its existing "N changes couldn't sync" row. The line itself uses the `lastSyncAt` row.
- `lastSyncAt` is per **active** ledger today. S2 and S3 must read the **Personal** ledger's `last_success_at`. Add `personalLastSyncAt` to `SyncStatus`, or a small query on `SyncController`, so a trip that is active doesn't show the trip's time.
- The raw `error` text (R14) stays where it is. This line uses only `UiText`.

### 5.6 S3: Personal Ledger Details

- Add an "Account" row to the Details card, below Owner, only for `type == PERSONAL`:
  - title `ledger_details_account` "Linked account"
  - value `%1$s` (masked email)
  - second line = the S2 line without the email (`ledger_details_sync_*`: "Synced 2 min ago", "Online sync is off", "Sign in to sync")
- The existing "can't be shared" note stays.
- Add a "Move to another account" row to the Manage card, Personal only (Part 2). It is hidden while the `PERSONAL_LEDGER_MOVE` feature toggle is off.

### 5.7 S4: first-sync confirmation

| String key | Text |
|---|---|
| `account_first_sync_title` | Your Personal ledger is in the cloud |
| `account_first_sync_body` | It's synced to %1$s. Sign in with this account on another phone to get it back. Preferences and place reminders stay on this phone; use a JSON backup to move them. |
| `account_first_sync_ok` | OK |

**How it triggers**
- An `AccountNoticeViewModel` combines `SyncController.status` with the Personal ledger's `last_success_at`, `binding.uidHash6()` and `AccountNoticeStore`.
- Because the check is a level check, not an event, a first sync done by `SyncWorker` in the background shows S4 the next time the app is in the foreground.
- **Rebind or move:** `rekey` deletes the old `sync_state`, so `last_success_at` is empty until the new uid's first push. The new `uid_hash6` makes S4 due again.
- **Use cloud data:** S4 shows after the pull completes, which is correct.
- **Ordering:** S4 never shows while S1, Terms or onboarding is up. It is suppressed until `link_notice_uid6 == uid_hash6`.

### 5.8 Part 1 edge cases

| Case | S1 | S2 / S3 | S4 |
|---|---|---|---|
| Sync off forever | Once, with "Turn on sync" | "Online sync is off" | Never |
| Rebind | Once, rebind wording | New hint, "Not synced yet" until the push | Once, after the first push to the new uid |
| Switch account (ERASE, then bind) | Once for the new account | New hint | Once, if the new account syncs |
| Passcode unlock, no Firebase session | If due, without the button | "Sign in to sync" | Not due (no new sync) |
| Old link with no `email_hint` | Provider fallback text | Provider fallback | Provider fallback |
| Process death on S1 | Shows again (flag not written) | n/a | n/a |
| Toggle `ACCOUNT_LINK_NOTICE` off | Hidden | S2 and S3 still shown | Hidden |

---

## 6. Part 2: moving the Personal ledger to another account

### 6.1 Constraints every approach must respect

1. **Proof of ownership for both accounts.** The old account is proved by a fresh sign-in or the live session, plus the device passcode when one is set. The new account is proved by its Firebase sign-in.
2. **One Firebase `currentUser` per `FirebaseApp`.** Any action on the old account's cloud data (final flush, invite the new email, delete the old copy) must happen **before** signing in the new account, unless a second named `FirebaseApp` is used.
3. **The rules** fix `ledgers/{uid}` to the uid, deny delete on a PERSONAL ledger, and deny delete on sub-collections. Deleting the old copy needs a rules change (or a server).
4. **Shared ledgers and trips** belong to uid membership. After the uid changes, the sync membership check removes their local copies.
5. **Crash safety:** an ordered marker (like `wipe_pending`), and an atomic re-key (one Room transaction).

### 6.2 Approaches

#### Approach A: Guided wizard over today's steps

**Overview:** a Settings wizard that runs the existing audited steps in order: rescue backup, then Switch account (sign in, ERASE, bind), then restore the rescue file into the new Personal ledger, then turn on sync.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph A1["BACKUP : old account"]
        direction TB
        a1["`**Rescue backup**
verified by re-read`"] --> a2["`**Remember file uri**
wizard state`"]
    end
    subgraph A2["SWITCH : existing flow"]
        direction TB
        a3["`**Sign in new**
SwitchAccount`"] --> a4["`**Type ERASE**
wipe device`"]
        a4 --> a5["`**Bind new**
PIN cleared`"]
    end
    subgraph A3["RESTORE : new account"]
        direction TB
        a6["`**Restore file**
foreign owner warning`"] --> a7["`**Turn on sync**
merge question`"]
    end
    A1 --> A2
    A2 --> A3
    classDef s fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    class a1,a2,a3,a4,a5,a6,a7 s
```

- **Key components:** `MoveWizardViewModel`, a wizard step marker, an auto-restore after bind, and copy changes on the ERASE screen.
- **Benefits:** reuses paths that are already tested (rescue backup, ERASE, restore). There is no new re-key path and no auth hard-rule change. Preferences and places move with the file (format 10 and later).
- **Trade-offs:**
  - The user must type ERASE to move their own data, which is frightening and error-prone.
  - The PIN is wiped and must be set again.
  - Restore tombstones only the active ledger and rewrites every row (new `updated_by`).
  - Shared ledgers and trips are wiped locally.
  - The flow depends on a file the user picked (a cloud file provider can fail).
  - The old cloud copy stays.
  - The R2 and R3 gaps apply.
- **Complexity:** Low to Medium. **Effort:** about 5 points.
- **Recommended for:** a quick, low-risk first version, or if the auth rules must not change.

#### Approach B: Direct move with a local re-key (recommended)

**Overview:** keep the local data. Re-key the Personal ledger id from the old uid to the new uid, the same way rebind and adopt do. Rebind the device to the new account and push to `ledgers/{newUid}`. No ERASE, no restore, the PIN stays.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph P["PREPARE : old account"]
        direction TB
        p1["`**Passcode**
if configured`"] --> p2["`**Fresh old sign-in**
within 5 min`"]
        p2 --> p3["`**Rescue backup**
required, verified`"]
    end
    subgraph O["OLD CLOUD : session live"]
        direction TB
        o1["`**Final sync**
dirty must reach 0`"] --> o2["`**Invite new email**
owned shared ledgers`"]
        o2 --> o3["`**Delete old copy**
optional, needs rules`"]
    end
    subgraph S["SWITCH SESSION : marker"]
        direction TB
        s1["`**Write marker**
TargetSignIn`"] --> s2["`**Sign out old**
Firebase`"]
        s2 --> s3["`**Sign in target**
picker forced`"]
    end
    subgraph T["TARGET CHECK : new account"]
        direction TB
        t1["`**Different uid**
else stop`"] --> t2["`**Cloud has data**
merge or cancel`"]
    end
    subgraph C["COMMIT : crash safe"]
        direction TB
        c1["`**Marker Rekey**
old and new uid`"] --> c2["`**Re-key ledger**
one Room txn`"]
        c2 --> c3["`**Drop shared copies**
synced only`"]
        c3 --> c4["`**Rebind device**
commit, PIN kept`"]
        c4 --> c5["`**Clear marker**
then unlock`"]
    end
    subgraph Y["SYNC : new account"]
        direction TB
        y1["`**Push all rows**
ledgers newUid`"] --> y2["`**Accept invites**
shared rejoin`"]
    end
    P --> O
    O --> S
    S --> T
    T --> C
    C --> Y
    classDef prep fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef old fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef sw fill:#f5f5f5,stroke:#616161,color:#212121
    classDef chk fill:#fffde7,stroke:#f9a825,color:#6d4c00
    classDef com fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef syn fill:#f3e5f5,stroke:#6a1b9a,color:#4a148c
    class p1,p2,p3 prep
    class o1,o2,o3 old
    class s1,s2,s3 sw
    class t1,t2 chk
    class c1,c2,c3,c4,c5 com
    class y1,y2 syn
    style P stroke:#1565c0
    style O stroke:#ef6c00
    style S stroke:#616161
    style T stroke:#f9a825
    style C stroke:#2e7d32
    style Y stroke:#6a1b9a
```

- **Key components:**
  - `AccountMoveCoordinator` (core/account), the move state machine.
  - `AccountMoveStore`: the marker in `app_lock`, see 6.4.
  - `LedgerOwnership.move(oldUid, newUid)`: the same `rekey`, plus the reverse direction for rollback.
  - `AccountBindingStore.moveTo(uid, provider, email)`: same writes as `rebind`, plus it clears `terms_accepted_version` (Q4).
  - A `SignInMode.MovePending` resume screen.
  - The `MoveAccountScreen` wizard.
  - A guard in `SyncController.signedInAsBoundAccount` that refuses while a move is pending.
- **Benefits:**
  - No data leaves the device except to the new account.
  - No ERASE.
  - The PIN, preferences, places and toggles stay, because they are device-local and the device doesn't change.
  - The re-key is the same atomic, tested code as rebind.
  - Every step can be resumed or rolled back.
  - Merging with the new account's cloud data reuses the first-sync merge.
- **Trade-offs:**
  - A new security-critical path: it amends a walletiq-auth hard rule (6.7).
  - Shared ledgers and trips still can't move. Membership is per uid and the owner can't be changed, so the user is helped to invite the new email first.
  - Deleting the old copy needs a rules change.
  - LWW merge risks when the target already has data (R1, L3).
- **Complexity:** Medium to High. **Effort:** about 13 points.
- **Recommended for:** the long-term move feature.

#### Approach C: Server-assisted transfer, or a dual-session copy

**Overview:** copy `ledgers/{oldUid}` to `ledgers/{newUid}` in the cloud while both identities are proven at the same time, then rebind the device to the new uid. There are two ways to build it:

- **C1, Cloud Function `transferPersonalLedger`:** the client sends both ID tokens. The Admin SDK copies the whole subtree, rewrites `id`, `owner_uid`, `memberUids` and `updatedBy`, optionally deletes the old subtree, and returns. The device then re-keys locally with a clean `sync_state` and pulls.
- **C2, a second named `FirebaseApp`** (`FirebaseApp.initializeApp(ctx, options, "move-target")`), each with its own `FirebaseAuth`. The old session stays live on the default app and the target signs in on the secondary app. The client pushes the local rows through a second `FirestoreSyncAdapter` bound to the secondary app, checks the counts, and only then deletes the old copy (with the rules change) and swaps the default session.

```mermaid
sequenceDiagram
    participant U as User
    participant App as Device
    participant Old as OldAuth
    participant New as NewAuth
    participant FS as Firestore
    U->>App: Move to another account
    App->>Old: fresh sign-in, old uid
    App->>New: sign in target on secondary app
    Note over App,New: both sessions live at once
    App->>FS: push all local rows as new uid
    FS-->>App: counts verified
    App->>FS: delete old personal subtree as old uid
    Note over FS: needs rules change for owner delete
    App->>App: re-key and rebind, swap default session
```

- **Benefits:** the old copy is deleted only **after** the new copy is verified, which is the safest ordering. C1 also works for very large ledgers, and leaves no client bugs in the copy.
- **Trade-offs:**
  - C1 needs Cloud Functions, so the Blaze plan. The project is on Spark (sync.md L15).
  - C1 adds a server to secure and deploy. Today the app has no backend code.
  - C2 doubles the Firebase wiring: DI currently provides one `FirebaseAuth` and one `FirebaseFirestore`.
  - Credential Manager must feed the Google ID token to the secondary app's auth.
  - C2 needs more testing on real devices.
  - Both still need the local re-key from B, so C is "B plus a cloud copy", not a replacement.
- **Complexity:** High. **Effort:** C1 about 13 points plus backend; C2 about 8 points on top of B.
- **Recommended for:** later, if users ask to have the old copy deleted reliably, or once the project moves to Blaze.

### 6.3 Comparison

| Criteria | A: Wizard | B: Direct re-key | C: Server or dual session |
|---|---|---|---|
| Local data kept without a file round trip | No (wipe, then restore) | Yes | Yes |
| ERASE needed | Yes | No | No |
| PIN kept | No | Yes | Yes |
| Preferences and places | Moved by file | Kept on the device | Kept on the device |
| Old cloud copy | Stays | Stays, or deleted with a rules change | Deleted after verify |
| Shared ledgers and trips | Wiped, re-invite | Guided invite, then rejoin | Guided invite, then rejoin |
| Crash safety | Wipe marker only | Ordered marker plus rollback | Marker plus server idempotency |
| Auth hard-rule change | None | One amended, one added | Same as B |
| New infrastructure | None | None | Functions (C1) or a second Firebase app (C2) |
| Complexity | Low to Medium | Medium to High | High |
| Effort | about 5 pts | about 13 pts | about 21 pts |

### 6.4 Approach B in detail

#### Entry points
- Personal Ledger Details → Manage → **Move to another account**.
- Settings → Profile → **Move Personal ledger to another account**, next to Switch account.
- Both are behind the `PERSONAL_LEDGER_MOVE` toggle (`feature_toggles.json`, default off until it ships).

#### Preconditions (checked on the intro page)
- Unlocked, and no `wipe_pending` or `account_move_pending`.
- Online.
- The old account session is live (`currentUid` matches the binding). When the user came in through a passcode, a fresh old-account sign-in is required (re-auth within 5 minutes, using `FirebaseUser.metadata.lastSignInTimestamp`).
- The passcode is verified, when one is configured.
- A verified rescue backup is saved (`backups.saveVerified(uri, BackupKind.Rescue)`). This is mandatory: it is the only copy that survives every failure.

#### The marker: `account_move_pending` in `app_lock`
- It is a JSON string, written with `commit()`: `{ "step": "TargetSignIn" | "Rekey" | "Rebind", "oldUid": "...", "newUid": "...", "newProvider": "...", "newEmail": "..." }`.
- `oldUid` and `newUid` are plain text. That is no new exposure: the Personal ledger id in Room is already the uid in plain text.
- `newEmail` is plain text only until `Rebind` finishes, because `rebind`/`moveTo` needs the raw email to hash it with the new salt. It lives in private prefs and is short-lived.
- The marker is cleared only by `AccountMoveCoordinator`. `unbind()` never touches it, the same treatment `wipe_pending` gets.

#### Marker states

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> TargetSignIn : prepare done, marker written
    TargetSignIn --> Idle : cancel or same uid, marker cleared
    TargetSignIn --> Rekey : target signed in, different uid
    Rekey --> Rebind : Room transaction committed
    Rekey --> Idle : rollback, re-key new to old
    Rebind --> Done : binding committed, marker cleared
    Done --> [*]
    state "Resume at launch" as Resume
    TargetSignIn --> Resume : process died
    Rekey --> Resume : process died
    Rebind --> Resume : process died
    Resume --> Rekey : target session live
    Resume --> Idle : user cancels before re-key
```

#### Steps, in order

1. **Final old-account sync:** `syncNow()`. Require `SyncDataSafetyGate == Safe`, meaning no dirty rows across **all** ledgers. If sync was off, offer "Turn on sync for the old account first" or skip; skipping is allowed because the rescue backup exists.
2. **Shared ledgers and trips:** list every non-personal ledger, with role.
   - **Owner:** offer "Invite the new email" (existing `invite`), sent while the old session is live. Accepting later needs the new account's verified email (L12). Re-invite after a leave is broken (L13).
   - **Member:** show "Ask the owner to invite <new email>".
   - The user ticks "I understand these leave this phone". Ownership stays with the old account.
3. **Delete the old cloud copy:** optional, Phase 4. It needs a rules change: an owner may delete `ledgers/{uid}` and its sub-collection docs when `l == request.auth.uid`. The rows are deleted while the old session is live, and the ledger doc last. If the delete is skipped, show "Your old account still holds a copy" on the done page.
4. **Write the marker** (`TargetSignIn`), then `authenticator.signOut()`, then sign in the target.
   - Google: force the account picker, using the account-picker fix from `plan_signout_offline_session_20261230_1315.md`.
   - Email: email and password.
   - Sign-in results don't go through `decideAccount`: the coordinator owns this sign-in.
5. **Check the target:**
   - Same uid as the old account: stop with "That's the account you're already using". Clear the marker and sign the old account back in.
   - Same verified email with a different uid: this is Rebind. Use the move path anyway; the result is the same.
   - **Cloud has data** (`checkCloudHasData(newUid)`): offer **Merge both** (union by id, LWW) or **Cancel**. "Use the new account's data" is not offered: that is Switch account, so link to it. "Replace the cloud with this phone" is deferred (Q5).
6. **Commit:**
   - Write the marker as `Rekey`.
   - `LedgerOwnership.move(oldUid, newUid)`, one Room transaction: re-key, all rows dirty, drop `sync_state` and quarantine.
   - Hard-delete the local copies of shared ledgers and trips with `deleteLocalLedger`. Do this only when they are clean; unsynced rows were already blocked in step 1.
   - Write the marker as `Rebind`.
   - `binding.moveTo(newUid, provider, email)` with `commit()`.
   - Write `link_notice_kind = move`.
   - Clear the marker, then unlock.
7. **Sync:** if sync was on, `syncNow()` pushes `ledgers/{newUid}`. If the user chose Merge, it runs the merge sync. The target's invites appear on the Home banner. S1 shows with the move wording, and S4 after the push.

#### Resume and rollback (the `MovePending` mode, checked in `SignInViewModel` init before the remembered-session check)

| Marker step at launch | Firebase user | Action |
|---|---|---|
| `TargetSignIn` | none or old uid | Screen: "Finish moving to another account", with **Continue** (sign in the target) or **Cancel** (clear the marker, back to normal Locked). The data is untouched. |
| `TargetSignIn` | a third uid | Sign out, then the same screen. |
| `Rekey` | any | Check the DB: Personal id == `oldUid` means the transaction never ran, so treat it as `TargetSignIn`. Personal id == `newUid` means it committed, so continue at `Rebind`. |
| `Rebind` | target uid | Finish `moveTo` (idempotent), clear the marker, unlock. |
| `Rebind` | none | Ask for the target sign-in (or offline: finish the binding with the stored email, clear the marker, and the Locked screen asks for the target). |

- Passcode and fingerprint **don't** unlock while the marker is set, the same as `WipePending`.
- **Rollback** after a committed re-key and before `Rebind` (the user picks Cancel on the resume screen): `move(newUid, oldUid)`, with the old account signed in again to prove ownership. Shared copies dropped in step 6 come back through discovery on the next old-account sync.

#### Sequence (B)

```mermaid
sequenceDiagram
    participant U as User
    participant W as MoveScreen
    participant K as Coordinator
    participant A as Auth
    participant O as Ownership
    participant B as Binding
    participant S as Sync
    U->>W: Move to another account
    W->>K: start
    K->>A: verify passcode and fresh old sign-in
    K->>K: rescue backup verified
    K->>S: syncNow as old uid
    S-->>K: no dirty rows
    K->>B: marker TargetSignIn
    K->>A: sign out old, sign in target
    A-->>K: new uid and email
    K->>S: cloud has data for new uid
    S-->>K: yes or no
    Note over K: yes asks Merge or Cancel
    K->>B: marker Rekey
    K->>O: move old uid to new uid
    Note over O: one Room transaction, all rows dirty
    K->>B: marker Rebind, then moveTo new uid
    K->>B: clear marker
    K-->>W: done
    W->>S: syncNow as new uid
```

### 6.5 Security

- **Old account:** the live session, refreshed within 5 minutes, plus the passcode when one is set. Holding the phone alone is not enough to redirect cloud identity, even though the person can already read the data on the phone.
- **New account:** a Firebase sign-in, Google or email. Require a **verified email** for an email/password target (open question Q6), to avoid moving data to a mistyped account the user can't recover.
- **During the move:** `syncNow` refuses while the marker is set, so nothing is pushed to `ledgers/{oldUid}` from a half-moved state and nothing to `ledgers/{newUid}` before the binding agrees.
- **Rules:** with no rules change, B needs none. The target creates `ledgers/{newUid}` as itself, and `owner_uid` and `memberUids` are rewritten by the re-key. The optional delete needs a narrowly scoped rule, plus `rules.test.js` cases: an owner can delete their own PERSONAL subtree only, a non-owner can't, and SHARED stays as it is.
- **Crashlytics and logs:** never log the uids or the email in plain text. Use `uid_hash6`.

### 6.6 Data-loss risks (B)

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| Unsynced shared or trip rows dropped | Medium | High | Step 1 requires `SyncDataSafetyGate == Safe` across all ledgers before the move |
| Target cloud has data; LWW overwrites newer edits | Medium | Medium | Merge or Cancel only. Name the risk in the dialog. The rescue backup exists. |
| Target built-ins overwrite the moved customisations (R1) | High | Low | Same as the first sync today. Fix R1 first (seed built-ins with `updated_at = 0`), or list it as a known limit |
| Crash between re-key and rebind | Low | High | Marker with resume by checking the DB. Re-key is one transaction. The rebind is a `commit()` |
| User picks the same account | Medium | Low | uid check in step 5 |
| Old copy left in the cloud | High | Low | Done-page notice. Phase 4 delete with the rules change |
| The move interrupted by a Google picker cancel | Medium | Low | Stay in `TargetSignIn` and offer Continue or Cancel |
| Shared membership lost | High | Medium | Guided invite to the new email before switching. Ownership can't move (rules) |

### 6.7 Impact on the walletiq-auth hard rules

| Rule | Change |
|---|---|
| "Rebind only when the email matches **and** is verified" | **Amend.** On the sign-in path this stays the same. Add: "Move (Settings, explicit) may re-key and rebind to a different account only through `AccountMoveCoordinator`, after the passcode, a fresh old-account sign-in, a verified rescue backup and a successful target sign-in." |
| "Never change the binding key schema without updating tests first" | **New key** `account_move_pending` in `app_lock`. Tests come first (`AccountBindingStoreTest`, `AccountMoveStoreTest`). |
| `unbind()` clear list | Unchanged. It must **not** clear `account_move_pending`; add it to the "never cleared by unbind" list with `wipe_pending`. |
| Remembered session or passcode unlock | **Add:** nothing unlocks while `account_move_pending` is set (`MovePending`, like `WipePending`). |
| `syncNow` guard (sync.md invariant) | **Extend:** it refuses while a move is pending. |
| Sync invariant "hard deletes only when left, deleted, purged or wiped" | **Add** "or moved (shared and trip copies, clean only)". |
| `rebind()` keeps `terms_accepted_version` | `moveTo` clears it (Q4), so the new account accepts the Terms. |
| `decideAccount` table | Unchanged. The move's target sign-in skips it. |
| Sign out only locks | Unchanged. The sign-out inside the move is internal and covered by the marker. |

---

## 7. Recommendation

- **Part 1:** build S1 to S4 as specified. It is small, has no auth hard-rule change, and its flags live outside `app_lock`.
- **Part 2: Approach B**, direct move with a local re-key. It keeps data, PIN and preferences on the device, reuses the tested `rekey` and first-sync merge, and is crash-safe with an ordered marker and rollback.
- Ship B in phases: re-key move and resume first, then guided shared-ledger invites, then (with the rules change) the old-copy delete.
- Keep **A** as a fallback if the auth hard-rule amendment is rejected. Consider **C2** (a second `FirebaseApp`) only if deleting the old copy after a verified copy becomes a requirement.

## 8. Risks and mitigations (overall)

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| Notice wording claims "synced" while sync is off | Medium | Medium | Wording table by state. `accountSyncLine` unit tests for each row |
| `lastSyncAt` shows the active trip's time, not the Personal ledger's | High | Low | Personal-only `last_success_at` query |
| New security path (move) introduces a bypass | Low | High | Coordinator-only entry. Marker blocks unlock and sync. Review by `walletiq-auth` rules. Tests first |
| R2 and R3 gaps interact with move or switch | Medium | Medium | Fix R2 (`isEmpty` across all ledgers) and R3 (`erase` disables sync) before or with Part 2 |
| Rules deployed later than the app (delete rule) | Medium | Low | Gate the delete option on a toggle. Treat denial as "kept old copy" |
| Users confuse Move with Switch | Medium | Medium | Intro page compares both in two lines. Link between them |

## 9. Test plan

**Unit (JVM)**
- `AccountNoticeStoreTest`: due or not due by `uid_hash6`; survives `unbind()` without being cleared; the kind is stored.
- `AccountSyncLineTest`: every row of the 5.5 table, the email fallback, and relative time.
- `AccountNoticeViewModelTest`: S1 due after bind, rebind, switch and move; S4 only after the Personal `last_success_at`; S4 suppressed while S1 is due; a background first sync shows on the next foreground.
- `SyncControllerStatusTest`: the Personal-only last sync while a trip is active.
- `LedgerOwnershipMoveTest`: the re-key moves all six scoped tables, marks dirty, drops `sync_state` and quarantine; refuses an existing target; the reverse move restores.
- `AccountMoveCoordinatorTest`: the happy path; same-uid stop; target cloud has data, then Merge or Cancel; unsynced rows block; a missing rescue backup blocks; a stale old session asks for re-auth; each marker step resumes correctly (`TargetSignIn`, `Rekey` before and after commit, `Rebind`); rollback.
- `AccountBindingStoreTest`: `moveTo` writes every key, clears `terms_accepted_version`, keeps the PIN keys; `unbind()` keeps `account_move_pending`.
- `SignInViewModelTest`: `MovePending` at launch; passcode doesn't unlock while the marker is set; the remembered target session finishes `Rebind`.
- `SyncAccountGuardTest`: `syncNow` refuses while a move is pending.
- `AccountDecisionTest`: unchanged, which proves the table didn't move.

**Instrumented**
- `AccountLinkNoticeScreenTest`: sync off and sync on variants, the button hidden with no session.
- `MoveAccountScreenTest`: the gates in order; ERASE is never shown.
- `AccountMoveDeviceTest` (real Room): kill after `Rekey` commit, relaunch, resume.

**Rules** (only if the delete is added): `firestore-tests/rules.test.js`: an owner deletes their own PERSONAL doc and sub-docs; a non-owner is denied; SHARED and TRIP delete rules don't change.

## 10. Open questions for the user

1. **Q1.** Show the full email or the masked `sa•••@gmail.com`? Masked works offline; the full email is only known while a Firebase session is live.
2. **Q2.** Show S1 once to existing installs that were bound before this ships?
3. **Q3.** May `firestore.rules` change so an owner can delete their own Personal ledger subtree? This is needed for "delete the old copy", and later for account deletion.
4. **Q4.** After a move, must the new account accept the Terms again? Assumed yes.
5. **Q5.** When the target account already has a Personal ledger in the cloud, are **Merge both** and **Cancel** enough, or do you also want "Replace the cloud with this phone" (tombstone every remote row first)?
6. **Q6.** Require a verified email for an email/password target account?
7. **Q7.** Should the rescue backup be mandatory for a move (recommended), or optional when sync was on and fully synced?
8. **Q8.** Do the entry points belong in Ledger Details, in Settings → Profile, or both?
9. **Q9.** Fix R2 and R3 in the same release as Part 2?

## 11. Task breakdown (for subagent-driven execution after approval)

- [ ] **Phase 1: account-link surfaces (Part 1)**
  - [ ] 1.1 `AccountNoticeStore` (`account_notices` file) plus tests.
  - [ ] 1.2 A Personal-only `last_success_at` in `SyncController`/`SyncStatus` plus a `SyncControllerStatusTest` case.
  - [ ] 1.3 The pure `accountSyncLine` function, the strings (`account_sync_*`, plurals) and `AccountSyncLineTest`.
  - [ ] 1.4 The S2 line in `DataManagementSection`, with a one-minute ticker.
  - [ ] 1.5 The S3 Account row in Ledger Details (Personal).
  - [ ] 1.6 `AccountNoticeViewModel`, plus `AccountLinkNoticeScreen` (S1) as a `SecureApp` gate after onboarding, plus `link_notice_kind` written in `rebindTo`.
  - [ ] 1.7 The S4 dialog in `MainRoute`.
  - [ ] 1.8 The `ACCOUNT_LINK_NOTICE` toggle, instrumented tests, and updates to `docs/design/auth.md`, `ledgers.md` and `sync.md`.
- [ ] **Phase 2: move core (Part 2, Approach B)** (depends on approval of the 6.7 rule changes)
  - [ ] 2.1 Amend the walletiq-auth skill, the auth.md hard rules and the test table (tests first).
  - [ ] 2.2 `AccountMoveStore` (the `account_move_pending` marker) plus `AccountBindingStore.moveTo` and tests.
  - [ ] 2.3 `LedgerOwnership.move` (and the reverse) plus `LedgerOwnershipMoveTest`.
  - [ ] 2.4 Extend the `SyncController` guard plus `SyncAccountGuardTest`.
  - [ ] 2.5 `AccountMoveCoordinator` (steps 1, 4, 5 and 6, resume, rollback) plus `AccountMoveCoordinatorTest`.
  - [ ] 2.6 `SignInMode.MovePending` and the resume screen, plus `SignInViewModelTest`.
  - [ ] 2.7 The `MoveAccountScreen` wizard (intro, passcode, re-auth, rescue, shared list, target sign-in, merge or cancel, done), plus the `PERSONAL_LEDGER_MOVE` toggle.
  - [ ] 2.8 Instrumented `MoveAccountScreenTest` and `AccountMoveDeviceTest`.
- [ ] **Phase 3: shared ledgers and trips**
  - [ ] 3.1 The shared and trip list with roles; owner "Invite the new email" before the switch.
  - [ ] 3.2 Drop clean local copies on commit; the done page lists the pending invites.
- [ ] **Phase 4: old cloud copy** (only if Q3 is yes)
  - [ ] 4.1 The rules change plus `rules.test.js`; deploy the rules by hand (deployment.md).
  - [ ] 4.2 An adapter `deletePersonalSubtree(uid)`, run while the old session is live; a denial is treated as "kept".
- [ ] **Phase 5: docs**
  - [ ] 5.1 Describe the shipped behaviour in `docs/design/auth.md` (Move section, state diagram, tests), `ledgers.md` (move re-key) and `sync.md` (guard, hard-delete invariant).

## 12. Approval
- [x] Phase 1 (Part 1) approved on: 2026-12-31. Q1 = masked email (`email_hint`). Q2 = yes, existing bound installs see S1 once.
- Comments: Part 2 (move) and Q3–Q9 still open; the S3 "Move to another account" row is not built in Phase 1.
