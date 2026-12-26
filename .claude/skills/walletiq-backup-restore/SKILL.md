---
name: walletiq-backup-restore
description: WalletIQ backup and restore logic. Use before any change that touches backup JSON format, restore, BackupService, BackupFileName, BackupVerifier, LedgerStore backup/restore, the meta block, rescue backups, export file names, the accountTag schema, or adding a new backup format version.
---

# WalletIQ backup and restore logic

Describes the **current** behavior (updated 2026-12-25). Paths are relative to `app/src/main/java/com/app/walletiq/`.

## 1. Backup format history

WalletIQ backups are JSON files. The `format` field (an integer) identifies the schema version. Restore supports formats 1 through 10 (the current format).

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
| 10 | `format >= 10` | `preferences`, `places`, `meta` | **Current format.** Adds everything the account-switch wipe clears: finance preferences (currency, greeting name, default category, budget threshold, category colors and order), place reminders (name, category, lat/lon, home flag), and a top-level `meta` object with app version, export time, account identity, and counts. |
| 11 | (Plan 2) | Ledger metadata: ledger slug, name, shared status, owner | Plan 2 adds multi-ledger support. Each backup will carry the ledger it came from. |

**Implementation:**
- `core/domain/backup/BackupModels.kt` defines `BackupFormat` with `CURRENT = 10` and `SUPPORTED = 1..CURRENT`.
- `core/data/database/LedgerStore.kt` `backup()` writes format 10, `restore(raw)` reads formats 1–10 with guards.
- `core/data/backup/BackupService.kt` adds `preferences`, `places` and `meta` to the Room backup JSON (format 10).

## 2. The `meta` block (format 10)

Format 10 backups carry a top-level `meta` object:

```json
"meta": {
  "app": "WalletIQ",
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
| `app` | string | Always `"WalletIQ"`. |
| `appVersion` | string | `BuildConfig.VERSION_NAME` at export time. |
| `kind` | string | `"backup"` (manual), `"rescue"` (account switch), or `"transactions"` (CSV, but CSV files have no `meta`). |
| `exportedAt` | string | ISO 8601 offset date-time, truncated to seconds. |
| `account.emailHint` | string? | Masked email (e.g. `sa•••@gmail.com`), or null if no email. |
| `account.uidHash6` | string? | First 6 hex chars of SHA-256(uid), or null if no binding. |
| `account.provider` | string? | `"google"` or `"password"`, or null if no binding. |
| `scope` | string | `"all"` for the whole ledger. Plan 2 adds ledger slugs such as `"personal"`, `"household-home"`, `"trip-goa-2027"`. |
| `counts.entries` | int | Number of expense/income entries. |
| `counts.rules` | int | Number of recurring rules. |
| `counts.budgets` | int | Number of budget rows. |
| `counts.categories` | int | Number of custom categories (`customCategories` only). |

**Counts definition:** `BackupVerifier.countsOf(root)` (`core/data/backup/BackupVerifier.kt`) computes counts from the JSON:
- `entries`: length of `entries` array.
- `rules`: length of `rules` array.
- `budgets`: number of keys in `budgets` object.
- `categories`: length of the `customCategories` array only. `categoryIcons`, `hiddenCategories` and `deletedCategories` are **not** counted (the Room side, `LedgerStore.counts()`, counts only `custom_categories` to match).

**Foreign owner warning:** when restoring, if `meta.account.uidHash6` exists and differs from the signed-in account's hash, `BackupService.foreignOwner(raw)` returns the `emailHint` or `uidHash6`, and the restore dialog warns "This backup belongs to sa•••@gmail.com. Import into your account?" The user can still proceed.

## 3. Restore semantics

`BackupService.restore(raw)` and `LedgerStore.restore(raw)` implement restore:

1. **Parse everything first.** The JSON is parsed and validated (format check, size limits, date parsing, category name validation) before the first write. If parsing fails, nothing is changed.
2. **Room replace.** All 8 ledger tables are cleared (`entries`, `budgets`, `recurring`, `recurring_occurrences`, `custom_categories`, `hidden_categories`, `deleted_categories`, `category_icons`), then the backup data is inserted. This is a full replace, not a merge. The whole operation runs in a Room transaction.
3. **Preferences and places (format 10 only).** If the backup has format 10, `preferences` and `places` are restored **only after** the Room restore succeeds. If the backup is format 9 or older, preferences and places are left as they are.
4. **Category mapping.** Every category name in the backup is passed through `migratedCategoryName(name)` before it is inserted. This handles renames such as `Dining → Eat Out` and `Utilities › Gas → Utilities › Home Gas`. Budget keys, entry categories, recurring rule categories, hidden categories and deleted category keys are all mapped.
5. **Failure isolation.** If the Room restore fails, preferences and places are not touched. If preferences or places fail to restore, the error is returned, but the Room data has already been replaced.

**Implementation:** `core/data/backup/BackupService.kt` `restore(raw)`, `core/data/database/LedgerStore.kt` `restore(raw)`.

## 4. Category name mapping

WalletIQ renamed some built-in categories in the v11 migration:
- `Dining → Eat Out` (and all children: `Dining › Restaurant → Eat Out › Restaurant`, etc.)
- `Utilities › Gas → Utilities › Home Gas`

The renames are stored in `core/model/CategoryRenames.kt` (`categoryRenamePairs`, `migratedCategoryName`). Every restore and the v10→v11 Room migration use this mapping.

**Rule:** built-in category names are **persisted data keys**. Never rename them in `assets/catelog_categories_default.json`. To rename one, add it to `categoryRenamePairs` and bump the Room schema version. The migration and restore will apply the mapping.

## 5. Rescue backup flow and verify-by-reread

A **rescue backup** is saved during the SwitchAccount flow. It's the same JSON as a manual backup, but `meta.kind = "rescue"` and the file name uses `walletiq_rescue_...`.

**Save and verify:** `BackupService.saveVerified(uri, kind)` builds the JSON, writes it through `LedgerDocuments`, **reads it back**, and verifies that the counts match. Only after verification passes is the user allowed to proceed with the wipe.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : Build"]
        direction TB
        A1["`**BackupService.build**
        Room backup + preferences + places + meta`"]
        A2["`**BackupCounts**
        entries, rules, budgets, categories`"]
        A1 --> A2
    end
    subgraph S2["2 : Write"]
        direction TB
        B1["`**LedgerDocuments.write**
        system file picker`"]
    end
    subgraph S3["3 : Verify"]
        direction TB
        C1["`**LedgerDocuments.read**
        read file back`"]
        C2["`**BackupVerifier.verify**
        parse and compare counts`"]
        C1 --> C2
    end
    subgraph S4["4 : Result"]
        direction TB
        D1["`**Verified**
        enable ERASE button`"]
        D2["`**Failed**
        show error, retry offered`"]
    end
    S1 --> S2
    S2 --> S3
    S3 --> D1
    S3 --> D2
    classDef build fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef io fill:#f5f5f5,stroke:#616161,color:#212121
    classDef check fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef result fill:#fff3e0,stroke:#e65100,color:#bf360c
    class A1,A2 build
    class B1,C1 io
    class C2 check
    class D1,D2 result
    style S1 stroke:#1565c0
    style S2 stroke:#616161
    style S3 stroke:#2e7d32
    style S4 stroke:#e65100
```

**Verification:** `BackupVerifier.verify(raw, expected)` (`core/data/backup/BackupVerifier.kt`) parses the JSON and checks:
- The JSON is readable.
- `counts.entries`, `counts.rules`, `counts.budgets` and `counts.categories` match the expected counts.

If verification fails, the ERASE button stays disabled and the user is shown an error. Retry is offered.

**Why verify by reread:** writing to external storage can silently truncate or corrupt files. Reading the file back and counting the records ensures that the file is complete and usable. The user will never lose data to a truncated backup.

## 6. Backup file-name schema

Manual backups, rescue backups and CSV exports all use one schema:

```
walletiq_<kind>_<account>_<scope>_<yyyyMMdd-HHmm>_f<format>.<ext>
```

| Part | Rule | Example |
|---|---|---|
| `kind` | `backup` (manual), `rescue` (account switch), `transactions` (CSV) | `rescue` |
| `account` | The **account tag**: email local part, lowercased, characters outside `[a-z0-9]` become `-`, runs of `-` collapse, cut to 20 chars, trim trailing `-`, then `-` and the first 6 hex chars of SHA-256(uid). If the email is missing, use `account` as the base. | `santhana-k-3f9a1c` |
| `scope` | `all` for the whole ledger. Plan 2 adds ledger slugs such as `personal`, `household-home`, `trip-goa-2027`. | `all` |
| `yyyyMMdd-HHmm` | Device local time. | `20261225-2124` |
| `f<format>` | Backup JSON format number. **Omitted for CSV.** | `f10` |
| `ext` | `json` or `csv` | `json` |

**Example:** `walletiq_rescue_santhana-k-3f9a1c_all_20261225-2124_f10.json`.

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

**Implementation:** `core/data/backup/BackupFileName.kt` (`build`, `accountTag`, `uidHash6`), tested in `BackupFileNameTest.kt`.

## 7. How to add format N+1

When adding a new backup field or changing the schema:

1. **Bump `BackupFormat.CURRENT`** to N+1 in `core/domain/backup/BackupModels.kt`.
2. **Keep `BackupFormat.SUPPORTED`** starting at 1, so old backups still restore.
3. **Write the new fields in `LedgerStore.backup()` or `BackupService.build()`.** Writers always write the current format, so they need no `format >=` guard: just add the new key to the `JSONObject` or `JsonObject`. Only readers need guards.
4. **Guard the restore reader** in `LedgerStore.restore(raw)`: `if (format >= N+1) { ... }`. If the field is missing (format N or older), use a safe default or skip it.
5. **Update `BackupVerifier.countsOf`** if the new field affects the counts.
6. **Write tests:**
   - A round-trip test: build a backup with format N+1, then restore it and check that the data matches.
   - A backward-compatibility test: a format N backup (without the new field) still restores without error.
7. **Update the format history table in this skill.**

**Example** (from Plan 2's format 11): Plan 2 adds ledger metadata (`ledgerSlug`, `ledgerName`, `sharedStatus`, `owner`). The writer adds `meta.ledger` in format 11. The reader checks `if (format >= 11)` and defaults to a single ledger named "Personal" if the field is missing.

## 8. Tests that encode the rules

| Rule | Test class | Test method |
|---|---|---|
| File name: spec example | `BackupFileNameTest` | `buildsSpecExample` |
| File name: sanitizes `+`, `.`, unicode | `BackupFileNameTest` | `sanitisesPlusDotsAndUnicode` |
| File name: cuts to 20 chars, trims trailing `-` | `BackupFileNameTest` | `cutsTo20AndTrimsTrailingDash` |
| File name: fallback when email is empty | `BackupFileNameTest` | `fallsBackToAccountWhenLocalPartEmpty` |
| CSV has no format part | `BackupFileNameTest` | `csvHasNoFormat` |
| File name is filesystem-safe | `BackupFileNameTest` | `outputIsFileSystemSafe` |
| Build adds `meta`, preferences and places | `BackupServiceTest` | `buildAddsMetaPreferencesAndPlaces` |
| Format 10 restore applies preferences and places | `BackupServiceTest` | `restoreFormatTenAppliesPreferencesAndPlaces` |
| Format 9 restore skips preferences and places | `BackupServiceTest` | `restoreFormatNineSkipsPreferencesAndPlaces` |
| Verify: truncated file is unreadable | `BackupVerifierTest` | `truncatedFileIsUnreadable` |
| Verify: mismatched counts fail | `BackupVerifierTest` | `countMismatchFails` |
| Verify: tampered `meta` fails | `BackupVerifierTest` | `tamperedMetaFails` |
| Gate: NothingToLose only for an untouched device | `BackupDataSafetyGateTest` | `hiddenCategoryNeedsBackup`, `iconOverrideNeedsBackup`, `changedPreferencesNeedBackup` |
| Rescue: verified allows ERASE | `SwitchAccountScreenTest` (androidTest) | `eraseDisabledUntilBackupVerified` |
| Restore: full Room replace | `LedgerDatabaseTest` (androidTest) | (covered by existing restore tests) |
| Category mapping: built-in renames | `CategoryRenameMapTest` | `diningIsMappedToEatOut`, `utilitiesGasIsMappedToUtilitiesHomeGas` and others |

## 9. Invariants and pitfalls

- **Format 10 is the current format.** Every new backup is format 10. Restore supports 1–10.
- **`meta` is format 10 only.** Older backups have no `meta`. The restore dialog checks for `meta.account.uidHash6` to show the foreign-owner warning, but it doesn't fail if `meta` is missing.
- **Preferences and places are format 10 only.** Restoring a format 9 backup leaves preferences and places as they are. This means a user who restores an old backup will keep their current currency, greeting name, default category, and place reminders.
- **Category names are persisted keys.** Never rename a built-in category in `assets/catelog_categories_default.json`. Use `categoryRenamePairs` and a Room migration.
- **Rescue backups are verified before ERASE.** The user can't proceed with the wipe until the backup has been written and re-read. This prevents data loss from a truncated or unreadable file.
- **The file name is informational.** Import trusts the JSON, never the file name. Users rename files, and the `meta` block is the source of truth for account identity and format version.
- **CSV exports have no format field.** They're not backups; they're read-only exports. `BackupFileName.build` enforces this: `kind == Transactions` requires `format == null`.
- **`meta.counts.categories` counts `customCategories` only.** `categoryIcons`, hidden and deleted categories are not in the counts, so the counts alone can't tell whether a device is empty.
- **Account-switch gate rule.** `BackupDataSafetyGate` (`core/data/account/`) says `NothingToLose` only when `LedgerRepository.isEmpty()` is true (every Room ledger table, including hidden, deleted and icon rows), there are no places, and `SettingsRepository.financeSnapshot()` equals `SettingsRepository.DEFAULT_FINANCE`. Anything else, or any failure, is `BackupRequired`, so a rescue backup is needed. Don't use `counts()` for this check.

## 10. How to change backup logic safely

- [ ] Read this skill before changing backup JSON, restore, file names, or the `meta` block.
- [ ] Never remove support for an old format version without a migration plan. Users may restore a backup from years ago.
- [ ] Always guard new fields with `format >= N` checks in the restore reader. If the field is missing, use a safe default.
- [ ] Never change the `accountTag` or `uidHash6` algorithm. Files are named with these hashes, and the foreign-owner warning depends on `uidHash6` matching.
- [ ] Rescue backups are verified by reread. Never skip the verification or allow the wipe to proceed before it passes.
- [ ] Run `./gradlew :app:testDebugUnitTest` (all unit tests including `BackupFileNameTest`, `BackupServiceTest`, `BackupVerifierTest`) and `:app:connectedDebugAndroidTest` (the instrumented tests including `LedgerDatabaseTest`). Check the XML results in `app/build/outputs/androidTest-results/connected/`; "BUILD SUCCESSFUL" alone is not enough.
- [ ] Update this skill when the format changes.
