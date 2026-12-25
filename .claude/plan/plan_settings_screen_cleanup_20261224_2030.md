# Plan: Settings screen cleanup (quick implementation)

Spec: `.claude/spec/spec_settings_screen_cleanup.md`. User asked for a quick, inline implementation with tests written last.

## Changes
1. **Profile header (new first section)** `feature/settings/sections/ProfileSection.kt`
   - Centered circular avatar: Google photo when signed in with Google, otherwise a person glyph.
   - Name below it. Empty name shows a placeholder plus a circular "+" button; set name shows a pencil button. Both open a name dialog.
   - Google display name is used when no local name is set; email shown underneath.
   - Profile comes from `GoogleAuthenticator.currentProfile()` and is exposed through a `LocalProfile` CompositionLocal set in `SecureApp`.
   - Photo is downloaded once on IO and cached in `cacheDir` (no image library).
2. **Preferences**: currency and default category rows get a chevron and open a radio-list selection dialog. Default category falls back to `Other` (not the first available) in Settings and in `MainRoute`.
3. **Themes**: two new palettes, `Ocean` and `Rose`, each with its own font: Rose uses Serif for all text, Ocean uses Monospace for headlines and titles (built-in families only, the app stays offline). `ExpensePalette` gains a `font` field; typography is built per palette. Theme picker uses swatches.
4. **Order**: Profile, Appearance, Theme, Preferences, Data management, Security, Sign out (own card, last).
5. **Tests (last)**: unit tests for default-category resolution and palette fonts; UI test for section order and dialogs.
