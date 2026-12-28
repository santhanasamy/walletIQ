# Backup, reset and reconcile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a last-resort Settings action, "Backup and reset". It keeps a full pre-reset copy of the database, wipes the ledger data, downloads everything again from Firestore, and lets the user reconcile the copy with the download (preview first, then apply) or undo the reset.

**Architecture:** A new, self-contained package `core/reset/` (`ResetPhaseStore`, `PreResetSnapshot`, `ResetService`, `Reconciler`, `ReconcilePlan`) and UI in `feature/settings/reset/`. Existing sync, backup and auth code is only called, never changed. Reconcile reads the copy through the existing `SyncTable` mappers on a throwaway working copy, decides per row by last-writer-wins, and writes through `SyncTable.apply` inside one transaction per ledger.

**Tech Stack:** Kotlin, Room / SupportSQLiteDatabase (raw SQL), Hilt, Compose M3, JUnit 4 + Robolectric + MockK.

**Spec:** `.claude/plan/plan_backup_reset_reconcile_design_20261227_2330.md` (approved 2026-12-27). Related: `docs/design/sync.md`, `.claude/plan/plan_sync_rejected_writes_design_20261227_1950.md`, `docs/design/backup_restore.md`.

**Runs after:** `plan_sync_rejected_writes_20261227_1950.md` is finished. It depends on the `sync_quarantine` table (v13), the personal-ledger self-heal (Task 6b) and Settings page 8 (Couldn't sync).

## Global Constraints

- The pre-reset copy lives at `filesDir/pre_reset/expenses_pre_reset.db` and `filesDir/pre_reset/meta.json`. Never inside `databases/`.
- `meta.json` holds: `createdAt` (epoch ms), `uid`, `appVersion` (versionName), `schemaVersion` (Room `user_version`), and `rowCounts` (a map from table name to count, covering every table in 13.json).
- The phase is stored in SharedPreferences file `pre_reset`, key `phase`, with values `NONE`, `SNAPSHOT_TAKEN`, `WIPED`, `DOWNLOADED` (enum `.name`, a persisted key, never localized).
- Copy method: if `select sqlite_version()` is ≥ 3.27.0, use `VACUUM INTO '<path>'`. Otherwise, hold Room's writable database inside `beginTransaction()` and copy `expenses.db` and `expenses.db-wal` together (if the `-wal` file exists).
- The copy is verified by opening it read-only and comparing per-table row counts with the live database. If verification fails, nothing is wiped.
- A verified export (`BackupService.saveVerified`, format 11) is required before the reset button is enabled.
- The wipe uses `LedgerStore.clearAll()`, then the active ledger is set back to the personal ledger. Account binding, PIN, settings and places stay.
- The download uses `SyncController.syncNow()`, which runs ledger discovery.
- Undo: available from `WIPED` until reconcile is applied. It closes Room (`ExpenseDatabase.close()`), moves the live `expenses.db*` files to `pre_reset/discarded/`, moves the copy to `databases/expenses.db`, sets the phase to `NONE` and keeps meta, then restarts: it relaunches `MainActivity` with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK` and ends the process.
- Reconcile writes nothing before the user confirms the preview. It uses one transaction per ledger (hard rule) and runs on `Dispatchers.IO`.
- Last-writer-wins, matching sync: the later `updated_at` wins, and ties go to the larger `updated_by` (string compare).
- Restored rows keep their original `updated_at` and `updated_by`, and are marked `dirty = 1, local_rev = local_rev + 1`.
- A missing shared or trip ledger the user owns is restored only if ticked (default **off**). The personal ledger is restored automatically.
- Skip a ledger if the user is no longer a member after the download or their role is `viewer`. List it as "couldn't bring back".
- The copy is deleted after apply or skip, or at startup when `createdAt` is older than 30 days (`30 * 24 * 60 * 60 * 1000L`).
- The `pre_reset/` folder is excluded from Android cloud backup and device transfer.
- Settings sub-page `PAGE_BACKUP_RESET = 9`. Confirm by typing `ERASE` (the same string as Switch account).
- Strings go in `strings.xml` with the `reset_` prefix and positional args; counts use `<plurals>`. ViewModel messages use `UiText`.
- Tests use JUnit assertions only (Kotlin `assert()` is a no-op). Database tests run on a real-shaped v13 schema (Room in-memory or file DB built from `ExpenseDatabase`), not a hand-written one.
- Keep each file's encoding: UTF-8 with BOM and CRLF where the file already uses them.
- No commits by implementers; the user approves commits separately.

## Review Focus

1. **App killed mid-reset:** relaunching in `SNAPSHOT_TAKEN` or `WIPED` must offer the right recovery (Continue/Cancel, or Continue download/Undo) and never lose the copy. Pinned by `ResetServiceTest.resumeFromEachPhase`.
2. **Copy taken while a sync writes:** the copy must be consistent. Pinned by `PreResetSnapshotTest.copyMatchesCountsAfterConcurrentInsert`, and verification refuses a mismatched copy.
3. **Trip entry whose split member is gone from the cloud:** the entry and its splits come back together, or the entry is skipped, never half. Pinned by `ReconcilerTest.tripEntryWithSplitsAllOrNothing`.
4. **Category re-created with the same name and a new id:** apply must not trip `idx_categories_unique_name`. It goes through `CategoriesTable.apply` collision handling. Pinned by `ReconcilerTest.sameNameCategoryMerges`.
5. **Copy from an older schema** (app updated between reset and reconcile): the copy is migrated with the app's Room migrations before reading. Pinned by `ReconcilerTest.olderSchemaCopyIsMigrated`.

---

### Task 1: Pre-reset snapshot, phase store and backup exclusion

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/reset/ResetPhaseStore.kt`
- Create: `app/src/main/java/com/app/walletiq/core/reset/PreResetSnapshot.kt`
- Create: `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml`
- Modify: `app/src/main/AndroidManifest.xml` (`<application>`: `android:dataExtractionRules="@xml/data_extraction_rules"` and `android:fullBackupContent="@xml/backup_rules"`)
- Test: `app/src/test/java/com/app/walletiq/reset/PreResetSnapshotTest.kt`, `app/src/test/java/com/app/walletiq/reset/ResetPhaseStoreTest.kt`

**Interfaces:**
- Produces:
  - `enum class ResetPhase { NONE, SNAPSHOT_TAKEN, WIPED, DOWNLOADED }`
  - `class ResetPhaseStore @Inject constructor(@ApplicationContext context)`, with `var phase: ResetPhase` (backed by prefs `pre_reset`/`phase`).
  - `@Serializable data class SnapshotMeta(val createdAt: Long, val uid: String, val appVersion: String, val schemaVersion: Int, val rowCounts: Map<String, Long>)`
  - `class PreResetSnapshot @Inject constructor(@ApplicationContext context, db: ExpenseDatabase, clock: () -> Long)`, with:
    - `val dir: File` (`filesDir/pre_reset`)
    - `val dbFile: File`
    - `fun take(uid: String): Result<SnapshotMeta>` (copy, then verify; on failure deletes the partial files)
    - `fun meta(): SnapshotMeta?`
    - `fun exists(): Boolean`
    - `fun delete()`
    - `fun isExpired(now: Long): Boolean`
    - `internal fun liveCounts(): Map<String, Long>`
    - `internal fun useVacuumInto(version: String): Boolean`

- [ ] **Step 1: Write failing tests** (Robolectric, file-based Room DB built from `ExpenseDatabase` with a temp name):
  - `takeWritesCopyAndMetaWithMatchingCounts`: seed 2 ledgers, 3 entries with 2 splits, and 1 quarantine row. `take("uid-1")` succeeds; `meta()!!.rowCounts["entries"] == 3L` and `["entry_splits"] == 2L`; the copy opened read-only has the same counts.
  - `copyMatchesCountsAfterConcurrentInsert`: insert rows on another thread while `take` runs. The result is either success with counts equal to the copy, or failure with no files left.
  - `verifyFailureDeletesPartialCopy`: inject a count mismatch through a test seam. The result is failure, and `exists() == false`.
  - `useVacuumIntoByVersion`: `"3.22.0"` → false, `"3.27.0"` → true, `"3.39.2"` → true.
  - `isExpiredAfterThirtyDays`: `createdAt = 0`; `isExpired(30d - 1) == false`, `isExpired(30d + 1) == true`.
  - `ResetPhaseStoreTest.roundTripsEveryPhase`, and an unknown stored value reads as `NONE`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.reset.*"`. Expected: FAIL (classes missing).
- [ ] **Step 3: Implement.**
  - `take` checkpoints nothing itself. It picks the method with `useVacuumInto(sqlite_version())`.
  - On the fallback path it copies inside `beginTransaction()`/`endTransaction()` (no `setTransactionSuccessful`; it only holds the lock).
  - The meta is written last, so a copy without meta is treated as absent.
  - The XML rules exclude `<exclude domain="file" path="pre_reset/"/>` for `cloud-backup` and `device-transfer`, and the same path in `full-backup-content`.
- [ ] **Step 4: Run** the same tests (PASS), then `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

---

### Task 2: ResetService (start, wipe, download, undo, resume, expiry)

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/reset/ResetService.kt`
- Create: `app/src/main/java/com/app/walletiq/core/reset/AppRestarter.kt`
- Modify: `app/src/main/java/com/app/walletiq/di/DataModule.kt` (bind `AppRestarter`, plus the `clock` used by `PreResetSnapshot` if it isn't already provided)
- Modify: `app/src/main/java/com/app/walletiq/WalletIQApplication.kt` (call `resetService.expireIfOld()` in `onCreate`, off the main thread)
- Test: `app/src/test/java/com/app/walletiq/reset/ResetServiceTest.kt`

**Interfaces:**
- Consumes: Task 1 types; `LedgerStore.clearAll()`; `ActiveLedgerStore.selectLedger(id)`; the personal ledger id for the uid (the same helper `SyncController` uses); `SyncController.syncNow(): Result<Unit>`; `SyncStatus` (enabled flag); `AccountBindingStore` (bound uid).
- Produces:
  - `interface AppRestarter { fun restart() }`, implemented by `ProcessAppRestarter`, which relaunches `MainActivity` with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK` and then calls `Runtime.getRuntime().exit(0)`.
  - `sealed interface ResetBlock { Offline; SyncOff; NotBound }`
  - `class ResetService @Inject constructor(...)`, with:
    - `fun blockReason(online: Boolean): ResetBlock?`
    - `suspend fun takeSnapshot(): Result<SnapshotMeta>` (phase → `SNAPSHOT_TAKEN`)
    - `suspend fun wipe()` (requires `SNAPSHOT_TAKEN`; `clearAll`, select the personal ledger, phase → `WIPED`)
    - `suspend fun download(): Result<Unit>` (`syncNow`; on success phase → `DOWNLOADED`; on failure the phase stays `WIPED`)
    - `fun cancel()` (only from `SNAPSHOT_TAKEN`: delete the copy, phase → `NONE`)
    - `fun undo()` (from `WIPED` or `DOWNLOADED`: the file swap, then `restarter.restart()`)
    - `fun finish()` (delete the copy, phase → `NONE`; called after apply or skip)
    - `fun expireIfOld()`
    - `val phase: ResetPhase`

- [ ] **Step 1: Write failing tests** (MockK for `SyncController`, `AppRestarter`, `AccountBindingStore`; a real DB and snapshot from Task 1):
  - `blockedWhenOfflineSyncOffOrUnbound`: each condition returns its `ResetBlock`; all clear returns null.
  - `wipeRequiresSnapshot`: `wipe()` in `NONE` throws `IllegalStateException`, and no rows are deleted.
  - `wipeKeepsSnapshotAndClearsLedgerData`: after `takeSnapshot()` + `wipe()`, the live `entries` count is 0, the copy is unchanged, the phase is `WIPED`, and the active ledger is the personal id.
  - `downloadFailureStaysWiped`: `syncNow` returns failure, so the phase stays `WIPED` and the copy still exists.
  - `undoSwapsFilesAndRestarts`: after the wipe, `undo()` makes `databases/expenses.db` equal the copy's bytes, puts the old live file under `pre_reset/discarded/`, and calls `restarter.restart()` exactly once.
  - `resumeFromEachPhase`: a fresh `ResetService` over a prefs value of each phase reports that phase. `cancel()` works only in `SNAPSHOT_TAKEN`.
  - `expireIfOldDeletesAfterThirtyDays`: it deletes the copy and sets `NONE`, but only when the phase is `NONE` or `DOWNLOADED`. It never deletes in `WIPED`, because the copy is the only data.
- [ ] **Step 2: Run** `--tests "com.app.walletiq.reset.ResetServiceTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** `undo()` must call `ExpenseDatabase.close()` before touching files, and move all of `expenses.db`, `-wal` and `-shm`. It keeps `meta.json`, so the post-restart app shows no reset banner (phase `NONE`) and the user is back to their pre-reset state.
- [ ] **Step 4: Run** (PASS), then the standard check.

---

### Task 3: Reconciler and ReconcilePlan

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/reset/ReconcilePlan.kt`
- Create: `app/src/main/java/com/app/walletiq/core/reset/Reconciler.kt`
- Test: `app/src/test/java/com/app/walletiq/reset/ReconcilerTest.kt`

**Interfaces:**
- Consumes: `SyncTable` implementations in `core/sync/tables/` (`collection`, `dirty(db, ledgerId)`, `apply(db, record)`); `SyncRecord`; Room migrations from `ExpenseDatabase`; `PreResetSnapshot.dbFile`; `SnapshotMeta`.
- Produces:
  - `enum class SkipReason { REMOVED, VIEWER, NOT_TICKED }`
  - `data class LedgerPlan(val ledgerId: String, val name: String, val type: String, val missingFromCloud: Boolean, val restore: List<SyncRecord>, val cloudNewer: Int, val skip: SkipReason?)`
  - `data class ReconcilePlan(val ledgers: List<LedgerPlan>)`, with `val restoreCount: Int`, `val conflictCount: Int`, `val skipped: List<LedgerPlan>`
  - `class Reconciler @Inject constructor(...)`, with:
    - `suspend fun build(currentUid: String): ReconcilePlan` (read-only for live and copy)
    - `suspend fun apply(plan: ReconcilePlan, tickedLedgerIds: Set<String>): Result<Int>` (returns the number of rows restored)

- [ ] **Step 1: Write failing tests** (a real v13 live DB plus a real v13 copy file, both seeded through SQL on Room-created schemas):
  - `sameRowsGiveEmptyPlan`.
  - `rowOnlyInCopyIsRestoredAndDirty`: the entry is in the copy, not live. After `apply`, the live row exists with the copy's `updated_at`/`updated_by`, `dirty = 1`, and `local_rev` incremented.
  - `cloudOnlyRowIsKept`: a row only in live survives `apply`.
  - `newerCopyWinsOlderCopyCountsAsConflict`: copy `updated_at` 200 vs live 100 → restored. Copy 100 vs live 200 → not restored, `cloudNewer == 1`. On equal `updated_at`, the larger `updated_by` wins.
  - `cloudTombstoneNewerStaysDeleted`: live `deleted = 1` at 300, copy alive at 200 → not restored. Copy alive at 400 → restored.
  - `sameNameCategoryMerges`: copy custom "Gym" id `c1`, live "Gym" id `c2` → after `apply`, exactly one live non-deleted "Gym" in that parent, and entries pointing at either id still resolve to a live category.
  - `tripEntryWithSplitsAllOrNothing`: the restored entry carries its splits from the copy, and `entry_splits` for it equals the copy's rows.
  - `removedOrViewerLedgerSkipped`: a ledger not in live where the copy's member row for `currentUid` is not `owner` → `skip = REMOVED`. A live member role `viewer` → `skip = VIEWER`, and nothing is written for either.
  - `missingOwnedSharedLedgerNeedsTick`: an owned SHARED ledger missing live → `missingFromCloud = true`. Without a tick, `apply` writes nothing for it. With a tick, the ledger row, members and entries are restored and dirty.
  - `personalLedgerMissingIsRestoredWithoutTick`.
  - `oneTransactionPerLedger`: make the second ledger's apply throw (a test seam). The first ledger is fully applied, and the second is untouched.
  - `olderSchemaCopyIsMigrated`: a copy file created at `user_version` 12 (built with the v12 schema from `MigrationV12` tests) is migrated before reading, and its rows appear in the plan.
  - `buildWritesNothing`: the live and copy files are byte-identical before and after `build`.
- [ ] **Step 2: Run** `--tests "com.app.walletiq.reset.ReconcilerTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Algorithm, which the tests don't fully determine:
    1. Copy `dbFile` to `pre_reset/work.db`. Open it through a Room builder of `ExpenseDatabase` with the app's migrations, so an older copy is migrated (the snapshot itself is never modified).
    2. In `work.db`, run `UPDATE <t> SET dirty = 1` for every synced table, then read records per ledger with each table's `dirty(workDb, ledgerId)`.
    3. Look up the live row per record by primary key (`ledgers.id`; `(ledger_id, id)` for members and categories; `id` for entries, recurring and settlements; `(ledger_id, category_id)` for budgets) and pick the winner by last-writer-wins.
    4. Order the ledger first, then members, categories, budgets, recurring, entries, settlements.
    5. `apply` runs `SyncTable.apply(liveDb, record)`, then sets `dirty = 1, local_rev = local_rev + 1` on that row, inside `liveDb.beginTransaction()` per ledger.
    6. Delete `work.db` when done, in both `build` and `apply`.
  - Membership comes from live `ledger_members` where `uid = currentUid AND deleted = 0`. The type comes from the copy's `ledgers.type` (`PERSONAL` / `SHARED` / `TRIP`, the values stored today).
- [ ] **Step 4: Run** (PASS), then the standard check.

---

### Task 4: Backup and reset page, Settings row and launch recovery

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/settings/reset/ResetViewModel.kt`
- Create: `app/src/main/java/com/app/walletiq/feature/settings/reset/BackupResetScreen.kt` (steps, ERASE field, progress, preview list with checkboxes, error states, Undo)
- Modify: `app/src/main/java/com/app/walletiq/feature/settings/SettingsScreen.kt` (`PAGE_BACKUP_RESET = 9`, title, route)
- Modify: `app/src/main/java/com/app/walletiq/feature/settings/sections/DataManagementSection.kt` (a "Backup and reset" row, `onBackupReset`)
- Modify: `app/src/main/java/com/app/walletiq/feature/main/MainRoute.kt` (create the ViewModel; use the existing rescue-backup launcher for the required export; when the phase ≠ `NONE` at launch, open page 9 once)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/app/walletiq/reset/ResetViewModelTest.kt`

**Interfaces:**
- Consumes: Task 2 `ResetService`, Task 3 `Reconciler`/`ReconcilePlan`, `BackupService.saveVerified(uri, kind): RescueOutcome`.
- Produces:
  - `sealed interface ResetUiState`, with: `Idle(block: ResetBlock?, exportVerified: Boolean)`, `Working(step: UiText)`, `Interrupted(phase: ResetPhase)`, `DownloadFailed(message: UiText)`, `Preview(plan: ReconcilePlan, ticked: Set<String>)`, `Done(restored: Int)`, `Error(message: UiText)`.
  - The ViewModel offers: `onExportResult(outcome)`, `start(confirmText: String)`, `continueReset()`, `cancel()`, `retryDownload()`, `undo()`, `toggle(ledgerId)`, `apply()`, `skip()`.

- [ ] **Step 1: Write failing tests:**
  - `startDisabledUntilExportVerified`: `start("ERASE")` before a verified export does nothing.
  - `startNeedsExactErase`: `"erase"` and `"ERASE "` are rejected; `"ERASE"` runs snapshot, wipe and download, then shows `Preview`.
  - `snapshotFailureShowsErrorAndNoWipe`: shows `Error(UiText.Res(R.string.reset_error_copy))`, and `wipe` is never called.
  - `downloadFailureOffersRetryAndUndo`: shows `DownloadFailed`; `retryDownload()` calls `download` again.
  - `interruptedPhasesRestore`: `SNAPSHOT_TAKEN` → `Interrupted(SNAPSHOT_TAKEN)`, and `WIPED` → `Interrupted(WIPED)`. `DOWNLOADED` → `build` is called, then `Preview`.
  - `applyPassesTickedAndFinishes`: `apply()` calls `reconciler.apply(plan, ticked)`, then `finish()`, then `Done(n)`.
  - `skipFinishesWithoutApply`.
- [ ] **Step 2: Run** `--tests "com.app.walletiq.reset.ResetViewModelTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Copy (strings, with the `reset_` prefix):
    - "Backup and reset"
    - "Couldn't make a safe copy"
    - "Reset wasn't finished"
    - "Reset in progress"
    - "Download didn't finish"
    - "Changes only on this device will be lost"
    - The preview line uses plurals: "%1$d changes only on this device will be restored", "%1$d edits: cloud version is newer, kept", "%1$d skipped".
  - Layout:
    - The page uses `ScreenContent` once and the shared `TopBarTitle`.
    - Skip and Undo show a confirm dialog.
    - Undo is visible in `Interrupted(WIPED)`, `DownloadFailed` and `Preview`.
- [ ] **Step 4: Run** (PASS), then the standard check plus `./gradlew :app:compileDebugAndroidTestKotlin`.
- [ ] **Step 5: Device check on `emulator-5554`:**
  1. Add entries offline.
  2. Run reset.
  3. Confirm the preview shows them.
  4. Apply.
  5. Confirm they upload.
  6. Run again, kill the app after the wipe (`adb shell am force-stop`), and confirm the relaunch shows "Reset in progress".
  7. Undo, and confirm the data is back.
  8. Take screenshots of each state.

---

### Task 5: Docs

**Files:**
- Modify:
  - `.claude/plan/plan_backup_reset_reconcile_design_20261227_2330.md` (Status: implemented, and note any rulings made during the build)
  - `docs/design/backup_restore.md` (a "Backup and reset" section linking the design)
  - `docs/design/sync.md` (switch the "Backup, reset and reconcile (planned)" section to implemented and link `core/reset/`)
  - `docs/design/database.md` (`pre_reset/` files and prefs)
  - `docs/design/README.md` (package map: `core/reset/`, `feature/settings/reset/`; describe the feature in the project design docs themselves, no link to plan files)
  - `CLAUDE.md` (Settings `page` list: add 8 couldn't sync, 9 backup and reset)

- Modify: `docs/design/sync_failures_recovery.md` (created by the sync plan's Task 10): replace the "planned" last-resort section with the real one.

- [ ] **Step 0: The last-resort and reconcile sections must answer these questions plainly:**
  1. **What is the last resort, and when should the user use it?** For example, rows stuck in Couldn't sync that Retry can't fix, a ledger deleted in the console, or a broken local state.
  2. **What should the user do, step by step?** Export the backup, open Backup and reset, type ERASE, wait for the download, review the preview, then Reconcile or Skip.
  3. **How does reconciliation work?** The case table (only on device, only in cloud, both but different, deleted in cloud, same-name category, removed/viewer ledger, missing owned shared ledger), with an example preview.
  4. **What happens if it goes wrong?** The errors table: app killed at each phase, download failed, Undo reset, and the copy expiring after 30 days.
  5. **What is kept, and what is wiped?** Account, PIN, settings and places are kept; ledger data is wiped and re-downloaded.
  Add one Mermaid flowchart of the reset flow, following the same Mermaid rules and render check as the sync plan's Task 10.
- [ ] **Step 1:** Update each file. The docs must match the code: page numbers, prefs keys and file paths.
- [ ] **Step 2:** Parse any changed Mermaid block (render with mermaid-cli, and check for no `<br` and no `foreignObject`).
