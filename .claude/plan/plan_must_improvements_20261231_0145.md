# Plan: backlog "Must improvements" (checked tasks)

Status: DRAFT, waiting on answers to the questions in section 3 and approval of the approaches.
Execution once approved: code everything first, then one combined review and test run (user preference, 2026-12-31).

Source: `docs/backlogs.md`, the checked items under **Must improvements** (Ledger switcher/selector screen) and **Application name change**. The `[✓]` item under common improvements (Personal ledger account link, Part 1) is already done and not part of this plan.

## 1. Project context found

### A. Ledger switcher
- **Switcher button.** `MainScaffold` already shows `LedgerSwitcherPill` in the `TopAppBar` `title` slot whenever there is an active ledger, so it sits at the left. It falls back to the `app_name` title only while `activeLedger == null` (the first load). So "always at the left" holds except during loading.
- **Create gating.** In `LedgerSwitcherScreenV1.CreateLedgerBottomBar`, the Create Shared / Create Trip button is enabled only when `syncEnabled`, with the `collab_sync_required_hint` text shown above it.
  - It does **not** look at whether a Firebase account is signed in. In a passcode or offline session, "Signed out · Working offline" is now possible, and enabling sync then fails with "Not signed in".
  - It does not send the user to the guide. The `LedgerTypeInfoScreen` pager ("Learn more", pages 0 Personal, 1 Shared, 2 Trip, with Enable sync) exists, but it is only reachable from the section "Learn more" links.

### B. App name change to "Wallet@Ease"
"WalletIQ" appears in several places.

| Area | Where | Risk |
|---|---|---|
| Display name | `app_name` in `res/values` and `res/debug` ("WalletIQ Dev") | Low |
| Wordmark | splash and sign-in hero (`BrandFont`), `ic_wallet_mark.xml` | Low (visual) |
| Kotlin package and namespace | `com.app.walletiq`: 86 main files plus test and androidTest; `namespace` and `applicationId` in `app/build.gradle.kts` | High churn |
| applicationId | `com.app.walletiq` and `.dev` | **Very high.** On Play it is a new app. Firebase needs a new Android app, a new `google-services.json` and new SHA registration. Existing installs are not upgraded: their local data, binding and passcode stay behind in the old app. |
| Class and theme names | `WalletIQApplication`, `Theme.WalletIQ*`, `WalletIQTheme`, log tag `"WalletIQ"` | Medium churn, no data risk |
| Persisted data | Backup file prefix `walletiq_…` (`BackupFileName`); backup JSON `meta.app = "WalletIQ"` (`BackupExtras`) | **Data.** Restore and verify must keep accepting old backups. |
| Firebase project | `.firebaserc` `walletiq-46bf4`; Firestore paths have no app name | The project id can't be renamed. Keep it. |
| Docs and store | README, CLAUDE.md, `docs/**`, `docs/store`, `distribution/release-notes.txt`, `THIRD_PARTY_NOTICES.md`, `settings.gradle.kts` (rootProject.name), `firestore-tests/package.json` | Low |
| Legal pages | bundled HTML assets (Terms and Privacy) name the app | Changing them means bumping `LegalDocuments.VERSION`, so everyone accepts again |

## 2. Proposed approaches

### A. Ledger switcher: create gating

**A1. Gate on the sign-in state, and use the guide as the warning (recommended).**
- Pass `signedIn` (Firebase user present) to `LedgerSwitcherScreenV1`, next to `syncEnabled`.
- When the user is not signed in, or sync is off, the Create button stays tappable. Tapping it shows a short warning dialog: "Shared ledgers and trips need an online account" (signed out) or "…need Online sync" (sync off). The dialog has a **Learn more** button that opens `LedgerTypeInfoScreen` on the matching page (1 Shared or 2 Trip), and Cancel.
- On that guide page, when signed out, show "Sign in to sync", which locks the app (the same path as Settings), instead of the Enable sync button, which would fail.
- Benefits: one clear path, reuses the guide, no dead disabled button.
- Trade-off: one extra tap before the guide.

**A2. Keep the button disabled, add an inline "Learn more" link under the hint.**
- Smallest change. A disabled button gives no feedback when tapped, which is the issue the backlog raises.

**A3. Open the guide straight from the Create tap, with no dialog.**
- Fewest taps.
- Trade-off: the user never sees why, and lands on a guide unexpectedly.

Switcher pill: show the pill as a loading placeholder in place of the app name while `activeLedger == null`, so the left slot is always the switcher (small change in `MainScaffold`).

### B. App name

**B1. Display rename plus a namespace-only code move; keep `applicationId` (recommended).**
- Change:
  - `app_name` becomes "Wallet@Ease" and "Wallet@Ease Dev".
  - Wordmark, store listing text and assets, README and docs.
  - New backup prefix `walletatease_…` and `meta.app = "Wallet@Ease"`, while restore still accepts `walletiq_…` and `"WalletIQ"`.
  - Optionally move `namespace` and the Kotlin package to `com.sparkwave.walletatease`.
- Keep `applicationId = com.app.walletiq`.
- Benefits:
  - Same Play listing.
  - Existing installs upgrade in place and keep their data, binding and passcode.
  - No Firebase re-registration.
  - Play shows only the label, never the id.
- Trade-off: the visible package id stays `com.app.walletiq`.
- Note: `namespace` only decides the `R`/`BuildConfig` package. Changing it alone is a cheap "rename" in code. A full Kotlin package move is about 150 files of churn for cosmetic value.

**B2. Full rename: new applicationId `com.sparkwave.walletatease`, plus package and Firebase.**
- What it takes:
  - A new Firebase Android app and `google-services.json` for both build types. You would provide these; I may not edit them.
  - SHA-1 and SHA-256 registration.
  - A new Play app.
  - Testers reinstall.
- Old installs keep their data only through backup and restore, or through cloud sync.
- Only worth it if the app has never been published under `com.app.walletiq`. If it hasn't been published (for example, internal App Distribution only), this is the cleanest point to do it.

**B3. Display-only rename.**
- Only labels, wordmark, store text and docs change. Package, namespace, backup prefix and log tags stay as they are.
- Smallest risk. Internal names keep saying WalletIQ.

## 3. Questions for you

1. **applicationId:** has `com.app.walletiq` been published on the Play Console (any track, including internal testing)?
   - If yes, I recommend B1 (keep the id).
   - If no and you want the new id, go with B2. You would need to supply the new `google-services.json` files and register the SHAs.
2. **Package/namespace:** with B1, should I move the Kotlin package and namespace to `com.sparkwave.walletatease`, or leave the code package as `com.app.walletiq`? Is `com.sparkwave.walletatease` the final id, or do you prefer, for example, `com.sparkwave.walletease`? An `@` can't appear in ids.
3. **Internal names:** rename `WalletIQApplication`, `WalletIQTheme`, `Theme.WalletIQ*` and the `"WalletIQ"` log tag too, or keep them (no user impact)?
4. **Backups:** use the new file prefix `walletatease_…` and `meta.app = "Wallet@Ease"`, while still restoring old `walletiq_…` and `"WalletIQ"` backups? (Recommended: yes.)
5. **Legal pages:** update the bundled Terms and Privacy text to the new name? That bumps `LegalDocuments.VERSION`, so every user re-accepts once.
6. **Store assets:** should I regenerate the screenshots (tall-frame pipeline) and the feature graphic with the new wordmark? Is there a new logo or icon, or does the current mark stay?
7. **Switcher gating:** A1 (warning dialog with Learn more), A2 or A3? And with sync off but signed in, should the dialog offer **Enable sync** directly, as well as Learn more?

## 4. Task breakdown (after approval, based on A1 + B1)
1. Switcher: add `signedIn` to `LedgerSwitcherScreenV1`, add the create-warning dialog (strings), add Learn more opening the guide on page 1 or 2, add the "Sign in to sync" variant on the guide, and add the pill placeholder in `MainScaffold`.
   - Unit and Compose tests: `LedgerSwitcherV1InteractionTest`, `LedgerTypeInfoScreenTest`.
2. Rename (display):
   - `app_name` in both build types, the wordmark, and strings that name the app.
   - `TitleCaseStringsTest` and screenshot tests updated.
3. Backup naming:
   - `BackupFileName` gets the new prefix; `BackupExtras.app` gets the new name.
   - `BackupVerifier` and restore accept both old and new values.
   - `BackupFileNameTest` and `BackupVerifierTest`.
   - Read the `walletiq-backup-restore` skill first.
4. Namespace and package move, if approved in Q2: `namespace`, the Kotlin package, `AndroidManifest`, `TrackerTestRunner`, and the Hilt test runner config in `build.gradle.kts`.
5. Docs and store: README, CLAUDE.md, `docs/design/**`, `docs/deployment.md`, `docs/store` text and assets, `distribution/release-notes.txt`, and `backlogs.md` ticks.
6. One combined review, then the full test run: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`.

## 5. Out of scope
- The Firebase project id (`walletiq-46bf4`) and the Firestore paths stay as they are.
- `google-services*.json`: never edited by me.
- Room schema: no change.

## 6. Decisions (user, 2026-12-31 01:54)

| # | Decision |
|---|---|
| Rename | **B2**: new applicationId `com.sparkwave.walletatease` (debug `com.sparkwave.walletatease.dev`), new Firebase Android apps, new SHA registration. |
| Code names | **Full code rename**: Kotlin package + namespace `com.sparkwave.walletatease`, `WalletIQApplication`, `WalletIQTheme`, `Theme.WalletIQ*`, log tag. |
| Backups | New prefix `walletatease_…` and `meta.app = "Wallet@Ease"`; restore keeps accepting `walletiq_…` / `"WalletIQ"` (assumed from the recommendation; B2 makes it more important, since old installs move over only through backup/restore or sync). |
| Legal | Update Terms and Privacy to the new name; bump `LegalDocuments.VERSION` (everyone re-accepts once). |
| Switcher | **A1** with "Enable sync" in the dialog when signed in and sync is off; signed out → guide shows "Sign in to sync". Pill placeholder while `activeLedger == null`. |
| Open | Q6 store assets/new logo — not answered; default: keep the current mark, regenerate screenshots later. Final id spelling `com.sparkwave.walletatease` assumed. |

### Prerequisites before the rename can build (user, in the Firebase console)
1. In project `walletiq-46bf4`, add Android apps `com.sparkwave.walletatease.dev` and `com.sparkwave.walletatease`.
2. Register SHA-1 + SHA-256 (from `./gradlew signingReport`) on each app; add Play app-signing key SHAs later.
3. Download both `google-services.json` files and place them at `app/src/debug/` and `app/src/release/` (Claude must not create or edit them). Until then the build fails (`No matching client found for package name`).
4. Old installs (`com.app.walletiq.dev` on the phone) are a different app: move data with a JSON backup → restore, or by signing in with sync on.

### Execution order
1. Commit the current uncommitted work first (separate permission), so the package move is a clean, reviewable diff.
2. Batch A (sonnet): switcher gating A1 + pill placeholder + tests.
3. Batch B (opus): package/namespace/class rename (git mv to keep history), applicationId, app_name, wordmark, backup prefix with legacy accept, legal text + VERSION bump, docs/README/CLAUDE.md/store text.
4. One combined review + `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` + targeted instrumented tests on `emulator-5554` only.

- [ ] Plan approved (with the order above)

**Update 02:03 (user):** the app is not published on Play (Firebase QA only), so `applicationId` changes to `com.sparkwave.walletatease` (debug `.dev`) in this batch, not later. The build after the flip needs the new `google-services.json` files; the final checklist lists the Firebase/SHA steps.
