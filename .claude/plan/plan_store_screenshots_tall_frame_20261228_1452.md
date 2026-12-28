# Plan: store screenshots at native phone size, taller frame

**Date:** 2026-12-28
**Status:** Approved by the user in chat ("go ahead and update the doc as well")

## Problem

- `capture.sh start` forces the phone to 1080×1920 (9:16).
- `shot.html` puts that 9:16 capture in a 9:16 phone frame, fully inside the 1080×1920 card.
- Modern phones are about 9:20 (the test phone, a Galaxy S10 Lite, is 1080×2400). Beside other Play listings, our mockup looks squat and stretched sideways.
- On the phone itself, the 1080×1920 override is scaled unevenly onto the 2400 px panel (392 × 315 dpi), so the live screen looks distorted while capturing.

## Approaches

| # | Approach | Benefit | Trade-off |
|---|---|---|---|
| A (chosen) | Capture at the phone's native size. The frame takes its ratio from the image and runs off the bottom of the card | Looks like a current phone. No distortion on the device. One template works for any phone | The bottom of the app screen is hidden under the card edge (as in the reference listing). Doc images in `docs/images/` get a mix of 9:16 (old) and 9:20 (new) sizes |
| B | Keep 1080×1920, only make the frame narrower with `object-fit: cover` | No capture change | Crops the sides of the app. Live screen still distorted |
| C | Capture at 1080×2340 (fixed 9:19.5) on every device | Same size everywhere | Still a non-native override on most phones, so it's distorted on the device |

## Design (approach A)

### `capture.sh`

- `start` no longer runs `wm size`. It still switches to gesture navigation and sets the demo status bar.
- `end` keeps `wm size reset`, which also cleans up phones left in the old 1080×1920 mode.
- `shot` accepts any portrait capture that is 1080 px wide and between 1.7 and 2.3 times as tall as it is wide. It deletes the file and exits 1 otherwise.
- Header comments are updated.

### `shot.html` + `store.css`

- The screen's `aspect-ratio` is set from the image's natural size, so there's no crop inside the frame. The placeholder uses 9:20.
- The phone frame has a fixed width (about 760 px) and sits under the caption. It is taller than the space left, so its bottom runs off the card. `.canvas` already hides overflow.
- The output stays 1080×1920 (Play accepts 9:16; nothing else changes for the listing).

### `render.mjs` / `check.mjs`

- `screenCrop` still measures object-fit crop and should be 0 now. The off-card cut is intentional and isn't counted.
- `check.mjs` keeps its checks. Output sizes don't change.

### `redact.mjs`

- Accept any portrait 1080-wide image (same rule as `capture.sh shot`) instead of exactly 1080×1920.

### Docs

- `docs/store/README.md`: capture-mode bullets (no resize), stretched-screen note, the S10 Lite example, shot-size errors and troubleshooting.
- `docs/store/src/README.md`: the capture and redact size rules, and how the frame works.

## Tasks

1. Update `capture.sh` and `redact.mjs` (size rules, comments).
2. Update `shot.html` and `store.css` (frame ratio from the image, taller frame running off the bottom, placeholder ratio).
3. Run `node render.mjs --placeholder` and `node check.mjs --allow-placeholder`, then view a render.
4. Update both READMEs.
5. Recapture all six shots on the phone, render, check and view (with the user at the phone).

## Out of scope

- The other doc images in `docs/images/` stay as they are until they're recaptured.
- One UI ignores the demo status bar, which stays a known limit (documented).
