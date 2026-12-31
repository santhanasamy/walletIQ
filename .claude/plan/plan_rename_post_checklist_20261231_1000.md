# Checklist: after the rename to Wallet@Ease

Date: 2026-12-31 · Branch: `feature/onboarding` · Related plan: `plan_must_improvements_20261231_0145.md` (completed and removed in the 2026-12-31 cleanup; recoverable from git history)

New ids:

| Build | Application ID | Label | Config file |
|---|---|---|---|
| debug | `com.sparkwave.walletatease.dev` | Wallet@Ease Dev | `app/src/debug/google-services.json` |
| release | `com.sparkwave.walletatease` | Wallet@Ease | `app/src/release/google-services.json` |

Unchanged: Firebase project `walletiq-46bf4`, Firestore paths and rules, Room database name and version (13), SharedPreferences file names, persisted data keys.

Until steps 1–4 are done, every Gradle build fails at `:app:processDebugGoogleServices` with "No matching client found for package name 'com.sparkwave.walletatease.dev'". This is expected.

## 1. Get the signing fingerprints (you, terminal)

- [ ] Run `./gradlew signingReport` (type `! ./gradlew signingReport` in Claude Code to run it here).
- [ ] Copy **SHA1** and **SHA-256** for `Variant: debug` (store `~/.android/debug.keystore`).
- [ ] Every developer machine has its own debug key. Repeat on each machine that builds the app.
- [ ] Release: there is no release key yet. When you create one (`docs/deployment.md`, signing section), take its SHA-1 and SHA-256 too.

## 2. Add the new Android apps in Firebase (you, Firebase console)

Firebase console → project `walletiq-46bf4` → Project settings → General → **Add app** → Android.

- [ ] Debug app: package name `com.sparkwave.walletatease.dev`, nickname "Wallet@Ease Dev".
- [ ] Release app: package name `com.sparkwave.walletatease`, nickname "Wallet@Ease".
- [ ] On each app → **Add fingerprint**: paste the SHA-1, save; then paste the SHA-256, save.
- [ ] Authentication → Sign-in method: Google and Email/Password are project-wide and already on. Check that the Google provider still shows the web client id. The app reads `default_web_client_id` from the new json.

## 3. Download and place the config files (you)

Download the json only **after** step 2, so the file contains the fingerprints' OAuth client.

- [ ] Debug app → download `google-services.json` → save as `app/src/debug/google-services.json` (replace the old one).
- [ ] Release app → download → save as `app/src/release/google-services.json`.
- [ ] Don't paste their contents into chat or commits of other files. Claude never edits them.

## 4. Build and test (Claude, after step 3)

- [ ] `./gradlew :app:clean` once, because Hilt caches the old Application class.
- [ ] `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`. Expected: green except the known `LegalDocumentsTest.urlsPointAtBundledAssets` (`{{PUBLISHER_NAME}}` in `privacy_policy.html`).
- [ ] Instrumented tests on the **emulator only** (`ANDROID_SERIAL=emulator-5554`). `connectedDebugAndroidTest` uninstalls the app. Include `MigrationV12Test` (needs the moved schema folder), `LedgerSwitcherV1InteractionTest`, `LedgerTypeInfoScreenTest`, `MainScaffoldTest`, `AccountLinkNoticeScreenTest`, `SettingsProfileTest`, `TermsAcceptanceScreenTest`.
- [ ] Read results from `app/build/outputs/androidTest-results/connected/**/*.xml`, not from "BUILD SUCCESSFUL".

## 5. Check on the phone (you)

The new id is a **separate app**. The old "WalletIQ Dev" (`com.app.walletiq.dev`) stays installed with its data.

- [ ] Install `app/build/outputs/apk/debug/app-debug.apk`. The launcher label reads "Wallet@Ease Dev".
- [ ] Splash and sign-in wordmark show "Wallet@Ease" correctly, including the `@`.
- [ ] Google sign-in works. If it fails with error 10 / DEVELOPER_ERROR, the SHA-1 is missing on the debug app: redo step 2 and re-download the json.
- [ ] Email/password sign-in works.
- [ ] Terms screen shows once (legal version 2), with the new name and the 12/31/2026 date.
- [ ] Data: in the old app, make a JSON backup (or turn on Online sync). In the new app, sign in with the same account; with sync on, the cloud data comes down. Otherwise restore the backup (old `walletiq_…` files are accepted).
- [ ] New backups are named `walletatease_…`.
- [ ] Account-link notice "Your Personal ledger is linked to sa•••@…" shows once, after onboarding.
- [ ] Settings → Sign out → passcode unlock: profile shows "Signed out · Working offline" and the sync area shows "Sign in to sync".
- [ ] Switch Ledger: Create Shared / Create Trip while signed out shows the warning; Learn more opens the guide page.
- [ ] When happy, uninstall the old `com.app.walletiq.dev`.

## 6. App Distribution (you, then Claude)

- [ ] The Gradle plugin takes the app id from the new json, so uploads go to the **new** Firebase app. Its tester list starts empty: in App Distribution → Testers & Groups, add the `qa` group to the new app (or re-invite).
- [ ] The service-account credentials (`firebase.distribution.credentials`) are project-wide and keep working.
- [ ] Update `distribution/release-notes.txt` for the rename build: "Wallet@Ease replaces WalletIQ. Install it as a new app; back up or sync your data first."
- [ ] Upload with `./gradlew assembleDebug appDistributionUploadDebug`. Claude runs it only after your explicit go-ahead.
- [ ] Crashlytics history starts fresh on the new app. The old app's crashes stay under the old app id.

## 7. Release and Play (later)

- [ ] No Play step now; the app is unpublished.
- [ ] When you create the release key, register its SHA-1 and SHA-256 on `com.sparkwave.walletatease`. With Play App Signing, also register the **app signing key** fingerprints from Play Console → Setup → App integrity, then re-download the release json.

## 8. Leftovers to decide

- [x] Feature graphic redesigned for Wallet@Ease (wordmark + three feature chips), rendered with `node render.mjs --feature-only`.
- [ ] Screenshots: the captions are fine, but recapture once the renamed app runs (the in-app wordmark changed), then `node render.mjs` + `node check.mjs`.
- [ ] Skill folders `.claude/skills/walletiq-*` keep their names (rename is optional).
- [ ] `docs/design/architecture.html` should be regenerated (archify) for the new paths.
- [x] 11 old plan files in `.claude/plan/`: deletion kept (committed in `6893604`; recoverable from `6f59394`).
- [x] Rename committed as `f334976`.
- [ ] Push (separate permission).
