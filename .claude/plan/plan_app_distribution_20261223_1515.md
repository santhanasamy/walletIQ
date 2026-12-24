# Plan: Firebase App Distribution

Status: **Approved (developer, 2026-12-23 15:26)**
Created: 2026-12-23 15:15
Depends on: `plan_crashlytics_variants_20261223_1450.md`. That plan sets up the debug and release build types and their per-build-type `google-services.json` files. This work runs after Phase 2 (the tests), because both touch the build.

## 1. Intent
Upload app builds to Firebase App Distribution with one Gradle command, so testers get each new build by email or through the Firebase tester app.

## 2. Decisions (developer, 2026-12-23)

| Topic | Decision |
|---|---|
| Builds | Configure both build types. **Debug works now.** It uploads to the dev Firebase app `com.app.walletiq.dev`. **Release works later**, once a release signing key exists, which is out of scope here. |
| Auth | **Service account JSON key.** Its path comes from `local.properties` or an environment variable, and it is never committed. |
| Testers | A **tester group** managed in the Firebase console. The default group alias is `qa`, and `local.properties` can override it. |
| Release notes | A **text file in the repo** that the developer edits for each build. |
| In-app update prompt | **None.** Testers are notified by email or the tester app only, so no App Distribution SDK goes into the app. |

## 3. Approaches

| | Approach | Pros | Cons |
|---|---|---|---|
| **A** | **App Distribution Gradle plugin** (`com.google.firebase.appdistribution`), giving `./gradlew assembleDebug appDistributionUploadDebug` (**chosen**) | Runs through Gradle, so nothing else is installed. Each build type has its own config. Reads the app ID from the per-build-type `google-services.json`. Ready for CI. | Another Gradle plugin, which must work with AGP 9.5.3 and Kotlin 2.2.21. The builder verifies this. |
| **B** | Firebase CLI (`firebase appdistribution:distribute`) | Doesn't touch the build. | Needs Node and firebase-tools installed, plus the app ID passed by hand for each build. |
| **C** | fastlane plugin | Common in CI pipelines. | Needs Ruby and fastlane, and there's no fastlane in this repo. Too heavy. |

## 4. Design

### 4.1 Gradle
- **Root `build.gradle.kts`:** `id("com.google.firebase.appdistribution") version "<v>" apply false`. Use the newest version that works with AGP 9.5.3 and Kotlin 2.2.21. The builder verifies it with a real `appDistributionUpload` dry path.
- **`app/build.gradle.kts`:** apply the plugin, then configure the `firebaseAppDistribution { }` block for both `debug` and `release` in `buildTypes`:
  - `artifactType = "APK"`
  - `serviceCredentialsFile`: the first match wins:
    1. `firebase.distribution.credentials` in `local.properties`
    2. the `FIREBASE_DISTRIBUTION_CREDENTIALS` environment variable
    3. not set, so the plugin falls back to its own lookup (`GOOGLE_APPLICATION_CREDENTIALS`) and gives a clear error if nothing is found
  - `groups`: `firebase.distribution.groups` in `local.properties`, defaulting to `"qa"`
  - `releaseNotesFile = "distribution/release-notes.txt"`, at the repo root
  - The app ID isn't set, so the plugin reads it from the build type's `google-services.json`.
- **`local.properties` reading:** done with `java.util.Properties` at configuration time. A missing file or key must not fail the build. Missing values only matter when an upload task runs.

### 4.2 Files
- **`distribution/release-notes.txt`:** a committed starter text, such as "Internal test build". The developer edits it for each upload.
- **`.gitignore`:** add `*service-account*.json` and `firebase-distribution-credentials.json` as extra safety. The key should live **outside** the repo.

### 4.3 README: "Distributing test builds"
One-time setup, per Firebase project:
1. Open App Distribution in the console and accept the terms.
2. Create a tester group with the alias `qa` and add testers.
3. In Google Cloud, go to IAM, then Service accounts, and create a key. Give it the role **Firebase App Distribution Admin**, and download the JSON to a path outside the repo.
4. Add `firebase.distribution.credentials=/absolute/path/key.json` to `local.properties`. Optionally add `firebase.distribution.groups=qa,beta`.

Each upload:
1. Edit `distribution/release-notes.txt`.
2. Bump `versionCode` in `app/build.gradle.kts`, if needed.
3. Run `./gradlew assembleDebug appDistributionUploadDebug`.

Release builds can't be uploaded until a release signing config exists, because App Distribution rejects unsigned APKs.

## 5. Verification
- `./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest` passes **without** any credentials configured.
- `./gradlew :app:tasks --all | grep appDistributionUpload` lists the Debug and Release tasks.
- With no credentials, `./gradlew :app:appDistributionUploadDebug` fails fast with a clear authentication error, not a build-script crash.
- **Real upload:** run only after the developer supplies a key, and **only with explicit developer confirmation**, because it publishes a build to testers.

## 6. Out of scope
- Release signing and keystore setup
- CI pipeline setup
- The in-app tester SDK
- Automatic version bumping

## 7. Execution
- **One task, D1:** plugin, config, release-notes file, `.gitignore` and README. One implementer and one reviewer, run subagent-driven.
- Runs after Phase 2 (the tests) completes.
- No commits. Ask before each commit or push, and ask before any real upload.
