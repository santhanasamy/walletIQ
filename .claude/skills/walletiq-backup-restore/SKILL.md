---
name: walletiq-backup-restore
description: WalletIQ backup and restore logic. Use before any change that touches backup JSON format, restore, BackupService, BackupFileName, BackupVerifier, LedgerStore backup/restore, the meta block, rescue backups, export file names, the accountTag schema, or adding a new backup format version.
---

# WalletIQ backup and restore

Verified JSON backups of the active ledger (format 11), restore of formats 1–11, rescue backups for Switch account, and CSV exports, all named by one file-name schema.

**Read first:** `docs/design/backup_restore.md` (format history, `meta` block, restore semantics, rescue and verify-by-reread, file-name schema with `ExportScope`, CSV and range export, how to add format N+1, test table). Related: `docs/design/auth.md` (Switch account gate).

## Hard rules

- [ ] Format 11 is current (`BackupFormat.CURRENT = 11`) and holds only the active ledger: no members, settlements, splits, payer, split mode or `trip:total`. Keep `SUPPORTED` starting at 1.
- [ ] Never remove support for an old format without a migration plan. Users may restore a backup from years ago.
- [ ] Writers always write the current format and need no guard; readers guard every new field with `format >= N` and use a safe default when it is missing.
- [ ] Restore parses and validates everything before the first write. Room restore tombstones the active ledger's categories, entries, rules and budgets (so deletions sync), inserts with `CONFLICT_REPLACE`, then `generateDue(reviveTombstones = true)`. Other ledgers are untouched.
- [ ] Preferences and places (format 10+) are restored only after the Room restore succeeds; format 9 and older leave them as they are.
- [ ] Legacy category names go through `migratedCategoryName`. Built-in names are persisted keys: never rename them in `assets/catelog_categories_default.json`; add to `categoryRenamePairs` and bump the Room schema.
- [ ] Every JSON backup goes through `BackupService.saveVerified` (build, write, read back, compare counts). Never skip verification or allow the wipe before a rescue backup passes it.
- [ ] Never change the `accountTag` or `uidHash6` algorithm. File names, `meta.account.uidHash6`, the binding's `uid_hash6` and the foreign-owner warning depend on them.
- [ ] Build every file name with `BackupFileName.build(kind, account, scope, now, format)`: `${BackupBrand.FILE_PREFIX}_<kind>_<account>_<scope>_<yyyyMMdd-HHmm>[_f<format>].<ext>` (currently `walletatease_`). CSV has no format part; only Transactions CSV may use `ExportScope.Range` (`yyyyMMdd-yyyyMMdd`, inclusive); everything else is `ExportScope.All`. `meta.scope` stays `all`. Legacy backups from before the rename (`walletiq_`, `meta.app = "WalletIQ"`) are accepted on restore, because restore trusts only the embedded `meta` and never checks `meta.app`.
- [ ] The Transactions range export writes exactly the visible rows (range filter plus search) after the confirm dialog; Settings export stays a full `all` export.
- [ ] The file name is informational; import trusts the embedded `meta`, never the name.
- [ ] `meta.counts.categories` counts custom categories only; don't use counts to decide whether a device is empty.
- [ ] Known gap: restoring into a different ledger moves rows by id (R7).

## Tests that encode the rules

- Unit: `BackupFileNameTest`, `BackupServiceTest`, `BackupVerifierTest`, `BackupVerifierFormatTest`, `BackupFormatElevenTest`, `BackupRoundTripTest`, `TransactionFilterTest`, `BackupDataSafetyGateTest`, `CategoryRenameMapTest`.
- Instrumented: `LedgerDatabaseTest` (restore), `SwitchAccountScreenTest` (`eraseDisabledUntilBackupVerified`).
- Run `./gradlew :app:testDebugUnitTest` and the instrumented tests; read the XML results in `app/build/outputs/androidTest-results/connected/` ("BUILD SUCCESSFUL" alone is not enough).

## Keep the doc current

Update `docs/design/backup_restore.md` (format history, file-name schema, test table) in the same change whenever backup, restore or export behaviour changes.
