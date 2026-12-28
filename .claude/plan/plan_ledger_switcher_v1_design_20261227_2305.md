# Ledger Switcher V1 (full screen) + App Toggles — design and plan

Date: 2026-12-27 · Status: awaiting approval

## Intent
The current Switch Ledger bottom sheet works but looks basic. Add a second, full-screen
**Switch Ledger V1** that looks clean, modern and professional and shows more detail per ledger.
Keep the current sheet unchanged. A feature toggle picks which one the app shows.

The toggle is the first one in a small **App Toggles** system. Toggles are defined in a JSON config
file and can be turned on or off in **Settings → Preferences → App Toggles**. It is built to be
swapped for a remote provider (something like LaunchDarkly) later.

## Goals
- V1 full-screen switcher with the same behaviour as the sheet: select, Edit/Delete (owner),
  Details/Leave (member), New shared ledger, New trip, sync-off lock with its hint, and the same
  confirm dialogs.
- An info (ⓘ) icon opens a swipeable pager with one page per type: Personal, Shared, Trip.
- Toggle definitions in `assets/feature_toggles.json`, with local on/off overrides.
- The App Toggles page is full screen and has one switch per toggle.

## Non-goals and anti-goals
- No change to ledger behaviour, the data layer, sync or the Room schema.
- No BuildConfig flag and no remote provider yet.
- Don't edit the old sheet (`LedgerSwitcherSheet`/`LedgerSwitcherContent`), apart from moving
  shared private helpers to `internal` so V1 can reuse them.
- Failure even if it works: V1 behaves differently from the sheet, or one toggle's state leaks
  into unrelated settings.

## Approaches considered

**Toggle storage**
1. **JSON asset for definitions + SharedPreferences for overrides, behind a `FeatureToggles`
   interface (picked).** It matches how the app already stores prefs and the category catalog.
   A remote provider can later implement the same interface.
2. JSON + DataStore overrides. Async-only reads make the first frame awkward; not worth it for
   one flag.
3. XML `<bool>` resources. Read-only, needs a second store anyway, and is less natural to grow
   into a remote config.

**Switcher**
1. **New file with a new full-screen composable that takes the same callbacks (picked).** The old
   sheet stays untouched and the confirm dialogs are reused.
2. Restyle the shared `LedgerSwitcherContent` and wrap it in a full screen. That would change V0
   too, which the user ruled out.

## Design

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph CFG["CONFIG"]
        direction TB
        C1["`**feature_toggles.json**
        key, default, title, description`"]
        C2["`**Overrides**
        SharedPreferences feature_toggles`"]
    end
    subgraph SVC["SERVICE"]
        direction TB
        S1["`**FeatureToggles**
        state: StateFlow of toggles`"]
        S2["`**set / reset**
        write or clear override`"]
        S1 --> S2
    end
    subgraph UI["UI"]
        direction TB
        U1["`**App Toggles page**
        Settings page 9, switches`"]
        U2["`**MainRoute**
        flag on: V1 full screen`"]
        U3["`**Flag off**
        existing sheet`"]
    end
    CFG --> SVC
    SVC --> UI
```

### Feature toggles (`core/featuretoggle/`)
- `assets/feature_toggles.json` defines each toggle as `{ "key", "default", "title", "description" }`.
  The first one is `ledger_switcher_fullscreen_v1`, default `false`.
  - **My call:** title and description sit in the JSON (English) because it's a config file
    meant to grow remotely. Strings in the App Toggles page's own chrome go in `strings.xml`.
- `FeatureToggleKeys` holds the keys as constants.
- `FeatureToggles` interface: `val toggles: StateFlow<List<FeatureToggle>>`,
  `fun isEnabled(key): Boolean`, `fun set(key, enabled)`, `fun reset(key)`.
  - `FeatureToggle(key, title, description, default, enabled, overridden)`.
- `LocalFeatureToggles`, implemented by `FeatureTogglesStore`:
  - Parses the JSON once via `AssetManager`, through a `by lazy`-style load.
  - Keeps overrides in the SharedPreferences file `feature_toggles`.
  - A key missing from the JSON is off. A malformed JSON gives an empty list and no crash.
- Hilt binding in `di/DataModule.kt`.
- `FeatureTogglesViewModel` exposes `toggles` with `set` and `reset`.

### App Toggles page
- New row "App Toggles" in `PreferencesSection` (glyph: an existing switch/settings glyph). It
  opens Settings sub-page **9 (`PAGE_APP_TOGGLES`)** through the existing `openSettings(page)`.
  It shows in every build.
- Full screen with the standard Settings sub-page header. Each toggle is a `SettingsSwitchRow`
  with title and description, plus a small "Changed" marker when overridden. A "Reset all"
  text action sits in the header.

### Switch Ledger V1 (`feature/main/ledgerswitcher/LedgerSwitcherScreenV1.kt`)
- **Opening:** `MainRoute` reads the toggle. When it's on, the ledger pill renders V1 full screen
  (replacing the tabs, like Ledger Details) instead of the sheet. It uses the same
  `ledgerSwitcherVisible` state, and back closes it.
- **Top bar:** back arrow, title "Ledgers", ⓘ action.
- **Current ledger hero card:** large emoji tile, name, type chip, role chip (Owner / Member),
  member count with an initials avatar stack, and, for trips, dates and currency. The style is a
  soft tonal gradient from the palette's primary container.
- **Sections:** Personal, Shared and Trips, each with a header and a count. Each row is an
  elevated card:
  - emoji tile
  - name
  - one meta line: role · members, or dates · currency for trips
  - an Archived badge when it applies
  - a check pill when active
  - the existing ⋯ menu
- **Create actions:** two tonal tiles at the bottom, "New shared ledger" and "New trip". With
  sync off they're disabled and one banner explains why, reusing `collab_sync_required_hint`.
- **Empty sections:** a compact inline card that reuses `SharedLedgerArt` / `TripLedgerArt` and
  the existing edu strings.
- **Info pager:** `ModalBottomSheet` with a `HorizontalPager` of 3 pages and page dots.
  - Each page has art, a title, a 1-line summary and 3 short bullets (who sees it, sync needed,
    what's special).
  - Personal: private, works offline, can't be shared.
  - Shared: invite by email, everyone adds, needs sync.
  - Trip: dates, participants, split and settle up, needs sync.
  - New strings use the `ledger_info_*` names.
- **Shared helpers:** reuses `LedgerActionDialogs`, `LedgerMenuItem` and `isLedgerOwner`, made
  `internal` where needed.
- **Layout and theme:** dark mode and every palette supported. Content is limited to 720dp wide
  on tablets, the same as the other full-screen pages.
- **Previews:** light and dark, sync off, and the info pager.

### Left to the builder
Exact spacing, elevation and gradient values, the choice among existing `AppGlyph`s, and the
string wording, which must stay title case for titles and follow `<area>_<purpose>` names.

## Implementation plan (one stretch; review and tests at the end, per the user)
1. Feature toggles: JSON asset, model, interface, store, Hilt binding, ViewModel.
2. App Toggles page: Preferences row, `PAGE_APP_TOGGLES = 9`, page UI, strings.
3. V1 switcher screen, info pager, strings, previews.
4. Wiring: `MainRoute`/`MainScaffold` choose V1 or the sheet from the toggle; back handling.
5. Docs: `docs/design/ledgers.md` (V1 and the toggle), `docs/design/README.md` (page 9,
   `core/featuretoggle`), and a short new `docs/design/feature_toggles.md`.
6. **At the end:**
   - Tests:
     - Unit: JSON parse, defaults, override, reset, unknown key, malformed JSON, ViewModel.
     - Compose instrumented: V1 select/menu/create-disabled/info pager, and App Toggles switch.
     - `TitleCaseStringsTest` keys.
   - Full build and unit tests, plus an androidTest compile (a device run if an emulator is up).
   - One whole-change code review, then fixes.
   - No commit or push without your separate OK.
