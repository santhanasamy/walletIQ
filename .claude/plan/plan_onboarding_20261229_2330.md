# Onboarding after sign-in

Reference: Figma "App Onboarding Prototype" (4 pages: Welcome, Trip, Personal, Shared). Built one-shot at the user's request (code, then tests, then review); no approval stops.

## Requirements (from the user)
- Onboarding pages shown after sign-in.
- Shown only once.
- Skip opens the Home screen.
- Uses the existing app theme (palette and dark mode), not the Figma colours.
- Text comes from `LedgerTypeInfoSheet` (`ledger_info_*` strings).

## Design
- **Gate:** `SecureApp` (`feature/authentication/SignInScreen.kt`). Order after unlock: Terms gate, then Onboarding gate, then `MainRoute`.
- **Store:** `core/onboarding/OnboardingStore`, SharedPreferences file `onboarding`, boolean `onboarding_seen`, written with `commit()`.
  - It lives in its own file, so `AccountBindingStore.unbind()` and the data wipe do not clear it.
  - Result: shown once per install. Signing out, switching accounts and reset do not show it again.
- **ViewModel:** `feature/onboarding/OnboardingViewModel`. `needsOnboarding: StateFlow<Boolean>`; `complete()` records it.
- **Screen:** `feature/onboarding/OnboardingScreen.kt`, a `HorizontalPager` with 4 pages:
  1. Welcome (`ic_wallet_mark`, new `onboarding_welcome_*` strings)
  2. Personal Ledger (`LedgerBadgeArt` + `ledger_info_personal_*`)
  3. Shared Ledger (`SharedLedgerArt` + `ledger_info_shared_*`)
  4. Trip (`TripTravelIllustration` + `ledger_info_trip_*`)
- **Layout (from Figma):**
  - Skip, top-right.
  - Art in the upper half, over concentric rings drawn in `primary` at low alpha.
  - Title, summary and bullets below the art.
  - Bottom row: round Back button (from page 2 onward), page indicator, round Next button; the last page shows a "Get started" button instead.
  - Each page's background is a light tint of a theme colour (primary, secondary or tertiary container) over `background`, so it works in every palette and in dark mode.
- **Exit:** Skip and Get started both call `complete()` and `ledger.navigate(0)`, which opens Home.

## Tests
- Unit: `OnboardingViewModelTest` (needs until complete; complete persists; already seen skips the gate).
- Instrumented: `OnboardingScreenTest` (Skip finishes on page 1; Next walks the pages to Get started; Back returns; Get started finishes).

## Out of scope
- Re-opening onboarding from Settings.
- Figma raster illustrations (Storyset; would need attribution). The app's own canvas illustrations are used instead.

## Update 2026-12-29: Figma style
- **Art:** the four Figma illustrations (`drawable-nodpi/onboarding_*.png`) replace the canvas art. They are credited in `THIRD_PARTY_NOTICES.md`.
- **Layout:** the Figma layout is used for both styles.
  - Skip, top-right: ExtraBold 22.
  - Title: Bold 24. Body: Medium 16.
  - Buttons: round, 64dp, with chevrons; the last page has a round "Start" button.
  - Decor: 24 gradient rings and 3 dots at the Figma frame positions, scaled to the screen width.
- **Colours per page (Figma):**

  | Page | Background | Title | Skip | Rings |
  |---|---|---|---|---|
  | Welcome | F0EEFF | 120068 | BE2757 | FF23C1 @10% |
  | Personal | E6F4FF | 120068 | 004C6D | 6B8CFF @75% |
  | Shared | FFF7FF | 660027 | EE316D | FF6BF9 @46% |
  | Trip | FFF1E3 (Figma FFF4F6, changed: too close to Shared) | 660027 | FF9182 | FF986B @75% |

  Every page uses accent 167F7C (deep teal; Figma EE316D read as a red warning) and body text 3C3C3C. The sync note uses the sync-arrows icon (AppGlyph.Refresh).
- **Switch:** feature toggle `onboarding_figma_style` (default on). Off uses the app theme: palette-tinted backgrounds, primary accent, and dark mode.
- **Sync note:** the Shared and Trip pages say "Needs sync. Enable it in Settings › Data Management › Online sync."
- **Status bar:** follows the system and app setting; it is not forced (user request).
