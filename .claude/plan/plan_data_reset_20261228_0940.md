# Soft and Hard Reset: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development.
> **User's cadence:** build the UI (Task 1), then **stop for the user's UI review**
> (screenshots), then the non-UI tasks (2–4). Tests, the whole-change review and the docs come
> last (Task 5). There are no per-task tests or reviews. Steps use `- [ ]`.

**Goal:** Settings → Data management → **Reset data** gives two guarded actions:
- **Soft reset:** remove transactions and settle-ups in the ledgers you own. For owned trips
  and shared ledgers you can choose Everyone, Only me or Selected people.
- **Hard reset:** pick ledgers to Empty (Personal), Delete everywhere (owned) or Leave (joined).

**Architecture:**
- A pure `ResetPlanner` maps ledgers to actions.
- `DataResetService` runs the plan through new ledger-scoped SQL in `LedgerStore` and the
  existing `CollaborationService.deleteLedger` / `leave`.
- `DataResetViewModel` drives a full-screen Settings page (page 10) plus warning, progress and
  result dialogs.

**Tech stack:** Kotlin, Compose M3, Hilt, Room raw SQL (`LedgerStore`), Firestore (existing
service), JUnit, Compose UI tests.

**Spec:** `.claude/plan/plan_data_reset_design_20261227_2320.md` (read it whole; it is binding)

## Global constraints
- App-level state is never touched:
  - appearance, finance preferences
  - PIN, biometrics, binding, sign-in
  - places, chart preferences, sync on/off
- No Room schema change, no sync-engine change, no Firestore rules change.
- Tombstone pattern: `deleted=1, dirty=1, updated_at=now, local_rev=local_rev+1`, the same as
  `LedgerStore.restore()` (around `LedgerStore.kt:1152`). Only rows with `deleted=0`.
- Every destructive action needs:
  - a warning with exact per-ledger, per-person counts
  - typing `RESET`
  - nothing runs before confirmation; Cancel changes nothing
- Viewer ledgers are skipped, never written.
- Network-bound steps (Delete, Leave):
  - connectivity pre-check, 20 s timeout each, `Failed(offline)` without hanging
  - Leave on NOT_FOUND / PERMISSION_DENIED removes the local copy
- Strings: `reset_*` in `strings.xml`, Title Case titles added to `TitleCaseStringsTest`. UTF-8
  BOM + CRLF in `.kt` files. Previews at the bottom.
- No commits or pushes without separate explicit permission.

## Review focus
1. **Signed out:** soft reset covers Personal only, and there's no crash on a missing uid.
2. **Offline during Hard reset:** owned and joined ledgers report `Failed(offline)` within 20 s,
   and Personal still empties.
3. **Active ledger deleted or left:** the app selects Personal, and no screen shows a ghost
   ledger.
4. **Running a reset twice in a row:** the second run is a no-op with zero counts, and nothing
   crashes.
5. **A trip "Selected people" where a person has 0 expenses but some settle-ups:** the
   settle-ups are still removed and the counts show them.

---

### Task 1: Reset data page and dialogs (UI only)

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/settings/reset/ResetDataScreen.kt`
- Create: `app/src/main/java/com/app/walletiq/feature/settings/reset/ResetDialogs.kt`
  (warning, progress, result)
- Create: `app/src/main/java/com/app/walletiq/core/datareset/ResetModels.kt` (UI-facing models
  only)
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/androidTest/java/com/app/walletiq/ResetDataScreenshotTest.kt`

**Interfaces (produced):**
```kotlin
enum class PersonScope { EVERYONE, ONLY_ME, SELECTED }
enum class HardAction { EMPTY, DELETE, LEAVE, SKIP_VIEWER }
data class ResetPerson(val memberId: String, val uid: String, val name: String, val isMe: Boolean)
data class SoftTarget(val ledger: LedgerInfo, val people: List<ResetPerson>,   // empty for Personal
                      val scope: PersonScope, val selected: Set<String>, val matchByLastEditor: Boolean)
data class HardTarget(val ledger: LedgerInfo, val action: HardAction, val selected: Boolean,
                      val membersAffected: Int, val hasUnsyncedChanges: Boolean)
data class ResetCount(val ledgerName: String, val people: List<String>, val entries: Int, val settlements: Int,
                      val action: HardAction? = null, val othersAffected: Int = 0, val unsynced: Boolean = false)
sealed interface LedgerResetOutcome { val ledgerName: String
  data class Done(override val ledgerName: String, val entries: Int, val settlements: Int, val action: HardAction?) : LedgerResetOutcome
  data class Failed(override val ledgerName: String, val reason: FailReason) : LedgerResetOutcome }
enum class FailReason { OFFLINE, PERMISSION, UNKNOWN }
data class ResetUiState(val soft: List<SoftTarget>, val hard: List<HardTarget>, val syncEnabled: Boolean,
                        val busy: ResetProgress? = null, val warning: List<ResetCount>? = null,
                        val results: List<LedgerResetOutcome>? = null)
data class ResetProgress(val done: Int, val total: Int)

@Composable internal fun ResetDataScreen(state: ResetUiState,
    onSoftScope: (ledgerId: String, PersonScope) -> Unit, onTogglePerson: (ledgerId: String, memberId: String) -> Unit,
    onSoftReset: () -> Unit, onToggleHard: (ledgerId: String) -> Unit, onSelectAllHard: () -> Unit,
    onHardReset: () -> Unit, modifier: Modifier = Modifier)
@Composable internal fun ResetWarningDialog(counts: List<ResetCount>, hard: Boolean,
    onBackupFirst: () -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit)   // RESET typed gate inside
@Composable internal fun ResetProgressDialog(progress: ResetProgress)        // non-dismissable, back blocked
@Composable internal fun ResetResultDialog(results: List<LedgerResetOutcome>, onDismiss: () -> Unit)
```

**Layout (from the spec):**
- **Two cards:**
  - **Soft reset:** "Removes transactions and settle-ups. Keeps categories, budgets, recurring
    rules, members and settings."
  - **Hard reset:** "Deletes the ledgers you pick, everywhere."
  - Each card has a "What's removed" / "What stays" list and a primary destructive button.
- **Soft card:** one row per owned ledger. Personal is fixed to "All transactions".
  - Shared and trip rows have a segmented chooser: Everyone · Only me · Selected people.
  - Selected people shows member checkboxes.
  - Shared rows show the caption "Matched by who last edited each entry".
- **Hard card:** a checklist of ledgers. Each row has the emoji, the name, the type and an
  action chip: Empty, Delete (red) or Leave. Viewer rows are disabled with "View only".
  - "Select all" sits above the list.
  - The button is disabled until a row is selected.
- **Warning dialog:**
  - a per-ledger list with exact counts and an "others affected" note
  - an unsynced-changes note
  - "Save a backup first" (the dialog says it covers the active ledger only)
  - a `RESET` text field; Confirm stays disabled until it matches exactly
- **Progress dialog:** "Resetting… (2 of 4)".
- **Result dialog:** a list with ✓ / ✕ and the reason ("Try again when online").

**Steps:**
- [ ] Implement the models, screens, dialogs, strings and previews (light, dark, sync off, a
  viewer row, the warning with counts, the result with a failure).
- [ ] Build: `./gradlew :app:assembleDebug :app:compileDebugAndroidTestKotlin`. Expected: BUILD
  SUCCESSFUL.
- [ ] Capture, from a copy outside OneDrive (OneDrive blocks the androidTest asset merge
  inside the repo):
  - Run `rsync -a --exclude build --exclude .gradle --exclude temp --exclude .superpowers <repo>/ /tmp/wiq_shots/WalletIQ/`.
  - Then run `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.ResetDataScreenshotTest`.
  - Save to `/sdcard/Download/` (delete the old files first) and pull into
    `temp/ui_review/reset/`.
  - PNGs: `reset_page_light`, `reset_page_dark`, `reset_soft_selected_people`,
    `reset_hard_selected`, `reset_warning`, `reset_progress`, `reset_result`.
- [ ] Read each PNG yourself and fix any visual problems.

### ⏸ Checkpoint: user UI review. Get explicit approval before Task 2.

### Task 2: Planner and ledger-scoped SQL (non-UI)

**Files:**
- Create: `core/datareset/ResetPlanner.kt` (pure)
- Modify: `core/data/database/LedgerStore.kt`, `core/domain/repository/LedgerRepository.kt`,
  `core/data/repository/RoomLedgerRepository.kt`

**Interfaces:**
```kotlin
object ResetPlanner {
  fun softTargets(ledgers: List<LedgerInfo>, currentUid: String?): List<SoftTarget>  // owned + not viewer; signed out → Personal only
  fun hardTargets(ledgers: List<LedgerInfo>, currentUid: String?, unsynced: Set<String>): List<HardTarget>
}
// LedgerRepository (atomic, NOT active-ledger scoped):
suspend fun countSoftReset(ledgerId: String, scope: PersonScope, memberIds: Set<String>, uids: Set<String>): ResetCount
suspend fun tombstoneTransactions(ledgerId: String, scope: PersonScope, memberIds: Set<String>, uids: Set<String>): ResetCount
suspend fun emptyLedger(ledgerId: String): ResetCount   // Personal: entries, settlements, budgets, recurring, custom categories → tombstone; built-ins restored to catalog (un-delete, un-hide, name/parent/icon/order) dirty=1
suspend fun hasUnsyncedChanges(ledgerId: String): Boolean
```
- **Rules by ledger type:**
  - **Trip:** match entries on `paid_by_member_id IN memberIds`, and settlements on
    `from_member_id IN memberIds OR to_member_id IN memberIds`.
  - **Shared:** match entries on `updated_by IN uids`, and settlements the same way as trips.
  - **EVERYONE:** match every live row.
- **Built-in restore:** add a new UPDATE helper over the catalog ids from
  `CategoryCatalogSource`. `ensureLedgerSeeded` is insert-only, so it can't do this.

### Task 3: DataResetService and ViewModel (non-UI)

**Files:**
- Create: `core/datareset/DataResetService.kt` (interface) and `LocalDataResetService.kt`
- Create: `feature/settings/reset/DataResetViewModel.kt`
- Modify: `di/DataModule.kt`

**Interfaces:**
```kotlin
interface DataResetService {
  suspend fun preview(soft: List<SoftTarget>): List<ResetCount>
  suspend fun previewHard(hard: List<HardTarget>): List<ResetCount>
  suspend fun softReset(soft: List<SoftTarget>, onProgress: (ResetProgress) -> Unit): List<LedgerResetOutcome>
  suspend fun hardReset(hard: List<HardTarget>, onProgress: (ResetProgress) -> Unit): List<LedgerResetOutcome>
}
```
- **Order:** ledgers one at a time. A failure doesn't stop the rest.
- **Network-bound steps:** connectivity pre-check (`ConnectivityManager`, injected behind a
  small `NetworkStatus` interface so it can be tested), plus `withTimeout(20_000)` around
  `deleteLedger` and `leave`.
- **Leave fallback:** a Firestore NOT_FOUND or PERMISSION_DENIED removes the local ledger
  through the same path SyncEngine uses on confirmed removal.
- **Afterwards:**
  - If the active ledger is gone, select Personal.
  - With sync on, call `syncController.scheduleExpeditedSync()`.
- **ViewModel:**
  - builds the state from `LedgerRepository.ledgers` and the uid
  - holds the scope and selection state and the `RESET` gate
  - runs one job at a time, guarded the same way as `DemoDataViewModel`
  - uses `UiText` for messages

### Task 4: Wiring (non-UI)
- `DataManagementSection`: a destructive "Reset data" row that calls `onReset`.
- `SettingsScreen`: `PAGE_RESET = 10`, a title mapping, and a `when` branch with
  `hiltViewModel<DataResetViewModel>()`.
- The backup-first action reuses the existing rescue-backup `CreateDocument` flow. Find how
  `MainRoute` and `SettingsScreen` launch backups today and pass a callback.
- After a reset, refresh the ledger tabs the same way Ledger Details does (`vm.retry()`).

### Task 5: Tests, docs, review (the "one shot at the end")
- **Unit tests:** the Review focus items, plus:
  - planner mapping: owner, member, viewer, personal, signed out
  - the SQL for each scope: trip paid-by, shared last editor, settlements both sides, an
    idempotent second run
  - `emptyLedger` restores built-ins and keeps the ledger row
  - a recurring rule doesn't re-post after soft reset
  - a failure in the middle doesn't stop the run; offline → `Failed(OFFLINE)`; the timeout
    fires
  - ViewModel: the `RESET` gate and the progress and result states
- **Compose instrumented tests:** the page, scope choosers, the checklist, confirm gating and
  the result dialog.
- **Docs:**
  - new `docs/design/data_reset.md` (Mermaid per the user's rules, validated)
  - README links and Settings page 10
  - the CLAUDE.md page list
  - a `sync.md` note
  - the backlog item "record entry creator"
- **Verification:** run the full unit suite and the instrumented suites for the new screens, and
  read the XML results. Then one whole-change review, then fixes, then ask the user separately
  for commit and push permission.
