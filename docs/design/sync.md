# Sync

Part of the [WalletIQ design](README.md). Related: [database.md](database.md) (sync columns, row lifecycle), [ledgers.md](ledgers.md) (membership writes), [security.md](security.md).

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

- **Settings, Data management:** sync toggle, status (state, last sync, "N changes waiting", raw error text), **Sync now**, the first-sync merge question.

<img src="../images/backup.png" alt="Backup" width="30%">

*Settings data management: last sync time, Sync now, JSON backup and restore, and CSV export*

<img src="../images/connected_accounts.png" alt="Connected accounts" width="30%">

*Connected accounts page showing shared ledgers and invites*

## LLD

### Classes and files

| Class | File | Role |
|---|---|---|
| `SyncController` | `core/sync/SyncController.kt` | enable, disable, merge choice, `syncNow()` under `syncMutex`, discovery, WorkManager scheduling, status |
| `SyncEngine` | `core/sync/SyncEngine.kt` | per-ledger push, pull, cursor, error mapping (`handleSyncError`) |
| `SyncAdapter`, `SyncRecord`, `PushResult` | `core/sync/SyncAdapter.kt` | backend contract |
| `SyncTable` + `tables/*Table.kt` | `core/sync/SyncTable.kt`, `core/sync/tables/` | row to record mappers and LWW apply |
| `SyncStatus` | `core/sync/SyncStatus.kt` | UI status |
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
| `SyncResult` | `Success(pushed, pulled)`, `Error(message)`, `RemovedFromLedger(id)`, `SessionExpired`, `NetworkUnavailable` |
| `SyncStatus` | `enabled`, `state` (IDLE, SYNCING, OFFLINE, ERROR), `lastSyncAt`, `dirtyCount` (active ledger), `error` (raw string) |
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
- Every document gets `updatedAt`, `updatedBy = currentUid`, `deleted`, `serverUpdatedAt = FieldValue.serverTimestamp()` and `schema = 12`.
- Records are chunked into `WriteBatch`es of 500 (Firestore's limit), committed one after the other.
- Error mapping: `PERMISSION_DENIED` to `PermissionDeniedException`, `UNAUTHENTICATED` to `SessionExpiredException`, `UNAVAILABLE` to `NetworkUnavailableException`, anything else to `PushResult.Failure` (push) or rethrown (pull).
- `LedgersTable.dirty` silently marks a dirty ledger row clean **without pushing** it when `updated_by` is set, `owner_uid` is set and they differ (only the owner may update the ledger document).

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

1. **Push first, then pull.** All dirty rows of the seven tables go in one `push` call.
2. **`markClean`** runs only after `PushResult.Success`, and only where `local_rev` is unchanged. On `PartialSuccess` nothing is marked clean. If a later batch of a multi-batch push fails, earlier batches stay committed but nothing is marked clean, so everything is re-pushed next time (harmless, costs writes).
3. **Pull** runs per collection from `cursor_ms − 30 s` (`CURSOR_OVERLAP_MS`), because commits can become visible slightly out of order. Re-applying a record is a no-op under LWW.
4. **Paging:** ordered by (`serverUpdatedAt`, document id), 100 per page, `startAfter(lastSnapshot)`, so equal timestamps never stall or skip. The adapter collects all pages into memory before returning.
5. **The ledger document** is a single `get()` of `ledgers/{L}`, applied only when its `serverUpdatedAt` is at or after the cursor.
6. **Cursor** = newest `serverUpdatedAt` seen, stored with `MAX(cursor_ms, ?)`.
7. **Not transactional:** records are applied one statement at a time, outside a Room transaction. A crash mid-pull leaves a partly applied set; the cursor wasn't saved, so the next run re-applies it.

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
| anything else, including `AccountMismatchException` and "Permission denied for personal ledger" | `retry` | retries forever with backoff (R5) |

No `setBackoffCriteria` is set, so WorkManager defaults apply.

**Concurrency:** `SyncController.syncNow()` runs inside `syncMutex.withLock`, so every caller (the worker, Sync now, enable and merge, the safety gate and the coordinator) is serialized in-process: a second call waits for the running one instead of overlapping. `local_rev` still guards `markClean` against a write made during a push.

**Cost per sync:** `syncNow()` reads at least `1 + 7 × N` Firestore documents or empty-query charges for N local ledgers (discovery query, then one ledger `get` and six collection queries per ledger), plus every changed document, plus the rule `get()` calls on each write. With the coordinator, every local write and every remote change runs a full all-ledger sync on each open device (bursts are merged by the 800 ms debounce).

### Foreground realtime sync

`core/sync/RealtimeSyncCoordinator.kt` (`@Singleton`) makes sync near real time while the app is open. `WalletIQApplication.onCreate` calls `initialize()`, which registers a `ProcessLifecycleOwner` observer, starts the single sync consumer and collects `GoogleAuthenticator.authStateFlow()`. All coordinator state runs on one single-threaded dispatcher (`Dispatchers.IO.limitedParallelism(1)`).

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
| **Signed in as a different account, or wipe pending** | `SyncController.syncNow` (`signedInAsBoundAccount`) | Returns `AccountMismatchException` before any push, pull, delete or seed. Protects the old account's data during Switch account. |
| **Permission denied, personal ledger** | `SyncEngine.handleSyncError` | `Error("Permission denied for personal ledger")`. Local data is never deleted. The worker retries forever (R5). |
| **Permission denied, shared or trip ledger with unsynced changes** | same | `Error("Cannot access ledger with unsynced changes")`. Kept until changes are safe. |
| **Permission denied, never synced** | same | `Error("Cannot access ledger")`. Kept. |
| **Permission denied, synced before** | same | Re-checks `ledgersForCurrentUser()`. Still listed: "temporary". Query failed: kept. Confirmed missing: **hard-deletes** every row of the ledger and its `sync_state`, returns `RemovedFromLedger`, and the controller selects the personal ledger if it was active. |
| **Session expired** (`UNAUTHENTICATED`) | adapter | Stops all syncing, status "Sign in again to sync". Local use continues through passcode or fingerprint. |
| **Offline** (`UNAVAILABLE`) | adapter | Stops all syncing, state OFFLINE, worker retries. |
| **Any other error** | per ledger | Recorded; the next ledger still syncs; the last error is reported at the end. |

- `SyncStatus.error` is shown raw in Settings (English exception text), not through `UiText` and `strings.xml` (R14).
- `SyncStatus.dirtyCount` is recomputed only when the state, the error or the active ledger changes, so "N changes waiting" can be stale.

### Online-only versus local-first collaboration writes

| Operation | Path | Needs network | Triggers sync |
|---|---|---|---|
| `createLedger` (SHARED, TRIP) | Firestore batch (ledger doc + owner member), then Room (clean) + seeded categories (dirty) | Yes | No |
| `invite` | Firestore batch (`invites/{L}_{email}` + INVITED member row). **No local row.** | Yes | No |
| `accept` | Firestore batch (ledger `memberUids`/`roles`, member row ACTIVE, invite ACCEPTED), then seed locally (clean), then `startSyncAfterJoin` | Yes | Yes |
| `decline` | invite status DECLINED | Yes | No |
| `removeMember` | Firestore batch, then local row REMOVED (clean) | Yes | No |
| `leave` | Firestore update (remove self), then delete the local copy | Yes | No |
| `renameLedger` | Firestore update **and** local row marked dirty (pushed twice) | Yes | No |
| `deleteLedger` | Delete `ledgers/{L}` if present and owned, then hard-delete the local copy | Yes, unless the remote doc is already gone | No |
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
- `markClean` only when `local_rev` is unchanged; never clear `dirty` any other way.
- `syncNow()` always runs under `syncMutex` and refuses unless the signed-in uid is the bound uid and no wipe is pending.
- Soft deletes only for synced rows; hard deletes only when a ledger is left, deleted, purged or wiped.
- `CancellationException` is always rethrown.

### Tests

- Unit: `SyncEngineTest`, `TwoDeviceSyncTest` (propagation, LWW tie-break, edit during push, recurring posted on both devices, built-ins not duplicated, trip entries with splits), `TripSyncTest`, `LedgerDiscoveryTest`, `SyncAccountGuardTest`, `RealtimeSyncCoordinatorTest`, `JsonConverterTest`, `SyncDataSafetyGateTest`, `SettingsViewModelTest`. The sync suites live in `app/src/test/java/com/app/walletiq/sync/` and use `FakeSyncAdapter`.
- Rules: `firestore-tests/rules.test.js` (see [testing.md](testing.md)).

### Known limitations

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| **L1** | **Real time only in the foreground.** The coordinator gives about 1 to 5 s while the app is open. A backgrounded or closed device has no push channel (no FCM) and syncs only on WorkManager jobs. | `RealtimeSyncCoordinator`, `SyncController` triggers | In the background up to 15 min (periodic), or hours under Doze and App Standby. |
| **L2** | **"Expedited" sync is a normal job.** No `setExpedited`. | `enqueueExpeditedSync` | The OS may defer it like any background job. |
| **L3** | **LWW per row on client clocks.** No field merge, no HLC. | `SyncTable.apply` | Two people editing different fields of one entry: one edit is lost. A fast clock wins every conflict. Split edits replace the whole list. |
| **L4** | **Membership changes don't trigger syncs.** | online-only table | A new participant isn't visible to the owner's own device (nor usable as payer or split) until the next pull. |
| **L5** | **Personal ledger can get stuck on `PERMISSION_DENIED`.** | `handleSyncError`, `SyncWorker` | The worker retries forever; personal data never reaches the cloud. Likely causes: rules deployed older than the repo; the local personal id isn't the current uid (adopt or rebind refused because the target id exists); blank or different `owner_uid`; remote doc exists with another owner or type; the remote doc was deleted (a `get` on a missing doc is denied, not "not found"). |
| **L6** | **First sync on a new device resets built-in category customisations in the cloud.** | first-sync merge | Hidden built-ins reappear, icons revert, on every device. |
| **L7** | **Full-collection listeners in the coordinator.** Listeners are not cursor-scoped, and there are six per local ledger. | `FirestoreSyncAdapter.observe` | Each attach (every foreground start, every re-attach) reads every document of every ledger, and Firestore bills each one. |
| **L7a** | **One extra echo sync per own write.** | `observe` `hasPendingWrites` filter | Bounded (the extra sync pushes nothing), but it costs the sync's reads. |
| **L7b** | **The top-level ledger document isn't observed.** | `observe` watches sub-collections only | A rename, archive or `memberUids` change arrives with the next sync, not instantly. |
| **L8** | **Batch atomicity.** Pushes over 500 rows commit in several batches; nothing is marked clean if a later one fails. | `push` | Re-pushes, extra writes. |
| **L9** | **Pull isn't transactional and pages are held in memory.** | `syncLedger`, `pull` | Brief half-applied UI state; a very large first pull is buffered fully. |
| **L10** | **Server leftovers.** `deleteLedger` deletes only `ledgers/{L}` (Firestore doesn't cascade). `leave` doesn't mark your member row as left. Rebind orphans `ledgers/<oldUid>`. | `FirestoreCollaborationService` | Unreadable storage leaks; a person who left still shows ACTIVE to others. |
| **L11** | **`leave` keeps `sync_state` and `entry_splits`.** | `leave` deletes six tables | Re-joining the same ledger later starts from the old cursor, so rows changed before the old cursor are **never pulled**. Orphan split rows stay. |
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
| **R5** | Medium | Endless retries for a personal `PERMISSION_DENIED` and for `AccountMismatchException`. | `SyncWorker` message matching | Typed results; map to `failure`; log ledger id, local owner and `auth.uid`. |
| **R6** | Medium | Real time only in the foreground; listeners read whole collections on every attach. | coordinator | Cursor-scope the listeners (`serverUpdatedAt > cursor`); consider FCM for background. |
| **R13** | Low | `CategoriesTable.apply` re-points budgets without checking the winner's budget, which can hit the (`ledger_id`, `category_id`) primary key and fail the sync. `createCustomIndexes` handles this case; the sync path doesn't. | `CategoriesTable.apply` | Delete the loser's budget first when the winner has one. |
| **R14** | Low | Raw sync error strings in the UI (`SyncStatus.error`). | `DataManagementSection` | Map to `UiText`. |

Tests that would pin these: second-device first sync keeps cloud built-in customisations (R1); a personal `PermissionDenied` maps to a non-retrying worker result (R5); leave then re-join pulls the full ledger (L11); re-invite after decline in `rules.test.js` (L13).
