# Ledger Switcher V1 + App Toggles: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development.
> **User's cadence:** build the UI tasks (1–2), then **stop for the user's UI review**
> (screenshots), then build the non-UI tasks (3–5). Tests, the whole-change review and the docs
> come last (Task 6). Steps use `- [ ]`.

**Goal:** Add a full-screen Switch Ledger V1 with an ⓘ ledger-type pager, selected by a
JSON-defined feature toggle that the user can flip in Settings → Preferences → App Toggles.

**Architecture:**
- UI composables stay pure: values in, callbacks out.
- Toggles: an asset JSON holds the definitions and SharedPreferences holds the overrides, behind
  a `FeatureToggles` interface bound in Hilt.
- `MainRoute` reads the toggle and renders V1 full screen in place of the existing sheet.

**Tech stack:** Kotlin, Compose M3, Hilt, kotlinx-serialization, SharedPreferences, JUnit,
Compose UI tests.

**Spec:** `.claude/plan/plan_ledger_switcher_v1_design_20261227_2305.md`

## Global constraints
- Behaviour is identical to the sheet:
  - select a ledger
  - owner: Edit, plus Delete for non-personal ledgers
  - member: Details / Leave
  - New shared ledger, New trip
  - create disabled while sync is off, with `collab_sync_required_hint`
  - the same confirm dialogs
- Don't change `LedgerSwitcherSheet` / `LedgerSwitcherContent`. Only make the private helpers
  `LedgerActionDialogs` and `LedgerMenuItem` `internal`.
- Strings go in `strings.xml` as `<area>_<purpose>` (`ledger_v1_*`, `ledger_info_*`,
  `settings_app_toggles*`). Titles use Title Case and are added to `TitleCaseStringsTest`.
- `.kt` files: UTF-8 with BOM and CRLF (match neighbours). Use real characters (`ⓘ`, `·`, `›`),
  never escaped ones.
- Previews go at the bottom of each UI file, light and dark.
- Call `ScreenContent` at most once per screen; don't nest it.
- Content width is at most 720dp on tablets, like the other full-screen pages.
- No commits or pushes without the user's explicit separate permission. There are no commit
  steps.

## Review focus
1. **Long ledger names / many ledgers (30+):** names ellipsize, the list scrolls, and the create
   tiles stay reachable.
2. **A trip without dates or currency:** the meta line omits the missing parts without leaving
   a dangling `·`.
3. **Malformed or missing `feature_toggles.json`:** the app starts and every toggle is off.
4. **Toggle flipped while the switcher is open:** no crash. The new mode applies the next time
   it opens.
5. **Back while V1 is open:** V1 closes and the app stays on the current tab; back doesn't leave
   the app.

---

### Task 1: Switch Ledger V1 screen and info pager (UI only)

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/main/ledgerswitcher/LedgerSwitcherScreenV1.kt`
- Create: `app/src/main/java/com/app/walletiq/feature/main/ledgerswitcher/LedgerTypeInfoPager.kt`
- Create: `app/src/main/java/com/app/walletiq/feature/main/ledgerswitcher/LedgerMeta.kt`
  (pure formatting helpers)
- Modify: `app/src/main/java/com/app/walletiq/feature/main/LedgerSwitcher.kt` (make
  `LedgerActionDialogs` and `LedgerMenuItem` `internal`; nothing else)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/app/walletiq/LedgerMetaTest.kt`
- Test: `app/src/androidTest/java/com/app/walletiq/LedgerSwitcherV1ScreenshotTest.kt`
  (captures review PNGs)

**Interfaces:**
- Produces:
  ```kotlin
  @Composable internal fun LedgerSwitcherScreenV1(
      ledgers: List<LedgerInfo>, activeLedgerId: String, syncEnabled: Boolean, currentUid: String,
      onBack: () -> Unit, onSelect: (String) -> Unit,
      onCreateSharedLedger: () -> Unit, onCreateTrip: () -> Unit,
      onOpenDetails: (LedgerInfo) -> Unit, onDeleteLedger: (String) -> Unit, onLeaveLedger: (String) -> Unit,
      modifier: Modifier = Modifier)
  @Composable internal fun LedgerTypeInfoSheet(onDismiss: () -> Unit, initialPage: Int = 0)
  internal fun activeMemberCount(ledger: LedgerInfo): Int
  internal fun memberInitials(ledger: LedgerInfo, max: Int = 3): List<String>
  // Trip "12 Mar – 18 Mar 2027 · USD"; skips missing parts; null when nothing to show
  internal fun tripMetaLine(ledger: LedgerInfo, locale: Locale = Locale.getDefault()): String?
  ```

**What it shows (from the spec):**
- **Top bar:** back, title "Ledgers" (`ledger_v1_title`), ⓘ action
  (`ledger_info_open` content description).
- **Hero "current ledger" card:**
  - emoji tile
  - name
  - type chip (Personal / Shared / Trip)
  - role chip (Owner / Member, via `isLedgerOwner`)
  - members count with a stack of initials avatars
  - for trips, `tripMetaLine`
  - a soft gradient from `primaryContainer`
- **Sections:** Personal, Shared and Trips, each header with a count. Each row is a card with:
  - the emoji tile and name
  - one meta line: role · members, or the trip meta
  - an Archived badge if `archived`
  - an active check pill
  - the existing ⋯ menu, with the same items and rules as `LedgerRow` in `LedgerSwitcher.kt`
- **Empty Shared or Trips section:** a compact card with `SharedLedgerArt` / `TripLedgerArt`
  and the `ledger_shared_edu_*` / `ledger_trips_edu_*` strings.
- **Bottom:** two tonal tiles, New shared ledger and New trip. Sync off disables both and shows
  one banner with `collab_sync_required_hint`.
- **Selecting a row:** calls `onSelect(id)` and then `onBack()`. Create and Details also call
  `onBack()` first, matching how the sheet dismisses.
- **Pager:** a `ModalBottomSheet` around a `HorizontalPager` of 3 pages, with page dots and a
  Next / Done button. Each page has art, a title, a summary and 3 bullets:
  - **Personal:** private to you; works offline; can't be shared or deleted.
  - **Shared:** invite people by email; everyone sees and adds; needs cloud sync.
  - **Trip:** dates, participants and a budget; split expenses and settle up; needs cloud sync.

**Steps:**
- [ ] **Step 1: Write the failing `LedgerMetaTest`.**
  - `tripMetaLine` with both dates and currency gives `"12 Mar – 18 Mar 2027 · USD"`
    (Locale.US).
  - With only a currency it gives `"USD"`.
  - With nothing it gives `null`.
  - `activeMemberCount` counts only `MemberStatus.ACTIVE`.
  - `memberInitials` takes the first letter of the display name, falling back to the email,
    upper-cased, at most `max`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.LedgerMetaTest"`.
  Expected: FAIL (unresolved references).
- [ ] **Step 3:** Implement `LedgerMeta.kt`, then the two composables, the strings and the
  previews:
  - light, dark, sync off with empty sections
  - a long name
  - the pager, one preview per page
- [ ] **Step 4:** Run the same test. Expected: PASS.
- [ ] **Step 5:** Write `LedgerSwitcherV1ScreenshotTest`, following the `captureScreenshot`
  pattern in `BudgetScreenshotTest.kt`. It renders `LedgerSwitcherScreenV1` with fixture data in
  `WalletIQTheme` and saves:
  - `ledger_v1_light.png` (personal, 2 shared, 1 trip with dates)
  - `ledger_v1_dark.png`
  - `ledger_v1_sync_off_empty.png`
  - `ledger_v1_info_p1.png`, `ledger_v1_info_p2.png`, `ledger_v1_info_p3.png`
- [ ] **Step 6:** Build and capture only on the emulator (this uninstalls the dev app there):
  - `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.LedgerSwitcherV1ScreenshotTest`
  - Then `adb -s emulator-5554 pull` the PNGs from the app's external files dir into
    `temp/ui_review/ledger_v1/`.
  - Expected: 6 PNGs, and the test XML shows 1+ tests run with 0 failures.

### Task 2: App Toggles page (UI only)

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/settings/apptoggles/AppTogglesScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: extend `LedgerSwitcherV1ScreenshotTest`, or create `AppTogglesScreenshotTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  // core/featuretoggle/FeatureToggle.kt is created here (model only), used by Task 3
  internal data class FeatureToggle(val key: String, val title: String, val description: String,
      val default: Boolean, val enabled: Boolean, val overridden: Boolean)
  @Composable internal fun AppTogglesScreen(toggles: List<FeatureToggle>,
      onToggle: (key: String, enabled: Boolean) -> Unit, onResetAll: () -> Unit,
      modifier: Modifier = Modifier)
  ```
- Page content: one `SettingsSwitchRow`-style row per toggle, with the title, the description,
  and a small "Changed" chip (`settings_app_toggles_changed`) when `overridden`. "Reset all"
  (`settings_app_toggles_reset_all`) is enabled only when any toggle is overridden. When there
  are no toggles, the page shows `settings_app_toggles_empty`.
- The page's header and back come from the existing Settings sub-page chrome, wired in Task 4.
  This task builds only the body.

**Steps:**
- [ ] **Step 1:** Create the `FeatureToggle` model, the `AppTogglesScreen` body, the strings
  (`settings_app_toggles` = "App Toggles") and previews: one toggle, a changed toggle, empty, and
  dark.
- [ ] **Step 2:** Capture `app_toggles_light.png` and `app_toggles_dark.png` the same way as
  Task 1 Step 6, into `temp/ui_review/app_toggles/`.

### ⏸ Checkpoint: user UI review
Show the user every PNG from `temp/ui_review/`. Apply their feedback by re-running Tasks 1–2 as
needed, and get their explicit confirmation before Task 3.

### Task 3: Feature toggle core (non-UI)

**Files:**
- Create: `app/src/main/assets/feature_toggles.json`
- Create: `app/src/main/java/com/app/walletiq/core/featuretoggle/FeatureToggles.kt`
  (interface + `FeatureToggleKeys`)
- Create: `app/src/main/java/com/app/walletiq/core/featuretoggle/LocalFeatureToggles.kt`
- Create: `app/src/main/java/com/app/walletiq/feature/settings/apptoggles/FeatureTogglesViewModel.kt`
- Modify: `app/src/main/java/com/app/walletiq/di/DataModule.kt` (bind)
- Test: `app/src/test/java/com/app/walletiq/LocalFeatureTogglesTest.kt`
- Test: `app/src/test/java/com/app/walletiq/FeatureTogglesViewModelTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  internal object FeatureToggleKeys { const val LEDGER_SWITCHER_FULLSCREEN_V1 = "ledger_switcher_fullscreen_v1" }
  internal interface FeatureToggles {
      val toggles: StateFlow<List<FeatureToggle>>
      fun isEnabled(key: String): Boolean
      fun set(key: String, enabled: Boolean)
      fun reset(key: String)
      fun resetAll()
  }
  // constructor takes the JSON text supplier and SharedPreferences, so it is JVM-testable
  internal class LocalFeatureToggles(json: () -> String?, prefs: SharedPreferences) : FeatureToggles
  ```
- JSON:
  ```json
  { "toggles": [ { "key": "ledger_switcher_fullscreen_v1", "default": false,
    "title": "Full-screen ledger switcher (V1)",
    "description": "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide." } ] }
  ```
- The prefs file is `feature_toggles`, keyed by the toggle key. `reset` removes the key.
- Parse with kotlinx-serialization and `ignoreUnknownKeys`. Malformed or missing JSON gives an
  empty list, and the error is logged.
- The Hilt provider reads `assets/feature_toggles.json` via `context.assets`, lazily.
- `FeatureTogglesViewModel(@Inject FeatureToggles)` exposes `toggles`, `set`, `resetAll`.

**Steps:**
- [ ] **Step 1: Write the failing tests.** Use a fake in-memory `SharedPreferences`; reuse one
  if the test sources already have it.
  - `parsesDefaults`: one toggle; `enabled == false`, `overridden == false`.
  - `setOverridesAndEmits`: `set(key, true)`, then `isEnabled` is true, `toggles.value[0]` has
    `overridden == true`, and the pref is stored.
  - `resetRestoresDefault`
  - `resetAllClearsEveryOverride`
  - `unknownKeyIsDisabled`: `isEnabled("nope") == false`.
  - `malformedJsonGivesEmptyList`, and `missingJsonGivesEmptyList` (`json = { null }`).
  - `realAssetParses`: read `feature_toggles.json` through the class loader (assets are a test
    resource dir) and expect `ledger_switcher_fullscreen_v1` with default false.
  - ViewModel: `set` delegates; `resetAll` delegates.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.LocalFeatureTogglesTest" --tests "com.app.walletiq.FeatureTogglesViewModelTest"`.
  Expected: FAIL.
- [ ] **Step 3:** Implement the JSON, interface, store, ViewModel and Hilt binding.
- [ ] **Step 4:** Run the same command. Expected: PASS.

### Task 4: Wiring (non-UI)

**Files:**
- Modify: `app/src/main/java/com/app/walletiq/feature/settings/sections/PreferencesSection.kt`
  (new `onAppToggles` row)
- Modify: `app/src/main/java/com/app/walletiq/feature/settings/SettingsScreen.kt`
  (`PAGE_APP_TOGGLES = 9`, title mapping, `when` branch rendering `AppTogglesScreen` with
  `hiltViewModel<FeatureTogglesViewModel>()`)
- Modify: `app/src/main/java/com/app/walletiq/feature/main/MainRoute.kt` and `MainScaffold.kt`
- Test: `app/src/androidTest/java/com/app/walletiq/LedgerSwitcherV1ScreenTest.kt`
- Test: `app/src/androidTest/java/com/app/walletiq/AppTogglesScreenTest.kt`

**Interfaces:**
- Consumes: `FeatureToggles` (Task 3), `LedgerSwitcherScreenV1` (Task 1), `AppTogglesScreen`
  (Task 2).
- **MainRoute:**
  - Collect the toggle from `FeatureTogglesViewModel.toggles` and derive
    `useFullScreenSwitcher`.
  - When `ledgerSwitcherVisible && useFullScreenSwitcher`, render `LedgerSwitcherScreenV1` as a
    full-screen branch in the same `if/else` chain as Ledger Details / Trip details, with the
    same callbacks the sheet receives in `MainScaffold`.
  - Pass `showLedgerSwitcher = ledgerSwitcherVisible && !useFullScreenSwitcher` to
    `MainScaffold`.
  - Add `ledgerSwitcherVisible && useFullScreenSwitcher` to the `BackHandler` condition, so Back
    closes V1 (Review focus 5).

**Steps:**
- [ ] **Step 1:** Write the Compose tests.
  - **V1:**
    - tapping a row calls `onSelect` with its id, then `onBack`
    - an owner's ⋯ menu shows Edit and Delete; a member's shows Details and Leave
    - with sync off, both create tiles are disabled
    - ⓘ opens the pager, and swiping reaches page 3
    - 30 ledgers scroll to the create tiles (Review focus 1)
  - **App Toggles:**
    - the switch calls `onToggle(key, true)`
    - the "Changed" chip shows when overridden
    - Reset all is disabled when nothing is overridden
- [ ] **Step 2:** Implement the wiring.
- [ ] **Step 3:** Run `./gradlew :app:assembleDebug :app:compileDebugAndroidTestKotlin`.
  Expected: BUILD SUCCESSFUL.

### Task 5: Docs
- [ ] Update these:
  - `docs/design/ledgers.md`: V1 next to the sheet, and the toggle.
  - `docs/design/README.md`: `core/featuretoggle`, Settings page 9, and a link to the new doc.
  - New `docs/design/feature_toggles.md`: JSON schema, overrides, how to add a toggle, and the
    future remote-provider seam. Any Mermaid follows the user's Mermaid rules (the init line,
    LR subgraphs) and is parse-validated.
  - The CLAUDE.md Settings page list: add 9 App Toggles.

### Task 6: Tests, review and final verification (the "one stretch at the end")
- [ ] Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: everything passes
  except the known pre-existing `LegalDocumentsTest.urlsPointAtBundledAssets`. Report the
  counts.
- [ ] Run `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.LedgerSwitcherV1ScreenTest,com.app.walletiq.AppTogglesScreenTest`,
  then read `app/build/outputs/androidTest-results/connected/**/*.xml`. Expected: tests run > 0,
  failures = 0.
- [ ] Run one whole-change code review (fresh reviewer), fix the findings, and re-run both
  commands above.
- [ ] Hand off to the user with the results. Ask separately for permission to commit, then to
  push.
