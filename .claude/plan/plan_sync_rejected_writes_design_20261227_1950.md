# Sync: rejected writes, quarantine and rule-mismatch fixes

Status: draft for approval (2026-12-27)
Related: [`sync.md`](../../docs/design/sync.md), [`ledgers.md`](../../docs/design/ledgers.md), [`database.md`](../../docs/design/database.md), repro `../../firestore-tests/test_sample`

## 1. Why

A trip owner renamed a member. The sync push for that member row was denied by `firestore.rules` (it added `createdAt`, which `invite()` never wrote). Because every dirty row of a ledger goes up in one all-or-nothing batch, the whole ledger stopped syncing, both push and pull, and every cycle reported `Cannot access ledger with unsynced changes` forever. An audit found more writes the rules deny and more ways one row can block a ledger.

**Goal:** a write the backend rejects for good must never block the rest of the ledger, never be silently lost, and must be visible to the user with Retry and Discard.

## 2. Goals, non-goals, anti-goals

**Goals**
- G1. Fix the confirmed rule mismatches (section 4).
- G2. One permanently rejected row never blocks other rows, and never blocks the pull.
- G3. Rejected rows are parked in a quarantine (a dead-letter list), shown to the user with **Retry** and **Discard**, and released automatically when the row is edited again or the app is updated.
- G4. Rules tests cover the real document shapes, so this class of bug is caught before it ships.

**Non-goals**
- Changing `firestore.rules` semantics. The fixes are on the client; the rules stay as they are.
- Per-field conflict resolution (last writer wins per row stays).
- A read-only mode for removed members.

**Anti-goals** (failure even if it "works")
- Losing a user's unsynced change without them choosing Discard.
- Quarantining on transient errors (network, timeout, session). Those keep today's retry behaviour.
- Retry storms: a quarantined row must not be re-sent every cycle.

## 3. Approaches considered (resilience)

| # | Approach | Trade-off |
|---|---|---|
| 1 | When a batch is denied, retry each row on its own. Failed rows stay dirty and are retried every cycle. | No schema change, but each stuck row costs a write every cycle forever, and there is no user action. |
| **2 (chosen)** | Same per-row fallback, plus a **quarantine table** so rejected rows stop retrying until edited, retried, discarded or the app updates. | Needs Room v13 and a migration. Gives the user Retry/Discard and stops the retry loop. |
| 3 | Only split the ledger and member rows into their own batch. | Smallest change, but one bad entry still blocks all entries. |

The user picked **2** with **Retry and Discard** in the UI.

## 4. Rule-mismatch fixes (audit results, verified against the code)

| # | Scenario | Cause | Fix |
|---|---|---|---|
| F1 | Owner renames another member: push denied | `invite()` writes no `createdAt`; `MembersTable` pushes the full row; the owner branch allows only `role/status/displayName` | (a) `invite()` writes `createdAt`. (b) `MembersTable` pushes **only** `displayName`, `role`, `status` (plus the adapter stamps) when the row's `uid` is not the signed-in uid. Own row: full payload, as today. Safe because other people's member rows only become dirty through `renameMember` (`FirestoreCollaborationService.kt:725`); the remote doc always exists already. |
| F2 | VIEWER edits locally: every write denied | No role check on any local write path (`!isViewerAfter` in the rules) | Block in the app. `LedgerStore` write methods refuse writes to a SHARED/TRIP ledger where the signed-in user's `ledger_members.role` is `VIEWER`. The UI hides or disables add/edit/delete for viewers. Defence in depth: `SyncEngine` never pushes for a ledger where the user is VIEWER (rows go to quarantine with reason `VIEWER`). |
| F3 | Removed member with unsynced changes stays stuck forever | `handleSyncError` returns early on `dirtyCount > 0` before verifying membership | Verify membership first. If removal is confirmed: quarantine every non-quarantined dirty row with reason `REMOVED`, keep the ledger, return `RemovedWithUnsyncedChanges` (shown as quarantine, not an error loop). When no dirty rows remain (all discarded), the existing removal path deletes the ledger on the next sync. |
| F4 | A denied push skips the pull | `PermissionDeniedException` from `push` aborts `syncLedger` | The pull always runs after the push phase, whatever happened to individual rows. A pull that is itself denied keeps today's `handleSyncError` path. |
| F5 | Chunked push (>500 rows): earlier chunks committed but nothing marked clean | `PushResult` has no per-record info | The adapter reports which records were committed; the engine marks exactly those clean. |
| F6 | Ledger doc pushed by a non-owner, or a ledger owned by nobody signed in (debug `createLocalSharedLedger` uses `owner_uid = 'debug-owner'`) | `LedgersTable` decides ownership from `updated_by`, not from the signed-in uid | `LedgersTable` pushes a ledger row only when `owner_uid` equals the signed-in uid (or is blank on a PERSONAL ledger, which is adopted). Otherwise it marks the row clean without pushing, as it does today for non-owners. |

Checked and **not** a problem: rebind of the personal ledger (`LedgerOwnership.rekey` moves the id to the new uid; it keeps `updated_by = oldUid`, so the `updated_by` check in `LedgersTable` had to go, see F6 and the final review finding I2; rekey deletes the ledger's quarantine entries, since every row is bumped); non-owners renaming other members (`renameMember` already blocks it); hard deletes (the app only soft-deletes with `deleted = true`).

## 5. Quarantine design

### 5.1 Table (Room v13)

`sync_quarantine`

| Column | Type | Notes |
|---|---|---|
| `ledger_id` | TEXT NOT NULL | PK part |
| `collection` | TEXT NOT NULL | `ledgers`, `members`, `entries`, … PK part |
| `row_id` | TEXT NOT NULL | PK part |
| `local_rev` | INTEGER NOT NULL | The row's `local_rev` when it was rejected |
| `reason` | TEXT NOT NULL | `PERMISSION_DENIED`, `INVALID`, `VIEWER`, `REMOVED` (persisted keys, never localized) |
| `detail` | TEXT | Backend message, for diagnostics only |
| `rejected_at` | INTEGER NOT NULL | epoch ms |

Primary key `(ledger_id, collection, row_id)`. Index on `ledger_id`. Migration `12 → 13` creates the table; the legacy `1..10 → 12` path must also reach 13. The exported schema `app/schemas/…/13.json` is generated by the build (a necessary change to an otherwise off-limits folder).

The row's data is never moved or copied. The quarantine is only a pointer.

### 5.2 Sync flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["COLLECT : dirty rows"]
        direction TB
        A1["`**Read dirty rows**
        every SyncTable`"] --> A2["`**Skip quarantined**
        same local_rev`"] --> A3["`**Viewer guard**
        VIEWER rows to quarantine`"]
    end
    subgraph S2["PUSH : batch first"]
        direction TB
        B1["`**Push in batches**
        500 per chunk`"] --> B2["`**Mark committed clean**
        per record`"]
    end
    subgraph S3["FALLBACK : on denial"]
        direction TB
        C1["`**Retry one by one**
        rows of the denied chunk`"] --> C2["`**Accepted**
        mark clean`"] --> C3["`**Denied**
        add to quarantine`"]
    end
    subgraph S4["PULL : always"]
        direction TB
        D1["`**Pull every collection**
        cursor based`"] --> D2["`**Report status**
        quarantined count`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4

    classDef collect fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef push fill:#eeeeee,stroke:#616161,color:#212121
    classDef fallback fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef pull fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class A1,A2,A3 collect
    class B1,B2 push
    class C1,C2,C3 fallback
    class D1,D2 pull
    style S1 stroke:#1565c0
    style S2 stroke:#616161
    style S3 stroke:#ef6c00
    style S4 stroke:#2e7d32
```

Rules for the fallback:
- Only `PERMISSION_DENIED` on a **single-row** write quarantines a row. A batch denial only triggers the one-by-one retry.
- Network, unavailable or session errors stop the push as today (rows stay dirty, no quarantine).
- A row whose current `local_rev` is higher than the quarantined `local_rev` is not skipped: the user changed it, so it gets a fresh try (its quarantine entry is deleted when it is accepted or replaced when it is denied again).
- Ledger order is kept: the ledger doc goes first so a first-time create still lands before its rows.

### 5.3 Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Dirty: local edit
    Dirty --> Clean: push accepted
    Dirty --> Quarantined: single-row push denied
    Quarantined --> Dirty: row edited again
    Quarantined --> Dirty: Retry, or app version changed
    Quarantined --> Discarded: Discard
    Clean --> Dirty: local edit
    Discarded --> [*]
```

- **Release on app update:** at startup, if the stored `PackageInfo.lastUpdateTime` differs from the running one, clear the quarantine once, so rows rejected because of an app bug (like F1) are retried with the corrected payload. `lastUpdateTime` changes on every install, including a debug reinstall without a `versionCode` bump, which `versionCode` would miss. This is how the stuck Miami trip heals.
- **Retry:** deletes the entries (one, one ledger, or all) and runs `syncNow()`.
- **Discard** (one row, or "Discard all" for one ledger) makes the device match the cloud again, with no need to know whether the row ever reached the cloud:
  - **sub-collection rows** (entries, categories, members, …): hard-delete the local row (and its `entry_splits` for an entry), delete the quarantine entry, and reset that collection's pull cursor for the ledger to 0. The next pull re-inserts the cloud version if one exists; a change that only ever existed on this device simply stays gone.
  - **the ledger row itself:** never deleted by Discard. Mark it clean, delete the entry, reset the `ledgers` cursor, so the pull restores the cloud copy.
  - **`REMOVED` rows:** the pull is denied for a removed member, so nothing comes back. Discard just deletes them, and once no dirty rows remain the existing removal path deletes the ledger on the next sync.
- **Ledger removed or wiped:** its quarantine entries are deleted with it (part of the removal transaction and of the account wipe).

### 5.5 Engine details (settled during review)

- **Which errors quarantine:** only a **single-row** write denied with `PERMISSION_DENIED` (reason `PERMISSION_DENIED`) or `INVALID_ARGUMENT` (reason `INVALID`). Every other code (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, `UNAUTHENTICATED`, `FAILED_PRECONDITION`, `RESOURCE_EXHAUSTED`, …) keeps today's behaviour: rows stay dirty and the cycle retries later. Reason keys, final for v13: `PERMISSION_DENIED`, `INVALID`, `VIEWER`, `REMOVED`.
- **Membership check:** after the push phase of a SHARED/TRIP ledger, if at least one row was denied (or the pull is denied), run `ledgersForCurrentUser()` once. If the ledger is missing from a successful answer, the user was removed: relabel that ledger's quarantine entries `REMOVED` and quarantine its remaining dirty rows as `REMOVED`. A failed membership query proves nothing and changes nothing.
- **Ledger doc quarantined:** its child rows are still tried one by one (one denied write each, once). Retry releases the ledger doc and its children together, because the ledger doc is pushed first.
- **Viewer role, source of truth:** the local `ledger_members` row for the signed-in uid, which sync pulls from the cloud. If the row is missing (just joined, not pulled yet), the guard allows the write and the rules stay the final judge; a denial then lands in quarantine as usual.
- **Viewer guard, how it refuses:** the UI hides or disables every add/edit/delete for viewers, so the guard should never fire in practice. `LedgerStore` write methods throw a single typed `ReadOnlyLedgerException`; `LedgerViewModel` catches it where it already catches write failures and shows `UiText.Res(R.string.ledger_error_read_only)`. No write method changes its signature.

### 5.4 What the user sees

- `SyncStatus` gains `quarantinedCount`. When it is above 0 and nothing else failed, the state is a new `ATTENTION` instead of `ERROR`.
- **Settings → sync row:** "N changes couldn't sync" with a link to a **Couldn't sync** list.
- **Couldn't sync list** (a Settings sub-page): one row per quarantined change, grouped by ledger, showing what it is (for example "Entry · Groceries · $12.40", "Member name · Janane") and why, in plain words:
  - `PERMISSION_DENIED`: "The cloud didn't accept this change."
  - `VIEWER`: "You can only view this ledger."
  - `REMOVED`: "You were removed from this ledger."
  - `INVALID`: "The cloud couldn't read this change."
- Each row has **Retry** and **Discard**. Each ledger group has **Discard all**; the page has **Retry all**. Discard asks for confirmation ("This change will be removed from this device").
- All text goes through `strings.xml`; the ViewModel uses `UiText`.

## 6. Constraints

- Room v12 → v13 with a migration; an unbumped schema change crashes old installs.
- `.kt` files keep UTF-8 BOM and CRLF.
- `firestore.rules` is not changed, so no rules deploy is needed.
- The reasons stored in `sync_quarantine.reason` are persisted keys; map them to strings only for display.
- Backup/restore: the quarantine is device-local sync state and is **not** part of backups (like `sync_state`). Check the `walletiq-backup-restore` skill to confirm nothing iterates all tables.

## 7. Testing

- **Rules tests** (`firestore-tests/rules.test.js`): owner rename with the real invite shape and the trimmed payload is allowed; the full payload is denied (documents why trimming matters); viewer writes denied; removed member writes denied; `invite()` member doc shape includes `createdAt`. Move `temp/test1` into the main suite with the expectations flipped.
- **Unit tests** (JVM, `FakeSyncAdapter`): batch denial falls back to one-by-one; only denied rows quarantined; transient errors never quarantine; quarantined row skipped until `local_rev` changes; pull runs after a denial; chunk partial success marks only committed rows clean; Retry, Discard (cursor reset, local-only delete), release on version change; removed member with dirty rows → quarantine `REMOVED` → ledger removed after all are discarded; viewer guard in `LedgerStore`; `LedgersTable` owner check by signed-in uid; `MembersTable` trimmed payload for others' rows.
- **Migration test** 12 → 13.
- **Device check:** the phone's Miami trip syncs after install (quarantine release on version change plus the F1 payload).

## 8. Calls I made (please check)

1. Removed member with unsynced changes: quarantine with reason `REMOVED` and keep the ledger until everything is discarded (no automatic rescue backup: it needs a user-picked file).
2. Viewers are blocked in the app, both in `LedgerStore` and in the UI; you didn't answer this one, so it is my default.
3. The quarantine is cleared once on every app install or update (`lastUpdateTime`, not `versionCode`).
4. Discard deletes the local row and resets the pull cursor, so the cloud version comes back if there is one (no "only on this device" label needed).
5. A new `SyncStatus.State.ATTENTION` instead of reusing `ERROR`.
6. No change to `firestore.rules`.
7. `INVALID_ARGUMENT` quarantines too (reason `INVALID`); other error codes keep retrying.
8. Membership is checked once per sync of a shared/trip ledger that had a denied row.
9. Viewer role comes from the local member row; if it's missing, the write is allowed and the rules decide.

## 9. Left to the builder

- Exact placement of the Couldn't sync page in the Settings `page` ints (next free number).
- How the viewer's role is exposed to the UI (a `currentRole` on the active ledger in `LedgerViewModel` state is the obvious path).
- Where the stored `versionCode` lives (the `finance_preferences` SharedPreferences or a sync prefs file).

## 10. Addendum (2026-12-27): personal ledger self-heal (approved)

Trigger seen on a device: the user deleted a personal ledger document (with its sub-collections) in the Firebase console. Every later write under `ledgers/{uid}` is denied (`getAfter(...).memberUids` has nothing to read), and the device's ledger row is clean, so nothing ever re-creates the document.

**Behaviour:** when a sync of the signed-in user's own PERSONAL ledger (`id == currentUid`, `owner_uid == currentUid`) sees a sign that the ledger doc itself is missing, namely a denied pull, or a `PERMISSION_DENIED` push of that ledger's own `ledgers` row, the engine re-uploads that ledger from the device once. A single denied sub-collection row while the pull succeeds is **not** a trigger: a missing doc makes the pull's `isMember` read fail, so a successful pull proves the doc exists and a re-upload of every row could not help (revised after the final review, finding I1):
- mark the ledger row and every row of that ledger dirty (`local_rev + 1`), release that ledger's quarantine entries, and reset its pull cursors to 0;
- the next push sends the ledger doc first (the adapter adds `memberUids = [uid]`, `roles = {uid: OWNER}`), which the create rule accepts (or, if the doc still exists, the owner-update rule), then the rows;
- guard against loops: at most one re-upload per ledger per app process; if the following sync is still denied, keep the rows quarantined as usual.
- the re-upload never deletes or overwrites local data; last-writer-wins on other devices sees the same values.
