# Backlogs in `WalletIQ`

## common Improvements
[ ] Record who created each entry (`created_by`) so reset "Only me / Choose" in shared ledgers is exact instead of matching the last editor (`updated_by`). See [data_reset.md](design/data_reset.md#known-limitations).
[ ] Server-side purge of deleted ledgers' sub-collections (Cloud Function). Hard reset Delete removes only `ledgers/{id}`; its sub-collection docs stay in Firestore, unreadable. See [data_reset.md](design/data_reset.md#known-limitations).

## Pending big features (Should be implemented latter)
[ ] Receipt scanning feature while adding transactions.
 