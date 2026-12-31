# Retaking the Play Store screenshots

This guide covers how to retake the six Play Store screenshots on a real phone or an emulator and rebuild the listing art. The script and template details are in [`src/README.md`](src/README.md); the listing text is in [`listing.md`](listing.md).

## What's in this folder

| Path | What it is |
|---|---|
| `screenshots/01_home.png` … `06_shared_sync.png` | Final 1080×1920 Play screenshots with captions (the phone frame runs off the bottom) |
| `feature_graphic_1024x500.png` | Play feature graphic |
| `icon_512.png` | 512×512 store icon |
| `src/` | Capture script, HTML templates and render/check scripts |

The raw device captures go to `docs/images/`. `src/shots.json` maps each one to its final screenshot.

## Flow

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["1 : Prepare"]
        direction TB
        A1["`**Install build**
installDebug`"] --> A2["`**Load demo data**
Developer Settings`"]
    end
    subgraph S2["2 : Capture"]
        direction TB
        B1["`**capture.sh start**
gesture nav, clean status bar`"] --> B2["`**capture.sh shot**
six screens`"] --> B3["`**capture.sh end**
restore phone`"]
    end
    subgraph S3["3 : Build"]
        direction TB
        C1["`**Check privacy**
redact.mjs if needed`"] --> C2["`**node render.mjs**
captioned shots`"] --> C3["`**node check.mjs**
must pass`"]
    end
    S1 --> S2
    S2 --> S3
    classDef step fill:#E8F1FB,stroke:#3B6EA8,color:#1F3B5C
    class A1,A2,B1,B2,B3,C1,C2,C3 step
    style S1 stroke:#3B6EA8
    style S2 stroke:#3B6EA8
    style S3 stroke:#3B6EA8
```

## Before you start

- macOS with `adb` on the `PATH` (the scripts use `sips`).
- Node.js, and `npm install` run once in `docs/store/src`.
- A phone or emulator connected through adb (USB or wireless). Check with `adb devices -l`.

## 1. Prepare the app

From the repo root:

```bash
./gradlew :app:installDebug
```

1. Open **Wallet@Ease Dev** and sign in with the demo account.
2. Load the demo data from **Settings → Developer Settings**, so every screen has realistic content.
3. Close any banners or sync messages.

## 2. Turn on capture mode

```bash
cd docs/store/src
export ANDROID_SERIAL=<serial from adb devices -l>   # the script defaults to emulator-5554
./capture.sh start
```

`start` changes these settings, and `end` puts them back:

- gesture navigation, so the 3-button bar doesn't cover content
- a demo status bar: 12:00, full battery, full Wi-Fi, no mobile signal, no notifications

`start` doesn't change the screen size. Shots are taken at the phone's native size (for example 1080×2400), so the app isn't distorted on the device. The phone frame in the final art takes its shape from the image.

If `start` fails part way, it restores the phone and exits 1.

## 3. Take the six shots

Go to each screen on the phone, then run its command. The names must match the `source` entries in `src/shots.json`:

| # | Screen to show | Command | Final file |
|---|---|---|---|
| 1 | Home tab | `./capture.sh shot home` | `01_home.png` |
| 2 | Budget tab | `./capture.sh shot budget` | `02_budgets.png` |
| 3 | Reports tab | `./capture.sh shot reports` | `03_reports.png` |
| 4 | Calendar tab, expanded | `./capture.sh shot calendar_expanded` | `04_calendar.png` |
| 5 | Trip Home (a trip as the active ledger) | `./capture.sh shot trip_home` | `05_trips.png` |
| 6 | Switch Ledger sheet open | `./capture.sh shot switch_ledger` | `06_shared_sync.png` |

Each shot overwrites `docs/images/<name>.png`. A shot must be portrait, 1080 px wide and 1.7 to 2.3 times as tall as it is wide (1080×1920 and 1080×2400 both pass). Any other shot is deleted with an error that shows its size.

## 4. Restore the phone

```bash
./capture.sh end
```

`end` restores the navigation mode and status bar, and runs `wm size reset`, which also fixes a phone left at 1080×1920 by an older version of the script. If the screen still looks the wrong size, run `adb shell wm size reset`.

## 5. Check for private text

The captures come from a signed-in account. Open each new image in `docs/images/` and look for an email address or real name, especially in `switch_ledger.png`.

If you find one:

1. Measure the text's rectangle in pixels.
2. Add it to `src/redactions.json` as `{ "file": "../../images/<name>.png", "rects": [[x, y, w, h]] }`.
3. Run `node redact.mjs`, then view the image again to confirm nothing private is left.

## 6. Render and check

```bash
node render.mjs
node check.mjs
```

- `render.mjs` writes the six files in `screenshots/` and the feature graphic.
- `check.mjs` must exit 0. It confirms the sizes, that there's no alpha channel (Play rejects alpha), that every headline fits in 2 lines and that the render is fresh.
- Open each file in `screenshots/` and check it before you upload to Play Console.

To change a caption, edit `headline` or `sub` in `src/shots.json`, then render and check again.

## Real phones

The script works on a phone as well as an emulator. Two things are different:

- **Status bar:** Samsung One UI and some other skins ignore parts of demo mode, so the real clock, carrier or notification icons can still show. Look at the first shot before you take the rest. If it isn't clean, clear your notifications and turn on Do Not Disturb.
- **Navigation:** the phone must have the `com.android.internal.systemui.navbar.gestural` overlay, or `start` fails and restores the phone. To check:

  ```bash
  adb shell cmd overlay list | grep navbar
  ```

### Example: Samsung Galaxy S10 Lite over wireless adb

This is what a real phone looked like when checked on 2026-12-28.

| Check | Command | Result |
|---|---|---|
| Device | `adb devices -l` | `adb-<serial>-<id>._adb-tls-connect._tcp device product:r5que model:SM_G770U1` |
| Android | `adb shell getprop ro.build.version.release` | Android 13 (API 33), One UI 5.1 |
| Screen | `adb shell wm size` / `wm density` | 1080×2400, 420 dpi |
| Navigation | `adb shell cmd overlay list \| grep navbar` | 3-button is on; the `gestural` overlay is listed, so `start` can switch to it |
| Demo mode | `adb shell settings get global sysui_demo_allowed` | `0`; `start` sets it to `1`, and `end` puts it back |
| App | `adb shell pm list packages --user 0 \| grep walletatease` | `com.sparkwave.walletatease.dev` is installed |

For this phone:

- **Serial:** a wireless device's serial is the long `adb-…._adb-tls-connect._tcp` name, not `emulator-5554`. Copy the whole serial into `ANDROID_SERIAL`, in quotes:

  ```bash
  export ANDROID_SERIAL='adb-<serial>-<id>._adb-tls-connect._tcp'
  ./capture.sh start
  ```

- **Screen size:** shots are taken at the native 1080×2400. `start` doesn't resize the screen.
- **Work profile or Secure Folder:** if the phone has either one, `adb shell pm list packages` fails with `Shell does not have permission to access user 11`. Add `--user 0` to list only the main user's apps. The capture script doesn't run `pm`, so this only affects your own checks.
- **Status bar:** this phone runs One UI. Check the first shot for a real clock, carrier name or notification icons before you take the rest.
- **Wireless drops:** if the phone sleeps or changes Wi-Fi, the serial disappears from `adb devices`. Reconnect it from **Developer options → Wireless debugging**, then check the serial is the same before you continue.

## Troubleshooting

| Problem | Fix |
|---|---|
| `error: device 'emulator-5554' not found` | Set `ANDROID_SERIAL` to your device's serial |
| `... is <w>x<h>, want 1080 wide and 1.7 to 2.3 times as tall` | The phone was in landscape, or its screen isn't 1080 px wide. Hold it in portrait and retake; for another width, run `adb shell wm size reset` and check `adb shell wm size` |
| Shot is all black | The phone screen is off or locked. Unlock it and retake |
| `check.mjs` says the report is stale | Run `node render.mjs` again, then `node check.mjs` |
| Render can't find Chromium | See **Browser** in [`src/README.md`](src/README.md) |
