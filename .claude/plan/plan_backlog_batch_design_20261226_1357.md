# Design: Backlog batch (Dec 26) — checked items in `docs/backlogs.md`

Status: draft, awaiting approval
Source: `docs/backlogs.md` (every `[x]` item, including the Transaction screen add-on; "Receipt scanning" is out of scope)

## Intent

Close out the checked backlog: polish visible UI inconsistencies (money spacing, title casing),
make the Switch Ledger sheet self-explanatory, add legal pages with one-time acceptance, make the
calendar collapsible, and reorganise documentation so humans and AI agents find topic docs fast.

## Goals / non-goals / anti-goals

- Goals: every checked item is done and verifiable; existing tests stay green; new behaviour has tests.
- Non-goals: real legal review of the policy text; receipt scanning; new currency support; Room schema changes.
- Anti-goals: renaming persisted data keys (category names, frequency values, palette enum names);
  breaking trip details; any change to sync, auth binding or backup format; a Room version bump.

## Constraints (from CLAUDE.md)

- UTF-8 with BOM + CRLF in most `.kt` files — preserve per file. Real characters, never escapes.
- User-visible text in `strings.xml` (`<area>_<purpose>`, positional args, plurals).
- Screens take values + callbacks, never the ViewModel. `ScreenContent` once per screen.
- Navigation is SavedStateHandle ints/flags in `LedgerViewModel`; no Navigation-Compose.
- Read skills before touching: `walletiq-auth` (terms gate sits right after unlock), `walletiq-budget-logic` (budget pill).
- Diagrams in Markdown are Mermaid and follow the user's Mermaid rules (init line, LR whiteboard layout, no `<br>`).
- No commits/pushes without separate explicit permission.

## Approaches (decided)

| Area | Considered | Picked | Why |
|---|---|---|---|
| Legal page display | WebView screen; Custom Tabs; Compose-rendered text | **WebView** | Same screen loads `file:///android_asset/...` now and an https URL later by changing one config value. Custom Tabs can't open assets and needs a new dep; Compose text would be rewritten when going remote. |
| Edit for non-trip ledgers | A: new Ledger Details screen for all; B: route per type; C: Edit only for trips | **A** (user) | One consistent Edit experience. |
| Ledger Details build | New `LedgerDetailsScreen` reusing components; generalise TripDetailsScreen | **New screen** | Keeps trip screen and its tests safe. |
| Switcher art | Compose Canvas; vector drawables | **Canvas** | Matches `AppGlyph`; follows palette/dark mode; no assets. |
| Money spacing | Change `expenseMoney` + fix manual sites | **That** | ~65 call sites fixed in one place. |
| Skills | Slim to pointers; delete | **Slim** | Skills auto-trigger on code changes; docs don't. |

## Design

### 1. Money spacing (Budget Screen item)

- `core/ui/Money.kt` `expenseMoney`: output `"<symbol> <amount>"`, e.g. `$ 450.00`, `€ 12.00`, negative `-$ 5.00` (sign glued to the symbol, one space before digits). Implement by setting the `DecimalFormat` positive/negative prefixes to `"<symbol> "` / `"-<symbol> "`, not by string-replace.
- Fix manual sites to go through a shared helper:
  - `TransactionRow.kt:82`, `TransactionPreviewDialog.kt:50` → `+$ 12.00` / `−$ 12.00` (sign stays glued to the symbol).
  - `CalendarMonth.kt:83-84` short form → `"$ 1.2k"` / `"$ 45"` via a new `expenseMoneyShort(cents)` in `Money.kt`.
  - `SettleUpDialog.kt:58` – leave as raw editable number (it's an input seed), not a display.
- Amount inputs (`FormInputs.kt` `AmountInput`, `EntryDialog.kt:156`, `TripSplitSection.kt:200`): show the currency symbol as a `prefix` **only when the field is non-empty** (backlog: "show dollar sign after entering amount"), with a trailing space (`"$ "`). Label stays "Amount (USD)".
- Budget pill (`BudgetCategoryList.kt:92-120`) inherits the space; verify `$ 1,250.00` still fits 132 dp at default font scale — if not, widen pill to fit (keep 70:30 split).
- Update unit tests asserting money strings (grep for `"\$` in `app/src/test` and `androidTest`).

### 2. Title Case for titles

- "Camel case" in the backlog = **Title Case** ("Switch Ledger", "Trip Details").
- Scope: strings used as screen titles, top-bar titles, dialog titles, section titles (`SectionTitle`, switcher section headers), and sheet titles. Inventory is in the exploration notes (≈70 entries: `*_title`, `ledger_recent_transactions`, `insights_*`, `collab_*`, `trip_details_*`, Settings section headers, etc.).
- Not in scope: body text, buttons, hints, notification bodies, empty-state descriptions, question-style confirm titles keep their `?` but get Title Case ("Delete This Ledger?").
- Rule: capitalise each major word; keep articles/short prepositions/conjunctions lowercase unless first (a, an, the, and, or, of, to, in, on, for, by, vs/versus). Proper nouns unchanged.
- Deduplicate `category_edit_title` vs `category_manage_edit_title` only if both are identical after change (keep both keys if referenced; no key renames required).
- Move hardcoded `SectionTitle("Recent activity")` (`core/designsystem/Layout.kt:113`) to strings.xml.
- Tests asserting exact title text (Compose UI tests using `onNodeWithText`) must be updated in the same task.

### 3. Switch Ledger sheet redesign

- Header: title "Switch Ledger" with an attractive treatment — Canvas-drawn ledger glyph badge (palette accent) beside title + subtitle "Choose where new transactions go".
- Always show **three sections**: Personal, Shared, Trips (stop filtering empty ones). Section headers in Title Case (drop `.uppercase()` or keep styling — builder's call, but readable).
- Personal section: the personal row plus a one-line info note "Your private ledger. It can't be shared." (strings).
- Empty Shared section: an info/education card — Canvas illustration (two person avatars linked to a shared book) + title "Share a Ledger" + 1–2 lines: share a household ledger with family; everyone sees and adds transactions; requires cloud sync. Contains the existing "New shared ledger" action.
- Empty Trips section: education card — Canvas illustration (suitcase/map pin + split coins) + "Track a Trip" + lines: a trip is its own ledger with dates, participants, budget and split expenses; settle up at the end. Contains "New trip" action.
- When a section has entries, its create action stays available below the list (as today in the footer) — keep footer or move per-section; builder's call, one placement only.
- Sync-off: actions disabled with existing `collab_sync_required_hint`.
- Row overflow menu:
  - Owner: **Edit** and **Delete** (Delete not on personal). Personal ledger: Edit only.
  - Non-owner (shared/trip member): **Details** (opens the same details screen read-only) and **Leave**.
  - Remove "Trip details" and "Add member" items (Trip details stays reachable from the trip home screen; members are managed on the details screens).
- Illustrations live in `feature/main/components/LedgerIllustrations.kt` as composables drawn with Canvas using `ExpensePalette`/MaterialTheme colours, with previews at bottom.

### 4. Ledger Details screen (Edit → details)

- **Edit** (owner) / **Details** (non-owner) in the switcher menu:
  - Trip → existing Trip Details (select ledger, then `openTripDetails()` as today).
  - Personal or Shared → new full-screen **Ledger Details** for that ledger.
- Navigation: new SavedStateHandle key `ledgerDetails` holding the **ledger id** (String?) in `LedgerViewModel` with `openLedgerDetails(id)` / `closeLedgerDetails()`; `back()` closes it first. Opening does **not** switch the active ledger.
- `feature/ledgers/LedgerDetailsScreen.kt` (values + callbacks):
  - Details card: emoji avatar, name, type (Personal / Shared), owner, created info if available; Edit button opens inline name+emoji edit (reuse existing edit logic `collaborationViewModel.editLedger`). Personal shows the "can't be shared" note.
  - Shared only — Members section: list (reuse member row UI from Connected accounts), pending invites, "Invite member" (reuse `AddParticipantDialog`/invite flow used by today's "Add member").
  - Manage section: Delete (owner, shared) / Leave (non-owner) with existing confirm dialogs and existing service calls.
- Read-only mode for non-owners (user decision): no edit button, no invite, no delete; shows details, members and Leave. Trip Details already handles non-owners via `isOwner`; verify it hides owner-only actions.
- The old `EditLedgerDialog` is removed once nothing uses it.
- Connected accounts page remains unchanged.

### 5. Terms & Conditions and Privacy Policy

- Assets: `app/src/main/assets/legal/privacy_policy.html`, `legal/terms_and_conditions.html` — simple, readable, self-contained HTML with inline CSS that respects `prefers-color-scheme`.
- Content (draft, marked "Draft – not legal advice" only in an HTML comment, not visible to users): accurate to the app:
  - Data stored on device by default (Room/SharedPreferences); no ads; no selling data.
  - Firebase Auth (email, display name, uid) for identity; Google sign-in via Credential Manager.
  - Optional cloud sync / shared ledgers / trips store ledger data in Cloud Firestore; shared members see shared ledger data; participant names/emails entered by the user.
  - Crashlytics crash reports (device model, OS, app version, stack traces).
  - Location: only for place reminders, on device, only if the user enables it.
  - Backups/CSV exports are files the user controls.
  - Retention & deletion: delete local data by uninstall/erase; cloud data removed when ledger deleted / sync disabled per actual behaviour; contact for account deletion.
  - Children: not directed at under-13.
  - Terms: provided as-is, user responsible for accuracy of financial entries, no financial advice, acceptable use for shared ledgers, changes to terms, governing law placeholder.
  - Placeholders: `{{PUBLISHER_NAME}}`, `{{CONTACT_EMAIL}}`, `{{GOVERNING_LAW}}`, effective date — clearly visible for the owner to fill in.
- Config: `core/legal/LegalDocuments.kt` — `object LegalDocuments { const val VERSION = 1; val PRIVACY_URL = "file:///android_asset/legal/privacy_policy.html"; val TERMS_URL = "file:///android_asset/legal/terms_and_conditions.html" }`. Switching to remote = change the two URLs (and bump VERSION to re-prompt). Remote URLs need INTERNET (already present).
- `feature/legal/LegalDocumentScreen.kt`: full-screen top bar (title, back) + `AndroidView(WebView)`; JavaScript disabled; `allowFileAccess` only for `file:///android_asset/`; external links open in the browser via intent; loading/error state for remote.
- Settings: new "Legal" `SettingsRowGroup` (after Security, before Sign out) with "Privacy Policy" and "Terms & Conditions" rows → Settings sub-pages (new `PAGE_PRIVACY = 6`, `PAGE_TERMS = 7`).
- One-time acceptance after sign-in:
  - Store `terms_accepted_version` (Int) per bound uid in `app_lock` prefs via a small `TermsAcceptanceStore` (or added to `AccountBindingStore`).
  - In `SecureApp`, when unlocked and `acceptedVersion < LegalDocuments.VERSION` → show `TermsAcceptanceScreen` (summary, links that open the two documents, checkbox "I agree to the Terms & Conditions and Privacy Policy", Continue button enabled only when checked, and "Sign out" secondary action). Accept → save version → MainRoute.
  - Applies to existing users too (they see it once after update).
  - Erasing account data (`AccountDataEraser`) clears the flag so a new account accepts again.
- Read `walletiq-auth` skill before wiring the gate; the gate must not alter unlock state.

### 6. Collapsible calendar

- `CalendarScreen`: a collapse/expand toggle (chevron icon button) in the calendar panel header row with the month switcher; state `rememberSaveable` (default expanded).
- Collapsed: `CalendarMonth` renders only the weekday header + the week row containing the selected day (or today if no selection in the month); animated with `animateContentSize`.
- Selecting a day in collapsed mode works; changing month while collapsed shows the week of the selected day/1st of month.
- Accessibility: content description "Collapse calendar" / "Expand calendar".

### 6b. Transactions filtering, filtered CSV export, file-name schema

- Read `walletiq-backup-restore` skill first.
- Filter chips (Material3 `FilterChip` in a `FlowRow`, 6 dp spacing, same as Reports range chips), below the search field:
  `This Month` · `Previous Month` · `All Time` · `Custom Range`. When a custom range is set, the Custom Range chip label shows it (`06/15/2026 – 12/31/2026`, locale short date) and tapping it reopens the picker.
- Default: This Month (my call). `All Time` added (my call) so older entries stay reachable.
- Custom range picker: M3 `DateRangePicker` in a `DatePickerDialog` (consistent with `TripDatePickerDialog`); future dates not selectable; cancel keeps the previous filter.
- State in `LedgerViewModel` SavedStateHandle: `txFilter` (enum name: THIS_MONTH, PREVIOUS_MONTH, ALL_TIME, CUSTOM), `txFrom`, `txTo` (ISO dates, inclusive). Pure filtering function in `ScreenData` (date range ∩ existing search), unit tested. "This Month" is evaluated against the current date each time (via clock), not stored dates.
- Empty state: "No transactions in this range" variant when the range yields nothing and search is blank.
- Export from Transactions: tapping Export opens a confirm dialog showing range label, transaction count, income total, expense total, and the active search text if any; Confirm → `CreateDocument` launcher with range file name → writes exactly the filtered list. Export with zero matches: button disabled.
- Export from Settings → Data management stays a full export (scope `all`).
- File-name schema (user picked option A), still built only in `BackupFileName`:
  `walletiq_<kind>_<accountTag>_<scope>_<yyyyMMdd-HHmm>[_f<format>].<ext>`
  - `scope` = `all` for full exports/backups/rescue; `<yyyyMMdd>-<yyyyMMdd>` for range CSV exports. All Time from Transactions = `all`.
  - Example: `walletiq_transactions_santhana-k-4a49ac_20260615-20261231_20261226-1152.csv`.
  - `accountTag` / `uidHash6` algorithms unchanged (skill hard rule). Add a typed scope (`ExportScope.All` / `ExportScope.Range(from,to)`) instead of a raw string.
  - Update `BackupFileNameTest` (add range cases; regex already allows `[a-z0-9-]+`), the skill section 6, and the restore docs. Restore does not parse names, so no compatibility risk.

### 7. Docs restructure

- `docs/design/` structure:
  - `README.md` — core design (HLD): overview, architecture, package map, app start, navigation, data layer summary; links to every topic doc. Includes an archify architecture diagram (`docs/design/architecture.html`) + Mermaid fallback.
  - `sync.md`, `ledgers.md` (types, roles, switcher, ledger details), `trips.md`, `auth.md`, `backup_restore.md`, `budgets_categories.md`, `database.md`, `security.md`, `testing.md` — each with **HLD** (purpose, flow diagram in Mermaid, screens) and **LLD** (classes, files, key code paths).
  - Content sourced from the former single features doc (removed; its content now lives in the `docs/design/` topic docs) + the three skills.
- `docs/deployment.md`: build types, Firebase project config, SHA-1/256 registration, App Distribution (credentials, groups, release notes, command), Firestore rules deploy (`firestore-tests`), release signing (to be configured), Play Console publishing checklist, version bumping. README's distribution section shrinks to a link.
- Demo data (user decision): a debug-only "Load demo data" action (Settings, debug builds only, code under `app/src/debug/` or guarded by `BuildConfig.DEBUG` with release stripping verified) that seeds the local database with a sample month of transactions, budgets, recurring rules, one shared ledger and one trip (participants, splits). It warns that it adds data to the current account. The user signs in once on the emulator; shared ledger/trip seeding requires sync on.
- Play Store assets (user decision): `docs/store/` with phone screenshots (1080×1920 or the emulator's native ratio, 2–8 shots), a 512×512 app icon PNG exported from the launcher artwork, a 1024×500 feature graphic, and `listing.md` (title ≤30 chars, short description ≤80, full description ≤4000, data-safety form answers consistent with the privacy policy).
- Screenshot order: instrumented tests run first (they uninstall the app), then demo data, then screenshots.
- README: retitle to WalletIQ, short feature list, screenshots table (`docs/images/*.png`) of Sign-in, Home, Transactions, Calendar (expanded/collapsed), Reports, Budget, Switch Ledger, Trip details, Settings. Screenshots taken from the emulator via `adb exec-out screencap` after app tasks are done, with demo data only (no personal data).
- Skills: slim each of the three to a short trigger + checklist of the hard rules + link to its topic doc (`docs/design/auth.md`, etc.). No skill removed.
- CLAUDE.md: replace design-doc reference with a "Docs" list pointing to `docs/design/README.md`, each topic doc, and `docs/deployment.md`.
- All Mermaid blocks validated (parse) per the user's rules.
- CLAUDE.md Working agreements updated: design docs go in `docs/` (topic docs in `docs/design/`), implementation plans in `.claude/plan/`. This design doc moves into `docs/design/` as part of the restructure; `docs/backlogs.md` stays where it is. (My call, based on the user's instruction.)

## Task order

1. Money spacing + amount field prefix
2. Title Case pass
3. Switch Ledger sheet redesign + menu cleanup
4. Ledger Details screen + Edit routing
5. Legal pages, Settings rows, acceptance gate
6. Collapsible calendar
6b. Transactions filters + filtered CSV export + file-name scope
7. Docs restructure + deployment doc + skills slim + CLAUDE.md
8. Screenshots + README (needs emulator)

Then whole-branch review, `./gradlew :app:assembleDebug :app:testDebugUnitTest`, and instrumented tests on the emulator.

## Left to the builder

- Exact Canvas art shapes and colours (must use palette, work in dark mode).
- Placement of create actions (footer vs per section) as long as it's one placement.
- Whether `TermsAcceptanceStore` is a new class or part of `AccountBindingStore`.
- Exact wording of info/education copy (short, plain, Title Case titles).
