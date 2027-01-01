# Backup, restore and export

Part of the [Wallet@Ease design](README.md). Related: [auth.md](auth.md) (rescue backup in Switch account), [database.md](database.md). The skill `.claude/skills/walletiq-backup-restore/SKILL.md` holds the hard rules checklist and points here.

## HLD

### Purpose

Let the user keep a verified copy of the active ledger, restore it, export transactions as CSV, and save a rescue backup before an account wipe. Backups are JSON files the user saves through the system file picker; Wallet@Ease never uploads them.

| Output | Kind | Started from | Scope |
|---|---|---|---|
| Manual backup | JSON, `meta.kind = "backup"` | Settings, Data management | active ledger, plus preferences and places |
| Rescue backup | JSON, `meta.kind = "rescue"` | Switch account; **Use cloud data** in the first-sync merge | same as a backup |
| Full CSV export | CSV, kind `transactions` | Settings, Data management | all entries of the active ledger, file-name scope `all` |
| Range CSV export | CSV, kind `transactions` | Transactions tab, **Export**, after the confirm dialog | exactly the visible rows (range filter plus search), file-name scope `<from>-<to>` |

### Flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph B["BUILD"]
        direction TB
        B1["`**LedgerStore.backup**
        format 11, active ledger`"]
        B2["`**BackupService.build**
        adds preferences, places, meta`"]
        B1 --> B2
    end
    subgraph W["WRITE"]
        direction TB
        W1["`**File name**
        kind, account tag, scope, time, f11`"]
        W2["`**LedgerDocuments.write**
        system file picker URI`"]
        W1 --> W2
    end
    subgraph V["VERIFY"]
        direction TB
        V1["`**Read back**
        same URI, 20 MB cap`"]
        V2["`**BackupVerifier**
        parse and compare counts`"]
        V1 --> V2
    end
    subgraph R["RESTORE"]
        direction TB
        R1["`**Validate all**
        size, format, references`"]
        R2["`**Tombstone ledger rows**
        deletions will sync`"]
        R3["`**Insert or revive**
        then post due recurring`"]
        R4["`**Preferences and places**
        format 10 and later only`"]
        R1 --> R2
        R2 --> R3
        R3 --> R4
    end
    B --> W
    W --> V
    V --> R
    classDef build fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef io fill:#f5f5f5,stroke:#616161,color:#212121
    classDef check fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef rest fill:#fff3e0,stroke:#e65100,color:#bf360c
    class B1,B2 build
    class W1,W2 io
    class V1,V2 check
    class R1,R2,R3,R4 rest
    style B stroke:#1565c0
    style W stroke:#616161
    style V stroke:#2e7d32
    style R stroke:#e65100
```

**Every JSON backup is verified.** Both the manual backup (`LedgerViewModel.export(csv = false)`) and the rescue backup go through `BackupService.saveVerified(uri, kind)`: build, write, read back, compare counts. Only a verified rescue backup enables ERASE in Switch account.

### Screens

- **Settings, Data management:** Backup, Restore (with the foreign-owner warning), Export CSV.
- **Transactions tab:** range chips (This Month, Previous Month, All Time, Custom Range), **Export** (disabled when nothing matches), export confirm dialog.

<img src="../images/transactions.png" alt="Transactions" width="30%">

*Transactions tab with range filter chips*

<img src="../images/export_confirm.png" alt="Export confirm" width="30%">

*CSV export confirmation dialog showing the range and totals*

<img src="../images/backup.png" alt="Backup" width="30%">

*Backup and restore section in Settings*

## LLD

### Classes and files

| Class | File | Role |
|---|---|---|
| `BackupFormat` (`CURRENT = 11`, `SUPPORTED = 1..CURRENT`), `BackupKind` | `core/domain/backup/BackupModels.kt` | format numbers, kinds |
| `LedgerStore.backup()`, `restore(raw)`, `restoreLegacy`, `counts()` | `core/data/database/LedgerStore.kt` | Room side |
| `BackupService` (`build`, `saveVerified`, `restore`, `foreignOwner`, `fileName(kind, scope)`) | `core/data/backup/BackupService.kt` | adds `preferences`, `places`, `meta`; orchestrates |
| `BackupVerifier` (`verify`, `countsOf`) | `core/data/backup/BackupVerifier.kt` | verify by re-read |
| `BackupFileName` (`build`, `accountTag`, `uidHash6`), `ExportScope` (`All`, `Range`) | `core/data/backup/BackupFileName.kt` | the single file-name schema |
| `LedgerDocuments` (`write`, `read`) | `core/data/LedgerDocuments.kt` | file I/O and CSV |
| `categoryRenamePairs`, `migratedCategoryName` | `core/model/CategoryRenames.kt` | legacy name mapping |
| `TxRange`, `TxFilter`, `bounds`, `exportScope`, `filterTransactions`, `exportSummary`, `rangeLabel` | `feature/transactions/TransactionFilter.kt` | range filter and export scope |
| `TransactionFilterChips` | `feature/transactions/components/TransactionFilterChips.kt` | chips and the custom `DateRangePicker` |
| `ExportConfirmDialog` | `feature/transactions/components/ExportConfirmDialog.kt` | range, count, totals, search |
| `LedgerViewModel.export`, `exportFiltered`, `saveRescueBackup`, `read`, `confirmRestore`, `fileName`, `exportFileName` | `feature/main/LedgerViewModel.kt` | entry points |

### Backup format history

The `format` field (an integer) identifies the schema version. Restore supports formats 1 through 11.

| Format | Reader guard | Added fields / behavior | Notes |
|---|---|---|---|
| 1 | (baseline) | `entries`, `budgets`, `rules`, `occurrences` | The initial format. |
| 2 | (no guard) | (no reader-visible change) | — |
| 3 | `format >= 3` | `customCategories` (array of strings) | Custom category names. |
| 4 | `format >= 4` | `income` field on recurring rules | Recurring income rules. |
| 5 | `format >= 5` | `customCategories` changed to array of `{name, icon}` objects | Custom category icons. Format 3–4 backups use the default icon 🏷️. |
| 6 | `format >= 6` | `hiddenCategories` (array of strings) | Hidden built-in categories. |
| 7 | `format >= 7` | `deletedCategories` (array of category keys) | Deleted categories. |
| 8 | (no guard) | (no reader-visible change) | Likely a writer-only change. |
| 9 | `format >= 9` | `categoryIcons` (array of `{name, icon}` objects) | User-chosen icons for built-in and custom categories. |
| 10 | `format >= 10` | `preferences`, `places`, `meta` | Adds everything the account-switch wipe clears: finance preferences (currency, greeting name, default category, budget threshold, category colors and order), place reminders (name, category, lat/lon, home flag), and a top-level `meta` object. |
| 11 | `format >= 11` (else `restoreLegacy`) | `ledger` {`id`, `type`, `name`, `emoji`, `currency`}; id-based `categories` {`id`, `name`, `icon`, `parentId`, `hidden`, `deleted`, `builtinKey`}; id-based `entries` {`id`, `cents`, `categoryId`, `note`, `description`, `date`, `income`, `recurringId`, `occurrenceDate`}, `rules` {`id`, `cents`, `categoryId`, `note`, `start`, `frequency`, `active`, `endDate`, `income`, `effectiveOn`} and `budgets` [{`categoryId`, `cents`}]; plus `preferences`, `places`, `meta` | **Current format** (Room v12). |

**What format 11 covers**

| Data | Included? |
|---|---|
| Scope | **Only the active ledger** |
| Members, settlements, splits, payer, split mode | **No.** Restored entries get `split_mode = NONE` and no payer. |
| Trip budget (`trip:total`) | **No** (filtered out on backup) |
| Category colour and order | In `preferences`, not in `categories` |
| Other ledgers | No |

- `LedgerStore.backup()` writes format 11 for the active ledger. `restore(raw)` reads format 11 directly; formats 1–10 go through `restoreLegacy`, which maps old names and Long ids to v12 ids (through `migratedCategoryName`) like the v12 migration.

### The `meta` block (format 10 and later)

```json
"meta": {
  "app": "Wallet@Ease",
  "appVersion": "1.4.0",
  "kind": "rescue",
  "exportedAt": "2026-12-25T21:24:05-05:00",
  "account": {
    "emailHint": "sa•••@gmail.com",
    "uidHash6": "3f9a1c",
    "provider": "google"
  },
  "scope": "all",
  "counts": {
    "entries": 412,
    "rules": 6,
    "budgets": 14,
    "categories": 38
  }
}
```

| Field | Type | Description |
|---|---|---|
| `app` | string | `"Wallet@Ease"` (`BackupBrand.APP_NAME`). Backups made before the rename say `"WalletIQ"`; restore and verify never read this field, so both (and a missing value) are accepted. |
| `appVersion` | string | `BuildConfig.VERSION_NAME` at export time. |
| `kind` | string | `"backup"` (manual), `"rescue"` (account switch), or `"transactions"` (CSV, but CSV files have no `meta`). |
| `exportedAt` | string | ISO 8601 offset date-time, truncated to seconds. |
| `account.emailHint` | string? | Masked email (e.g. `sa•••@gmail.com`), or null if no email. |
| `account.uidHash6` | string? | First 6 hex chars of SHA-256(uid), or null if no binding. |
| `account.provider` | string? | `"google"` or `"password"`, or null if no binding. |
| `scope` | string | Always `"all"` in JSON backups. |
| `counts.entries` | int | Number of expense/income entries. |
| `counts.rules` | int | Number of recurring rules. |
| `counts.budgets` | int | Number of budget rows. |
| `counts.categories` | int | Number of custom categories (format 11: `categories` without a `builtinKey`; formats 1–10: `customCategories`). |

**Counts definition:** `BackupVerifier.countsOf(root)` computes counts from the JSON:

- `entries`: length of `entries` array.
- `rules`: length of `rules` array.
- `budgets`: length of the `budgets` array (format 11) or number of keys in the `budgets` object (formats 1–10).
- `categories`: format 11 counts `categories` entries without a `builtinKey`; formats 1–10 count the `customCategories` array. Built-in icon overrides, hidden and deleted built-ins are **not** counted (the Room side, `LedgerStore.counts()`, counts live custom categories, `builtin_key IS NULL`, of the active ledger to match).

**Foreign owner warning:** when restoring, if `meta.account.uidHash6` exists and differs from the signed-in account's hash, `BackupService.foreignOwner(raw)` returns the `emailHint` or `uidHash6`, and the restore dialog warns "This backup belongs to sa•••@gmail.com. Import into your account?" The user can still proceed.

### Restore semantics

`BackupService.restore(raw)` and `LedgerStore.restore(raw)`:

1. **Parse and validate everything first**, before the first write: under 20 MB; supported format; under 100k entries, 10k rules and 10k categories; valid and unique category names and ids; every reference points at a category in the file; amounts above 0; budgets at least 0; valid frequencies; dates parse. If anything fails, nothing is changed.
2. **Tombstone (active ledger only)** in one Room transaction: every category, entry, recurring rule and budget of the **active** ledger is soft-deleted (`deleted = 1`, `dirty = 1`, `local_rev + 1`, including `trip:total`), so the deletions sync. Other ledgers are not touched.
3. **Insert** rows from the file with `CONFLICT_REPLACE`, scoped to the active ledger, `dirty = 1`. Reused ids revive the matching tombstones. Legacy formats (1–10) also hard-delete the active ledger's built-in categories and re-seed them before mapping.
4. **Post due:** `generateDue(reviveTombstones = true)`.
5. **Preferences and places** (format 10 and later) are replaced **only after** the Room restore succeeds. Format 9 and older leave them as they are.
6. **Category mapping:** every category name from a legacy backup is passed through `migratedCategoryName(name)` (renames such as `Dining → Eat Out` and `Utilities › Gas → Utilities › Home Gas`). Budget keys, entry categories, recurring rule categories, hidden categories and deleted category keys are all mapped. Format 11 references category ids directly.
7. **Failure isolation:** if the Room restore fails, preferences and places are not touched. If preferences or places fail to restore, the error is returned, but the Room data has already been replaced.
8. Restore doesn't schedule a sync; the tombstones and revived rows go out on the next trigger. Restored rows have a blank `updated_by` until the adapter stamps it on push.

### Category name mapping

Wallet@Ease renamed some built-in categories in the v11 migration: `Dining → Eat Out` (and all children, `Dining › Restaurant → Eat Out › Restaurant`, etc.) and `Utilities › Gas → Utilities › Home Gas`. The renames are stored in `core/model/CategoryRenames.kt` (`categoryRenamePairs`, `migratedCategoryName`). Every restore and the v10→v11 Room migration use this mapping.

**Rule:** built-in category names are **persisted data keys**. Never rename them in `assets/catelog_categories_default.json`. To rename one, add it to `categoryRenamePairs` and bump the Room schema version.

### Rescue backup and verify-by-reread

A rescue backup is the same JSON as a manual backup with `meta.kind = "rescue"` and a `walletatease_rescue_...` file name. It is used in the Switch account flow ([auth.md](auth.md#switchaccount-two-entry-paths)) and in the **Use cloud data** confirmation of the first-sync merge ([sync.md](sync.md#turning-sync-on-and-the-first-sync-merge)).

`BackupService.saveVerified(uri, kind)` builds the JSON, writes it through `LedgerDocuments`, **reads it back**, and checks with `BackupVerifier.verify(raw, expected)` that the JSON is readable and that `counts.entries`, `counts.rules`, `counts.budgets` and `counts.categories` match. If verification fails, ERASE stays disabled, the user sees an error and retry is offered.

**Why verify by reread:** writing to external storage can silently truncate or corrupt files. Reading the file back and counting the records ensures that the file is complete and usable.

### File-name schema

All backups and exports use one schema, built only in `BackupFileName.build`:

```
walletatease_<kind>_<account>_<scope>_<yyyyMMdd-HHmm>[_f<format>].<ext>
```

| Part | Rule | Example |
|---|---|---|
| `kind` | `backup` (manual), `rescue` (account switch), `transactions` (CSV) | `rescue` |
| `account` | The **account tag** (`file_tag` from the binding; `account` when unbound): email local part, lowercased, characters outside `[a-z0-9]` become `-`, runs of `-` collapse, cut to 20 chars, trim trailing `-`, then `-` and the first 6 hex chars of SHA-256(uid). | `santhana-k-3f9a1c` |
| `scope` | An `ExportScope`. `all` (`ExportScope.All`) for backups, rescue backups and full CSV exports (Settings), even though a format 11 backup holds only the active ledger. `<yyyyMMdd>-<yyyyMMdd>` (inclusive, `ExportScope.Range`) for range CSV exports from the Transactions tab; All Time from the Transactions tab is `all`. `build` rejects a range for any kind but `transactions`, and `Range` rejects an end before its start. The JSON `meta.scope` stays `all`. Per-ledger slugs (`personal`, `trip-goa-2027`) were planned, not built. | `all`, `20260615-20261231` |
| `yyyyMMdd-HHmm` | Device local time. | `20261225-2124` |
| `f<format>` | Backup JSON format number. **Omitted for CSV**: `build` requires `format == null` exactly when `kind == Transactions`. | `f11` |
| `ext` | `json` or `csv` | `json` |

**Examples:** `walletatease_rescue_santhana-k-3f9a1c_all_20261225-2124_f11.json`; range CSV (15 June to 31 December 2026): `walletatease_transactions_santhana-k-4a49ac_20260615-20261231_20261226-1152.csv`.

**Before the rename** (app id `com.app.walletiq`) files started with `walletiq_`. The prefix (`BackupBrand.FILE_PREFIX`) only names new files: restore reads whatever file the user picks and never checks its name, so old `walletiq_…` backups still restore.

**Account tag rules** (`BackupFileName.accountTag(email, uid)`):

- Extract the email local part (before `@`), lowercase it.
- Replace every character outside `[a-z0-9]` with `-`.
- Collapse runs of `-` into one.
- Trim leading and trailing `-`.
- Cut to 20 characters, then trim trailing `-` again.
- If the result is empty, use `account`.
- Append `-` and the first 6 hex chars of SHA-256(uid) (`uidHash6`).

**UID hash:** `BackupFileName.uidHash6(uid)` returns the first 6 hex chars of SHA-256(uid). It's the same hash used in `meta.account.uidHash6` and `AccountBindingStore.uid_hash6`.

**Examples** (from `BackupFileNameTest`):

- Email `Santhana.K+wallet@Gmail.com`, uid `uid-1` → account tag `santhana-k-wallet-4a49ac`.
- Email with accents: `josé.ñ@x.com` → `jos-4a49ac` (non-ASCII letters become `-`, then runs collapse and ends are trimmed).
- A local part with only non-ASCII or symbols (for example `用户@example.com` or `+++@x.com`) trims to empty, so it becomes `account-<hash6>`.
- No email, uid only → `account-<hash6>`. No email and no uid → `account`.
- Very long local part is cut to 20 chars before the hash suffix.

**Informational only:** the file name is a hint. Import trusts the embedded `meta` block, never the file name, because users rename files.

### CSV export

- `LedgerDocuments.write(destination, null, entries, currency)`. Header `Date,Type,Category,Amount,Note,Currency,Description`. Every value is quoted, `"` doubled, CR and LF become spaces. Amount is `BigDecimal(cents, 2)`.
- **Full export** (Settings): all entries of the active ledger (`LedgerState.Ready.data.ledger.entries`), file name from `vm.fileName(BackupKind.Transactions)` (scope `all`).
- **Range export** (Transactions tab):
  - **Filter:** `TxFilter(range, from, to)` in `SavedStateHandle` keys `txFilter`, `txFrom`, `txTo`. With nothing saved, the default is All Time while a trip is active and This Month otherwise; `selectLedger()` clears the keys. "This Month" and "Previous Month" are evaluated against today each time (`bounds(today)`), not stored. A custom range without both ends, or with the end before the start, counts as All Time.
  - **Chips:** Material 3 `FilterChip`s in a `FlowRow`: This Month, Previous Month, All Time, Custom Range. A set custom range shows its dates on the chip (`rangeLabel`, locale short date order with a 4-digit year, e.g. `06/15/2026 – 12/31/2026`); tapping it reopens the `DateRangePicker`, whose future dates are not selectable. Cancel keeps the previous filter.
  - **Rows:** `ScreenData.filtered(filter, search, today)` = the search matches, then `filterTransactions` keeps ISO dates inside the bounds.
  - **Confirm dialog** (`ExportConfirmDialog`): the range name with its dates, the active search text if any, and `exportSummary` (count, income total, expense total). **Export** is disabled when nothing matches.
  - **Write:** Confirm launches `CreateDocument("text/csv")` with `vm.exportFileName(txFilter.exportScope(today))`, then `exportFiltered(uri, currency)` writes exactly the visible rows.
- **Gaps:** no payer, split or share columns for trips. The currency column is the currency passed by the caller (the user's preference), not the trip's currency. Values starting with `=`, `+`, `-` or `@` are not neutralised (spreadsheet formula injection, low risk for a personal export). The CSV isn't verified by re-read.

### How to add format N+1

1. **Bump `BackupFormat.CURRENT`** to N+1 in `core/domain/backup/BackupModels.kt`.
2. **Keep `BackupFormat.SUPPORTED`** starting at 1, so old backups still restore.
3. **Write the new fields in `LedgerStore.backup()` or `BackupService.build()`.** Writers always write the current format, so they need no `format >=` guard. Only readers need guards.
4. **Guard the restore reader** in `LedgerStore.restore(raw)`: `if (format >= N+1) { ... }`. If the field is missing (format N or older), use a safe default or skip it.
5. **Update `BackupVerifier.countsOf`** if the new field affects the counts.
6. **Write tests:** a round-trip test for format N+1, and a backward-compatibility test that a format N backup still restores.
7. **Update the format history table in this doc.**

Example (format 11): the Room v12 change moved to id-based rows and added a top-level `ledger` object. `LedgerStore.restore` reads format 11 directly and sends anything older to `restoreLegacy`.

### Invariants and pitfalls

- **Format 11 is the current format.** Every new backup is format 11 and holds only the active ledger. Restore supports 1–11.
- **`meta` is format 10 and later.** Older backups have no `meta`. The restore dialog checks for `meta.account.uidHash6` to show the foreign-owner warning, but it doesn't fail if `meta` is missing.
- **Preferences and places are format 10 and later.** Restoring a format 9 backup keeps the current currency, greeting name, default category and place reminders.
- **Category names are persisted keys.** Use `categoryRenamePairs` and a Room migration; never rename in place.
- **Rescue backups are verified before ERASE.**
- **The file name is informational.** Import trusts the JSON.
- **CSV exports have no format field**, and only CSV exports may carry a range scope.
- **`meta.counts.categories` counts custom categories only**, so the counts alone can't tell whether a device is empty. The account-switch gate uses `isEmpty()`, places and preferences instead ([auth.md](auth.md)); don't use `counts()` for it.

### Hard rules (how to change backup logic safely)

- Never remove support for an old format version without a migration plan. Users may restore a backup from years ago.
- Always guard new fields with `format >= N` checks in the restore reader; use a safe default when missing.
- Never change the `accountTag` or `uidHash6` algorithm. Files are named with these hashes, and the foreign-owner warning depends on `uidHash6` matching.
- Build every file name through `BackupFileName.build` with a typed `ExportScope`; never concatenate names elsewhere.
- Rescue backups are verified by reread. Never skip the verification or allow the wipe to proceed before it passes.

### Tests that encode the rules

| Rule | Test class | Test method |
|---|---|---|
| File name: spec example | `BackupFileNameTest` | `buildsSpecExample` |
| File name: sanitizes `+`, `.`, unicode | `BackupFileNameTest` | `sanitisesPlusDotsAndUnicode` |
| File name: cuts to 20 chars, trims trailing `-` | `BackupFileNameTest` | `cutsTo20AndTrimsTrailingDash` |
| File name: fallback when email is empty | `BackupFileNameTest` | `fallsBackToAccountWhenLocalPartEmpty` |
| CSV has no format part | `BackupFileNameTest` | `csvHasNoFormat` |
| File name is filesystem-safe | `BackupFileNameTest` | `outputIsFileSystemSafe` |
| Range scope only for Transactions CSV | `BackupFileNameTest`, `BackupServiceTest` | (range cases) |
| Filter bounds, export scope, summary, range label | `TransactionFilterTest` | |
| Build adds `meta`, preferences and places | `BackupServiceTest` | `buildAddsMetaPreferencesAndPlaces` |
| Format 10 restore applies preferences and places | `BackupServiceTest` | `restoreFormatTenAppliesPreferencesAndPlaces` |
| Format 9 restore skips preferences and places | `BackupServiceTest` | `restoreFormatNineSkipsPreferencesAndPlaces` |
| Format 11 build and restore | `BackupFormatElevenTest`, `BackupRoundTripTest`, `BackupVerifierFormatTest` | |
| Verify: truncated file is unreadable | `BackupVerifierTest` | `truncatedFileIsUnreadable` |
| Verify: mismatched counts fail | `BackupVerifierTest` | `countMismatchFails` |
| Verify: tampered `meta` fails | `BackupVerifierTest` | `tamperedMetaFails` |
| Gate: NothingToLose only for an untouched device | `BackupDataSafetyGateTest` | `hiddenCategoryNeedsBackup`, `iconOverrideNeedsBackup`, `changedPreferencesNeedBackup` |
| Rescue: verified allows ERASE | `SwitchAccountScreenTest` (androidTest) | `eraseDisabledUntilBackupVerified` |
| Restore: tombstone and revive of the active ledger | `LedgerDatabaseTest` (androidTest) | (restore tests) |
| Category mapping: built-in renames | `CategoryRenameMapTest` | `diningIsMappedToEatOut`, `utilitiesGasIsMappedToUtilitiesHomeGas` and others |

### Known limitations

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R7** | Medium | **Restoring a backup into a different ledger moves rows.** `entries` and `recurring` are keyed by `id` alone. Restoring a personal backup while a trip (or another ledger) is active replaces rows **by id**, which rewrites their `ledger_id` to the active ledger: the entries leave the ledger they came from. The file's `ledger.id` is not checked against the active ledger. | `LedgerStore.restore` | Refuse when `ledger.id` differs from the active ledger, or mint new ids. |

- **Scope naming:** a backup taken while a trip is active is a trip backup named `..._all_...` like a full backup.
- **Trip data loss on round trip:** splits, payers, settlements and the trip budget are not in format 11.

Test that would pin R7: restore into another ledger doesn't move rows.
