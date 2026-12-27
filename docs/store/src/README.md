# Store artwork render pipeline

HTML/CSS templates plus Playwright scripts that turn raw app screenshots into the Google Play listing art:

- `../screenshots/01_home.png` … `06_shared_sync.png`: 1080×1920 captioned phone shots.
- `../feature_graphic_1024x500.png`: 1024×500 feature graphic (wallet mark, name, tagline).

Everything renders offline: system fonts only, no network assets.

**macOS only.** `check.mjs` and `capture.sh` call `sips` (built into macOS) to read image size and alpha. On Linux, swap `sips` for an equivalent such as ImageMagick `identify`.

## Setup

```bash
cd docs/store/src
npm install
```

`playwright-core` is pinned to `1.67.0-alpha-2026-12-17`. You usually don't need a browser download; see Browser below.

## Render and check

```bash
node render.mjs                # every source image in shots.json must exist
node render.mjs --placeholder  # grey placeholder screens stand in for missing sources (layout preview)
node check.mjs                 # exit 0 only if all 7 files exist, have the exact size, have no alpha,
                               # every headline fits in 2 lines and the report is fresh
node check.mjs --allow-placeholder  # accept a --placeholder render (layout preview only)
```

`render.mjs` serves `docs/` on a local port, captures `shot.html?id=<id>` for each entry and `feature.html`, and writes the measured headline line counts to `render-report.json` (git-ignored), which `check.mjs` reads. Always run `check.mjs` after a render.

- Chromium screenshots are re-encoded as 24-bit RGB PNGs without loss (`png.mjs`), because Play rejects alpha.
- `render.mjs` deletes `render-report.json` first and writes it last, so a failed render leaves no report.
- `check.mjs` fails when the report is older than any output PNG or `shots.json`, when its headlines differ from `shots.json`, when a measurement is missing or not a number, or when the render used placeholders (unless `--allow-placeholder`).

## Redacting private text in doc screenshots

`docs/images/` captures come from a signed-in demo account, so some screens show its email. Cover it before committing:

```bash
node redact.mjs
```

`redact.mjs` reads `redactions.json`, a list of `{ "file": "<path from this folder>", "rects": [[x, y, w, h], …] }`, and paints an opaque, hard-edged rounded bar in `#E2E8F0` over each rect, with no substitute text. It decodes and paints in a Chromium canvas, then writes the file back as a 1080×1920 24-bit PNG. Running it again produces byte-identical files. After a recapture, find the new text positions, update `redactions.json`, run it, and view each image to confirm nothing private is left.

## Capturing app screenshots

`capture.sh` drives the emulator (`ANDROID_SERIAL`, default `emulator-5554`):

```bash
./capture.sh start        # saves the nav overlay and sysui_demo_allowed, then 1080x1920 + demo status bar
./capture.sh shot home    # docs/images/home.png; fails (and deletes it) unless it is 1080x1920
./capture.sh end          # restores the saved settings and the real screen size
```

If `start` fails or is interrupted, it runs `end` and exits 1.

## Browser

`render.mjs` and `redact.mjs` share `browser.mjs`, which looks for Chromium in this order:

1. `CHROMIUM_PATH`, if set. It must point to an existing Chromium or `chrome-headless-shell` executable, or the render stops with an error.
2. The browser revision the pinned `playwright-core` expects.
3. The newest cached `chromium_headless_shell-*` and then `chromium-*` (Chrome for Testing) build of any revision in the Playwright cache. The cache is `$PLAYWRIGHT_BROWSERS_PATH`, otherwise `~/Library/Caches/ms-playwright` (macOS) or `~/.cache/ms-playwright` (Linux).

If none of these works, it exits non-zero. Fix it with one of:

```bash
CHROMIUM_PATH=/path/to/chrome-headless-shell node render.mjs
npx playwright-core install chromium-headless-shell
```

## Editing `shots.json`

Each entry is one Play screenshot, in listing order:

```json
{ "id": "01_home", "headline": "See your month at a glance", "sub": "…", "source": "../../images/home.png" }
```

- `id`: output file name (`../screenshots/<id>.png`).
- `headline`: big caption; must wrap to 2 lines or fewer (`check.mjs` fails otherwise).
- `sub`: one short sub-line under the headline.
- `source`: raw device screenshot, relative to this folder (normally `docs/images/`). Portrait phone captures fit best; the image is cropped from the top to fill the frame.

Colours, frame size and type sizes live in `store.css`.
