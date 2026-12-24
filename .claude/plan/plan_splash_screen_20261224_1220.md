# Splash Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show a 2-second branded splash on launch with `v<versionName>` at the bottom center.

**Architecture:** `androidx.core:core-splashscreen` styles the system launch splash (icon on `#F5F4EE`) on all API levels. Then `MainActivity` shows a stateless Compose `SplashScreen` inside `WalletIQTheme` for 2000 ms, and after that renders the existing `SecureApp`.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, core-splashscreen 1.0.1, ui-test-junit4.

**Spec:** `.claude/plan/plan_splash_screen_design_20261224_1218.md`

## Global Constraints
- minSdk 26, compileSdk 36, targetSdk 35.
- User-visible text lives in `app/src/main/res/values/strings.xml` (UTF-8, CRLF). New key: `splash_version` = `v%1$s`.
- `.kt` files are UTF-8 with BOM. Match each file's existing line endings: `MainActivity.kt` uses LF, androidTest files use CRLF.
- Version text comes from `BuildConfig.VERSION_NAME`: "1.3" in release, "1.3-dev" in debug.
- Splash duration: exactly 2000 ms.
- **No git commits.** The user must approve every commit separately.
- Don't touch `app/schemas/**` or the gradle wrapper/daemon properties.

## Review Focus
1. **Rotation or process recreation during or after the splash:** the splash must not replay after it has finished. Use `rememberSaveable`. Checked manually on the emulator in Task 2.
2. **Dark mode or a non-default palette chosen in the app:** the Compose splash must use theme colors, never hard-coded light colors. Covered in Task 1 by a test that renders with `dark = true`.
3. **Notification or reminder intent that launches the app (`suggestion`):** after the splash, the intent must still reach `SecureApp`. Don't consume it during the splash. Checked in Task 2 code review.
4. **Very long version name, or small screens at 360 dp:** the version text must stay one centered line, clear of the gesture/nav bar. Use `navigationBarsPadding()`.
5. **Adaptive launcher icon:** Compose can't render a `mipmap-anydpi` adaptive icon. Use `R.drawable.wallet_icon_art` (in `drawable-nodpi`), or the splash crashes.

---

### Task 1: `SplashScreen` composable + string + UI test

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/splash/SplashScreen.kt`
- Modify: `app/src/main/res/values/strings.xml` (add `splash_version`)
- Test: `app/src/androidTest/java/com/app/walletiq/SplashScreenTest.kt`

**Interfaces:**
- Produces: `@Composable internal fun SplashScreen(version: String, modifier: Modifier = Modifier)` in package `com.app.walletiq.feature.splash`.

- [ ] **Step 1: Write the failing test** `SplashScreenTest` (`createComposeRule()`, JUnit assertions only):
  - `showsVersionAtBottomAndAppName`: `WalletIQTheme(palette = ExpensePalette.Emerald) { SplashScreen("1.2.3") }`. Assert `onNodeWithText("v1.2.3").assertIsDisplayed()` and `onNodeWithText("WalletIQ").assertIsDisplayed()`. Also assert that the version node's `boundsInRoot.top` is greater than the app-name node's `boundsInRoot.bottom`.
  - `rendersInDarkTheme`: `WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) { SplashScreen("1.3-dev") }`, then assert `v1.3-dev` is displayed.
- [ ] **Step 2: Compile-check (expect failure):** `./gradlew :app:compileDebugAndroidTestKotlin` should FAIL with an unresolved `SplashScreen`.
- [ ] **Step 3: Implement.** Add `<string name="splash_version">v%1$s</string>`.
  - Layout: a full-size `Box` with `MaterialTheme.colorScheme.background`.
  - Center: a `Column` with `Image(painterResource(R.drawable.wallet_icon_art))` at about 96 dp, then `Text(stringResource(R.string.app_name))` in a headline style.
  - Bottom center: `Text(stringResource(R.string.splash_version, version))` in `bodySmall` / `onSurfaceVariant`, with `maxLines = 1`, `navigationBarsPadding()` and bottom padding of about 24 dp.
  - Add a `@Preview` at the bottom of the file.
- [ ] **Step 4: Verify:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` should give BUILD SUCCESSFUL. If a device is attached, also run `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.SplashScreenTest`, and confirm 2 tests passed in `app/build/outputs/androidTest-results/connected/**/*.xml`.

### Task 2: System splash theme + `MainActivity` wiring

**Files:**
- Modify: `app/build.gradle.kts` (add `implementation("androidx.core:core-splashscreen:1.0.1")`)
- Modify: `app/src/main/res/values/themes.xml`: add `Theme.WalletIQ.Starting`
- Modify: `app/src/main/AndroidManifest.xml`: set `android:theme="@style/Theme.WalletIQ.Starting"` on `MainActivity`
- Modify: `app/src/main/java/com/app/walletiq/MainActivity.kt`

**Interfaces:**
- Consumes: `SplashScreen(version: String, modifier: Modifier = Modifier)` from Task 1.

- [ ] **Step 1: Theme.** Add `<style name="Theme.WalletIQ.Starting" parent="Theme.SplashScreen">` with these items:
  - `windowSplashScreenBackground` = `#F5F4EE`
  - `windowSplashScreenAnimatedIcon` = `@mipmap/ic_launcher_wallet`
  - `postSplashScreenTheme` = `@style/Theme.ExpenseTracker`
- [ ] **Step 2: MainActivity.**
  - Call `installSplashScreen()` (from `androidx.core.splashscreen.SplashScreen.Companion`) before `super.onCreate`.
  - Inside `WalletIQTheme`, add `var showSplash by rememberSaveable { mutableStateOf(true) }` and `LaunchedEffect(Unit) { if (showSplash) { delay(2000); showSplash = false } }`.
  - Render `if (showSplash) SplashScreen(BuildConfig.VERSION_NAME) else SecureApp(...)`, leaving the `SecureApp` call unchanged.
- [ ] **Step 3: Verify build/tests:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` should give BUILD SUCCESSFUL with all unit tests passing.
- [ ] **Step 4: Emulator check** (if a device is attached):
  - Install the debug APK and cold-launch it.
  - The system splash should run straight into the Compose splash, which shows `v1.3-dev` at the bottom center for about 2 s and then the sign-in screen.
  - Rotate after the splash: it must not replay.
  - Take a screenshot.
