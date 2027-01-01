# Feature Toggles

Part of the [Wallet@Ease design](README.md).

## HLD

### Purpose

Feature toggles control optional or experimental features. Definitions live in `assets/feature_toggles.json` and user overrides are stored in SharedPreferences. The first toggle controls Switch Ledger V1: when off, the existing sheet shows; when on, a full-screen page opens instead.

## LLD

### Architecture

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph CFG["CONFIGURATION"]
        direction TB
        C1["`**feature_toggles.json**
        key, default, title, desc`"]
        C2["`**Overrides**
        SharedPreferences`"]
        C1 ~~~ C2
    end
    subgraph SVC["SERVICE"]
        direction TB
        S1["`**FeatureToggles**
        StateFlow of toggles`"]
        S2["`**isEnabled, set**
        query and override`"]
        S1 --> S2
    end
    subgraph UI["UI"]
        direction TB
        U1["`**App Toggles page**
        Settings page 9`"]
        U2["`**Feature UI**
        queries isEnabled`"]
        U1 ~~~ U2
    end
    CFG --> SVC
    SVC --> UI
    classDef cfg fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef svc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef ui fill:#fff3e0,stroke:#e65100,color:#bf360c
    class C1,C2 cfg
    class S1,S2 svc
    class U1,U2 ui
    style CFG stroke:#1565c0
    style SVC stroke:#616161
    style UI stroke:#e65100
```

### Classes and files

| Class or function | File | Role |
|---|---|---|
| `FeatureToggles` | `core/featuretoggle/FeatureToggles.kt` | Interface: `StateFlow<List<FeatureToggle>>`, `isEnabled`, `set`, `reset`, `resetAll` |
| `FeatureToggleKeys` | same | Constants for each toggle key |
| `LocalFeatureToggles` | `core/featuretoggle/LocalFeatureToggles.kt` | Implementation: parses JSON, reads/writes `feature_toggles` SharedPreferences |
| `FeatureToggle` | `core/featuretoggle/FeatureToggle.kt` | Data model: key, title, description, default, enabled, overridden |
| `FeatureTogglesViewModel` | `feature/settings/apptoggles/FeatureTogglesViewModel.kt` | Exposes `toggles` flow and delegates `set`/`resetAll` |
| `AppTogglesScreen` | `feature/settings/apptoggles/AppTogglesScreen.kt` | Settings page 9: switch rows, "Changed" chips, "Reset all" button |
| binding | `di/DataModule.kt` | Provides `LocalFeatureToggles` as singleton, reads asset via `AssetManager`, binds as `FeatureToggles` |

### JSON schema

```json
{
  "toggles": [
    {
      "key": "ledger_switcher_fullscreen_v1",
      "default": true,
      "title": "Full-screen ledger switcher (V1)",
      "description": "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide."
    }
  ]
}
```

- **Keys** (use `FeatureToggleKeys` constants):
  - `ledger_switcher_fullscreen_v1` (default on: Switch Ledger opens full screen; off: the bottom sheet)
  - `onboarding_figma_style` (default on: onboarding uses the Figma prototype colours; off: the app theme)
  - `account_link_notice` (default on: shows the account-link notice S1 and first-sync confirmation S4; off: hides both but keeps the status line S2 and Ledger Details row S3)
- **default**: the out-of-box value
- **title** and **description**: English only, displayed in App Toggles page
- Parsing uses `kotlinx-serialization` with `ignoreUnknownKeys`
- Malformed or missing JSON gives an empty list (no crash), logged as a warning

### Overrides

- Stored in `SharedPreferences` file `feature_toggles`, one boolean per key
- `set(key, enabled)` writes the override and updates the flow
- `reset(key)` removes the key, reverting to the default
- `resetAll()` clears the prefs file
- An unknown key returns `false` from `isEnabled(key)`

### App Toggles page

- **Location:** Settings → Developer Settings → "App Toggles" (page 9). Developer Settings shows only in the QA (debug) build, so release builds have no App Toggles entry and run on the JSON defaults
- Each toggle is a switch row with:
  - title and description from the JSON
  - "Changed" chip when `overridden == true`
  - switch state from `enabled`
- "Reset all" tonal button is enabled when any toggle is overridden
- Empty state shows `settings_app_toggles_empty`

### How to add a toggle

1. Add a new entry to `assets/feature_toggles.json` with a unique key, default, title and description
2. Add the key as a constant in `FeatureToggleKeys`
3. Query `featureToggles.isEnabled(FeatureToggleKeys.YOUR_KEY)` where the UI branches
4. Collect `toggles` flow or use `isEnabled` directly (a boolean read, not reactive)

### Remote provider seam

The `FeatureToggles` interface is the seam. A future remote provider (LaunchDarkly, Firebase Remote Config) would:
- implement the same interface
- fetch definitions remotely instead of parsing the asset
- keep overrides in the same prefs file or respect remote precedence
- swap the Hilt binding

The interface and the page stay unchanged.

### Invariants

- JSON definitions are immutable at runtime; only user overrides change
- An unknown key is always off
- A toggle with no override reads its default
- The `toggles` flow updates on every `set`/`reset`/`resetAll`

### Tests

- Unit: `LocalFeatureTogglesTest` (parse, defaults, set, reset, resetAll, unknown key, malformed JSON, missing JSON, real asset reads correctly), `FeatureTogglesViewModelTest`
- Future Compose UI tests: switch interaction, "Changed" chip visibility, "Reset all" enabled state
