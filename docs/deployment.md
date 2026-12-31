# Deployment and publishing

How Wallet@Ease is built, configured in Firebase, sent to testers, and published. Design context: [design/README.md](design/README.md). Security and data-safety facts: [design/security.md](design/security.md).

> **Production actions need explicit confirmation.** Uploading to App Distribution, deploying Firestore rules and uploading to Play Console are never run without the owner's go-ahead for that specific run.

## Build types and Firebase config

| Build | Application ID | Label | Version name | Config file |
|---|---|---|---|---|
| debug | `com.sparkwave.walletatease.dev` | "Wallet@Ease Dev" | `<versionName>-dev` | `app/src/debug/google-services.json` |
| release | `com.sparkwave.walletatease` | — | `<versionName>` | `app/src/release/google-services.json` |

- The two builds install side by side.
- **Never print, copy or edit the `google-services*.json` files.** Download them from the Firebase console and place them at the paths above. They are not documentation.
- Without a config file the build still passes and the sign-in screen shows "Google sign-in not configured". A file downloaded **before** enabling the Google provider has no web client ID, and the Google button stays disabled; download it again after the steps below.
- Crash reports (stack traces, device model, OS and app version) go to Firebase Crashlytics. No finance data is included.

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # unsigned until a release signing config exists
```

## Firebase project setup (once per project)

1. Create or choose a Firebase project (separate projects for dev and prod are recommended).
2. Add an Android app: `com.sparkwave.walletatease.dev` for debug, `com.sparkwave.walletatease` for release.
3. Register the signing certificate fingerprints (next section).
4. Authentication, Sign-in method: enable **Google** and **Email/Password**.
5. Enable **Cloud Firestore** (production mode) and deploy the rules (below).
6. Enable **Crashlytics**.
7. Download `google-services.json` **after** the steps above and save it to the build type's path.

## App rename: WalletIQ to Wallet@Ease (2026-12-31)

The app was renamed before it was published on Play (it had only gone to testers through App Distribution). The application id changed from `com.app.walletiq` (`.dev`) to `com.sparkwave.walletatease` (`.dev`), so Android, Firebase and Play treat it as a new app.

- **Firebase project:** stays `walletiq-46bf4` (`.firebaserc`). A project id can't be renamed, and it is never shown to users. Firestore paths and rules have no app name in them and don't change.
- **Firebase Android apps:** in that project, add `com.sparkwave.walletatease.dev` and `com.sparkwave.walletatease`, register their SHA-1 and SHA-256 (next section), then download each `google-services.json` to `app/src/debug/` and `app/src/release/`. Until the files list the new package, the build fails with `No matching client found for package name 'com.sparkwave.walletatease.dev'`.
- **Old apps:** the `com.app.walletiq*` Firebase apps can be removed once no tester needs the old build.
- **Testers:** the new build installs next to the old one; it doesn't upgrade it. Local data, the account binding and the passcode stay in the old app. Move data with a JSON backup (Settings) and restore it in the new app, or sign in with cloud sync on. Old `walletiq_…` backups and `meta.app = "WalletIQ"` restore as before ([design/backup_restore.md](design/backup_restore.md)).
- **Terms:** `LegalDocuments.VERSION` went to 2 with the new name, so every account accepts the terms once more.
- **App Distribution:** uploads now go to the new Firebase app (taken from the new `google-services.json`). Testers in the `qa` group get a fresh invite for the new app id, and earlier releases stay under the old app. Set the new app id in the distribution config if it's referenced.
- **Crashlytics:** crash-report history starts again under the new Firebase app.
- **Google sign-in:** download the `google-services.json` **after** adding the SHA-1 and SHA-256 (next section) **and** enabling the Google provider, or the `default_web_client_id` string resource is missing and sign-in fails. See the general setup steps above.
- **Play Console:** no Play Console action is needed because the app is not yet published.

## SHA-1 and SHA-256 registration

Google sign-in only works when the signing key's SHA-1 and SHA-256 are registered on the Firebase Android app.

```bash
./gradlew signingReport
```

- **Debug:** the report lists the debug keystore (`~/.android/debug.keystore` on macOS/Linux, `%USERPROFILE%\.android\debug.keystore` on Windows). Each developer machine has its own debug key, so register each one.
- **Release:** register the release key's fingerprints once it exists. With Play App Signing, also register the **app signing key** fingerprints shown in Play Console (Setup, App integrity); the upload key alone is not enough for installs from Play.
- After adding fingerprints, download `google-services.json` again.

## Firebase App Distribution (testers)

**Only with explicit confirmation.** Uploading sends a build to real testers.

One-time setup:

1. Open App Distribution in the Firebase console and accept the terms.
2. Create a tester group with the alias `qa` and add testers.
3. In Google Cloud, IAM, Service accounts, create a service account with the **Firebase App Distribution Admin** role. Download its JSON key to a path **outside** the repository.
4. Point the build at the key, in either place:
   - `local.properties`: `firebase.distribution.credentials=/absolute/path/key.json`
   - environment: `FIREBASE_DISTRIBUTION_CREDENTIALS=/absolute/path/key.json` (CI)

Tester groups: the default is `qa`. To send to several groups, set their **aliases** (not display names), comma-separated with no spaces:

```properties
firebase.distribution.groups=qa,beta,internal-testers
```

Every listed group must exist, or the upload fails with `[404] Requested entity was not found`.

Each upload:

1. Edit `distribution/release-notes.txt` with what changed in this build.
2. Bump `versionCode` if testers already have this one (see Versioning).
3. Run:

```bash
./gradlew assembleDebug appDistributionUploadDebug
```

To override the targets for one upload: `--groups="qa,beta"` or `--testers="a@example.com,b@example.com"`. Release builds can't be uploaded until a release signing config exists, because App Distribution rejects unsigned APKs.

| Error | Cause and fix |
|---|---|
| `Could not find credentials` | No service account key configured. Set `firebase.distribution.credentials` or `FIREBASE_DISTRIBUTION_CREDENTIALS`. |
| `[404] Requested entity was not found` when adding testers or groups | A group alias in `firebase.distribution.groups` (default `qa`) doesn't exist. Create it or fix the alias. |
| `403` or permission denied | The service account lacks **Firebase App Distribution Admin**, or belongs to another Firebase project. |

## Firestore security rules

The rules live in `firestore.rules` (wired by `firebase.json`; the emulator uses port 8080 and the UI port 4000). They are deployed by hand, so the deployed copy can lag the repo; the app can't detect that, and an old deployment shows up as `PERMISSION_DENIED` sync errors ([design/sync.md](design/sync.md#known-limitations), L5).

Test first (Node.js 18+ and the Firebase CLI, `npm install -g firebase-tools`):

```bash
firebase emulators:start --only firestore     # terminal 1, from the repo root
cd firestore-tests && npm install && npm test  # terminal 2
```

Then, **only with explicit confirmation** and after checking the target project (`firebase use`):

```bash
firebase deploy --only firestore:rules
```

## Release signing (to be configured)

There is no release signing key or `signingConfig` in the repository. To set one up:

1. Create an upload keystore outside the repo, for example `keytool -genkeypair -v -keystore ~/keys/walletatease-upload.jks -alias walletatease -keyalg RSA -keysize 4096 -validity 10000`. Back it up; losing it blocks updates unless Play App Signing can reset the upload key.
2. Keep the passwords out of git: put `walletatease.signing.storeFile`, `walletatease.signing.storePassword`, `walletatease.signing.keyAlias` and `walletatease.signing.keyPassword` in `local.properties` (or CI environment variables). These key names are a suggestion; nothing reads them yet.
3. In `app/build.gradle.kts`, read those properties the same way the distribution settings are read, add `signingConfigs { create("release") { … } }`, and set `signingConfig = signingConfigs.getByName("release")` in the `release` build type.
4. Register the key's SHA-1 and SHA-256 in Firebase (above), and enroll in Play App Signing when creating the Play app.
5. Build the bundle: `./gradlew :app:bundleRelease` (output in `app/build/outputs/bundle/release/`).

## Versioning

`app/build.gradle.kts`, `defaultConfig`: `versionCode = 4`, `versionName = "1.3"` at the time of writing.

- Increase `versionCode` by 1 for every build that goes to testers or Play; Play and App Distribution reject a code they already have.
- Change `versionName` for user-visible releases (`1.4`, `1.4.1`). Debug builds append `-dev`.
- `BuildConfig.VERSION_NAME` is written into backup `meta.appVersion`.

## Play Console checklist

1. **App and listing:** create the app (default language, app, free). Fill the store listing from `docs/store/listing.md` (title up to 30 characters, short description up to 80, full description up to 4,000), with the screenshots in `docs/store/screenshots/`, the 512×512 icon and the 1024×500 feature graphic from `docs/store/`.
2. **Privacy policy URL:** Play needs a public https URL. Host `app/src/main/assets/legal/privacy_policy.html` (with its placeholders filled), then switch `PRIVACY_URL` and `TERMS_URL` in `core/legal/LegalDocuments.kt` to the hosted URLs and bump `VERSION` ([design/security.md](design/security.md#legal-pages)).
3. **Data safety form:** answer from the data-safety summary in [design/security.md](design/security.md#data-safety-summary) and the answers in `docs/store/listing.md`: email, name and user id (account management); financial info (app functionality, only stored in the cloud when sync or sharing is used); crash logs and diagnostics (Crashlytics); approximate or precise location used on device only; data encrypted in transit; account and data deletion by request.
4. **Content rating:** complete the IARC questionnaire (finance utility, no user-generated public content, no ads).
5. **Target audience:** not directed at children under 13.
6. **App access:** sign-in is required; provide a test account for review.
7. **Ads:** declare that the app contains no ads.
8. **Release:** bump `versionCode`, build a signed AAB (`./gradlew :app:bundleRelease`), upload it to an internal testing track first, then promote. **Only with explicit confirmation.**
9. Register the Play app signing key fingerprints in Firebase so Google sign-in works for Play installs.
