# Sync failures and recovery

Part of the [Wallet@Ease design](README.md). Related: [sync.md](sync.md) (the sync contract, cycle and engine tables), [ledgers.md](ledgers.md) (roles and the viewer guard), [backup_restore.md](backup_restore.md) (JSON backup and rescue backup), [auth.md](auth.md) (sign-in and Switch account), [testing.md](testing.md).

This doc explains, in plain words, what Wallet@Ease does when cloud sync goes wrong and what the user should do about it. It describes the app as built. [sync.md](sync.md) stays the reference for the sync contract; this doc is the "what happens and what do I do" view on top of it.

## In short

| Question | Short answer | Section |
|---|---|---|
| How does the app behave if sync fails? | The app keeps working on the data on the phone. Nothing waits for the network and nothing is deleted. A change the cloud refuses is parked in a "Couldn't sync" list, and the rest of the ledger keeps syncing. | [1](#1-how-the-app-behaves-when-sync-fails) |
| What should the user do during the failure? | Usually nothing: offline and short errors fix themselves. Sign in again when asked. For parked changes, open **Couldn't sync** and tap **Retry** or **Discard**, or ask the ledger owner. | [2](#2-what-the-user-should-do-during-a-failure) |
| When are parked changes tried again on their own? | When the row is edited again, when the user taps Retry, and once after the app is installed or updated. | [3](#3-when-quarantined-rows-are-retried-automatically) |
| How does reconciliation (conflict resolution) work? | Per row, the newer edit wins (later `updated_at`; a tie goes to the larger `updated_by`). Two custom categories with the same name are merged into one. Discard brings back the cloud copy. | [4](#4-how-conflicts-are-resolved) |
| What is the last rescue, and what should the user do? | Today: save a JSON backup, then Discard what can't sync. Planned: **Backup and reset**, which keeps a full copy, downloads everything again and reconciles the copy with the download. | [5](#5-the-last-resort) |

## Words used in this doc

| Word | Meaning |
|---|---|
| **Ledger** | A personal ledger, a shared ledger or a trip. Each one syncs on its own. |
| **Row** | One stored item: an entry, budget, category, recurring rule, settlement, member or the ledger itself. |
| **Dirty** | A row changed on this phone that the cloud doesn't have yet (`dirty = 1`). The dirty rows are the outbox. |
| **`local_rev`** | A counter on each row that goes up on every local edit. It tells the app "this row changed since it was rejected". |
| **Sync cycle** | One run of `SyncController.syncNow()`: for every ledger, push the dirty rows, then pull the changes from the cloud. |
| **Quarantine** | The `sync_quarantine` table. A pointer to a row the cloud refused, with the reason. The row itself stays where it is, unchanged and still dirty. The user sees it as the **Couldn't sync** list. |
| **Membership check** | A one-off question to the cloud (`ledgersForCurrentUser()`): "which shared ledgers and trips am I still in?" It is always answered by the server, never from a cache. |

## 1. How the app behaves when sync fails

Three rules hold in every failure:

1. **The phone keeps working.** Every read and write goes to the database on the phone first. Sync runs in the background and never blocks the screen.
2. **Nothing is lost silently.** A change leaves the outbox only when the cloud accepts it, or when the user discards it. A ledger is deleted from the phone only when the cloud confirms the user was removed **and** no unsynced change is left in it.
3. **One bad row never blocks the rest.** A refused row is parked in the quarantine and skipped; every other row of the ledger still goes up and comes down.

### The sync cycle and its failure branches

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : START"]
        direction TB
        A1["`**Trigger**
        write, remote change, worker, Sync now`"] --> A2["`**Guard**
        bound account signed in, no wipe`"]
    end
    subgraph S2["2 : PUSH"]
        direction TB
        B1["`**Skip parked rows**
        quarantined at the same local_rev`"] --> B2["`**Viewer check**
        viewer rows parked as VIEWER`"] --> B3["`**Push in chunks**
        500 rows per batch`"]
    end
    subgraph S3["3 : FALLBACK"]
        direction TB
        C1["`**Chunk refused**
        permission denied or invalid data`"] --> C2["`**One row at a time**
        accepted rows marked clean`"] --> C3["`**Park the rejects**
        quarantine, row stays dirty`"]
    end
    subgraph S4["4 : PULL"]
        direction TB
        D1["`**Pull always runs**
        per collection, from the cursor`"] --> D2["`**Newer edit wins**
        per row`"] --> D3["`**Self-heal**
        own personal ledger, once per run of the app`"]
    end
    subgraph S5["5 : MEMBERSHIP CHECK"]
        direction TB
        E1["`**Ask the cloud once**
        shared or trip, after a refusal`"]
        E1 --> E2["`**Still a member**
        keep everything`"]
        E1 --> E3["`**Removed**
        park as REMOVED, or delete the copy`"]
    end
    subgraph S6["6 : RESULT"]
        direction TB
        F1["`**IDLE**
        all synced`"]
        F2["`**ATTENTION**
        sync works, some rows parked`"]
        F3["`**OFFLINE or ERROR**
        cycle stopped, unsent rows stay dirty`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4
    S4 --> S5
    S5 --> S6

    classDef input fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef step fill:#eeeeee,stroke:#616161,color:#212121
    classDef warn fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef ok fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef bad fill:#ffebee,stroke:#c62828,color:#b71c1c
    class A1,A2 input
    class B1,B2,B3,D1,D2 step
    class C1,C2,C3,E1,E3 warn
    class D3,E2,F1 ok
    class F2 warn
    class F3 bad
    style S1 stroke:#1565c0
    style S2 stroke:#616161
    style S3 stroke:#ef6c00
    style S4 stroke:#616161
    style S5 stroke:#ef6c00
    style S6 stroke:#2e7d32
```

Read it left to right. Column 5 branches: the answer is either "still a member" or "removed". Column 6 lists the three possible results; a cycle ends in exactly one of them. A network or session failure can stop the cycle at the push or the pull; it jumps straight to OFFLINE or ERROR. Chunks the server already accepted in that cycle are marked clean; every row not yet accepted stays dirty for the next cycle.

### Sync states and where they show

`SyncStatus.state` is one of five values. The user sees them in **Settings → Data Management**, under the **Online sync** switch.

| State | Meaning | What the user sees |
|---|---|---|
| `SYNCING` | A cycle is running. | Account line "Syncing to %1$s…" (masked email); **Sync now** is disabled. |
| `IDLE` | Sync is on and nothing failed. | Account line "Synced to %1$s · 2 minutes ago" (masked email, relative time), or "N changes waiting to sync to %1$s" (plurals) while the active ledger still has dirty rows. |
| `ATTENTION` | Sync works, but the cloud refused some rows (the quarantine is not empty, on any ledger). | The account line uses the Personal ledger's time (see IDLE), shown in the theme's tertiary colour, **not** in red. Below it, a row "%1$d change couldn't sync" / "%1$d changes couldn't sync" (`sync_issues_count`) that opens the **Couldn't sync** page. |
| `OFFLINE` | The network was unavailable. | Account line "Offline · syncs to %1$s when online" (masked email) in red. |
| `ERROR` | The last cycle failed for another reason. | Account line "Couldn't sync to %1$s" (masked email) in red. Below it, a separate line (`sync_error_text`) with the raw error text, for example "Sign in again to sync", "You were removed from a ledger", or an English error message (see the table below). |

- **The account line** shows under the Online sync switch in Settings → Data Management (see [auth.md § "Which account is my Personal ledger linked to?"](auth.md#which-account-is-my-personal-ledger-linked-to) for the full S2 table). First match wins: signed out, sync off, SYNCING, OFFLINE, ERROR, dirty > 0, synced, never synced.
- **ATTENTION is live.** It follows the quarantine table, so it appears as soon as a row is parked and goes back to IDLE as soon as the list is emptied by Retry or Discard, without waiting for a sync.
- **The "couldn't sync" row stays visible even when sync is turned off,** as long as rows are parked.
- **Snackbars:** a manual **Sync now** that fails shows "Sync failed. Try again later." A Retry or Discard whose **local step** fails (a database error) shows "Couldn't finish. Try again." The sync that follows a Retry or Discard reports through the status line only, so a successful **Discard all** on a ledger you were removed from shows "You were removed from a ledger", not a failure.
- **Error texts are raw.** `SyncStatus.error` is plain English from `SyncController` and `SyncEngine`, not from `strings.xml` (see [Known gaps](#6-known-gaps)).

### Each failure, one by one

| Failure | What the app does | What the user sees | State |
|---|---|---|---|
| **Offline** (Firestore `UNAVAILABLE`) | The cycle stops for all ledgers. Nothing is parked. Chunks the server already accepted are marked clean; every other row stays dirty. The background job asks WorkManager to retry, and jobs only run with a network connection. | "Network unavailable". The app works normally on local data. | `OFFLINE` |
| **Timeout or another server error** (for example `DEADLINE_EXCEEDED`) | That ledger's cycle fails and its rows stay dirty; the other ledgers still sync. The background job retries. | The raw error text from the backend. | `ERROR` |
| **Session expired** (`UNAUTHENTICATED`) | The cycle stops for all ledgers. Chunks already accepted are marked clean; the other rows stay dirty. The one-time background job gives up; the 15-minute job keeps trying. | "Sign in again to sync". Passcode and fingerprint still unlock the local data. | `ERROR` |
| **One row refused** (`PERMISSION_DENIED` or `INVALID_ARGUMENT`) | The chunk is sent again one row at a time. The rows the cloud accepts are marked clean. The refused row is parked with reason `PERMISSION_DENIED` or `INVALID` at its current `local_rev`, and later cycles skip it. The pull still runs, so changes from others still arrive. On a shared ledger or trip, the membership check runs once; if the user is still a member, the cycle counts as a success. | Row in **Couldn't sync** with "The cloud didn't accept this change." or "The cloud couldn't read this change." | `ATTENTION` |
| **A whole batch refused** | Same as above: the one-by-one fallback finds the rows that are really refused, and only those are parked. If the network or session fails during the fallback, the push stops there, the rest stays dirty, the pull still runs, and the result is offline or session expired. | Only the truly refused rows are listed. | `ATTENTION` (or `OFFLINE`/`ERROR`) |
| **Viewer edits a shared ledger or trip** | A viewer can't change the ledger. The app hides the add button and ignores taps on the editors; `LedgerStore` refuses any write with `ReadOnlyLedgerException`, including a JSON restore into the active viewer ledger. If a dirty row exists anyway (for example, written before the owner made the user a viewer), sync never pushes it: it is parked with reason `VIEWER`. | "You can only view this ledger." as a message on a refused write, and as the reason in **Couldn't sync**. | `ATTENTION` |
| **Removed from a shared ledger or trip, with unsynced changes** | A refusal triggers the membership check. When the cloud confirms the ledger is no longer listed, every unsynced row of that ledger is parked with reason `REMOVED`, and the ledger **stays** on the phone. Nothing is deleted. | The ledger is still there; its unsynced rows show in **Couldn't sync** with "You were removed from this ledger." | `ATTENTION` |
| **Removed, nothing unsynced** (or the last parked row was discarded) | The local copy of the ledger is deleted. If it was the active ledger, the personal ledger becomes active. | The ledger disappears; status "You were removed from a ledger". | `ERROR` until the next good cycle |
| **Membership check failed** | Nothing is parked, relabelled or deleted. The next cycle asks again. | "Cannot verify ledger membership: …" | `ERROR` |
| **Still a member, but the pull was refused** | Nothing changes. | "Temporary permission error: …" | `ERROR` |
| **Shared ledger never synced and not listed** | Nothing changes: the ledger can't be created, which doesn't prove a removal. | "Cannot access ledger: …" | `ERROR` |
| **Own personal ledger missing in the cloud** (for example, deleted in the Firebase console) | **Self-heal.** When the pull is refused, or the write of the personal ledger document itself is refused with `PERMISSION_DENIED`, the app marks the whole personal ledger for upload again (`markLedgerForReupload`: every row dirty, its parked rows released, pull cursors back to 0) and runs the cycle once more. The ledger document goes first, which recreates it. This happens at most once per ledger per run of the app; a pass cut short by the network or an expired session doesn't use it up. A single refused row while the pull still works does **not** start it: a readable ledger proves its document exists, so a re-upload of every row could not help (the row is parked as usual). Local data is never deleted or changed. | Nothing, if it works. If it is still refused, the rows show in **Couldn't sync** (push) or "Permission denied for personal ledger" (pull). | `IDLE`, else `ATTENTION` or `ERROR` |
| **Signed in as a different account, or a wipe is pending** | No cycle runs at all: no push, pull, delete or discovery. This protects the old account's data during Switch account. | A manual **Sync now** shows "Sync failed. Try again later." | unchanged |

**Member rows.** An owner who renames another member only sends the fields the rules let an owner change (`displayName`, `role`, `status`, plus the stamps `updatedAt`, `updatedBy` and `serverUpdatedAt`; see `MemberPushFields`). `deleted` and `schema` are left out, so a future `schema` stamp can't block a rename; the merge keeps the cloud values. This was the original cause of a trip that could not sync at all.

## 2. What the user should do during a failure

| Situation | Message shown | What to do | What happens next |
|---|---|---|---|
| Offline | "Network unavailable" | **Wait.** Keep using the app. | The next sync after the connection comes back sends everything. |
| Timeout or server error | The raw error text from the backend | **Wait**, or tap **Sync now** later. | The background job retries; the rows stay dirty until accepted. |
| Session expired | "Sign in again to sync" | **Sign in again** with the same account (Settings → Sign out locks the app; signing back in with the bound account restores the session). | The next sync sends all waiting changes. |
| A change the cloud didn't accept | "The cloud didn't accept this change." | Open the **"N changes couldn't sync"** row. If something has changed since (the owner gave you edit rights, the app was updated), tap **Retry**. If the change isn't needed, tap **Discard**. You can also **edit the row** again, which gives it a fresh try. | Retry: sent again now; if accepted, it leaves the list; if refused again, it comes back. Discard: the change is removed from the phone and the cloud version (if any) comes back. |
| A change the cloud couldn't read | "The cloud couldn't read this change." | Usually an app bug. **Update the app** when a new version is out, or **Discard** the change. Editing the row also retries it. | The first start after an update clears the list once, so the row is sent again with the fixed app. |
| You only view this ledger | "You can only view this ledger." | **Ask the owner** to make you an editor, then tap **Retry**. Otherwise tap **Discard**. Retry alone does nothing while you are still a viewer. | After a role change: Retry sends it. If the phone hasn't received the new role yet, the first Retry parks the row again (the role check runs before the pull that brings the new role); tap **Retry** a second time. Discard: the phone matches the cloud again. |
| Removed from a shared ledger or trip | "You were removed from this ledger." | **Ask the owner** to invite you again, **accept the new invite** (the invite banner in the app), then tap **Retry**. Retry before accepting just parks the rows again. If the changes aren't needed, **Discard** them (or **Discard all** for the ledger). Save a JSON backup first if you want to keep a copy. | Once nothing unsynced is left, the sync that follows removes the ledger from the phone and switches to the personal ledger if it was active. |
| Removed, nothing unsynced | "You were removed from a ledger" | Nothing to do. Ask the owner if it was a mistake. | The status clears on the next good sync. |
| Membership check failed, temporary permission error | "Cannot verify ledger membership: …", "Temporary permission error: …" | **Wait** and try **Sync now** later. | Nothing was changed; the next cycle asks again. |
| Personal ledger still refused after the self-heal | Rows in **Couldn't sync**, or "Permission denied for personal ledger" | Restart the app once (force stop it in Android settings, then open it; a new run of the app allows one more self-heal), then **Retry**. If it is still refused, keep the data safe with **Save JSON backup** and contact support. See [5](#5-the-last-resort). | The data stays on the phone; nothing is deleted. |
| A Retry or Discard whose local step fails | "Couldn't finish. Try again." | Tap it again later. | The list reloads either way. A failed sync after a successful Retry or Discard is not shown here; it shows in the status line. |

**The Couldn't sync page** (Settings page 8) lists the parked rows grouped by ledger, oldest first:

- Each row shows its kind and a short description, for example "Entry · Groceries · $ 12.50", and the reason. A row that no longer exists on the phone shows "Removed item"; a ledger that is gone shows "Unknown ledger".
- **Retry** and **Discard** sit on each row. **Discard all** sits on each ledger's header. **Retry all** is in the bottom bar.
- Discard asks first: "This change will be removed from this device." or, for Discard all, "These changes will be removed from this device."
- When the list is empty it shows "Everything is synced."

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph Q1["PARKED"]
        direction TB
        P1["`**Cloud refuses a row**
        rules or bad data`"] --> P2["`**Entry in sync_quarantine**
        row stays dirty, skipped`"]
    end
    subgraph Q2["SHOWN"]
        direction TB
        S1["`**Settings row**
        N changes couldn't sync`"] --> S2["`**Couldn't sync page**
        Settings page 8`"]
    end
    subgraph Q3["TRY AGAIN"]
        direction TB
        T1["`**Edit the row**
        local_rev changes`"]
        T2["`**Retry**
        entry released, sync now`"]
        T3["`**Install or update**
        whole list released once`"]
    end
    subgraph Q4["GIVE UP"]
        direction TB
        G1["`**Discard**
        local change removed`"] --> G2["`**Pull**
        cloud copy comes back`"]
    end
    Q1 --> Q2
    Q2 --> Q3
    Q2 --> Q4

    classDef warn fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef input fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef ok fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef bad fill:#ffebee,stroke:#c62828,color:#b71c1c
    class P1,P2 warn
    class S1,S2 input
    class T1,T2,T3 ok
    class G1,G2 bad
    style Q1 stroke:#ef6c00
    style Q2 stroke:#1565c0
    style Q3 stroke:#2e7d32
    style Q4 stroke:#c62828
```

### What Retry and Discard do exactly

- **Retry** (`SyncController.retryQuarantined`) removes the matching entries from the quarantine (one row, or everything for **Retry all**) and runs a sync. The row is still dirty, so it is pushed again. Retrying the **ledger** row releases every parked row of that ledger, because its other rows were most likely refused only because the ledger document was missing, and the ledger document is pushed first.
- **Discard** (`SyncController.discardQuarantined`, through `SyncEngine.discard`) makes the phone match the cloud again, in one database transaction per row:
  - An entry, budget, category, recurring rule, settlement or member row is deleted from the phone (an entry together with its trip splits). The next pull brings the cloud version back if there is one. A change that only lived on the phone is gone.
  - The ledger row itself is never deleted. It is marked clean, so the pull restores the cloud copy.
  - A row edited again after it was parked is **not** deleted: only its quarantine entry is released, so the newer edit is pushed.
  - The discard step itself never starts the personal-ledger self-heal. The sync that runs right after it can, like any other sync, if that sync is refused on the own personal ledger.
- Both wait for a running sync to finish first, so they never race it.
- **The result is the local step's.** The follow-up sync still runs, but only a failed local step shows "Couldn't finish. Try again."; the sync's own outcome shows in the status line.
- **With sync turned off,** the local step still runs (Retry releases the entries; Discard deletes the local change) and no message is shown, but the follow-up sync is refused. After a Discard the cloud copy comes back only once sync is turned on again.
- **A ledger's parked rows go with the ledger.** Leaving a ledger, deleting it, being removed from it, erasing the device and a rebind (the personal ledger moves to the new uid, and every row gets a fresh try) all delete that ledger's quarantine entries.

## 3. When quarantined rows are retried automatically

A parked row is skipped only while its `local_rev` is the same as when it was refused. Three things give it a fresh try:

| Trigger | How | Notes |
|---|---|---|
| **The row is edited** | Any edit raises `local_rev`, so the next cycle no longer sees it as parked and pushes it. | If the cloud accepts it, the entry is removed. If it refuses again, the entry is replaced with the new `local_rev`. |
| **Retry** | The user taps Retry or Retry all on the Couldn't sync page. | Runs a sync at once. |
| **App installed or updated** | `QuarantineReleaseOnUpdate.runOnce()`, called from `WalletAtEaseApplication.onCreate` on a background thread, compares the install time (`PackageInfo.lastUpdateTime`) with the value stored in the `sync_quarantine` preferences file. When it changed, it clears the whole quarantine once. | It does **not** start a sync itself. The rows go up with the next sync, usually the one that runs when the app comes to the foreground; if that sync starts before the release finishes, they go up with the one after. A debug reinstall counts as an update. |

Nothing else retries a parked row. Viewer rows are parked again at once on Retry while the user is still a viewer.

## 4. How conflicts are resolved

This is the reconciliation that happens on every pull.

**Last writer wins, per row.** When a row comes down from the cloud:

| Row on this phone | Condition | Result |
|---|---|---|
| Missing, or not changed here | any | The cloud version is stored. |
| Changed here (dirty) | The phone's `updated_at` is later | The phone's version is kept and pushed next. |
| Changed here (dirty) | Same `updated_at`, and the phone's `updated_by` is the larger string | The phone's version is kept. |
| Changed here (dirty) | otherwise | The cloud version wins; the phone's edit is replaced. |

- **Whole rows, not fields.** Two people editing different fields of one entry: one of the two edits is lost.
- **An entry and its splits change together.** The splits are replaced from the incoming entry.
- **The clock is the phone's clock.** A phone whose clock runs ahead wins every conflict.
- **Categories with the same name.** Before the rule above, a category arriving with the same parent and name (ignoring case) as a different local one is merged: the built-in one is kept if there is one, otherwise the smaller id. Entries, rules and budgets pointing at the other one are moved over, and the other one is deleted, so every phone ends up with one category.
- **Turning sync on with data on both sides.** The user picks "Merge both (recommended)" (union by id, with the category merge above) or keeps the cloud data. See [sync.md](sync.md#turning-sync-on-and-the-first-sync-merge).
- **Discard** is a manual reconcile for one row: the phone's version goes, the cloud's version comes back (section 2).
- **Rows sent twice are harmless.** Pulls start 30 seconds before the last cursor, and re-applying the same row changes nothing under last writer wins.

## 5. The last resort

### Today

When Retry doesn't help and the data matters, this is what the user can do with the app as built:

1. **Keep a copy.** Settings → Data Management → **Save JSON backup**. The backup holds the active ledger (see [backup_restore.md](backup_restore.md)). Repeat for each ledger that has parked rows.
2. **Ask the owner** of a shared ledger or trip to restore your access (invite again, or make you an editor), then **Retry**.
3. **Discard** what still can't sync. The phone then matches the cloud again.
4. If a change is still needed, enter it again after the access is fixed, or restore it from the JSON backup.
5. For a personal ledger that stays refused after reopening the app, keep the backup and contact support: the cause is usually on the server side (for example, security rules that are older than the app).

### Planned: Backup and reset

> **Planned, not built.** This section describes the approved design. It will be updated when the feature ships.

**Backup and reset** will be one action in Settings → Data Management for a phone whose sync is badly stuck. The user stays signed in and the phone stays bound to the account; only ledger data is wiped and downloaded again, and nothing that only exists on the phone is lost.

What the user will do:

1. Be signed in, with sync on and the phone online. Otherwise the action is disabled with the reason.
2. Save a verified backup (required). The app also makes a full, verified copy of the phone's database (the pre-reset copy).
3. Type `ERASE` to confirm.
4. The app wipes the ledger data (account, passcode, settings and places stay) and downloads every ledger again from the cloud.
5. Look at the reconcile preview, for example "14 changes only on this device will be restored · 3 edits: cloud version is newer, kept · 2 skipped (you were removed from Office)", and tap **Reconcile**. Nothing is written before that tap.
6. If anything fails after the wipe (offline, download error, the app was closed), tap **Undo reset** to get the phone back exactly as it was.

How reconcile will compare the pre-reset copy with the download, row by row, per ledger:

| Case | Example | What happens |
|---|---|---|
| Same in both | most rows | Nothing |
| **Only in the pre-reset copy** | an entry that never uploaded; a ledger deleted in the console | **Brought back** and uploaded |
| Only in the cloud | added on another device after the copy | Kept, never deleted |
| In both, different | edited on two devices | **Newer edit wins** (the same rule as sync); the older version is counted as a conflict |
| Deleted in the cloud, alive in the copy | someone deleted it later | Stays deleted if the delete is newer; brought back if the copy's edit is newer |
| Category with the same name, different id | custom "Gym" created twice | Merged into one, as in section 4 |
| Shared ledger or trip you're no longer in, or only view | removed while resetting | Skipped and listed as "couldn't bring back" |

Restored rows will keep their original `updated_at`, be marked dirty and go up through the normal sync, so a restored row the cloud refuses lands in **Couldn't sync** like any other. A missing personal ledger comes back through the self-heal.

## 6. Known gaps

| Gap | Effect |
|---|---|
| **Release on install or update doesn't start a sync.** | Released rows wait for the next sync trigger (foreground start, a write, the 15-minute job, Sync now). |
| **Some controls stay visible for viewers but do nothing.** Home's add expense and add income buttons, the calendar's add-for-day, and Edit and Delete in the entry preview. | Tapping them does nothing. The data layer still refuses the write. |
| **The self-heal runs at most once per ledger per run of the app**, and only on a refused pull or a `PERMISSION_DENIED` write of the personal ledger document (never on a single refused row under a readable ledger, never on an `INVALID` row). | A second refusal in the same run stays parked until the app is restarted and the user retries. |
| **Parked rows still count as waiting.** They stay dirty. | The active ledger's status line can show "%1$d changes waiting" while sync is in ATTENTION. The count is also only refreshed when the state, the error, the active ledger or the number of parked rows changes, so it can be stale after other edits. |
| **Error texts are English and raw** (`SyncStatus.error`). | They aren't translated and can show backend detail. |
| **Discarding a category can leave entries pointing at nothing.** Discard deletes a parked category even when entries, recurring rules or budgets on the phone still use it. | For a category that only ever existed on the phone (never accepted by the cloud), the pull brings nothing back, so those rows keep a dangling category id. |
| **The engine doesn't log quarantines.** | Read the `sync_quarantine` table to see what was parked and why (section 7). |

## 7. Troubleshooting for developers

### Logcat

```bash
adb logcat -s WalletAtEase SyncController
```

| Tag | Lines worth reading |
|---|---|
| `WalletAtEase` | `RealtimeSyncCoordinator: sync failed` (with the exception), `Sync action failed` (Settings toggle or Sync now), `Removed from a ledger with N unsynced change(s)`, `Ledger discovery failed`, `Discovered N remote ledger(s)`, `Quarantine release on update failed`, `Could not read the install time; quarantine kept` |
| `SyncController` | `Quarantine action failed` (a Retry or Discard whose local step threw) |
| `Firestore` | the Firestore SDK's own warnings |

### Inspect `sync_quarantine` on a device

The debug build is `com.sparkwave.walletatease.dev` and the database file is `expenses.db`. Either use Android Studio's App Inspection → Database Inspector, or copy the files and open them locally:

```bash
mkdir -p /tmp/walletatease-db && cd /tmp/walletatease-db
for f in expenses.db expenses.db-wal expenses.db-shm; do
  adb exec-out run-as com.sparkwave.walletatease.dev cat databases/$f > $f
done
sqlite3 expenses.db "SELECT ledger_id, collection, row_id, local_rev, reason, detail, datetime(rejected_at/1000,'unixepoch') FROM sync_quarantine ORDER BY rejected_at;"
sqlite3 expenses.db "SELECT ledger_id, collection, cursor_ms, last_success_at, last_error FROM sync_state;"
sqlite3 expenses.db "SELECT id, uid, role, status, dirty, local_rev FROM ledger_members WHERE dirty = 1;"
```

- `detail` holds the backend message of the refusal.
- A parked row is skipped only while the row's own `local_rev` equals the entry's `local_rev`.
- `run-as` works only on the debug build.

### Reproduce a rule denial with `firestore-tests`

The rules tests run against the local Firestore emulator, never the real project (see `firestore-tests/README.md`):

```bash
firebase emulators:exec --only firestore "cd firestore-tests && npm test"
```

1. Copy the payload the app really sends: `core/sync/tables/*Table.kt` builds it, `FirestoreSyncAdapter.push()` adds `updatedAt`, `updatedBy`, `deleted`, `serverUpdatedAt` and `schema`, and `MemberPushFields` trims another member's row.
2. Add a test to the `sync payload shapes` block of `firestore-tests/rules.test.js`; its first test, "owner rename with trimmed member payload is allowed", is a worked example (the owner rename that once blocked a trip). Seed the "before" state with `withSecurityRulesDisabled`, act as the user with `authenticatedContext`, and expect `assertFails` for the refusal (or `assertSucceeds` once fixed).
3. Scratch reproductions can go under `../../firestore-tests/test_sample` while you work. That folder is git-ignored, so it exists only on your machine: move the case into `rules.test.js` before you finish.

The deployed rules can lag the repo, and the app can't tell. A row that the tests accept but the phone parks as `PERMISSION_DENIED` usually means the rules in the Firebase project are older than `firestore.rules`.

### Where the code lives

| Piece | File |
|---|---|
| Cycle, fallback, quarantine, membership check, self-heal, discard | `core/sync/SyncEngine.kt` |
| `syncNow`, status (`ATTENTION`), Retry, Discard | `core/sync/SyncController.kt`, `core/sync/SyncStatus.kt` |
| Quarantine table and descriptions | `core/sync/quarantine/SyncQuarantineStore.kt` |
| Release on install or update | `core/sync/quarantine/QuarantineReleaseOnUpdate.kt` |
| Error mapping, member trim | `core/sync/firestore/FirestoreSyncAdapter.kt`, `core/sync/firestore/MemberPushFields.kt` |
| Viewer guard | `core/data/database/LedgerStore.kt` (`isActiveLedgerReadOnly`, `requireWritable`), `feature/main/LedgerViewModel.kt` (`canEdit`) |
| Couldn't sync page | `feature/settings/syncissues/` (`SyncIssuesScreen`, `SyncIssuesViewModel`) |
| Background retries | `core/sync/SyncWorker.kt` |
| Tests | `SyncEnginePushTest`, `SyncEngineMembershipTest`, `PersonalLedgerSelfHealTest`, `SyncControllerStatusTest`, `QuarantineActionsTest`, `SyncIssuesViewModelTest`, `ViewerGuardTest` |
