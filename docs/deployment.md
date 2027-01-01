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
- **CI (QA builds):** CI signs debug builds with the shared team debug keystore from the `DEBUG_KEYSTORE_B64` secret (see [Shared debug keystore](#shared-debug-keystore-for-qa-builds)). Register that keystore's SHA-1 and SHA-256 on the `com.sparkwave.walletatease.dev` Firebase app once.
- **Release:** register the release key's fingerprints once it exists. With Play App Signing, also register the **app signing key** fingerprints shown in Play Console (Setup, App integrity); the upload key alone is not enough for installs from Play.
- After adding fingerprints, download `google-services.json` again.

## Firebase App Distribution (testers)

**Manual uploads only with explicit confirmation.** Uploading sends a build to real testers. In CI, a push to `main` uploads a QA build automatically (that is the agreed pipeline); Prod uploads wait for an environment reviewer.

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

## CI/CD with GitHub Actions

The repository has automated pipelines for building, testing and distributing the app. See `.github/workflows/` and the diagram below.

### Pipelines

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph TRIG["TRIGGER : Git event"]
        direction TB
        T1["`**Pull request**
any branch to main`"]
        T2["`**Push to main**
or release tag`"]
        T3["`**Manual**
workflow_dispatch`"]
    end
    subgraph CI["CI : android-ci.yml"]
        direction TB
        C1["`**Unit tests**
testDebugUnitTest`"]
        C2["`**Lint**
lintDebug`"]
        C3["`**Build debug APK**
assembleDebug`"]
        C4["`**Firestore rules**
emulator tests`"]
        C1 --> C2
        C2 --> C3
    end
    subgraph DIST["DISTRIBUTE : android-distribute.yml"]
        direction TB
        D1["`**QA**
debug APK → qa group`"]
        D2["`**Prod**
signed APK → prod groups`"]
    end
    subgraph PLAY["PLAY : android-play.yml"]
        direction TB
        P1["`**Build AAB**
bundleRelease`"]
        P2["`**Upload**
internal track by default`"]
        P1 --> P2
    end
    subgraph INST["INSTRUMENTED : android-instrumented.yml"]
        direction TB
        I1["`**Daily**
2 AM UTC`"]
        I2["`**API 35 emulator**
connectedDebugAndroidTest`"]
        I1 --> I2
    end
    TRIG --> CI
    CI --> DIST
    DIST --> PLAY
    classDef trig fill:#E3F2FD,stroke:#1565C0,color:#0D47A1
    classDef ci fill:#ECEFF1,stroke:#455A64,color:#263238
    classDef dist fill:#FFF3E0,stroke:#EF6C00,color:#E65100
    classDef play fill:#E8F5E9,stroke:#2E7D32,color:#1B5E20
    classDef inst fill:#FCE4EC,stroke:#C2185B,color:#880E4F
    class T1,T2,T3 trig
    class C1,C2,C3,C4 ci
    class D1,D2 dist
    class P1,P2 play
    class I1,I2 inst
    style TRIG stroke:#1565C0
    style CI stroke:#455A64
    style DIST stroke:#EF6C00
    style PLAY stroke:#2E7D32
    style INST stroke:#C2185B
```

| Workflow | Triggers | Jobs | Environments | Notes |
|---|---|---|---|---|
| `android-ci.yml` | `pull_request` (all branches), `push` to any branch except tags, `workflow_dispatch`, `workflow_call` | `unit-test-lint-build` (unit tests, lint, debug APK), `firestore-rules` (emulator) | none | Runs on every PR and push. Uploads test reports and debug APK artifact. |
| `android-distribute.yml` | `push` to `main` → QA; `push` tag `v*` → QA + Prod; `workflow_dispatch` input `target: qa / prod / both` | calls `android-ci.yml`, then `distribute-qa` and `distribute-prod` | `firebase-qa`, `firebase-prod` | QA ships automatically on push to `main` (no reviewer). Prod runs only from `main` or a `v*` tag and waits for a `firebase-prod` reviewer. Version code = `100 + run_number` of this workflow. |
| `android-play.yml` | `workflow_dispatch` (inputs `track`, `status`, `user_fraction`), `release: published` → internal | calls `android-ci.yml`, then `play-upload` (AAB, mapping, `r0adkll/upload-google-play`) | `google-play` | **Only with explicit confirmation.** Runs only from `main` or a `v*` tag and waits for a `google-play` reviewer. Version code = `100 + run_number` of this workflow. Reads release notes from `distribution/whatsnew/whatsnew-en-US`. |
| `android-instrumented.yml` | `schedule` daily 2 AM UTC, `workflow_dispatch` | `connectedDebugAndroidTest` on API 35 emulator (Pixel 6 profile) | none | Uploads XML results and reports. Takes about 15 minutes. |

### Triggers

- **Pull requests** run CI only (tests, lint, build). No distribution.
- **Push to `main`** runs CI, then uploads a debug APK to the `qa` group in Firebase App Distribution.
- **Push a tag `v*`** (e.g. `v1.3.0`) runs CI, then uploads to both `qa` and `prod` groups.
- **Manual dispatch** of the distribute workflow lets you choose `qa`, `prod` or `both`. `prod` and `both` only ship from `main` or a `v*` tag; from any other ref the `prod-ref-guard` job fails with "Prod distribution runs only from main or a v* tag" (QA still runs for `both`).
- **Manual dispatch** of the Play workflow lets you choose the track (`internal`, `alpha`, `beta`, `production`, default `internal`), status (`completed`, `draft`, `halted`, `inProgress`) and an optional staged rollout fraction (greater than 0 and less than 1). It only runs from `main` or a `v*` tag; from any other ref the `play-ref-guard` job fails with a clear message.
- **GitHub release published** uploads to the **internal** track automatically (safe default). Promote it from there (see [Promoting a release](#promoting-a-release)).
- **Pushes never upload to Play.** Only a manual dispatch or a published GitHub release does.
- **Nightly** instrumented tests run every night at 2 AM UTC on an API 35 emulator.

All production uploads (Prod distribution and Play) require GitHub Environment approval from a designated reviewer.

**Duplicate CI runs are expected.** A pull request from a branch in this repository runs `android-ci.yml` twice (once for the push, once for the pull request), and a push to `main` or a `v*` tag runs it once on its own and once inside `android-distribute.yml` (which calls CI before it ships). Both results are the same SHA; the one inside Distribute is the gate for delivery.

### Environments and secrets

Create three GitHub Environments in the repository settings: `firebase-qa`, `firebase-prod` and `google-play`. Add required reviewers to `firebase-prod` and `google-play`.

Recommended: also set **Deployment branches and tags** to "Selected branches and tags" on `firebase-prod` and `google-play`, with the rules `main` (branch) and `v*` (tag). The workflows already refuse other refs; the environment rule enforces the same thing on GitHub's side, even if a workflow file is changed on a branch.

| Name | Kind | Used by | Content |
|---|---|---|---|
| `GOOGLE_SERVICES_DEBUG_JSON_B64` | secret | CI, QA | base64 of `app/src/debug/google-services.json` |
| `GOOGLE_SERVICES_RELEASE_JSON_B64` | secret | Prod, Play | base64 of `app/src/release/google-services.json` |
| `FIREBASE_DISTRIBUTION_CREDENTIALS_JSON_B64` | secret | QA, Prod | base64 of the App Distribution service account key |
| `DEBUG_KEYSTORE_B64` | secret | QA (required), Instrumented (optional) | base64 of the shared team debug keystore (`debug.keystore`), see below |
| `ANDROID_UPLOAD_KEYSTORE_B64` | secret | Prod, Play | base64 of the upload keystore (`.jks`) |
| `ANDROID_UPLOAD_KEYSTORE_PASSWORD` | secret | Prod, Play | keystore password |
| `ANDROID_UPLOAD_KEY_ALIAS` | secret | Prod, Play | key alias |
| `ANDROID_UPLOAD_KEY_PASSWORD` | secret | Prod, Play | key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | secret | Play | Play Console service account JSON (plain text, not base64) |
| `FIREBASE_QA_GROUPS` | variable | QA | default `qa` |
| `FIREBASE_PROD_GROUPS` | variable | Prod | default `prod` |

The CI workflow passes without the debug `google-services.json` secret (the plugin uses WARN strategy), so PRs from forks run successfully.

#### Base64 encoding a file

macOS/Linux:

```bash
base64 -i app/src/debug/google-services.json | pbcopy    # copies to clipboard
base64 -i ~/keys/walletatease-upload.jks | pbcopy
```

Windows PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("app\src\debug\google-services.json")) | Set-Clipboard
```

Paste the result into the secret value field in GitHub.

#### Shared debug keystore for QA builds

AGP signs debug builds with `~/.android/debug.keystore` and creates a new one when it is missing, so a fresh CI runner would sign every QA build with a different key. Testers then can't install a QA build over the previous one ("signatures don't match"; uninstalling wipes the dev app's local data), and Google sign-in fails because the new SHA-1 is never registered. To avoid that, `distribute-qa` decodes `DEBUG_KEYSTORE_B64` to `$HOME/.android/debug.keystore` before Gradle runs and fails fast if the secret is missing. The instrumented job uses it when present.

One-time setup:

1. Pick one debug keystore for the team (for example the one whose SHA is already registered on the `.dev` Firebase app), or create one with the standard debug values:

   ```bash
   keytool -genkeypair -v -keystore ~/keys/walletatease-debug.keystore \
     -storepass android -alias androiddebugkey -keypass android \
     -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
   ```

   AGP expects the default debug values: store password `android`, alias `androiddebugkey`, key password `android`.

2. Base64-encode it and add it as the `DEBUG_KEYSTORE_B64` secret (repository secret, or on the `firebase-qa` environment):

   ```bash
   base64 -i ~/keys/walletatease-debug.keystore | pbcopy
   ```

3. Read its fingerprints and add the SHA-1 and SHA-256 to the `com.sparkwave.walletatease.dev` app in Firebase (Project settings, Your apps, Add fingerprint):

   ```bash
   keytool -list -v -keystore ~/keys/walletatease-debug.keystore -alias androiddebugkey -storepass android
   ```

4. Download the `.dev` `google-services.json` again and update `GOOGLE_SERVICES_DEBUG_JSON_B64`.
5. Optional: copy the same keystore to `~/.android/debug.keystore` on developer machines so local debug builds can also upgrade QA installs.

Keep the keystore file out of the repository and never print it in a workflow log.

### Version code in CI

CI builds use version code `100 + github.run_number` (passed as `-Pwalletatease.versionCode=<n>`), which stays above the hard-coded 4 in `app/build.gradle.kts`. Local builds keep using 4 unless you override it manually.

- **Each workflow has its own `run_number`.** `android-distribute.yml` (QA and Prod) and `android-play.yml` count separately, so a Play build and a Firebase build made the same day usually have different codes, and one counter can be behind the other.
- **Re-running a run reuses its number.** "Re-run jobs" keeps the same `run_number`, so it builds the same version code again. If the upload of that run already succeeded, the re-run is rejected (`Version code <n> has already been used`); start a new run instead.

### Running workflows manually

1. Go to Actions, select the workflow, click "Run workflow".
2. Choose the branch: `main` or a `v*` tag for Prod and Play (other refs are rejected); any branch for QA.
3. For `android-distribute.yml`, pick the target (`qa`, `prod` or `both`).
4. For `android-play.yml`, pick the track (`internal`, `alpha`, `beta`, `production`; see the track table below), status (`completed` for immediate release, `draft` to review in Play Console first, `inProgress` or `halted` with `user_fraction` for staged rollout), and the optional staged rollout fraction (greater than 0 and less than 1, e.g. `0.1`).
5. Wait for environment approval if required.

### Promoting a release

Play tracks, as named in the workflow (Play API) and in Play Console:

| `track` input | Play Console name | Who gets it |
|---|---|---|
| `internal` | Testing › Internal testing | Up to 100 listed testers, available within minutes. The default for dispatch and for published GitHub releases. |
| `alpha` | Testing › Closed testing | Testers you invite by email list or Google Group. |
| `beta` | Testing › Open testing | Anyone who opts in from the Play listing. |
| `production` | Production | Everyone in the selected countries. |

Promotion path: **internal → closed (`alpha`) → open (`beta`) → production.**

1. Publish a GitHub release, or dispatch `android-play.yml` with `track: internal` and `status: completed`. Test it with the internal testers.
2. Closed testing: promote the same release in Play Console (Testing › Internal testing › Promote release › Closed testing), or dispatch with `track: alpha`.
3. Open testing: promote to Open testing in Play Console, or dispatch with `track: beta`.
4. Production: promote in Play Console, or dispatch with `track: production`. For a staged rollout use `status: inProgress` with `user_fraction: 0.1` (10%).
5. To raise the rollout percentage of an existing production release, or to finish it, use Play Console (Production › Releases › Manage rollout). Dispatching again with `status: completed` also finishes at 100%, but as a new release.

Rules to know:

- **New personal developer accounts need a closed test first.** A personal Play developer account created after 13 November 2023 must run a closed test (`alpha`) with at least 12 testers who stay opted in for at least 14 continuous days, then apply for production access in Play Console. Until that is granted, Open testing (`beta`) and Production can't be used, and uploads to them fail. Organization accounts are exempt.
- **`user_fraction` must be greater than 0 and less than 1.** The Play API rejects `inProgress` with `1.0`, so the workflow rejects `user_fraction >= 1` before it builds. To roll out to everyone, use `status: completed` without a fraction.
- **Every dispatch uploads a new AAB** with a new version code and creates a new release on the chosen track. To move an existing release to another track, or to change its rollout, use Play Console instead of re-dispatching.

### CI troubleshooting

| Error or symptom | Cause and fix |
|---|---|
| `GOOGLE_SERVICES_DEBUG_JSON_B64 secret is not configured` | The secret is missing or empty. Base64-encode the file and add it to the repository secrets or the environment. |
| `GOOGLE_SERVICES_RELEASE_JSON_B64 secret is not configured` | The secret is missing. Base64-encode `app/src/release/google-services.json` and add it. |
| `ANDROID_UPLOAD_KEYSTORE_B64 secret is not configured` | The keystore secret is missing. Base64-encode the `.jks` file and add it. |
| `Decoded keystore file is empty or missing` | The base64 string is malformed or empty. Re-encode the keystore and update the secret. |
| `FIREBASE_DISTRIBUTION_CREDENTIALS_JSON_B64 secret is not configured` | The App Distribution service account key is missing. Download it from Google Cloud IAM, base64-encode it, and add it. |
| `PLAY_SERVICE_ACCOUNT_JSON secret is not configured` | The Play Console service account JSON is missing. Download it from Google Cloud IAM and add it as a plain-text secret (not base64). |
| Unit tests pass locally but fail in CI | Check the JDK version (CI uses Temurin 25). Check for timezone, locale or filesystem case-sensitivity differences. |
| Lint fails in CI but passes locally | CI runs `lintDebug` on a clean build. Run `./gradlew clean :app:lintDebug` locally to reproduce. |
| Instrumented tests time out or hang | The emulator may not have started correctly. Re-run the workflow. If it persists, check the emulator runner logs for KVM errors (for example `/dev/kvm` permission denied). |
| Distribution upload succeeds but testers don't get notified | Check that the group alias (default `qa`) exists in Firebase App Distribution and has testers. |
| Play upload fails with `403` or permission denied | The service account lacks the "Release Manager" or "Release Editor" role in Play Console. Add it under Users and permissions. |
| Play upload fails with `Version code <n> has already been used` | The version code must increase for every upload. A new run uses a higher `100 + run_number`; a **re-run** of the same run reuses its number and fails again, so start a new run. |
| `user_fraction must be a number greater than 0 and less than 1` | The fraction was `1.0` or out of range. Use a value such as `0.1`, or `status: completed` without a fraction for 100%. |
| `Google Play upload runs only from main or a v* tag` / `Prod distribution runs only from main or a v* tag` | The workflow was dispatched from another branch. Dispatch it from `main` or a `v*` tag. |
| `DEBUG_KEYSTORE_B64 secret is not configured` | QA builds need the shared team debug keystore. Add it as described in [Shared debug keystore](#shared-debug-keystore-for-qa-builds). |
| QA build won't install over the previous one ("signatures don't match") | The QA builds were signed with different debug keys. Set `DEBUG_KEYSTORE_B64` once; testers uninstall one last time, then builds upgrade in place. |
| Upload to `beta` or `production` fails for a new personal developer account | Production access isn't granted yet. Run a closed test (`alpha`) with 12+ testers for 14 days and apply for production access in Play Console. |
| Release notes don't appear in Play Console | Check `distribution/whatsnew/whatsnew-en-US` has content (max 500 characters). The file must have no extension and be in that exact path. |
| Workflow runs old code after a push | Check the branch selector at the top of the workflow run. The workflow runs the code from the commit that triggered it, not the latest code. |
| `No matching client found for package name` in CI | The base64-decoded `google-services.json` doesn't list the package name (`com.sparkwave.walletatease.dev` or `com.sparkwave.walletatease`). Download the file again from Firebase after adding the Android app and registering the SHA fingerprints. |

## Release signing

The release build is signed when all four signing properties are present: `walletatease.signing.storeFile`, `walletatease.signing.storePassword`, `walletatease.signing.keyAlias` and `walletatease.signing.keyPassword`. These are read from `local.properties` or environment variables. Without them, the release build stays unsigned.

### Local setup

1. Create an upload keystore outside the repo:

   ```bash
   keytool -genkeypair -v -keystore ~/keys/walletatease-upload.jks \
     -alias walletatease -keyalg RSA -keysize 4096 -validity 10000
   ```

   Choose strong passwords and back up the keystore. Losing it blocks updates unless Play App Signing can reset the upload key.

2. Add these lines to `local.properties`:

   ```properties
   walletatease.signing.storeFile=/absolute/path/to/keys/walletatease-upload.jks
   walletatease.signing.storePassword=<your-store-password>
   walletatease.signing.keyAlias=walletatease
   walletatease.signing.keyPassword=<your-key-password>
   ```

3. Register the key's SHA-1 and SHA-256 in Firebase:

   ```bash
   ./gradlew signingReport
   ```

   Copy the SHA-1 and SHA-256 from the `release` config and add them to the Firebase Android app. Download `google-services.json` again.

4. Enroll in Play App Signing when creating the Play app (next section). Google will generate an app signing key and you'll upload builds signed with your upload key. The app signing key's SHA-1 and SHA-256 (shown in Play Console, Setup, App integrity) must also be registered in Firebase for Google sign-in to work on Play installs.

5. Build the signed release:

   ```bash
   ./gradlew :app:assembleRelease    # APK in app/build/outputs/apk/release/
   ./gradlew :app:bundleRelease      # AAB in app/build/outputs/bundle/release/
   ```

### CI setup

The CI workflows read the same properties from environment variables:

- `WALLETATEASE_SIGNING_STORE_FILE`
- `WALLETATEASE_SIGNING_STORE_PASSWORD`
- `WALLETATEASE_SIGNING_KEY_ALIAS`
- `WALLETATEASE_SIGNING_KEY_PASSWORD`

The workflows base64-encode the keystore and pass it as `ANDROID_UPLOAD_KEYSTORE_B64`, then decode it to a temp file and set `WALLETATEASE_SIGNING_STORE_FILE` to that path. The passwords and alias are passed directly as secrets. See "Environments and secrets" above.

## APK vs App Bundle

| APK | App Bundle (AAB) |
|---|---|
| **What it is:** The installable file Android uses. Every Android app is installed from an APK. | **What it is:** A publishing format that contains all the app's compiled code and resources but is not installable. Play generates optimized APKs from it. |
| **Size:** Contains all resources (all screen densities, all languages, all architectures) even if the device only needs one. Larger download. | **Size:** Play generates split APKs tailored to each device (only the density, language and architecture it needs). Smaller download, typically 15-30% less. |
| **Signing:** Signed with your key. The same signature forever. | **Signing:** Signed with your upload key. Play re-signs it with the app signing key (Google holds it). Lets Google reset your upload key if you lose it. |
| **Installation:** Can be sideloaded (`adb install`, file manager, App Distribution). Works on any device. | **Installation:** Cannot be sideloaded directly. Only Play can generate and serve the split APKs to devices. For local testing, use `bundletool` (below). |
| **Play Console:** Deprecated for new apps since August 2021. Existing apps can still upload APKs. | **Play Console:** Required for new apps. Lets Play deliver optimized splits and do on-demand feature modules. |
| **When to use:** Firebase App Distribution (testers install it directly). Local testing. Legacy devices. | **When to use:** Play Console uploads (internal, closed, open and production tracks). It's the only option for new apps. |

**Recommendation:** Use APKs for App Distribution (testers), AABs for Play Console (all testing tracks and production). The workflows follow this: `android-distribute.yml` builds APKs, `android-play.yml` builds AABs.

## Google Play beta deployment (with a bundle)

This is the full flow from creating the Play Console app to uploading a signed AAB via CI.

### One-time Play Console setup

1. **Create the app** in Play Console (https://play.google.com/console):
   - Choose "Create app".
   - App name: **Wallet@Ease** (30 characters max; this is the user-visible name).
   - Default language: English (United States).
   - App or game: App.
   - Free or paid: Free.
   - Accept the declarations and create the app.

2. **Enroll in Play App Signing:**
   - Go to Setup › App integrity › App signing.
   - Choose "Use Play App Signing" (Google generates the app signing key; you sign with the upload key).
   - If you already have a signing key you want to keep, choose "Use the same key" and export it. Otherwise, let Play generate a new app signing key.
   - **Critical:** Copy the **app signing key certificate** SHA-1 and SHA-256 (shown on the same page under "App signing key certificate") and register them in Firebase (Android app settings, Add fingerprint). Without this, Google sign-in will not work for installs from Play.

3. **Store listing** (Setup › Store listing):
   - Fill the listing from `docs/store/listing.md`:
     - App name: Wallet@Ease (30 chars max, already set above)
     - Short description: 80 chars max
     - Full description: 4000 chars max
   - Upload the 512×512 icon and the 1024×500 feature graphic from `docs/store/`.
   - Upload screenshots from `docs/store/screenshots/` (phone and tablet, at least 2 per category).
   - App category: Finance.
   - Contact details: email and optional website.

4. **Privacy policy URL** (Setup › App content › Privacy policy):
   - Play requires a **public https privacy policy URL before the app can be submitted** (any track). The in-app copy `app/src/main/assets/legal/privacy_policy.html` is a local asset the app shows offline, so it is not enough on its own: publish the same policy on a public https page (fill in any placeholder text, such as contact details, in the hosted copy).
   - Enter that URL in Play Console.
   - Update `PRIVACY_URL` and `TERMS_URL` in `core/legal/LegalDocuments.kt` to the hosted URLs and bump `LegalDocuments.VERSION` ([design/security.md](design/security.md#legal-pages)).

5. **Data safety form** (Setup › App content › Data safety):
   - Answer from the summary in [design/security.md](design/security.md#data-safety-summary):
     - Collects: email, name, user id (account management); financial info (app functionality); crash logs and diagnostics (optional, from Crashlytics).
     - Financial info is only sent to servers when the user enables cloud sync or uses shared ledgers or trips (both require sign-in).
     - Approximate or precise location: used on device only (place reminders).
     - Data encrypted in transit: yes.
     - Users can request account and data deletion: yes (contact email).

6. **Content rating** (Setup › App content › Content rating):
   - Complete the IARC questionnaire: Finance utility, no user-generated public content, no ads.

7. **Target audience** (Setup › App content › Target audience):
   - Not directed at children under 13.

8. **App access** (Setup › App content › App access):
   - All features require sign-in. Add a note and provide a test account for review (email/password account, not Google).

9. **Ads** (Setup › App content › Ads):
   - Declare that the app contains no ads.

10. **Countries/regions** (Setup › Countries/regions):
    - Select the countries where the app will be available (default: all).

### Service account for CI

The `android-play.yml` workflow uploads to Play via the API. It needs a service account with the "Release Manager" or "Release Editor" role.

1. **Create a service account** in Google Cloud (https://console.cloud.google.com):
   - Go to IAM & Admin › Service accounts.
   - Create a service account (name it e.g. `walletatease-play-upload`).
   - Grant it the "Service Account User" role (this is on the Google Cloud project).
   - Create and download a JSON key.

2. **Link the service account to Play Console:**
   - In Play Console, go to Setup › API access.
   - Link your Google Cloud project if not already linked.
   - Under Service accounts, click "Grant access" for the service account you just created.
   - Grant it the "Release Manager" or "Release Editor" role (not "Service Account User"; that's a Google Cloud role). This lets it upload and create releases.
   - Save.

3. **Add the JSON key to GitHub:**
   - Copy the entire contents of the service account JSON key file.
   - In GitHub, go to Settings › Secrets and variables › Actions › Secrets.
   - Create a new secret named `PLAY_SERVICE_ACCOUNT_JSON` and paste the JSON as-is (plain text, not base64). Add it to the `google-play` environment.

### First manual upload

The Play Console API cannot create the app or upload the first release. The first AAB must be uploaded manually in the web UI. After that, the workflow can upload.

1. **Build the signed AAB locally:**

   ```bash
   ./gradlew :app:bundleRelease
   ```

   The AAB lands in `app/build/outputs/bundle/release/app-release.aab`.

2. **Upload to an internal testing track:**
   - In Play Console, go to Testing › Internal testing.
   - Click "Create new release".
   - Upload `app-release.aab`.
   - Enter release notes.
   - Review and roll out to internal testing.

3. **Verify the upload:**
   - Add yourself to the internal testing track (Testing › Internal testing › Testers › Manage).
   - Copy the opt-in URL and open it on a device.
   - Install the app and verify Google sign-in works. If it doesn't, check that the app signing key SHA-1 and SHA-256 are registered in Firebase.

After the first manual upload, the `android-play.yml` workflow can upload subsequent releases.

### Uploading via CI

1. **Dispatch the `android-play.yml` workflow** manually from `main` or a `v*` tag (Actions › Google Play Upload › Run workflow), or **publish a GitHub release** (uploads to `internal`). A push to `main` never uploads to Play; it only ships a QA build to Firebase App Distribution.
2. Choose the track (`internal` (default), `alpha`, `beta`, `production`; see [Promoting a release](#promoting-a-release)), status (`completed`, `draft`, `halted`, `inProgress`) and the optional `user_fraction` (staged rollout, greater than 0 and less than 1).
3. The workflow runs CI first, then builds the signed AAB and uploads it to Play Console via `r0adkll/upload-google-play`.
4. Release notes come from `distribution/whatsnew/whatsnew-en-US` (max 500 characters, no file extension).
5. If the R8 mapping file `app/build/outputs/mapping/release/mapping.txt` exists, it's uploaded automatically. It is produced only when minify is enabled for the release build (today it isn't, so nothing is uploaded).

**Example: staged rollout to production**

1. Dispatch with `track: production`, `status: inProgress`, `user_fraction: 0.1` (10% of users).
2. Monitor crash reports for 24-48 hours.
3. Raise the percentage (for example to 50%) in Play Console, Production › Releases › Manage rollout. Don't re-dispatch for this: each dispatch uploads a new AAB with a new version code.
4. Finish the rollout in Play Console (Complete rollout). `user_fraction: 1.0` is rejected; to ship a new build straight to 100%, dispatch with `status: completed` and no fraction.

Or, to release immediately without staging: dispatch with `track: production` and `status: completed`.

### Local testing with bundletool

You can't install an AAB directly on a device (`adb install app-release.aab` fails). Use `bundletool` to generate device-specific APKs:

1. **Download `bundletool`** from https://github.com/google/bundletool/releases (the `.jar`).

2. **Generate APKs for a connected device:**

   ```bash
   java -jar bundletool.jar build-apks \
     --bundle=app/build/outputs/bundle/release/app-release.aab \
     --output=app-release.apks \
     --connected-device \
     --ks=~/keys/walletatease-upload.jks \
     --ks-key-alias=walletatease
   ```

   This creates `app-release.apks` (a zip of split APKs tailored to the connected device).

3. **Install the APKs:**

   ```bash
   java -jar bundletool.jar install-apks --apks=app-release.apks
   ```

   The app installs on the connected device exactly as Play would deliver it.

4. **Inspect what's inside the bundle:**

   ```bash
   java -jar bundletool.jar dump manifest --bundle=app-release.aab
   java -jar bundletool.jar get-size total --bundle=app-release.aab
   ```

This is useful to test the exact split APKs a device will receive before uploading to Play.

## Versioning

`app/build.gradle.kts`, `defaultConfig`: `versionCode = 4`, `versionName = "1.3"` at the time of writing.

- Increase `versionCode` by 1 for every build that goes to testers or Play. Play and App Distribution reject a code they already have.
- Change `versionName` for user-visible releases (`1.4`, `1.4.1`). Debug builds append `-dev`.
- `BuildConfig.VERSION_NAME` is written into backup `meta.appVersion`.
- **In CI:** version code is overridden to `100 + github.run_number` via `-Pwalletatease.versionCode=<n>`. It stays above the hard-coded 4. Each workflow has its own `run_number` (Distribute for QA/Prod, Play for the AAB), so their codes are independent, and re-running a run reuses the same number (see [Version code in CI](#version-code-in-ci)). Local builds keep using 4 unless you override it manually:

  ```bash
  ./gradlew :app:assembleDebug -Pwalletatease.versionCode=105
  ```

  Optional: override the version name too with `-Pwalletatease.versionName="1.4.0"`. Both can be set via environment variables (`WALLETATEASE_VERSION_CODE`, `WALLETATEASE_VERSION_NAME`).

## Play Console checklist (short form)

For the complete step-by-step process, see "Google Play beta deployment (with a bundle)" above. This is the quick checklist:

1. **App and listing:** create the app (default language, app, free). Fill the store listing from `docs/store/listing.md` (title up to 30 characters, short description up to 80, full description up to 4,000), with the screenshots in `docs/store/screenshots/`, the 512×512 icon and the 1024×500 feature graphic from `docs/store/`.
2. **Enroll in Play App Signing** and register the **app signing key** SHA-1 and SHA-256 (shown in Play Console, Setup, App integrity) in Firebase so Google sign-in works for Play installs.
3. **Privacy policy URL:** host `app/src/main/assets/legal/privacy_policy.html` on a public https URL and enter it in Play Console. Update `PRIVACY_URL` and `TERMS_URL` in `core/legal/LegalDocuments.kt` and bump `VERSION` ([design/security.md](design/security.md#legal-pages)).
4. **Data safety form:** answer from [design/security.md](design/security.md#data-safety-summary) and `docs/store/listing.md`: email, name and user id (account management); financial info (app functionality, only stored in the cloud when sync or sharing is used); crash logs and diagnostics (Crashlytics); approximate or precise location used on device only; data encrypted in transit; account and data deletion by request.
5. **Content rating:** complete the IARC questionnaire (finance utility, no user-generated public content, no ads).
6. **Target audience:** not directed at children under 13.
7. **App access:** sign-in is required; provide a test account for review.
8. **Ads:** declare that the app contains no ads.
9. **Service account for CI:** create a service account with "Release Manager" or "Release Editor" role in Play Console, download its JSON key, and add it as `PLAY_SERVICE_ACCOUNT_JSON` to GitHub.
10. **First manual upload:** build a signed AAB (`./gradlew :app:bundleRelease`) and upload it manually to the internal testing track in Play Console. **Only with explicit confirmation.** After that, CI can upload.
11. **Tracks:** roll out internal → closed (`alpha`) → open (`beta`) → production. New personal developer accounts need a closed test with at least 12 testers for 14 days before production access (see [Promoting a release](#promoting-a-release)).
