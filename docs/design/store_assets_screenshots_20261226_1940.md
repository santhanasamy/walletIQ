# Play Store Assets and Flow Screenshots

Status: draft for approval, 2026-12-26. Extends Task 9 (steps 6-11) of `.claude/plan/plan_backlog_batch_impl_20261226_1430.md`.

## Intent

- Publish-ready Google Play listing artwork that explains what the app does at a glance: captioned marketing screenshots, a feature graphic and the icon.
- Real screenshots of the main flows, embedded in the topic design docs so a reader sees each flow next to its description.

## Goals

- 6 captioned Play screenshots, 1080×1920 PNG, in this order (user decision):
  1. Home overview
  2. Budgets
  3. Reports
  4. Calendar
  5. Trips with splits and settle-up
  6. Shared ledgers and sync
- `feature_graphic_1024x500.png` and `icon_512.png`.
- `docs/store/listing.md`: title, short and full description, data-safety answers, asset list (as Task 9 step 9).
- Raw flow screenshots in `docs/images/`, linked from the matching topic doc.
- README screenshots table (Task 9 step 10).

## Non-goals and anti-goals

- No real Pixel device mockup images or third-party frame assets (licensing).
- No personal data in any image: demo data only, every image checked before saving.
- No marketing code in the app's main source set.
- No change to app behaviour.

## Approaches

| Approach | Trade-off | Decision |
|---|---|---|
| **A. HTML/CSS templates rendered by headless Chrome (Playwright)** | Fast iteration on copy and colour, reproducible, nothing to install. The frame is a CSS shape and the fonts are not the app's own. | **Chosen (user)** |
| B. Compose artwork in `StoreArtworkCapture` | Exactly on brand, but every change needs a rebuild, an install and a pull. Adds marketing code to test sources. | Rejected |
| C. Python + Pillow | Needs installing, rougher text and frames, no advantage over A. | Rejected |

The 512 icon still comes from the launcher artwork through `StoreArtworkCapture` (plan Task 9 step 7) so it matches the real icon exactly. The feature graphic moves to the HTML pipeline so it matches the screenshots' style.

## Design

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["CAPTURE : Emulator"]
        direction TB
        C1["`**Instrumented run**
before capture (uninstalls)`"] --> C2["`**Sign in + sync on**
user at emulator`"] --> C3["`**Load demo data**
Settings, debug only`"] --> C4["`**adb screencap**
1080×1920`"]
    end
    subgraph S2["RAW : docs/images"]
        direction TB
        R1["`**Flow screenshots**
one per screen`"]
    end
    subgraph S3["COMPOSE : docs/store/src"]
        direction TB
        T1["`**HTML templates**
headline + frame`"] --> T2["`**render.mjs**
Playwright`"]
    end
    subgraph S4["OUTPUT"]
        direction TB
        O1["`**Store screenshots**
6 captioned PNGs`"]
        O2["`**Feature graphic**
1024×500`"]
        O3["`**Topic docs + README**
image links`"]
    end
    S1 --> S2 --> S3 --> S4
    classDef cap fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef raw fill:#eeeeee,stroke:#616161,color:#212121
    classDef comp fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef out fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class C1,C2,C3,C4 cap
    class R1 raw
    class T1,T2 comp
    class O1,O2,O3 out
```

### Capture

- Account (user decision): a fresh demo account with a demo display name, created by the user. No real account is signed in, so nothing needs redacting and no real ledgers sync down. Prerequisite before capture.
- Order: instrumented suite first (it uninstalls the app), then sign-in, sync on, Load demo data, then captures.
- `adb shell wm size 1080x1920` during capture, `wm size reset` after.
- Light theme, default palette (builder's call; a dark variant is out of scope).
- Status bar: `adb shell settings put global sysui_demo_allowed 1` plus demo-mode clock 12:00, full battery, full signal, no notifications, so shots look clean. Exit demo mode after.

### Flow screenshot catalogue (`docs/images/`)

| File | Screen / flow step | Linked from |
|---|---|---|
| `signin.png` | Sign-in choice | `auth.md` (exists) |
| `signin_passcode.png` | Passcode unlock | `auth.md` |
| `terms_acceptance.png` | Terms gate | `auth.md`, `security.md` |
| `home.png` | Home | `README.md` (exists) |
| `add_transaction.png` | New transaction editor | `budgets_categories.md` |
| `transactions.png` | Transactions with range chips | `backup_restore.md` (exists) |
| `export_confirm.png` | Filtered CSV export confirm | `backup_restore.md` |
| `calendar_expanded.png`, `calendar_collapsed.png` | Calendar | `README.md` |
| `reports.png` | Reports | `budgets_categories.md` |
| `budget.png` | Budget tab | `budgets_categories.md` (exists) |
| `set_budget.png` | Set budget dialog | `budgets_categories.md` |
| `recurring.png` | Recurring payments | `budgets_categories.md` |
| `switch_ledger.png` | Switch Ledger sheet | `ledgers.md` (exists) |
| `ledger_details.png` | Ledger Details | `ledgers.md` |
| `new_trip.png` | New trip with participants | `trips.md` |
| `trip_details.png` | Trip details, balances | `trips.md` (exists) |
| `settle_up.png` | Settle up | `trips.md` |
| `settings.png` | Settings main | `security.md`, `sync.md` (exist) |
| `connected_accounts.png` | Connected accounts / sync | `sync.md` |
| `backup.png` | Backup and restore section | `backup_restore.md` |

- Each topic doc gets its images under its existing `### Screens` area (or a new `### Screens` heading at the end of HLD), each with a one-line caption.
- A screen that the demo data cannot reach cleanly is dropped and listed in the hand-off, not faked.
- Debug build artefacts (builder's call): the Settings shot shows the top of the main page. The debug-only "Load demo data" section sits below Legal and stays out of frame. No app code changes to hide it.

### Captioned Play screenshots (`docs/store/`)

- `src/store.css`, `src/shot.html` (one template, query/JSON driven), `src/feature.html`, `src/shots.json` (headline, sub-line, source image per shot), `src/render.mjs`.
- Layout per 1080×1920 canvas: brand gradient background from the default palette; headline (2 lines max) and one sub-line in the top ~25%; phone frame (rounded rect, bezel, punch-hole) holding the raw screenshot, scaled to fit the rest.
- Fonts: system font stack, no network fetches (rendered offline).
- Output: `docs/store/screenshots/01_home.png` … `06_shared_sync.png`, `docs/store/feature_graphic_1024x500.png`.
- Proposed headlines (editable in `shots.json`):
  1. "See your month at a glance"
  2. "Budgets that keep you on track"
  3. "Know where your money goes"
  4. "Every day, every expense"
  5. "Split trips, settle up fairly"
  6. "Share a ledger, sync everywhere"
- Tooling (builder's call): `docs/store/src/package.json` with `playwright-core` pinned to `1.67.0-alpha-2026-12-17`, the version that matches the cached `chromium-1248` browser, so no browser download is needed. `docs/store/src/node_modules/` is added to `.gitignore`. One `npm install` in `docs/store/src`.
- Run: `node docs/store/src/render.mjs`. Check sizes with `sips`.

### Listing and README

As Task 9 steps 9-10 of the plan, plus `listing.md` lists the 6 captioned screenshots and their headlines.

## Constraints

- Play: screenshots 16:9 or 9:16, min side ≥320 px, long side ≤2× short side; feature graphic exactly 1024×500 PNG/JPEG; icon 512×512 32-bit PNG.
- Needs the user at the emulator once (sign in, turn sync on).
- Commit only with permission, separately from push.

## Left to the builder

- Exact gradient stops, frame proportions and type sizes.
- Captions under the doc images.
- Which demo month day is "today" in shots (whatever the seeder produces).
