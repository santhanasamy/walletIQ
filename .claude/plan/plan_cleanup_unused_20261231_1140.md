# Plan: clean up unused files, scratch folders and resources

Date: 2026-12-31 · Branch: `feature/onboarding` · Status: **approved 2026-12-31: groups A, B, D (C skipped)**

## Goal

Remove workspace scratch, stray local files and unused Android resources, without changing app behaviour.

## How the candidates were found

- **Android resources:** `./gradlew :app:lintDebug`, `UnusedResources` check (42 hits). Each hit was then grepped across `app/src` (main, test, androidTest), `docs/` and `.claude/skills/`, outside `res/values`. The only runtime name lookup (`getIdentifier`) is for `default_web_client_id`, which isn't on the list.
- **App assets:** all five files in `app/src/main/assets/` are read by code. Nothing to remove.
- **Drawables, fonts, mipmaps:** lint flagged none.
- **Doc images:** each file in `docs/images/` was searched for in tracked `.md`, `.html`, `.kt`, `.mjs` and `.json` files.

## Candidates

### A. Git-ignored scratch (not in git; deleting can't be undone)

| Path | Size | What it is |
|---|---|---|
| `.superpowers/sdd/` (7 workspaces) | 4.1 MB | Subagent-driven workspaces for plans that are all implemented and committed: `auth_account_switch_impl`, `backlog_batch_impl`, `dropdown_to_dialog`, `must_improvements`, `personal_ledger_account_link_design`, `store_assets_screenshots`, `trip_details_screen` |
| `.playwright-mcp/` | 120 KB | Browser snapshots and logs from 2026-12-24 |
| `temp/` (`ui_review/reset`, `.DS_Store`) | 32 KB | Old UI review scratch from 2026-12-28 |
| `firestore-debug.log`, `firestore-tests/firestore-debug.log` | 88 KB | Emulator logs; recreated on each emulator run |
| `.DS_Store` files (13) | small | macOS Finder metadata |

**Kept:** `firestore-tests/test_sample/` (documented bug-repro scratch in `firestore-tests/README.md`), `.remember/`, `local.properties`, `local/`, `google-services.json`.

### B. Unused strings and plurals (`app/src/main/res/values/strings.xml`)

**B1. Not referenced anywhere (39):**

- Sign-in: `signin_passcode_login`, `signin_google`
- Categories: `category_manage_new`, `category_manage_custom_icons`
- Preview: `preview_amount`, `preview_category`, `preview_payment_method`
- Ledger: `ledger_sync_merging`, `ledger_sync_replacing`, `ledger_categories`, `ledger_add_category`, `ledger_add_subcategory`, `ledger_info_open`, plurals `ledger_v1_members`
- Budget: plurals `budget_children_set`
- Editor: `editor_add_new_category`, `editor_add_new_subcategory`, `editor_expense`, `editor_income`, `editor_save_transaction`, `editor_save_and_add_another`
- Plan: `plan_recurring_income`, `plan_recurring_expense`
- Collaboration: `collab_create_ledger_emoji`, `collab_error_decline_failed`
- Trips: `trip_emoji_label`, `trip_reports_paid_by`, `trip_reports_balance`, `trip_details_error_emoji`
- Sync errors: `sync_error_permission_denied`, `sync_error_session_expired`, `sync_error_network_unavailable`, `sync_error_removed_from_ledger`, `sync_error_offline`, `sync_error_account_unavailable`, `sync_error_sync_unavailable`
- Reset: plurals `reset_warning_entries_settlements`, `reset_result_done_soft`, plurals `reset_result_transactions_settlements`

**B2. Only referenced by `TitleCaseStringsTest` (3):** `signin_title`, `category_manage_edit_title`, `trip_details_title`. Removing them also means removing those three names from the test's list.

`strings.xml` keeps its encoding and line endings.

### C. Unreferenced doc images (tracked in git, 6)

`docs/images/`: `budget_set.png`, `home_default_personal_ledger.png`, `home_shared_ledger.png`, `ledger_details_info.png`, `settings-preference.png`, `trip_detail.png`. These may be meant for docs that haven't been written yet.

### D. Completed plan files in `.claude/plan/` (tracked)

`plan_onboarding_20261229_2330.md`, `plan_signout_offline_session_20261230_1315.md`, `plan_personal_ledger_account_link_design_20261230_1330.md` and `plan_must_improvements_20261231_0145.md` are implemented. `plan_rename_post_checklist_20261231_1000.md` is still in use.

## Out of scope

- Unused Kotlin code (lint doesn't detect it; it needs its own review).
- Other lint warnings (`UseKtx`, `ApplySharedPref`, and the `RememberReturnType` error that stops `lintDebug`).
- `docs/store/src/` tooling and generated files.

## Steps after approval

1. Delete the approved group A paths.
2. Remove the approved group B entries from `strings.xml` (and B2's names from `TitleCaseStringsTest`).
3. `git rm` the approved group C and D files.
4. Verify: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`; check that lint's `UnusedResources` count drops to 0, and that the only test failure is the known `LegalDocumentsTest`.
5. Report back. Commit only with separate permission.
