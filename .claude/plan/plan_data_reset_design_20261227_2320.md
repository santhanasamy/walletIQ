# Soft and Hard Reset: design

Date: 2026-12-27. Status: approved by the user; builder check done; all questions answered.

## Intent
Users (and the developer while testing) need a clean way to start over without reinstalling
or switching accounts:

- **Soft reset** clears transactions and settle-ups in the ledgers the user owns, on the phone
  and in the cloud. Everything else stays.
- **Hard reset** lets the user pick ledgers. Each picked ledger is removed everywhere: emptied
  (Personal), deleted (owned shared or trip) or left (joined shared or trip).

Neither reset touches app-level state:
- appearance, currency, finance preferences
- PIN, biometrics, account binding, sign-in
- place reminders, chart preferences, sync on or off

## Goals
- Two clear, guarded actions in Settings → Data management → **Reset data**.
- The result sticks:
  - Recurring rules must not re-post the deleted history.
  - Sync must not bring the deleted rows back.
- Each ledger reports its own outcome. A failure in one ledger doesn't stop the rest.

## Non-goals
- No full-device erase. Switch account already does that.
- No server-side purge (Cloud Function). Deleted ledgers' sub-collection docs stay in Firestore
  but can no longer be read, because the rules gate them on the ledger document. This is
  documented as a known limit.
- No change to the sync engine, the Firestore rules or the Room schema.
- Not part of the planned "Backup and reset" (rebuild from cloud), which is a separate feature.

## Anti-goals (failure even if it "works")
- Soft reset deletes entries in a ledger the user doesn't own.
- A view-only ledger produces "Couldn't sync" rows.
- Deleted history reappears after the next app open or sync.
- App settings, the PIN or the sign-in state change.

## Approaches
1. **A dedicated reset service and page (picked).** A new `core/datareset/` service holds both
   operations. It reuses the existing tombstone pattern (`deleted=1, dirty=1, updated_at=now,
   local_rev+1`, as in `LedgerStore.restore()` at `LedgerStore.kt:1152`) and the existing
   `CollaborationService.deleteLedger` / `leaveLedger`. A new full-screen Settings page drives it.
   It doesn't change how sync works.
2. **Fold into the planned Backup and reset.** Rejected: that feature means "wipe local and
   re-download". The two meanings would blur, and that feature isn't built yet.
3. **Soft reset as sync-only tombstoning with no service.** Rejected: Hard reset needs
   per-ledger orchestration anyway.

## Decided behaviour

### Soft reset
- **Scope:** every ledger where `ownerUid == currentUid`. That is Personal plus owned shared
  and trip ledgers, skipping any where the user is a VIEWER (defensive).
- **Not signed in:** only Personal, the local id or the uid.
- **What it does:** for each ledger in scope, tombstone all live `entries` and `settlements` rows.
  - `entry_splits` travel inside the entry payload and need no separate step.
  - Tombstones keep `generateDue` from re-posting past recurring occurrences, because it skips
    existing ids including tombstones.
  - Future occurrences post normally.
- **Stays:** categories, budgets, recurring rules, members, ledgers.
- **Sync on:** schedule an expedited sync afterwards. Other members' copies of the user's owned
  shared or trip ledgers lose those transactions too, and the warning says so.
- **Sync off:** the tombstones stay dirty locally and push when sync is turned on.
- **Works offline.**

### Soft reset: who to remove (user decision 2026-12-27)
- **Trips the user owns:** a per-trip choice: **Everyone**, **Only me** or **Selected people**.
  - People are matched on `entries.paid_by_member_id`.
  - With Only me or Selected people, every settlement whose `from_member_id` or
    `to_member_id` is one of the selected people is also tombstoned, so balances stay
    consistent.
- **Shared ledgers the user owns (user decision: recommendation accepted):** the same three choices.
  People are matched on the last editor (`entries.updated_by` = the member's uid). This is an
  approximation, because the app doesn't record who created an entry. The warning shows exact
  counts per person, so the user can check them before confirming. The page labels it "by last
  editor". Recording the creator is a backlog item (`docs/backlogs.md`).
- **Every destructive step shows a warning and needs explicit confirmation (user requirement):**
  - The warning lists each ledger, the chosen scope and the exact counts: "Orlando: 12 expenses
    and 2 settle-ups from Jane and Tom will be deleted for all 3 members".
  - The user types `RESET` to enable the confirm button.
  - The same applies to Hard reset (Empty, Delete, Leave).
  - Nothing runs before confirmation, and cancelling changes nothing.

### Hard reset
The picker lists every ledger on the device, with one action per row:

| Ledger | Action | How |
|---|---|---|
| Personal | **Empty** | Tombstone every live row in `entries`, `settlements`, `budgets` and `recurring`, and every custom (non built-in) `categories` row. Then restore built-ins with a **new UPDATE helper** (`ensureLedgerSeeded` is insert-only and won't undelete): un-delete, un-hide, and reset name, parent, icon and order to the catalog values for every built-in id, marking them dirty so the change syncs. The ledger row, id, name, emoji and currency stay (builder-check call). |
| Shared / Trip, owner | **Delete everywhere** | `CollaborationService.deleteLedger(id)`. Needs network when the ledger exists remotely. Other members lose it, and the warning says so. |
| Shared / Trip, member | **Leave** | `CollaborationService.leave(id)`; if the remote ledger is gone or unreadable (NOT_FOUND / PERMISSION_DENIED), remove the local copy instead, as SyncEngine does on confirmed removal. Removes it from this device and takes the user off the members. The data stays for the others. |

- **Defaults:** nothing is pre-selected. A "Select all" is offered.
- **Network:** before any Delete or Leave, check connectivity; offline, those ledgers are reported `Failed(offline)` without calling Firestore. Each Delete or Leave call is also wrapped in a 20 s timeout, because Firestore writes' `await()` waits for the server. (Builder-check call.)
- **Unsynced changes:** Delete and Leave drop that ledger's unsynced local edits (`deleteLocalLedger`). The warning says so when the ledger has dirty rows. (Builder-check call.)
- **Order:** ledgers are processed one at a time. Each result is `Done`, or `Failed(reason)`
  where the reason is offline, permission or unknown.
- **Active ledger:** if it was deleted or left, the app selects Personal afterwards.
- **Afterwards:** trigger a refresh (`vm.retry()`, as Ledger Details does) and an expedited sync
  when sync is on.

### Safety and UX flow
Settings → Data management gets a new row, **Reset data**, styled as destructive. It opens
full-screen Settings sub-page **10 (`PAGE_RESET`)**. Page 9 is reserved for App Toggles.

1. **The page** has two cards: Soft reset and Hard reset. Each has a title, a one-line summary,
   a "What's removed / what stays" list and a primary button.
2. **Hard reset ledger checklist:** each row has the emoji, the name, the type and an action
   chip (Empty, Delete, Leave). The action chip is red for Delete. The button is disabled until
   at least one ledger is selected.
3. **Warning dialog:**
   - It names exactly what will happen, e.g. "Household will be deleted for all 3 members".
   - It offers **Save a backup first**, through the existing rescue-backup flow
     (`saveRescueBackup` and the `CreateDocument` launcher). The backup covers only the active
     ledger, and the dialog says so.
   - The user types `RESET` to enable confirming.
4. **While running:** a progress dialog that can't be dismissed (back is blocked), showing
   "Resetting… (2 of 4)".
5. **Result:** a dialog lists each ledger's outcome. A failed shared or trip delete or leave
   (usually offline) says "Try again when online". The rest of the run still happens.

### Architecture
- `core/datareset/DataResetService` (interface) is implemented by `LocalDataResetService`.
  - `suspend fun softReset(): SoftResetResult`, which returns the ledgers touched and the rows
    tombstoned.
  - `suspend fun hardReset(targets: List<String>, onProgress): List<LedgerResetOutcome>`.
  - `fun plan(ledgers, currentUid): List<ResetTarget>`. This is a pure function: it maps each
    ledger to Empty, Delete, Leave or Skip(viewer) and decides the soft scope. It is
    unit-tested.
- New ledger-scoped SQL in `LedgerStore`, explicitly not active-ledger scoped:
  - `tombstoneTransactions(ledgerId)`
  - `emptyLedger(ledgerId)`
  - both inside `atomic {}`, through `LedgerRepository`.
- `DataResetViewModel`: page state, selection, `RESET` confirmation text, progress and results.
  It uses `UiText` for messages.
- Hilt binding in `di/DataModule.kt`.
- Strings use `reset_*` names, and titles are added to `TitleCaseStringsTest`.

### Docs
- New `docs/design/data_reset.md`.
- Links from `docs/design/README.md`.
- The Settings page list (page 10) in the README and in CLAUDE.md's navigation note.
- `sync.md` gets a note on reset tombstones.

### Tests (run at the end, per the user)
- **Unit:**
  - the `plan()` mapping (owner, member, viewer, personal, signed out)
  - soft-reset SQL: only `entries` and `settlements`, only owned ledgers, and an idempotent
    second run
  - `emptyLedger`: categories back to defaults, the ledger row kept
  - a recurring rule doesn't re-post after a soft reset
  - hard-reset orchestration: one failure doesn't stop the others; the active ledger falls back
    to Personal
  - ViewModel: the `RESET` gate and the progress and result states
- **Compose instrumented:** the page, the checklist selection, the confirm gating and the
  result dialog.

## Left to the builder
- Exact visual styling, which must match Settings sub-pages.
- Icon choice from the existing `AppGlyph`s.
- String wording.
- The exact helper that reuses the category seeding for "restore defaults".

## Builder-check notes
- Known hole, accepted: if a reset tombstone is quarantined and the user picks Discard on the Couldn't sync page, that row is hard-deleted and `generateDue` can re-post that one recurring occurrence.
