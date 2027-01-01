# Sync

Part of the [Wallet@Ease design](README.md). Related: [database.md](database.md) (sync columns, row lifecycle), [ledgers.md](ledgers.md) (membership writes), [security.md](security.md).

## HLD

### Purpose

Keep each ledger the same on every device of every member, without ever making the UI wait for the network.

- **Local-first.** Every read and write goes to Room. The UI never waits for the network. Room's `dirty` flag is the outbox.
- **Opt-in.** `sync_enabled` in `sync_prefs` is off by default. Turning it on needs a signed-in Firebase account (`SyncController.enable()`).
- **Backend-neutral.** `SyncEngine` talks to a `SyncAdapter` interface (`push`, `pull`, `observe`, `ledgersForCurrentUser`). Firestore is the only production adapter. The Firestore SDK cache is turned **off** (`setPersistenceEnabled(false)`) because Room is the cache.
- **Row-level last-writer-wins.** Conflicts are resolved per row by client `updated_at`, then `updated_by`.
- **Per-ledger, all ledgers.** `syncNow()` syncs every local ledger, not only the active one, after discovering remote ledgers the device doesn't have yet.
- **Near real time in the foreground only.** While the app is open, sync is on and a user is signed in, `RealtimeSyncCoordinator` turns a remote change into a sync within about 1 to 5 seconds. In the background only WorkManager runs.

### Flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph TRIG["TRIGGERS"]
        direction TB
        T1["`**Local write**
        scheduleExpeditedSync`"]
        T2["`**Remote change**
        foreground listener`"]
        T3["`**WorkManager**
        one-time or 15 min periodic`"]
        T4["`**Manual**
        Sync now, enable, merge`"]
        T1 ~~~ T2
        T2 ~~~ T3
        T3 ~~~ T4
    end
    subgraph CTL["SYNCCONTROLLER"]
        direction TB
        K1["`**Guard**
        bound account signed in, no wipe`"]
        K2["`**syncMutex**
        one sync at a time`"]
        K3["`**Discovery**
        seed new shared and trip ledgers`"]
        K1 --> K2
        K2 --> K3
    end
    subgraph ENG["SYNCENGINE PER LEDGER"]
        direction TB
        E1["`**Push**
        dirty rows of 7 tables`"]
        E2["`**markClean**
        only if local_rev unchanged`"]
        E3["`**Pull**
        per collection since cursor`"]
        E4["`**Apply**
        LWW per row`"]
        E1 --> E2
        E2 --> E3
        E3 --> E4
    end
    subgraph FS["CLOUD FIRESTORE"]
        direction TB
        F1["`**ledgers/{id}**
        membership on the doc`"]
        F2["`**Sub-collections**
        entries, categories, budgets`"]
        F1 --> F2
    end
    TRIG --> CTL
    CTL --> ENG
    ENG --> FS
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef sync fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class T1,T2,T3,T4 inp
    class K1,K2,K3 calc
    class E1,E2,E3,E4 sync
    class F1,F2 out
    style TRIG stroke:#1565c0
    style CTL stroke:#616161
    style ENG stroke:#2e7d32
    style FS stroke:#e65100
```

### Screens

- **Settings, Data management:** sync toggle, the account-link status line (S2: "Linked to [email] · [state]"; see [auth.md](auth.md#which-account-is-my-personal-ledger-linked-to)), raw error text (when signed in + enabled + error state), **Sync now**, the first-sync merge question, and, while `quarantinedCount > 0`, an "N changes couldn't sync" row that opens the Couldn't sync page.
- **Couldn't sync** (Settings page 8, `SyncIssuesScreen` + `SyncIssuesViewModel` in `feature/settings/syncissues/`): the quarantined rows grouped by ledger, each with a title "<type> · <detail>" (type from `sync_issues_type_*`: Entry, Budget, Recurring, Category, Member, Settlement, Ledger; detail from `SyncQuarantineStore.describe`: an entry is "category · amount", a member its name, a category, budget or recurring rule its category, a settlement its amount, a ledger its name; "Removed item" when the row is gone) and its reason. **Retry** calls `retryQuarantined` for the row, **Retry all** (bottom bar) retries everything, **Discard** and the per-ledger **Discard all** ask for confirmation, then call `discardQuarantined` (the confirm survives rotation). If the local step throws, the controller returns a failure instead of crashing and no sync runs; only that failed local step shows the snackbar "Couldn't finish. Try again." (a failed follow-up sync shows in the status line instead), and the list reloads either way. The list is built only while page 8 is open, and follows the `sync_quarantine` table and reloads after each action; when it is empty it shows "Everything is synced."

<img src="../images/backup.png" alt="Backup" width="30%">

*Settings data management: last sync time, Sync now, JSON backup and restore, and CSV export*

<img src="../images/connected_accounts.png" alt="Connected accounts" width="30%">

*Connected accounts page showing shared ledgers and invites*

## LLD

### Classes and files

| Class | File | Role |
|---|---|---|
| `SyncController` | `core/sync/SyncController.kt` | enable, disable, merge choice, `syncNow()` under `syncMutex`, discovery, WorkManager scheduling, status, `retryQuarantined`, `discardQuarantined` |
| `SyncEngine` | `core/sync/SyncEngine.kt` | per-ledger push (chunks, one-by-one fallback, quarantine), pull, cursor, membership check (`resolveDenial`), `discard` |
| `SyncQuarantineStore` | `core/sync/quarantine/SyncQuarantineStore.kt` | `sync_quarantine` table: rows the cloud rejected ([sync_failures_recovery.md](sync_failures_recovery.md)) |
| `SyncAdapter`, `SyncRecord`, `PushResult` | `core/sync/SyncAdapter.kt` | backend contract |
| `SyncTable` + `tables/*Table.kt` | `core/sync/SyncTable.kt`, `core/sync/tables/` | row to record mappers and LWW apply |
| `SyncStatus` | `core/sync/SyncStatus.kt` | UI status |
| `SyncIssuesViewModel`, `SyncIssuesScreen` | `feature/settings/syncissues/` | Couldn't sync page (Settings page 8): grouped quarantined rows, Retry, Retry all, Discard, Discard all |
| `QuarantineReleaseOnUpdate` | `core/sync/quarantine/QuarantineReleaseOnUpdate.kt` | clears the quarantine once after an install or update (`WalletAtEaseApplication.onCreate`, background thread) |
| `SyncWorker` | `core/sync/SyncWorker.kt` | `@HiltWorker`; calls `controller.syncNow()` |
| `RealtimeSyncCoordinator` | `core/sync/RealtimeSyncCoordinator.kt` | foreground listeners, debounce, single consumer |
| `FirestoreSyncAdapter` | `core/sync/firestore/FirestoreSyncAdapter.kt` | Firestore push, pull, observe, discovery query |
| `FirestoreCollaborationService` | `core/sync/firestore/FirestoreCollaborationService.kt` | online-only membership writes ([ledgers.md](ledgers.md)) |
| `JsonConverter` | `core/sync/firestore/JsonConverter.kt` | `JsonObject` to Firestore maps |
| `SyncDataSafetyGate` | `core/data/account/` | Switch account safety via sync ([auth.md](auth.md)) |
| `FakeSyncAdapter` | test sources | in-memory server for unit tests |

### Contract

| Type | Definition (`core/sync/`) |
|---|---|
| `SyncAdapter` | `push(ledgerId, records): PushResult`, `pull(ledgerId, collection, since): PullPage`, `observe(ledgerId): Flow<List<SyncRecord>>`, `ledgersForCurrentUser(): List<RemoteLedger>` (throws on failure; an empty list always means "member of nothing") |
| `SyncRecord` | `collection`, `ledgerId`, `id`, `updatedAt`, `updatedBy`, `deleted`, `payload: JsonObject` |
| `SyncCursor` | `timestampMs` (newest `serverUpdatedAt` applied), `ledgerId`, `collection` |
| `PushResult` | `Success(n)`, `PartialSuccess(...)` (never returned by Firestore), `Failure(error)` |
| `SyncTable` | `dirty(db, ledgerId)` returns (record, `local_rev`) pairs; `apply(db, record)` applies LWW; `markClean(db, ledgerId, id, rev)` |
| Tables, in push and pull order | `LedgersTable`, `MembersTable`, `CategoriesTable`, `EntriesTable`, `RecurringTable`, `BudgetsTable`, `SettlementsTable` |
| `SyncResult` | `Success(pushed, pulled, quarantined)`, `Error(message, quarantined)`, `RemovedFromLedger(id)`, `RemovedWithUnsyncedChanges(id, unsynced)`, `SessionExpired(quarantined)`, `NetworkUnavailable(quarantined)`. `quarantined` = rows this run put in the quarantine. |
| `SyncStatus` | `enabled`, `state` (IDLE, SYNCING, OFFLINE, ERROR, ATTENTION), `lastSyncAt`, `dirtyCount` (active ledger), `error` (raw string), `quarantinedCount` (all ledgers), `personalLastSyncAt` (Personal ledger only, epoch ms, null if never synced) |
| `MergeChoice` / `MergeDecision` | first-sync conflict: `USE_CLOUD` or `MERGE_BOTH` |

### Firestore data layout

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph ROOT["ROOT COLLECTIONS"]
        direction TB
        F1["`**ledgers/{ledgerId}**
        type, name, emoji, ownerUid, currency`"]
        F2["`**ledgers membership fields**
        memberUids array, roles map`"]
        F3["`**invites/{ledgerId}_{emailLower}**
        ledgerId, role, status, memberId`"]
        F4["`**users/{uid}**
        rule exists, never written`"]
        F1 ~~~ F2
        F2 ~~~ F3
        F3 ~~~ F4
    end
    subgraph SUB["SUB-COLLECTIONS OF A LEDGER"]
        direction TB
        G1["`**members/{memberId}**
        uid, emailLower, displayName, role, status`"]
        G2["`**categories/{categoryId}**
        b key or UUID`"]
        G3["`**entries/{entryId}**
        splits embedded as an array`"]
        G4["`**recurring/{ruleId}**
        rule fields`"]
        G5["`**budgets/{categoryId}**
        trip:total for a trip budget`"]
        G6["`**settlements/{id}**
        from, to, cents, date`"]
        G1 ~~~ G2
        G2 ~~~ G3
        G3 ~~~ G4
        G4 ~~~ G5
        G5 ~~~ G6
    end
    subgraph META["FIELDS ON EVERY SYNCED DOC"]
        direction TB
        M1["`**updatedAt**
        client epoch ms`"]
        M2["`**updatedBy**
        must equal auth uid`"]
        M3["`**serverUpdatedAt**
        must equal request.time`"]
        M4["`**deleted and schema**
        tombstone flag, schema 12`"]
        M1 --> M2
        M2 --> M3
        M3 --> M4
    end
    ROOT --> SUB
    SUB --> META
    classDef root fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef sub fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef meta fill:#f5f5f5,stroke:#616161,color:#212121
    class F1,F2,F3,F4 root
    class G1,G2,G3,G4,G5,G6 sub
    class M1,M2,M3,M4 meta
    style ROOT stroke:#1565c0
    style SUB stroke:#2e7d32
    style META stroke:#616161
```

**Payload fields per collection** (camelCase, written by `SyncTable.dirty`):

| Collection | Payload |
|---|---|
| `ledgers` | `type`, `name`, `emoji`, `color`, `ownerUid`, `currency`, `defaultCategoryId`, `startDate`, `endDate`, `archived`, `createdAt` (+ `memberUids`, `roles` from the collaboration flow) |
| `members` | `uid`, `emailLower`, `displayName`, `role`, `status`, `createdAt` |
| `categories` | `parentId`, `name`, `icon`, `color`, `sortOrder`, `hidden`, `builtinKey`, `createdAt` |
| `entries` | `cents`, `categoryId`, `note`, `description`, `date`, `income`, `recurringId`, `occurrenceDate`, `paidByMemberId`, `splitMode`, `splits[] {memberId, shareCents, shareWeight}`, `createdAt` |
| `recurring` | `cents`, `categoryId`, `note`, `startDate`, `frequency`, `active`, `endDate`, `income`, `effectiveOn`, `createdAt` |
| `budgets` | `categoryId`, `cents`, `createdAt` |
| `settlements` | `fromMemberId`, `toMemberId`, `cents`, `date`, `note`, `createdAt` |

**Adapter write behaviour** (`FirestoreSyncAdapter.push`):

- The `ledgers` record goes to the top-level `ledgers/{id}`; everything else to `ledgers/{L}/{collection}/{id}`.
- `ledgers` and `members` are written with `SetOptions.merge()`, so a push never wipes `memberUids`, `roles` or invite-flow fields. For a PERSONAL ledger the adapter forces `memberUids = [uid]` and `roles = {uid: OWNER}`.
- Every other collection is a full `set` (whole-document replace).
- Every document gets `updatedAt`, `updatedBy = currentUid`, `deleted`, `serverUpdatedAt = FieldValue.serverTimestamp()` and `schema = 12`. Another member's row is then trimmed by `MemberPushFields` to exactly the rules' owner set: `displayName`, `role`, `status`, `updatedAt`, `updatedBy`, `serverUpdatedAt` (no `deleted`, no `schema`; the merge keeps the remote values).
- Records are chunked into `WriteBatch`es of 500 (Firestore's limit), committed one after the other.
- Error mapping: `PERMISSION_DENIED` to `PermissionDeniedException`, `UNAUTHENTICATED` to `SessionExpiredException`, `UNAVAILABLE` to `NetworkUnavailableException`, anything else to `PushResult.Failure` (push) or rethrown (pull).
- Who may push a ledger row is decided by the signed-in uid, never by `updated_by`: `SyncEngine` marks a dirty ledger row clean **without pushing** it unless `owner_uid` is the signed-in uid (or the ledger is PERSONAL with a blank owner). After a rebind `updated_by` still holds the old uid, so an `updated_by` check would never push `ledgers/<newUid>`.

### End-to-end cycle

```mermaid
sequenceDiagram
    participant UI as UI
    participant Repo as Repository
    participant Room as Room
    participant Ctl as SyncController
    participant WM as WorkManager
    participant Eng as SyncEngine
    participant Adp as FirestoreAdapter
    participant FS as Firestore
    UI->>Repo: save entry
    Repo->>Room: upsert, dirty 1, updated_at now, local_rev plus 1
    Room-->>UI: invalidation Flow emits, screen redraws
    Repo->>Ctl: scheduleExpeditedSync
    Note over Ctl: coordinator active, so requestSync in process instead
    Ctl->>WM: otherwise one-time work sync_expedited, APPEND_OR_REPLACE
    WM->>Ctl: SyncWorker.doWork calls syncNow
    Ctl->>Ctl: refuse unless signed in as the bound account and no wipe pending
    Ctl->>Adp: discovery, ledgers where memberUids contains uid
    Ctl->>Room: seed missing shared and trip ledgers, clean
    loop every local ledger
        Eng->>Room: dirty rows of all 7 tables
        Eng->>Adp: push
        Adp->>FS: WriteBatch commits of up to 500
        Eng->>Room: markClean where local_rev unchanged
        loop each of 7 collections
            Eng->>Room: cursor_ms minus 30 s
            Eng->>Adp: pull since cursor
            Adp->>FS: serverUpdatedAt at or after cursor, pages of 100
            Eng->>Room: apply each record with LWW
            Eng->>Room: cursor_ms moves forward only
        end
        Eng->>Room: last_success_at now for every collection
    end
```

**Rules of the cycle** (`SyncEngine.syncLedger`)

1. **Push first, then pull.** Dirty rows of the seven tables, minus rows quarantined at their current `local_rev`, go out in chunks of 500 (`PUSH_CHUNK`), ledger row first. With the signed-in uid, a ledger row is pushed only by its owner, and a VIEWER's rows are quarantined (`VIEWER`) instead of pushed.
2. **`markClean`** runs per chunk after `PushResult.Success`, only where `local_rev` is unchanged, and releases those rows' quarantine entries. On `PartialSuccess` nothing is marked clean.
3. **Push fallback:** a chunk denied with `PERMISSION_DENIED` or `INVALID_ARGUMENT` is retried one row at a time. A row still rejected on its own goes to the quarantine (`PERMISSION_DENIED` or `INVALID`) and stays dirty; the others are marked clean. A network or session error during the retry stops the push (rows stay dirty), the pull still runs, and the result is `NetworkUnavailable` or `SessionExpired`. See [sync_failures_recovery.md](sync_failures_recovery.md).
4. **The pull always runs** after the push phase, whatever happened to single rows.
5. **Membership check** (SHARED and TRIP only): if this run quarantined a row, or the pull was denied, `ledgersForCurrentUser()` runs once. The outcomes are in [Error handling](#error-handling).
6. **Pull** runs per collection from `cursor_ms − 30 s` (`CURSOR_OVERLAP_MS`), because commits can become visible slightly out of order. Re-applying a record is a no-op under LWW.
7. **Paging:** ordered by (`serverUpdatedAt`, document id), 100 per page, `startAfter(lastSnapshot)`, so equal timestamps never stall or skip. The adapter collects all pages into memory before returning.
8. **The ledger document** is a single `get()` of `ledgers/{L}`, applied only when its `serverUpdatedAt` is at or after the cursor.
9. **Cursor** = newest `serverUpdatedAt` seen, stored with `MAX(cursor_ms, ?)`.
10. **Not transactional:** records are applied one statement at a time, outside a Room transaction. A crash mid-pull leaves a partly applied set; the cursor wasn't saved, so the next run re-applies it.

### Remote ledger discovery

- `SyncController.syncNow` first calls `discoverRemoteLedgers()`: `ledgersForCurrentUser()` (a `get(Source.SERVER)` query `ledgers where memberUids array-contains uid`), then `ensureLedgerSeeded(remote.id, type, name, ownerUid, dirty = 0, updatedAt = 0)` for each SHARED or TRIP ledger not in Room. The pull that follows fills it.
- PERSONAL ledgers are never discovered; enabling sync adopts or claims the personal ledger.
- A failed discovery is logged and skipped; local ledgers still sync.
- A ledger created or joined on device A appears on device B of the same account at B's next sync.

### Conflict resolution: last writer wins per row

Every `SyncTable.apply` uses the same rule:

| Local row | Condition | Result |
|---|---|---|
| Missing or clean | any | The incoming record wins and is written with `dirty = 0`. |
| Dirty | `local.updated_at > remote.updatedAt` | Local kept; pushed next cycle. |
| Dirty | equal timestamps and `local.updated_by > remote.updatedBy` (string compare) | Local kept. |
| Dirty | otherwise | Incoming wins; the local edit is discarded. |

- **Whole-row replace** (`INSERT ... CONFLICT_REPLACE`). No field-level merge. `local_rev` falls back to 0.
- **Entries:** the entry's splits are deleted and re-inserted from the payload, so an entry and its splits always change together.
- **Categories:** before LWW, `CategoriesTable.apply` looks for a live row in the same ledger with the same parent and `lower(name)` but a different id. The kept row is the built-in (`b:`) if there is one, otherwise the smaller id. Entries, rules and budgets pointing at the loser are re-pointed (marked dirty), and the loser is tombstoned and marked dirty, so all devices converge.
- **Reset Data tombstones:** Soft reset and the Personal **Empty** action ([data_reset.md](data_reset.md)) write ordinary tombstones (`deleted = 1`, `dirty = 1`, `updated_at = now`, `updated_by = uid`, `local_rev + 1`). They push and win LWW exactly like a user delete; there is no special reset path in the engine. Hard reset **Delete** and **Leave** go through `CollaborationService` instead (online-only).
- **Clock dependence:** `updated_at` is the device clock. A device whose clock runs ahead wins every conflict. **Plan vs code:** the plan named a hybrid logical clock as the upgrade path; not built.

### Triggers and timing

**Is it real time?** Near real time while the app is open, not in the background. A change on device A reaches device B when **B** runs a sync. While B is in the foreground with sync on and a user signed in, `RealtimeSyncCoordinator` keeps Firestore snapshot listeners on every local ledger, so a change from A triggers a debounced sync on B within about 1 to 5 seconds. When B is in the background, nothing pushes to it: it syncs only on WorkManager jobs (a one-time job after its own writes, the 15-minute periodic job), which Doze and App Standby can delay.

| Trigger | Where | Mechanism and constraints | Typical delay |
|---|---|---|---|
| **Local write** | `RoomLedgerRepository` (save, delete, budget, rule, category, trip entry, settlement), local-first collaboration edits (`editLedger`, `editTrip`, `setArchived`, `renameMember`), invite accept | `scheduleExpeditedSync()`. **Coordinator active:** `coordinator.requestSync()`, a debounced in-process `syncNow()`; no WorkManager job, so it can't run alongside the in-process sync. **Coordinator not active:** `OneTimeWorkRequest`, unique `sync_expedited`, `ExistingWorkPolicy.APPEND_OR_REPLACE` (a running worker is never cancelled; the new job runs after it), `NetworkType.CONNECTED`. **Not** `setExpedited` (dropped because `SyncWorker` has no `getForegroundInfo`, which API 26 to 30 need). | About 1 s in the foreground (800 ms debounce plus the sync). In the background the job is subject to Doze, App Standby buckets and battery saver: minutes, sometimes longer. |
| **Periodic** | `schedulePeriodicSync()` when `isEnabled` becomes true | `PeriodicWorkRequest` every 15 min (the WorkManager minimum), `CONNECTED`, unique `sync_periodic`, `KEEP`. Cancelled by `disable()`. | 15 min nominal, with flex; can stretch to hours in Doze. |
| **App start / unlock** | `MainRoute` `LaunchedEffect(Unit)` calls `requestBackgroundSync()` (`scheduleExpeditedSync()`); the coordinator also requests a sync each time it starts | Same path as a write | Seconds |
| **Manual** | Settings, Data management, **Sync now** | Calls `syncNow()` directly in `viewModelScope` | Immediate |
| **Enable sync / merge decision** | `enable()`, `resolveMergeConflict()` | Direct `syncNow()` | Immediate |
| **Invite accepted** | `FirestoreCollaborationService.accept` then `startSyncAfterJoin()` | Enables sync if it was off (may stop at the merge question), then `scheduleExpeditedSync()` | Seconds |
| **Account switch from Settings** | `SyncDataSafetyGate.assess()` | Direct `syncNow()` | Immediate |
| **Foreground listeners** | `RealtimeSyncCoordinator` | Firestore snapshot listeners on every local ledger, 800 ms debounce, then a serialized `syncNow()` | About 1 to 5 s while the app is open |
| **Coordinator stop** | `RealtimeSyncCoordinator.stop()` (app to background or sign-out; when sync is turned off the call is a no-op) | `enqueueBackgroundSync()`, the same one-time job, only if any ledger still has dirty rows | WorkManager timing |
| **App resume** | `MainActivity` calls `ledger.resume()` | Posts due recurring entries only. Those writes do schedule a sync. | n/a |

**What does not trigger a sync on the other device**

- Creating a shared ledger or trip, inviting a member, removing a member, leaving, renaming or deleting a ledger: these write Firestore directly (see the online-only table below) and don't schedule a sync even locally. The **owner's own device** doesn't see an invited participant's member row until its next pull (R9). While the coordinator is active, that pull usually comes within seconds, because the server event for the new member row fires the `members` listener.
- These writes reach other open devices only indirectly: a member row change fires their `members` listener; a change to the top-level `ledgers/{L}` document (rename, archive, `memberUids`) is not observed and arrives with the next sync.
- Invites have their own listener: `pendingInvites()` is a Firestore snapshot listener, so the invitee's banner appears within seconds while the app is open and the email is verified.

**`SyncWorker` result mapping** (message text matching on the failure from `syncNow`):

| Failure message contains | Worker result | Effect |
|---|---|---|
| (sync disabled) | `success` | nothing |
| "Session expired" | `failure` | this one-time job stops; the periodic job tries again next period |
| "Network unavailable" | `retry` | WorkManager default backoff: exponential, 30 s initial, capped at 5 h |
| "Removed from ledger" | `failure` | |
| anything else, including "Not signed in", `AccountMismatchException` and "Permission denied for personal ledger" | `retry` | retries forever with backoff (R5) |

No `setBackoffCriteria` is set, so WorkManager defaults apply.

**Concurrency:** `SyncController.syncNow()` runs inside `syncMutex.withLock`, so every caller (the worker, Sync now, enable and merge, the safety gate and the coordinator) is serialized in-process: a second call waits for the running one instead of overlapping. `local_rev` still guards `markClean` against a write made during a push.

**Cost per sync:** `syncNow()` reads at least `1 + 7 × N` Firestore documents or empty-query charges for N local ledgers (discovery query, then one ledger `get` and six collection queries per ledger), plus every changed document, plus the rule `get()` calls on each write. With the coordinator, every local write and every remote change runs a full all-ledger sync on each open device (bursts are merged by the 800 ms debounce).

### Foreground realtime sync

`core/sync/RealtimeSyncCoordinator.kt` (`@Singleton`) makes sync near real time while the app is open. `WalletAtEaseApplication.onCreate` calls `initialize()`, which registers a `ProcessLifecycleOwner` observer, starts the single sync consumer and collects `GoogleAuthenticator.authStateFlow()`. All coordinator state runs on one single-threaded dispatcher (`Dispatchers.IO.limitedParallelism(1)`).

```mermaid
sequenceDiagram
    participant A as Device A
    participant FS as Firestore
    participant Co as Coordinator on B
    participant Ctl as SyncController on B
    participant Room as Room on B
    Note over Co: foreground, sync on, signed in, so start
    Co->>Co: requestSync
    Co->>FS: 6 snapshot listeners per local ledger
    FS-->>Co: initial snapshot, every document
    A->>FS: push entry
    FS-->>Co: server change, no pending writes
    Co->>Co: conflated request, wait 800 ms, drain
    Co->>Ctl: syncNow
    Note over Ctl: syncMutex, one sync at a time for all callers
    Ctl->>FS: discovery, push, cursor pulls for all ledgers
    Ctl->>Room: apply with LWW
    Ctl-->>Co: result
    Co->>Co: refresh listeners for added or removed ledgers
    Note over Co: background, sync off or sign-out, so stop
    Co->>Ctl: enqueueBackgroundSync if dirty rows remain
```

**Start and stop.** `evaluateAndUpdate()` makes the coordinator active exactly when all three hold:

| Condition | Source | Re-evaluated on |
|---|---|---|
| App in the foreground | `ProcessLifecycleOwner` `onStart` / `onStop` | every foreground and background change |
| Sync enabled | `SyncController.isEnabled` | the `isEnabled` setter calls `onSyncEnabledChanged()` |
| A user is signed in | `authStateFlow()`, a `callbackFlow` over `FirebaseAuth.AuthStateListener` that emits the current uid at once and on every change (`flowOf(null)` when Firebase isn't available) | every sign-in and sign-out |

- **On start:** sets `isActive`, requests one sync at once (so opening the app catches up), and attaches listeners.
- **On stop:** cancels every listener job but **never cancels an in-flight sync**. If any local ledger still has dirty rows, it calls `SyncController.enqueueBackgroundSync()` (the `sync_expedited` one-time job, `APPEND_OR_REPLACE`; a no-op when sync is off). Requests that arrive while inactive are ignored, and a debounced request that comes due after stop is dropped.

**Listeners.** `updateLedgerListeners()` reads `SELECT id FROM ledgers WHERE deleted = 0` (personal, shared and trips, archived included: the same set `syncNow` uses) and keeps one observer job per ledger. Each job collects `FirestoreSyncAdapter.observe(ledgerId)`, which adds one `addSnapshotListener` per sub-collection: `entries`, `categories`, `recurring`, `budgets`, `members`, `settlements` (six per ledger). The top-level `ledgers/{L}` document is not observed; `pull()` picks it up. The records are **not applied** directly; any non-empty event just calls `requestSync()`.

**Debounce and the single consumer.** `requestSync()` sends to a `Channel.CONFLATED`. One sequential consumer loops: receive, wait `DEBOUNCE_MS` (800 ms), drain anything that arrived meanwhile, then `performSync()`. So a burst of remote changes or local writes becomes one sync, and a new request never cancels the sync that is running; it queues at most one follow-up.

**One sync at a time.** `performSync()` calls `SyncController.syncNow()`, which holds `syncMutex` for the whole run. While the coordinator is active, `scheduleExpeditedSync()` (every local write and the app-start trigger) calls `coordinator.requestSync()` instead of enqueuing WorkManager, so foreground writes don't start a worker next to the in-process sync.

**Echo handling.** The adapter drops events from the local cache (`metadata.isFromCache`), `REMOVED` changes and, per document, changes with `hasPendingWrites()`. A device's own write therefore doesn't fire its listener while the write is pending. When the server acknowledges it, `serverUpdatedAt` resolves and Firestore delivers one more event for that document, which causes **one extra, bounded sync**: it has nothing to push, so it doesn't echo again.

**After each sync** the coordinator re-reads the ledger set and attaches or removes listeners, so a ledger discovered on pull, joined through an invite, created, left or removed starts or stops being observed. A failed sync is logged; the next event or trigger tries again.

**Listener errors.** On a listener error the adapter calls `close(error)`. The observer job catches it, removes itself from the job map and waits a backoff (`INITIAL_BACKOFF_MS` 1 s, doubling up to `MAX_BACKOFF_MS` 30 s). Because the job is no longer in the map, its loop then ends, so in practice the wait is the 1 s initial delay and the ledger is re-attached by the next post-sync refresh. For example, after `PERMISSION_DENIED` on a ledger the user was removed from, the next sync deletes the local copy and its listener is not re-attached. `CancellationException` is always rethrown (here and in `SyncEngine.syncLedger`), so stopping the coordinator or cancelling a sync never turns into a recorded sync error.

**Background fallback.** In the background only WorkManager runs: the one-time job after writes (or after stop with dirty rows) and the 15-minute periodic job.

### Turning sync on and the first-sync merge

```mermaid
sequenceDiagram
    participant User as User
    participant VM as SettingsViewModel
    participant Ctl as SyncController
    participant Own as LedgerOwnership
    participant FS as Firestore
    User->>VM: toggle Sync on
    VM->>Ctl: enable
    Ctl->>Ctl: currentUid or fail Not signed in
    Ctl->>Own: adopt uid, local-personal becomes uid
    Ctl->>Ctl: personal ledger owned by uid, else claimPersonalLedger
    Ctl->>Ctl: deviceHasData, live entries or custom categories
    Ctl->>FS: ledgersForCurrentUser, then pull entries, categories, budgets
    FS-->>Ctl: cloudHasData, any error counts as no
    alt device and cloud both have data
        Ctl-->>VM: mergeChoice, sync stays off
        User->>VM: Merge both, Use cloud data, or Cancel
        Note over Ctl: USE_CLOUD deletes local rows of the personal ledger and keeps built-ins clean with updated_at 0
        Note over Ctl: MERGE_BOTH is a normal sync, a union by id
        Note over VM: Cancel turns sync off
    else no conflict
        Ctl->>Ctl: sync_enabled true, schedule periodic
        Ctl->>FS: syncNow
    end
```

- `claimPersonalLedger(uid)` stamps `owner_uid` on an unowned PERSONAL row whose id is the uid, or seeds one if there is no personal ledger at all. It refuses (returns null, "Personal ledger not found") when another PERSONAL ledger exists, so it never creates a second one next to another account's data.
- **Use cloud data** first offers a rescue backup (`ledger_sync_rescue_backup`) or "Skip backup".
- `mergeChoice` lives in memory only. If the process dies, sync simply stays off.
- **Turning sync off** clears the flag and cancels the periodic job. An already queued `sync_expedited` job still runs and returns `success` immediately. Local data stays.
- **Gaps:**
  - **First sync on a second device overwrites the cloud's built-in category customisations (R1).** `checkDeviceHasData` ignores built-ins, so a fresh device takes the no-conflict path. Its seeded built-ins are `dirty = 1` with `updated_at = now`, so the first push replaces the cloud's built-in rows (hidden flag, icon, colour, sort order) with defaults before the pull runs. The personal ledger row (currency seeded as USD) is merged over the cloud one the same way. Only `USE_CLOUD` resets built-ins to `updated_at = 0`.
  - `checkCloudHasData` treats any error as "cloud empty", so enabling sync while the network is flaky skips the merge question.
  - **Plan vs code:** `MERGE_BOTH` doesn't list duplicate-looking recurring rules, as the plan asked.

### Error handling

| Situation | Detected in | Behaviour |
|---|---|---|
| **No Firebase user** (signed out, or a passcode unlock without a session) | `SyncController.syncNow` (`currentUid() == null`, checked before the account match) | Sync refuses to run and returns `"Not signed in"` before any push, pull, delete or seed. Settings → **Sync now** reports "You're signed out. Sign in to sync." (`ledger_sync_error_signed_out_now`); turning sync on reports "Sign in with your account to turn on online sync." (`ledger_sync_error_signed_out`). The worker retries (R5). See [auth.md](auth.md#sign-out-and-the-offline-session). |
| **Signed in as a different account, or wipe pending** | `SyncController.syncNow` (`signedInAsBoundAccount`) | Returns `AccountMismatchException` before any push, pull, delete or seed. Protects the old account's data during Switch account. |
| **Single row rejected** (`PERMISSION_DENIED`, `INVALID_ARGUMENT`) | `SyncEngine` push fallback | Row quarantined, the rest of the ledger syncs. Still a member: `Success(quarantined = n)`. |
| **Permission denied, own personal ledger** (`id == uid`, `owner_uid == uid`) | `SyncEngine.syncLedger` (self-heal) | Only when the ledger doc itself looks missing: a denied pull, or a `PERMISSION_DENIED` push of the ledger's own `ledgers` row. A denied sub-collection row while the pull succeeds never triggers it (a readable ledger proves the doc exists), nor does an `INVALID` row. Once per ledger per app process (a pass cut short by the network or an expired session doesn't count): `markLedgerForReupload` marks the ledger row and every row of the ledger dirty (`local_rev + 1`, values and `updated_at` untouched), releases its quarantine entries and resets its cursors to 0; the cycle then runs again, ledger doc first, which recreates a deleted document. If it is still denied, the row below applies. |
| **Permission denied, personal ledger** | `SyncEngine.resolveDenial` | No membership check. Push denials: `Success(quarantined = n)`. Denied pull: `Error("Permission denied for personal ledger")`. Local data is never deleted. The worker retries forever (R5). |
| **Shared or trip, membership query failed** | same | `Error("Cannot verify ledger membership")`. Nothing changes. |
| **Shared or trip, still a member, pull denied** | same | `Error("Temporary permission error")`. Kept. |
| **Shared or trip, not listed, never synced** (`last_success_at` 0) | same | `Error("Cannot access ledger")`. Kept. |
| **Shared or trip, removed, unsynced rows** | same | Existing entries not already `REMOVED` relabelled `REMOVED` (a repeat sync rewrites nothing), every other dirty row quarantined as `REMOVED`, ledger kept. Returns `RemovedWithUnsyncedChanges(id, unsynced)`, which is not an error: the user retries or discards them. |
| **Shared or trip, removed, nothing unsynced** | same | Re-checks the dirty count inside the delete transaction (a local write since the first check keeps the ledger and goes the "unsynced rows" way), then **hard-deletes** every row of the ledger, its `sync_state` and its quarantine entries, returns `RemovedFromLedger`, and the controller selects the personal ledger if it was active. |
| **Session expired** (`UNAUTHENTICATED`) | adapter | Stops all syncing, status "Sign in again to sync". Local use continues through passcode or fingerprint. |
| **Offline** (`UNAVAILABLE`) | adapter | Stops all syncing, state OFFLINE, worker retries. |
| **Any other error** | per ledger | Recorded; the next ledger still syncs; the last error is reported at the end. |

- **ATTENTION:** when no ledger errored and the quarantine is not empty, `syncNow()` ends in `ATTENTION` with `error = null`. `status` combines `SyncQuarantineStore.observeCount()`, so `quarantinedCount` is live, IDLE shows as ATTENTION while rows are quarantined, and ATTENTION falls back to IDLE once the quarantine is emptied.
- **`personalLastSyncAt`:** the Personal ledger's `last_success_at` (read via `readPersonalLastSuccessAt()`: `MAX(last_success_at)` of `sync_state` joined to `ledgers` with `type='PERSONAL' AND deleted=0`), not the active ledger's time. The account-link status line (S2) and Ledger Details (S3) use this, so an active trip doesn't show the trip's time. `lastSyncAt` and `dirtyCount` are still per active ledger.
- **Retry** (`SyncController.retryQuarantined(ledgerId?, collection?, rowId?)`): deletes the matching quarantine entries (one row, one ledger, or all) under `syncMutex`, then runs `syncNow()`, which pushes the still-dirty rows again. Retrying the `ledgers` row releases every entry of that ledger, because its child rows were most likely denied for the missing ledger doc, which is pushed first.
- **Discard** (`SyncController.discardQuarantined(ledgerId, collection?, rowId?)`; both null is "Discard all" for the ledger): under `syncMutex`, `SyncEngine.discard` runs for each matching entry, then `syncNow()`. Each discard is one transaction that makes the device match the cloud again:
  - a sub-collection row (entries, categories, members, recurring, budgets, settlements) is hard-deleted, with its `entry_splits` for an entry, so trip balances drop it at once;
  - the `ledgers` row is never deleted: it is marked clean (`dirty = 0`);
  - a row edited again after it was quarantined (`local_rev` above the entry's) is not deleted or marked clean: only the entry is released, so the newer edit is pushed;
  - the quarantine entry is deleted and `sync_state.cursor_ms` for (ledger, collection) is set to 0, so the next pull re-inserts the cloud version if one exists; a change that only lived on this device stays gone;
  - `REMOVED` rows follow the same rules; their pull is denied, so nothing comes back, and once nothing dirty is left the next sync removes the ledger (see the removal rows above).
  - The discard step itself never triggers the personal-ledger self-heal, also not for the personal ledger row; the `syncNow()` that follows can, like any sync that is denied on the own personal ledger.
- **Result of Retry and Discard:** both return the result of the local step only. The follow-up `syncNow()` still runs (and is awaited), but its outcome shows through the sync status, not as a failed action: Discard all on a `REMOVED` ledger ends in "You were removed from a ledger", and an unrelated ledger's error is that ledger's, so neither shows "Couldn't finish. Try again."
- **Release on install or update** (`QuarantineReleaseOnUpdate.runOnce()`, from `WalletAtEaseApplication.onCreate` on a background thread): compares `PackageInfo.lastUpdateTime` with `last_install_time` in the `sync_quarantine` SharedPreferences file. When they differ (or nothing is stored yet, the first run) it clears the whole quarantine, then stores the new value, so rows rejected because of an app bug get one fresh try with the fixed payload on the next sync. `lastUpdateTime` changes on every install, including a debug reinstall without a `versionCode` bump.
- `SyncStatus.error` is shown raw in Settings (English exception text), not through `UiText` and `strings.xml` (R14).
- `SyncStatus.dirtyCount` is recomputed only when the state, the error, the active ledger or the quarantine count changes, so "N changes waiting" can be stale.

### Conflicts and errors

What happens in each situation, from the user's side and from the app's side. The tables above give the engine detail. For the user's view (what each message means, what to do, Retry and Discard, and the last resort), see [sync_failures_recovery.md](sync_failures_recovery.md).

| Situation | What the user sees | What the app does |
|---|---|---|
| **Offline or network error** (`UNAVAILABLE`) | Sync status "Network unavailable"; the app keeps working on local data | Stops the cycle, every row stays dirty, the worker and the next trigger retry. Nothing is quarantined. A timeout (`DEADLINE_EXCEEDED`) is not mapped to offline: it fails that ledger with the raw error text (state ERROR) and the next ledger still syncs. |
| **Session expired** (`UNAUTHENTICATED`) | "Sign in again to sync"; passcode and fingerprint still unlock local data | Stops all syncing; rows stay dirty until the user signs in again. |
| **Same row edited on two devices** | Only the newer edit remains on both devices | Last writer wins per row: the later `updated_at` wins; equal timestamps are broken by `updated_by` (string compare). Whole row, no field merge. |
| **One row denied** (`PERMISSION_DENIED`) | State ATTENTION (account line in the tertiary colour), with an "N changes couldn't sync" row that opens "Couldn't sync" (Retry or Discard) | The batch is retried one row at a time; the denied row is quarantined at its `local_rev` and skipped, the rest of the ledger syncs. Editing the row again, Retry, or an app update gives it a fresh try. |
| **One row invalid** (`INVALID_ARGUMENT`) | Same as above, reason "invalid" | Quarantined with reason `INVALID`; same Retry and Discard rules. |
| **Viewer edits a shared ledger** | Editing is hidden or refused ("You can only view this ledger.") | `LedgerViewModel.canEdit` hides the add and edit actions, and `LedgerStore` throws `ReadOnlyLedgerException` on any user write ([ledgers.md](ledgers.md)). If a row still ends up dirty (for example, written before the role changed to VIEWER), it is quarantined as `VIEWER` and never pushed. |
| **Removed from a shared ledger, with unsynced changes** | The ledger stays; its unsynced rows show in "Couldn't sync" as "removed" | Membership query confirms the removal; dirty rows are quarantined as `REMOVED` and the ledger is kept (`RemovedWithUnsyncedChanges`). Once they are discarded, the next sync deletes the local copy. With nothing unsynced, the local copy is deleted at once and the personal ledger becomes active. |
| **Personal ledger document deleted in the console** | Nothing, if the re-upload works; otherwise the rows show in "Couldn't sync" | Self-heal: the whole personal ledger is marked dirty and pushed again, ledger doc first, which the create rule accepts. Triggered by a denied pull or a `PERMISSION_DENIED` push of the ledger doc itself; never by a single denied row under a readable ledger, never by an invalid row. At most once per ledger per app process (a pass cut short by the network or an expired session doesn't use it up); a second denial keeps the rows quarantined as usual. Local data is never deleted or changed. |
| **Batch partly committed** (more than 500 rows) | Nothing; a later sync finishes the job | Each chunk of 500 is its own batch. Committed chunks are marked clean; a chunk that fails stays dirty and is pushed again on the next cycle. Re-sending a row is harmless under last writer wins. |
| **Membership query failed** | Sync error "Cannot verify ledger membership" | Nothing is relabelled, quarantined or deleted; the next cycle asks again. |
| **Migration mismatch at app start** ("Migration didn't properly handle") | The app crashes at launch | Room validates the schema after migrating. Custom partial and expression indexes aren't declared on the entities, so every migration drops them first (`dropCustomIndexes`) and `onOpen` recreates them after validation (`createCustomIndexes`). A schema change without a version bump crashes old installs until the app data is cleared. |

#### Backup, reset and reconcile (planned)

A last-resort rescue, not built yet: keep a verified copy of the device's data, wipe the ledger data, download everything again and reconcile the copy with the download. The user steps and the reconcile case table are in [sync_failures_recovery.md](sync_failures_recovery.md#planned-backup-and-reset).

### Online-only versus local-first collaboration writes

| Operation | Path | Needs network | Triggers sync |
|---|---|---|---|
| `createLedger` (SHARED, TRIP) | Firestore batch (ledger doc + owner member), then Room (clean) + seeded categories (dirty) | Yes | No |
| `invite` | Firestore batch (`invites/{L}_{email}` + INVITED member row). **No local row.** | Yes | No |
| `accept` | Firestore batch (ledger `memberUids`/`roles`, member row ACTIVE, invite ACCEPTED), then seed locally (clean), then `startSyncAfterJoin` | Yes | Yes |
| `decline` | invite status DECLINED | Yes | No |
| `removeMember` | Firestore batch, then local row REMOVED (clean) | Yes | No |
| `leave` | Firestore update (remove self), then delete the local copy (`deleteLocalLedger`: every row with `entry_splits`, `sync_state` and quarantine entries) | Yes | No |
| `renameLedger` | Firestore update **and** local row marked dirty (pushed twice) | Yes | No |
| `deleteLedger` | Delete `ledgers/{L}` if present and owned, then hard-delete the local copy (`deleteLocalLedger`, as for `leave`) | Yes, unless the remote doc is already gone | No |
| `editLedger`, `editTrip`, `setArchived`, `renameMember` | Room only, `dirty = 1` | No | Yes |

### Security rules summary

`firestore.rules` (deployed by hand, see [../deployment.md](../deployment.md); the deployed copy can lag the repo and the app can't detect that):

| Path | Read | Write |
|---|---|---|
| `ledgers/{l}` | `get`: member (`isMember` reads the ledger doc). `list`: `request.auth.uid in resource.data.memberUids` | **create:** `stamped()`, owner is the caller, `memberUids == [uid]`, and PERSONAL with `l == uid` or SHARED/TRIP with a UUID id. **update:** owner (type and owner immutable; PERSONAL stays single-member), or an invitee joining (verified email, PENDING invite at the deterministic id, adds only themselves with the invite's role), or a non-owner member removing only themselves. **delete:** owner, not PERSONAL. |
| `ledgers/{l}/{entries, categories, recurring, budgets, settlements}` | member | create and update: `isMemberAfter(l)`, not `isViewerAfter(l)`, `stamped()`. **No delete.** |
| `ledgers/{l}/members/{id}` | member | create: member after the batch, not a viewer, stamped. update: own row (any field), or owner changing only `role`, `status`, `displayName`, or an invitee claiming the INVITED row in the accept batch. |
| `invites/{id}` | verified email and (invite is yours or you own the ledger) | create: owner, id `ledgerId_emailLower`, not PERSONAL, PENDING. update: owner PENDING to PENDING, or invitee PENDING to ACCEPTED or DECLINED (status only). delete: owner. |
| `users/{uid}` | self | self (unused) |
| anything else | denied | denied |

`stamped()` requires `updatedBy == auth.uid` and `serverUpdatedAt == request.time` on every write, so a client can't back-date the field the pull cursor depends on.

### Invariants

- Room is the source of truth; never read Firestore from the UI.
- Only `core/sync/firestore/` imports the Firestore SDK.
- `markClean` only when `local_rev` is unchanged; never clear `dirty` any other way, except for the user's explicit Discard of a quarantined `ledgers` row (`SyncEngine.discard`), which marks it clean so the pull restores the cloud copy.
- `syncNow()` always runs under `syncMutex` and refuses unless the signed-in uid is the bound uid and no wipe is pending.
- Soft deletes only for synced rows; hard deletes only when a ledger is left, deleted, purged or wiped, or when the user explicitly discards a quarantined sub-collection row (`SyncEngine.discard`; the pull then re-inserts the cloud version if one exists).
- `CancellationException` is always rethrown.

### Tests

- Unit: `SyncEngineTest`, `SyncEnginePushTest` (chunks, fallback, quarantine, owner and viewer checks), `SyncEngineMembershipTest` (membership check, `REMOVED`), `PersonalLedgerSelfHealTest` (re-upload of a deleted personal ledger, and no re-upload for a single denied row), `LocalLedgerRemovalTest` (leave and delete remove the quarantine entries), `SyncControllerStatusTest` (ATTENTION), `QuarantineActionsTest` (Retry, Discard, Discard all, release on update), `SyncIssuesViewModelTest` (grouping, actions, `describe` titles and fallbacks, in `app/src/test/java/com/sparkwave/walletatease/settings/`), `TwoDeviceSyncTest` (propagation, LWW tie-break, edit during push, recurring posted on both devices, built-ins not duplicated, trip entries with splits), `TripSyncTest`, `LedgerDiscoveryTest`, `SyncAccountGuardTest`, `RealtimeSyncCoordinatorTest`, `JsonConverterTest`, `SyncDataSafetyGateTest`, `SettingsViewModelTest`. The sync suites live in `app/src/test/java/com/sparkwave/walletatease/sync/` and use `FakeSyncAdapter`.
- Rules: `firestore-tests/rules.test.js` (see [testing.md](testing.md)).

### Known limitations

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| **L1** | **Real time only in the foreground.** The coordinator gives about 1 to 5 s while the app is open. A backgrounded or closed device has no push channel (no FCM) and syncs only on WorkManager jobs. | `RealtimeSyncCoordinator`, `SyncController` triggers | In the background up to 15 min (periodic), or hours under Doze and App Standby. |
| **L2** | **"Expedited" sync is a normal job.** No `setExpedited`. | `enqueueExpeditedSync` | The OS may defer it like any background job. |
| **L3** | **LWW per row on client clocks.** No field merge, no HLC. | `SyncTable.apply` | Two people editing different fields of one entry: one edit is lost. A fast clock wins every conflict. Split edits replace the whole list. |
| **L4** | **Membership changes don't trigger syncs.** | online-only table | A new participant isn't visible to the owner's own device (nor usable as payer or split) until the next pull. |
| **L5** | **Personal ledger can get stuck on `PERMISSION_DENIED`.** | `SyncEngine.resolveDenial`, `SyncWorker` | The worker retries forever; personal data never reaches the cloud. Likely causes: rules deployed older than the repo; the local personal id isn't the current uid (adopt or rebind refused because the target id exists); blank or different `owner_uid`; remote doc exists with another owner or type; the remote doc was deleted (a `get` on a missing doc is denied, not "not found"). The last cause now heals itself (one re-upload per app process); the others still retry forever. |
| **L6** | **First sync on a new device resets built-in category customisations in the cloud.** | first-sync merge | Hidden built-ins reappear, icons revert, on every device. |
| **L7** | **Full-collection listeners in the coordinator.** Listeners are not cursor-scoped, and there are six per local ledger. | `FirestoreSyncAdapter.observe` | Each attach (every foreground start, every re-attach) reads every document of every ledger, and Firestore bills each one. |
| **L7a** | **One extra echo sync per own write.** | `observe` `hasPendingWrites` filter | Bounded (the extra sync pushes nothing), but it costs the sync's reads. |
| **L7b** | **The top-level ledger document isn't observed.** | `observe` watches sub-collections only | A rename, archive or `memberUids` change arrives with the next sync, not instantly. |
| **L8** | **Batch atomicity.** Pushes over 500 rows commit in several batches; nothing is marked clean if a later one fails. | `push` | Re-pushes, extra writes. |
| **L9** | **Pull isn't transactional and pages are held in memory.** | `syncLedger`, `pull` | Brief half-applied UI state; a very large first pull is buffered fully. |
| **L10** | **Server leftovers.** `deleteLedger` deletes only `ledgers/{L}` (Firestore doesn't cascade). `leave` doesn't mark your member row as left. Rebind orphans `ledgers/<oldUid>`. | `FirestoreCollaborationService` | Unreadable storage leaks; a person who left still shows ACTIVE to others. |
| **L11** | *Fixed:* `leave` now deletes the local copy through `deleteLocalLedger`, with `entry_splits`, `sync_state` and quarantine entries, so a re-join starts from cursor 0. | `leave` | None left. |
| **L12** | **Invites are keyed by exact lowercased email and need `email_verified`.** | `firestore.rules` `pendingInvite` | Unverified email/password users can't see or accept invites (the Home banner offers verification). Aliases such as `googlemail.com` versus `gmail.com` never match. |
| **L13** | **Re-inviting after decline or leave is denied.** `invite` uses `batch.set` on the existing `invites/{L}_{email}` document, which is an update; the rule allows owner updates only from PENDING to PENDING. | `invite`, invites update rule | Owner sees "invite failed" for a person who declined or left before. |
| **L14** | **The sync lock is in-process only.** | `syncNow` | Fine in practice: `SyncWorker` runs in the app process, and LWW plus `local_rev` keep concurrent devices correct. |
| **L15** | **Rule reads cost money.** Every sub-collection write runs one or two `get`/`getAfter` calls. | `firestore.rules` | Fine for household use on the Spark plan; a large first upload costs about two reads per write. |
| **L16** | **Personal ledger never discovered.** | `discoverRemoteLedgers` skips PERSONAL | A device whose personal id differs from the uid never self-heals. |
| **L17** | **Archived and VIEWER are not enforced for archive.** Archived trips are only a UI state. | rules have no `archived` check | Any editor's device can still write to an archived trip. |

**Risks owned by sync** (severity, suggested fix):

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R1** | High | A new device's first sync resets the cloud's built-in category customisations and merges a USD personal ledger row over the cloud one. | `SyncController.enableOnIo` / `checkDeviceHasData`, `ensureLedgerSeeded` | Seed built-ins clean with `updated_at = 0` (as `USE_CLOUD` and discovery do), or pull before the first push. |
| **R5** | Medium | Endless retries for a personal `PERMISSION_DENIED`, for `AccountMismatchException` and for "Not signed in" (signed out with sync on). | `SyncWorker` message matching | Typed results; map to `failure`; log ledger id, local owner and `auth.uid`. |
| **R6** | Medium | Real time only in the foreground; listeners read whole collections on every attach. | coordinator | Cursor-scope the listeners (`serverUpdatedAt > cursor`); consider FCM for background. |
| **R13** | Low | `CategoriesTable.apply` re-points budgets without checking the winner's budget, which can hit the (`ledger_id`, `category_id`) primary key and fail the sync. `createCustomIndexes` handles this case; the sync path doesn't. | `CategoriesTable.apply` | Delete the loser's budget first when the winner has one. |
| **R14** | Low | Raw sync error strings in the UI (`SyncStatus.error`). | `DataManagementSection` | Map to `UiText`. |

Tests that would pin these: second-device first sync keeps cloud built-in customisations (R1); a personal `PermissionDenied` maps to a non-retrying worker result (R5); re-invite after decline in `rules.test.js` (L13).
