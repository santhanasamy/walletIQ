# Splash Screen — Design (approved 2026-12-24 12:18)

## Intent
Show a simple branded splash when WalletIQ launches, with the app version centered at the bottom.

## Goals / non-goals
- Goal: icon + "WalletIQ" centered, `v<versionName>` bottom-center, shown for 2 s, then the normal `SecureApp` flow.
- Non-goal: loading data behind the splash, animations, a separate activity.
- Anti-goal: an obvious "double splash" (system icon splash followed by a different-looking screen).

## Constraints
- Android 12+ always shows a system splash (icon only, no text). Can't host the version there.
- minSdk 26; Compose + Material 3; strings in `strings.xml`; `.kt` files UTF-8 BOM (match existing file style).
- Launcher icon is adaptive (`mipmap-anydpi-v26`), so Compose can't `painterResource` it; use `drawable-nodpi/wallet_icon_art.png`.

## Approaches
1. **System splash (core-splashscreen) + 2 s Compose splash** — PICKED. Matching background/icon makes the two read as one screen; works API 26–35.
2. System splash only — can't show the version. Rejected.
3. Separate `SplashActivity` — still double splash on 12+, more code. Rejected.

## Decided
- Dependency `androidx.core:core-splashscreen:1.0.1`; new `Theme.WalletIQ.Starting` (parent `Theme.SplashScreen`, background `#F5F4EE`, icon `@mipmap/ic_launcher_wallet`, `postSplashScreenTheme` = `Theme.ExpenseTracker`) set on `MainActivity` in the manifest; `installSplashScreen()` before `super.onCreate`.
- `feature/splash/SplashScreen.kt`: stateless `SplashScreen(version: String)` using theme colors; icon + app name centered, `stringResource(R.string.splash_version, version)` bottom-center above nav-bar insets. Preview at bottom.
- Version source: `BuildConfig.VERSION_NAME` (release "1.3", debug "1.3-dev").
- `MainActivity`: `showSplash` held with `rememberSaveable`; `LaunchedEffect` delays 2000 ms then hides; rotation does not replay it. Splash renders inside `WalletIQTheme` so it follows the user's palette/dark mode.
- String: `splash_version` = `v%1$s`.
- Test: Compose UI test asserting `v1.2.3` text and app name are displayed.

## Left to the builder
Exact sizes/spacing of icon and text.
