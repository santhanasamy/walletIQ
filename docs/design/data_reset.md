# Reset data

Part of the [Wallet@Ease design](README.md). Related: [ledgers.md](ledgers.md) (types, roles, ownership, leave and delete), [trips.md](trips.md) (payer and settlements), [sync.md](sync.md) (tombstones and last writer wins), [sync_failures_recovery.md](sync_failures_recovery.md) (quarantine and Discard), [backup_restore.md](backup_restore.md) (JSON backup), [budgets_categories.md](budgets_categories.md) (recurring and built-in categories).

This doc describes the Reset Data page as built. It is reached from **Settings → Data management → Reset Data** (Settings page 10, `PAGE_RESET`).

## HLD

### Purpose

Reset Data lets the user clear data without erasing the device or switching account. It has two tabs:

| Tab | What it removes | What stays |
|---|---|---|
| **Soft Reset** | Transactions and settle-ups in the ledgers the user **owns**. | Categories, budgets, recurring rules, ledgers and members, app settings, the account. |
| **Hard Reset** | Whole ledgers the user picks: Personal is emptied, owned shared ledgers and trips are deleted everywhere, joined ones are left. | Ledgers not picked, app settings, the account. |

Two rules make the result stick:

- **Recurring rules don't re-post the history.** Rows are tombstoned (`deleted = 1`), not hard-deleted. `LedgerStore.generateDue` builds each occurrence id with `uuidv5(rule.id, date)` and skips an id that already exists, tombstone included, so the cleared occurrences are not posted again.
- **Sync doesn't bring rows back.** A tombstone is an ordinary dirty row (`dirty = 1`, `updated_at = now`, `updated_by = uid`, `local_rev + 1`). It pushes like a user delete and wins last writer wins on the other devices. With sync off the tombstones stay dirty and push when sync is turned on.

A full-device erase is not part of this page; Switch account already does that ([auth.md](auth.md)).

### Flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : OPEN"]
        direction TB
        A1["`**Settings row**
        Data management, Reset Data`"] --> A2["`**Load ledgers**
        all ledgers, unsynced flags`"] --> A3["`**Plan targets**
        ResetPlanner soft and hard`"]
    end
    subgraph S2["2 : CHOOSE"]
        direction TB
        B1["`**Soft Reset tab**
        scope per owned ledger`"]
        B2["`**Hard Reset tab**
        checklist, Select all`"]
    end
    subgraph S3["3 : WARN"]
        direction TB
        C1["`**Preview counts**
        per ledger, nothing changed yet`"] --> C2["`**Unsynced warning**
        per ledger with dirty rows`"] --> C3["`**Save a backup first**
        optional, active ledger only`"] --> C4["`**Type RESET**
        Confirm stays disabled until then`"]
    end
    subgraph S4["4 : RUN"]
        direction TB
        D1["`**Progress dialog**
        N of M ledgers`"] --> D2["`**Ledger by ledger**
        a failure doesn't stop the rest`"] --> D3["`**Tombstone or remove**
        soft, Empty, Delete, Leave`"]
    end
    subgraph S5["5 : AFTER"]
        direction TB
        E1["`**Expedited sync**
        when sync is on`"] --> E2["`**Active ledger check**
        gone means select Personal`"] --> E3["`**Results dialog**
        done or failed per ledger`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4
    S4 --> S5

    classDef entry fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef choose fill:#ede7f6,stroke:#5e35b1,color:#311b92
    classDef warn fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef run fill:#eceff1,stroke:#546e7a,color:#263238
    classDef done fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class A1,A2,A3 entry
    class B1,B2 choose
    class C1,C2,C3,C4 warn
    class D1,D2,D3 run
    class E1,E2,E3 done
    style S1 stroke:#1565c0
    style S2 stroke:#5e35b1
    style S3 stroke:#ef6c00
    style S4 stroke:#546e7a
    style S5 stroke:#2e7d32
```

### Screens

- **Reset Data page** (`ResetDataScreen`): top bar with back, a `PrimaryTabRow` (Soft Reset, Hard Reset), a "What's removed" and "What stays" summary per tab, the ledger rows, and a red bottom button (**Remove Transactions** or **Delete Selected Ledgers**). The page has its own `LazyColumn`, so `SettingsScreen` renders it outside `ScreenContent`.
- **Warning dialog** (`ResetWarningDialog`): title **Remove Transactions?** or **Delete Ledgers?**, one line per ledger, the unsynced note, **Save a backup first**, the RESET field and **Confirm**.
- **Progress dialog** (`ResetProgressDialog`): "Resetting…", "N of M". It can't be dismissed.
- **Results dialog** (`ResetResultDialog`): "Reset Complete" with one line per ledger, **Done**.

## Soft reset

### Scope

- **Only owned ledgers.** `ResetPlanner.softTargets` keeps a ledger when `ownerUid` is the current uid (or it is Personal and nobody is signed in) and the user is not a viewer in it. Signed out, only Personal is listed.
- **Every listed ledger is reset.** There is no per-ledger checkbox on this tab; the choice per ledger is the person scope.
- **Personal** has one option: **All transactions**.
- **Shared ledgers and trips** have a segmented choice:

| Scope | Trip (`matchByLastEditor = false`) | Shared (`matchByLastEditor = true`) |
|---|---|---|
| **Everyone** (default) | Every live entry and settlement in the ledger. | Same. |
| **Only me** | Entries where `paid_by_member_id` is my member id. | Entries where `updated_by` is my uid. |
| **Choose** | Checkboxes for the active members; entries whose payer is one of them. | Checkboxes for the active members; entries whose last editor is one of them. |

- **Shared ledgers match by last editor.** Entries have no `created_by` column, so "who added it" is approximated by `updated_by`. The row shows the caption "Matched by who last edited each entry". An entry added by A and later edited by B counts as B's.
- **Settlements** follow the people: with Everyone, all settlements in the ledger; with Only me or Choose, every settlement whose `from_member_id` **or** `to_member_id` is one of the chosen people, so balances stay consistent.
- **SQL:** `LedgerStore.countSoftReset` (preview) and `LedgerStore.tombstoneTransactions` (run, one transaction per ledger). Both take the target ledger id explicitly; neither is scoped to the active ledger.

## Hard reset

### Actions

`ResetPlanner.hardTargets` lists **every** ledger with one action. Nothing is selected by default; **Select all** toggles every row that isn't a viewer row.

| Ledger | Action | Row subtitle | What runs |
|---|---|---|---|
| Personal | **Empty** | "Empties it, keeps the ledger" | `LedgerStore.emptyLedger`: tombstones every live entry, settlement, budget and recurring rule, and every custom category (`builtin_key IS NULL`). Then restores the built-ins from the catalog (un-delete, un-hide, reset name, parent, icon and order) and marks them dirty so the restore syncs. The ledger row, id, name, emoji and currency stay. |
| Shared or trip I own | **Delete** | "Deleted for all N members" | `CollaborationService.deleteLedger`: deletes `ledgers/{id}` in Firestore, then the local copy (`deleteLocalLedger`). Other members lose it on their next sync. |
| Shared or trip I joined | **Leave** | "You leave; others keep it" | `CollaborationService.leave`. The data stays for the other members. |
| Any ledger where I'm a viewer | **View only** (disabled) | "View only" | Skipped. The row can't be selected; if it ever reaches the service it reports "Access denied". |

## Safety

- **Two steps before anything changes.** The bottom button only opens the warning; nothing is written until **Confirm**.
- **Warning with counts.** `DataResetService.previewSoft` runs the same WHERE clauses as the reset and shows, per ledger, the entry and settlement counts and the people ("from You, Asha"). `previewHard` shows the action per ledger ("will be emptied on this device", "will be deleted for all N members", "You will leave …").
- **Unsynced changes.** Each ledger with dirty rows (`LedgerStore.hasUnsyncedChanges`: the ledger, members, entries, settlements, categories, budgets, recurring) gets "This ledger has unsynced changes that will be lost."
- **RESET gate.** **Confirm** is enabled only when the field holds exactly `RESET` (trimmed, case-sensitive).
- **Backup first.** **Save a backup first** launches the verified rescue backup (`onRescueBackup`, the same flow as Switch account). The note names the active ledger and says the backup covers only that ledger, because the backup format holds one ledger ([backup_restore.md](backup_restore.md)).
- **Warning kind.** `onSoftReset` and `onHardReset` record `warningKind` (`SOFT` or `HARD`) in `ResetUiState`. The dialog and the Confirm route read it, so a warning opened from the Soft tab always runs a soft reset, whatever is ticked on the Hard tab.
- **Progress.** A blocking progress dialog shows "N of M" after each ledger. A second confirm while a reset runs is ignored (`resetJob`).
- **Per-ledger results.** Each ledger ends `Done` (with counts or the action) or `Failed` with a reason: **Try again when online**, **We couldn't confirm this. It may finish when you're back online. Check again later.**, **Access denied**, or **Failed. Try again.** One failure never stops the others.

## Network handling

Only **Delete** and **Leave** need the network. Soft reset and Empty are local writes that sync later.

- **Pre-check.** Before each Delete or Leave, `isNetworkAvailable()` asks `ConnectivityManager` for a network with `INTERNET` and `VALIDATED`. Without one the ledger fails at once with "Try again when online".
- **20 s timeout.** Each remote call runs inside `withTimeout(20_000)`. A timeout is reported as `NOT_CONFIRMED`, not as a failure: Firestore keeps a timed-out write queued and may commit it later.
- **Error mapping.** By `FirebaseFirestoreException.code`: `UNAVAILABLE` → offline, `DEADLINE_EXCEEDED` → not confirmed, `PERMISSION_DENIED` → Access denied, a `NOT_FOUND` thrown during Leave → Access denied (one returned by `leave` triggers the fallback below); anything else → the generic failure. `CancellationException` is rethrown, never reported as a failure.
- **Leave fallback.** If `leave` fails with Firestore `NOT_FOUND` or `PERMISSION_DENIED` (the ledger is already gone, or the user was already removed), the local copy is deleted with `FirestoreCollaborationService.deleteLocalLedger` and the ledger counts as left.
- **Delete with no remote doc.** `deleteLedger` treats a missing or unreadable remote doc as "nothing to delete there" and still removes the local copy.

## After a reset

- **Sync.** When sync is on, `SyncController.scheduleExpeditedSync()` pushes the tombstones straight away.
- **Active ledger.** `ensureActiveLedgerExists()` selects Personal if the active ledger was deleted or left.
- **Reload.** The view model reloads its targets so the page shows the new state. The reload keeps the result dialog. `refresh()` also runs each time the page is opened, clearing any old warning and selection, because the view model is scoped to the activity. A preview failure shows `reset_error_preview` instead of crashing.

## What is never touched

- Ledgers the user doesn't own (soft reset), and ledgers not picked (hard reset).
- Entries in other people's scope when Only me or Choose is used.
- On soft reset: categories, budgets, recurring rules, members and the ledger rows.
- The account, the device binding, the passcode and biometrics (`app_lock`).
- App settings and preferences: appearance, finance preferences, chart preferences, place reminders, feature toggle overrides.
- The sync quarantine and sync cursors of ledgers that still exist.

## LLD

### Classes and files

Paths are relative to `app/src/main/java/com/sparkwave/walletatease/`.

| Class or file | Path | Role |
|---|---|---|
| `PersonScope`, `HardAction`, `ResetPerson`, `SoftTarget`, `HardTarget`, `ResetCount`, `LedgerResetOutcome`, `FailReason`, `ResetProgress`, `ResetUiState` | `core/datareset/ResetModels.kt` | UI-facing models |
| `ResetPlanner` | `core/datareset/ResetPlanner.kt` | Pure logic: owned, non-viewer ledgers to soft targets; every ledger to a hard action |
| `DataResetService` | `core/datareset/DataResetService.kt` | `previewSoft`, `previewHard`, `softReset`, `hardReset` |
| `LocalDataResetService` | `core/datareset/LocalDataResetService.kt` | Runs ledger by ledger: SQL through `LedgerRepository`, Delete and Leave through `CollaborationService`, network pre-check, timeout, Leave fallback, expedited sync, active-ledger check |
| `DataResetViewModel` | `feature/settings/reset/DataResetViewModel.kt` | Loads targets, holds selections, preview, confirm, progress and results |
| `ResetDataScreen` | `feature/settings/reset/ResetDataScreen.kt` | The page, both tabs and the bottom button |
| `ResetWarningDialog`, `ResetProgressDialog`, `ResetResultDialog` | `feature/settings/reset/ResetDialogs.kt` | The three dialogs |
| `countSoftReset`, `tombstoneTransactions`, `emptyLedger`, `hasUnsyncedChanges`, `getLedgerInfo` | `core/data/database/LedgerStore.kt` | Ledger-scoped SQL (takes the ledger id, not the active ledger) |
| Repository methods | `core/domain/repository/LedgerRepository.kt`, `core/data/repository/RoomLedgerRepository.kt` | Wrap the `LedgerStore` calls in `Result` |
| `PAGE_RESET = 10` | `feature/settings/SettingsScreen.kt` | Routes page 10 and shows the dialogs |
| Reset Data row | `feature/settings/sections/DataManagementSection.kt` | Destructive row, trash glyph |
| DI binding | `di/DataModule.kt` | `DataResetService` bound to `LocalDataResetService` (Singleton) |
| Strings | `app/src/main/res/values/strings.xml` | `reset_*` |

### Tests

| Test | Layer | Covers |
|---|---|---|
| `ResetPlannerTest` | JVM | Owned, non-viewer ledgers to soft targets; every ledger to a hard action; Personal is never deleted |
| `LedgerStoreResetTest` | Robolectric + in-memory Room | Trip Everyone and Selected (`paid_by_member_id`), shared Only me (`updated_by`, settle-ups by member id mapped from uid), tombstone columns, other ledgers untouched, idempotent re-runs, `emptyLedger` restores built-ins |
| `LocalDataResetServiceTest` | Robolectric | Offline pre-check, timeout to `NOT_CONFIRMED`, Leave fallback (`NOT_FOUND`, `PERMISSION_DENIED`), one failure doesn't stop the others, active ledger falls back to Personal, expedited sync only when sync is on, people in the preview, cancellation rethrown |
| `DataResetViewModelTest` | JVM | Soft warning never runs a hard reset, results survive the reload, preview errors, `refresh()`, the single-run guard, RESET gate |
| `ResetDataScreenshotTest` | Instrumented | Screenshots of both tabs and the dialogs |

Error-code mapping from a real `FirebaseFirestoreException` is not unit-tested: the exception can't be built on the JVM.

### Known limitations

| Limit | Effect |
|---|---|
| **Server sub-collections stay.** | Delete removes only the `ledgers/{id}` document. Its `entries`, `categories`, `recurring`, `budgets`, `members` and `settlements` docs stay in Firestore, but nobody can read them, because the rules gate them on the ledger document. A server-side purge (Cloud Function) is in the [backlog](../backlogs.md). |
| **Quarantine Discard hole.** | If a reset tombstone is refused and parked, and the user taps **Discard** on the Couldn't sync page, that row is hard-deleted locally and the cloud copy comes back. For a recurring occurrence, `generateDue` can then post it again. Accepted. |
| **Last-editor approximation.** | In shared ledgers, Only me and Choose match `updated_by`, not the creator. Recording `created_by` is in the [backlog](../backlogs.md). |
| **Backup covers one ledger.** | **Save a backup first** saves the active ledger only. |
| **Unconfirmed Delete or Leave.** | After a timeout, a queued Firestore write may still go through later, while the local copy stays. The result says "couldn't confirm". The user checks again when online. |
