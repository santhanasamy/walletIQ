# Plan: Crashlytics and per-build-type Firebase config

Status: **Awaiting approval**
Created: 2026-12-23 14:50
Depends on: the Google Sign-In feature (`plan_google_sso_20261223_1350.md`). This work starts after its security fix wave lands, because both touch `app/build.gradle.kts`.

## 1. Intent
- **Crashlytics:** add Firebase Crashlytics so crashes from every build are reported.
- **Per-build-type Firebase config:** build **debug** against a dev Firebase project and **release** (prod) against a prod Firebase project. Each build type reads its own `google-services.json`.

## 2. Decisions (developer, 2026-12-23)

| Topic | Decision |
|---|---|
| Variant model | **Build types `debug` and `release`**, no product flavors |
| Config file locations | `app/src/debug/google-services.json` (dev) and `app/src/release/google-services.json` (prod) |
| Application ID | debug: `com.app.walletiq.dev` (`applicationIdSuffix = ".dev"`). release: `com.app.walletiq`. Both can be installed side by side. |
| Firebase projects | **Separate** dev and prod projects |
| Crashlytics collection | **All builds**, debug included |

## 3. Current state
- `app/build.gradle.kts` has no `buildTypes` block, so only the AGP defaults apply. There's no release signing config and no minify.
- The google-services plugin 4.6.0 is applied only when `app/google-services.json` exists.
- Firebase BoM is 33.1.0. Kotlin 2.2.21 blocks newer BoMs.
- There's a developer-supplied `app/google-services.json` (project `walletiq-46bf4`, package `com.app.walletiq`). Its `oauth_client` is empty, so Google sign-in can't work with it yet.
- There are no `app/src/debug` or `app/src/release` source sets yet.

## 4. Approaches

### Crashlytics

**A. Crashlytics SDK and the Crashlytics Gradle plugin (chosen, the only sensible way)**
- Add `com.google.firebase:firebase-crashlytics` from the BoM.
- Add the `com.google.firebase.crashlytics` plugin. The plugin injects the build ID that the SDK requires; without it, the SDK throws at startup.
- If minify is enabled later, the plugin also uploads mapping files.

**B. SDK without the plugin.** Rejected: the SDK fails at startup because the build ID is missing.

**C. A different crash reporter (Sentry, Bugsnag).** Rejected: Firebase is already in place, and the developer asked for Crashlytics.

### Handling missing config files

**A. Always apply the google-services plugin, with a warning when a file is missing (recommended)**
- Set `googleServices { missingGoogleServicesStrategy = WARN }`.
- A build type without its file still builds. Firebase just stays off for it, and the app already handles that: the Google button is disabled and Crashlytics is inactive.
- The file-exists check in Gradle goes away.

**B. Keep a file-exists check per build type**
- Gradle can't apply a plugin per variant, so this ends up applying the plugin when *any* file exists. A build type without its file then fails.
- Rejected: brittle.

## 5. Design

### 5.1 Gradle
- **Root `build.gradle.kts`:** add `id("com.google.firebase.crashlytics") version "<v>" apply false`. Use the newest version that works with AGP 9.5.3 and Kotlin 2.2.21; the builder verifies this and records evidence.
- **`app/build.gradle.kts`:**
  - Apply `com.google.gms.google-services` and `com.google.firebase.crashlytics` unconditionally in `plugins {}`.
  - Add `googleServices { missingGoogleServicesStrategy = com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy.WARN }`.
  - Add `buildTypes { debug { applicationIdSuffix = ".dev"; versionNameSuffix = "-dev" } release { /* unchanged: no minify, no signing */ } }`.
  - Add `implementation("com.google.firebase:firebase-crashlytics")`, with no version because the BoM supplies it.
- **App name:** the debug build shows **"WalletIQ Dev"** via `app/src/debug/res/values/strings.xml`, so the two installed apps can be told apart.

### 5.2 Config files
- `app/src/debug/google-services.json` is the dev project, with package `com.app.walletiq.dev`.
- `app/src/release/google-services.json` is the prod project, with package `com.app.walletiq`.
- The existing `app/google-services.json` moves into the folder matching its project (see §7) and is then removed from `app/`. A root-level file would be used for both build types and would fail the debug build, because its package doesn't match.
- `.gitignore` already ignores `google-services.json` at any depth, so neither file is committed.

### 5.3 Crashlytics runtime
- Collection is on by default in all builds. No code is needed for crash capture.
- Without a config file, Firebase doesn't initialise and Crashlytics does nothing. Nothing must crash in that case; the builder verifies this.
- **Google sign-in failures:** `FirebaseGoogleAuthenticator`'s existing failure log also calls `FirebaseCrashlytics.getInstance().recordException(e)` when `available`. This reports the non-fatal setup errors (wrong SHA-1, wrong client ID) to the dashboard. No tokens or user data go into custom keys or logs.
- **Test crash:** add a debug-only Settings row, **"Send test crash"**, that throws `RuntimeException("Crashlytics test crash")`. It's shown only when `BuildConfig.DEBUG`, and needs `buildFeatures.buildConfig = true`. This proves the pipeline end to end.

### 5.4 README
- Add a section on build types and Firebase projects: which file goes where, and that the debug app ID is `.dev`.
- Firebase setup must be done **once per project**:
  - add the app ID
  - add the SHA-1 and SHA-256 of the signing key (debug: `~/.android/debug.keystore`; release: the release key, which this repo doesn't configure yet)
  - enable the Google provider
  - enable Crashlytics
  - then download the config file
- **Privacy:** crash reports (stack traces, device model, OS and app version) are sent to Firebase Crashlytics. No finance data is included.

## 6. Verification
- `./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest` passes in each of these cases:
  - both config files present
  - only one present
  - neither present
- **Emulator:** install the debug build and check the "WalletIQ Dev" label and the `com.app.walletiq.dev` package. Send a test crash. Relaunch, because Crashlytics uploads on the next launch. Check logcat for `FirebaseCrashlytics` upload lines.
- Phase 2 tests for the Google feature are unchanged. A Crashlytics wrapper isn't worth unit-testing; it's covered by the manual test crash.

## 7. Open item for the developer
- **Existing file:** is the current `app/google-services.json` (project `walletiq-46bf4`) the **dev** or the **prod** project?
  - If dev, it has to be re-registered for package `com.app.walletiq.dev`.
- **Downloads needed:** each project's file must be downloaded after:
  - registering the right package
  - adding the SHA-1
  - enabling the Google provider

## 8. Out of scope
- Release signing config and a release keystore. Prod Google sign-in needs the release key's SHA-1 later.
- Enabling minify/R8.
- Crashlytics opt-out UI.

## 9. Execution
- **Task C1:** the Gradle and build-type setup, config-file placement, the debug app name, Crashlytics in the authenticator, the test-crash row and the README. One implementer and one reviewer, using the subagent-driven method.
- **Order:** this runs after the Google sign-in fix wave is reviewed and before the Google Phase 2 tests.
- **Git:** no commits. Ask before each commit or push.
