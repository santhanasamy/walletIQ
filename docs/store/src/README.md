# Store artwork render pipeline

HTML/CSS templates plus Playwright scripts that turn raw app screenshots into the Google Play listing art:

- `../screenshots/01_home.png` … `06_shared_sync.png`: 1080×1920 captioned phone shots.
- `../feature_graphic_1024x500.png`: 1024×500 feature graphic (wallet mark, name, tagline).

Everything renders offline: system fonts only, no network assets.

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
                               # and every headline fits in 2 lines
```

`render.mjs` serves `docs/` on a local port, captures `shot.html?id=<id>` for each entry and `feature.html`, and writes the measured headline line counts to `render-report.json` (git-ignored), which `check.mjs` reads. Always run `check.mjs` after a render.

## Browser

`render.mjs` looks for Chromium in this order:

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
