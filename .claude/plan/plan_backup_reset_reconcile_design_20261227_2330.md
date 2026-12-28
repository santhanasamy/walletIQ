# Backup, reset and reconcile (last-resort rescue)

Status: draft for approval (2026-12-27)
Related: [`sync.md`](../../docs/design/sync.md), [`plan_sync_rejected_writes_design_20261227_1950.md`](plan_sync_rejected_writes_design_20261227_1950.md), [`backup_restore.md`](../../docs/design/backup_restore.md), [`auth.md`](../../docs/design/auth.md)

## 1. Why

When a device's sync is badly stuck (for example a ledger deleted in the Firebase console, rows stuck in "Couldn't sync", or a broken local state), the user needs one last option that starts the device over from the cloud **without losing anything that only exists on the device**.

## 2. Goals, non-goals, anti-goals

**Goals**
- G1. One Settings action: **Backup and reset**. The user stays signed in and bound; only ledger data is wiped and re-downloaded from Firestore.
- G2. A full pre-reset copy of the device's data is kept in its own folder, and the user can **reconcile** it with the fresh download: see a preview, then apply.
- G3. If anything fails after the wipe (offline, download error, app killed), the user can **undo the reset** and get the device back exactly as it was.

**Non-goals**
- A new backup file format. The exported backup stays format 11 (active ledger only) and is only a safety net.
- Resetting the account, passcode, appearance or place reminders (that is Switch account's job).

**Anti-goals** (failure even if it "works")
- Deleting anything other people added to a shared ledger or trip.
- Restoring rows into a ledger the user may no longer write to (removed, viewer).
- Writing anything during reconcile before the user confirms the preview.

## 3. Approaches considered

| # | Source of the pre-reset copy | Trade-off |
|---|---|---|
| **1 (chosen)** | A full copy of the Room database file in its own folder, plus the existing verified backup export | Covers every ledger and table (members, splits, settlements); no new format. The copy is lost on uninstall, which is what the export is for. |
| 2 | A new backup format 12 holding every ledger | Survives uninstall, but needs a new format, migrations and tests. |
| 3 | Today's format 11 file only | One ledger only; can't bring trips back correctly. |

The user picked **1**, kept as separate as possible from the rest of the app.

## 4. Where things live (kept separate)

| Piece | Location |
|---|---|
| Code | new package `core/reset/` (`ResetService`, `PreResetSnapshot`, `Reconciler`, `ReconcilePlan`), UI in `feature/settings/reset/` |
| Pre-reset copy | `filesDir/pre_reset/expenses_pre_reset.db` and `filesDir/pre_reset/meta.json` (created time, uid, app version, schema version, row counts). Never inside `databases/`. |
| State flag | SharedPreferences file `pre_reset`, key `phase` (`NONE`, `SNAPSHOT_TAKEN`, `WIPED`, `DOWNLOADED`) |
| Android cloud backup | the `pre_reset/` folder is excluded in the data extraction rules |

The existing sync, backup and auth code is only **called**, never changed by this feature, except one hook: the reset entry sits in Settings → Data management.

## 5. The flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : CHECK"]
        direction TB
        A1["`**Signed in and bound**
        sync on`"] --> A2["`**Online**
        Firestore reachable`"]
    end
    subgraph S2["2 : SAFETY COPY"]
        direction TB
        B1["`**Export backup**
        verified, active ledger`"] --> B2["`**Pre-reset copy**
        consistent copy to pre_reset/`"] --> B3["`**Verify copy**
        open and count rows`"]
    end
    subgraph S3["3 : RESET"]
        direction TB
        C1["`**Type ERASE**
        confirm`"] --> C2["`**Wipe ledger data**
        keep account and PIN`"]
    end
    subgraph S4["4 : DOWNLOAD"]
        direction TB
        D1["`**Discover ledgers**
        membership query`"] --> D2["`**Full sync**
        cursors from zero`"]
    end
    subgraph S5["5 : RECONCILE"]
        direction TB
        E1["`**Compare**
        copy vs download`"] --> E2["`**Preview**
        counts per ledger`"] --> E3["`**Apply or skip**
        restored rows upload`"]
    end
    subgraph S6["6 : CLEAN UP"]
        direction TB
        F1["`**Delete copy**
        after apply or skip`"]
        F2["`**Or expire**
        after 30 days`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> S4
    S4 --> S5
    S5 --> S6

    classDef check fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef safe fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef reset fill:#ffebee,stroke:#c62828,color:#b71c1c
    classDef down fill:#eeeeee,stroke:#616161,color:#212121
    classDef rec fill:#fff3e0,stroke:#ef6c00,color:#e65100
    class A1,A2 check
    class B1,B2,B3,F1,F2 safe
    class C1,C2 reset
    class D1,D2 down
    class E1,E2,E3 rec
    style S1 stroke:#1565c0
    style S2 stroke:#2e7d32
    style S3 stroke:#c62828
    style S4 stroke:#616161
    style S5 stroke:#ef6c00
    style S6 stroke:#2e7d32
```

Details:
- **Copy:** `VACUUM INTO` (SQLite 3.27+) makes a consistent single-file copy, WAL included, while the app is running. Older Android versions use a locked file copy instead (see section 8, call 6). The copy is verified by opening it read-only and comparing row counts with the live database. If verification fails, the reset stops before anything is wiped.
- **Wipe:** `LedgerStore.clearAll()` (ledgers, all ledger tables, `sync_state`, `sync_quarantine`). The account binding, passcode, settings and places stay. The active ledger is set back to the personal ledger.
- **Download:** `SyncController.syncNow()` after ledger discovery. Every cursor starts at zero, so everything is pulled again.
- **Undo reset:** available from the moment of the wipe until reconcile is applied. It closes Room, replaces the database with the pre-reset copy, and restarts the app. It's the escape hatch when the download fails.

## 6. What happens while reconciling

Reconcile compares the pre-reset copy with the downloaded data **row by row, by primary key, per ledger**, for categories, entries (with their splits), recurring rules, budgets, settlements and members. It builds a plan, shows a preview, and writes nothing until the user taps **Reconcile**.

| Case | Example | What happens |
|---|---|---|
| Same in both | most rows | Nothing |
| **Only in the pre-reset copy** | an entry that never uploaded; a ledger deleted in the console | **Brought back** and uploaded |
| Only in the cloud | added on another device after the copy | Kept, never deleted |
| In both, different | edited on two devices | **Newer edit wins** (same rule as sync: later `updated_at`, ties broken by `updated_by`); the older version is counted as a conflict |
| Deleted in cloud, alive in copy | someone deleted it later | Stays deleted if the delete is newer; brought back if the copy's edit is newer |
| Category with same name, different id | custom "Gym" created twice | Merged into one, using the existing name-collision handling from "Merge both" |
| Shared/trip ledger you're no longer in, or only view | removed while reset | Skipped and listed as "couldn't bring back" |

Extra rules:
- **Whole ledgers missing from the cloud:** your own personal ledger is brought back automatically (the self-heal recreates its document). A shared or trip ledger you own that is missing is listed with a checkbox, **off** by default, because you (or someone in the console) may have deleted it on purpose.
- **Trip entries** come back together with their splits and payer, or not at all. A split never comes back without its entry.
- **Restored rows** keep their original `updated_at`, so other devices apply the same "newer edit wins" rule. They are marked dirty and uploaded by the normal sync. A rejected upload goes into the "Couldn't sync" quarantine like any other.
- **Preview** example: "14 changes only on this device will be restored · 3 edits: cloud version is newer, kept · 2 skipped (you were removed from Office)".

## 7. What happens on errors

| Situation | What the user sees | What the app does |
|---|---|---|
| Offline, or sync off, before starting | The action is disabled, with the reason | Nothing |
| Export or copy fails verification | "Couldn't make a safe copy" | Stops before the wipe; nothing changed |
| App killed after the copy, before the wipe | Next launch: "Reset wasn't finished" with **Continue** or **Cancel** | Cancel deletes the copy; data untouched |
| App killed after the wipe | Next launch: "Reset in progress" with **Continue download** or **Undo reset** | `phase = WIPED` survives in prefs |
| Download fails (offline, permission, timeout) | "Download didn't finish" with **Retry** or **Undo reset** | The copy stays; nothing reconciled |
| Download works, user skips reconcile | Copy deleted after a confirm ("Changes only on this device will be lost") | Normal app |
| A restored row is rejected on upload | Appears in "Couldn't sync" with Retry / Discard | Quarantine rules ([`plan_sync_rejected_writes_design_20261227_1950.md`](plan_sync_rejected_writes_design_20261227_1950.md)) |
| Copy is older than 30 days | Deleted at startup | Logged only |
| Schema of the copy differs from the app (app updated in between) | Reconcile offers **Undo reset** only if the schema matches; otherwise it migrates the copy with the normal Room migrations first | Room migrations on the copy file |

## 8. Calls I made (please check)

1. The verified export is **required** before reset, like Switch account (the button stays disabled until the export is verified).
2. The pre-reset copy is deleted after apply or skip, or after 30 days.
3. A missing shared/trip ledger you own is **not** restored unless you tick it.
4. **Undo reset** is offered from the wipe until reconcile is applied.
5. The UI is a Settings sub-page: Data management → "Backup and reset", typed `ERASE` to confirm.

6. **Copy method by SQLite version:** Android 8–10 ship SQLite older than 3.27, which has no `VACUUM INTO`. Check `select sqlite_version()`. On 3.27 or newer, use `VACUUM INTO`. Otherwise, hold a write lock (`beginTransaction()` on Room's writable database, so no other writer can commit) and copy `expenses.db` **and** `expenses.db-wal` together into `pre_reset/`. The pair opens as one consistent database. Either way, the copy is then verified (opened read-only, with row counts per table compared).
7. **Undo mechanism:** close Room (`ExpenseDatabase.close()`), move the live files aside to `pre_reset/discarded/`, move the copy into `databases/`, then restart the app process (relaunch `MainActivity` with `FLAG_ACTIVITY_NEW_TASK | CLEAR_TASK`, then end the process). No in-place reopen of Room.
8. **Reconcile transactions:** one transaction per ledger is a hard rule, so a ledger is either fully reconciled or untouched. It runs on the IO dispatcher with a progress indicator. SQLite handles tens of thousands of rows in one transaction without trouble, so no size limit or split is needed.

## 9. Left to the builder

- Exact Settings `page` number and layout of the preview list.
- Batch sizes when applying a large reconcile plan (must stay in one transaction per ledger).
