# External services and configuration

A list of everything Wallet@Ease uses outside the repository: the Firebase project, Cloud Firestore, Authentication, Crashlytics, App Distribution, Google Cloud, signing keys and local machine settings. How to *use* them (setup steps, uploads, rules deploys, Play) is in [deployment.md](deployment.md). How sync uses Firestore is in [design/sync.md](design/sync.md).

> **No secrets in this file.** It holds identifiers (project id, app ids, region) and the *locations* of secrets, never their values. Don't paste keys, passwords, service-account JSON or `google-services.json` contents here.

Facts marked **(live)** were read from the Firebase CLI (`firebase-tools` 16.0.1) on 2026-12-31. Re-check them in the console before relying on them.

## Overview

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph DEV["DEVELOPER MACHINE : Local secrets"]
        direction TB
        D1["`**local.properties**
        SDK path, distribution settings`"]
        D2["`**~/walletatease/keys/**
        keystores, SA key, fingerprints`"]
        D3["`**google-services.json**
        one per build type`"]
        D1 --> D2
        D2 --> D3
    end
    subgraph APP["ANDROID APP : Two build types"]
        direction TB
        A1["`**debug**
        com.sparkwave.walletatease.dev`"]
        A2["`**release**
        com.sparkwave.walletatease`"]
    end
    subgraph FB["FIREBASE : walletiq-46bf4"]
        direction TB
        F1["`**Authentication**
        Google, Email/Password`"]
        F2["`**Cloud Firestore**
        (default), nam5`"]
        F3["`**Crashlytics**
        crash reports only`"]
        F4["`**App Distribution**
        group qa`"]
    end
    subgraph GCP["GOOGLE CLOUD : Same project"]
        direction TB
        G1["`**OAuth clients**
        web client, Android clients`"]
        G2["`**Service account**
        App Distribution Admin`"]
        G3["`**IAM and billing**
        project owner account`"]
    end
    DEV --> APP
    APP --> FB
    FB --> GCP
    classDef local fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef app fill:#f5f5f5,stroke:#616161,color:#212121
    classDef fire fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef cloud fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class D1,D2,D3 local
    class A1,A2 app
    class F1,F2,F3,F4 fire
    class G1,G2,G3 cloud
    style DEV stroke:#1565c0
    style APP stroke:#616161
    style FB stroke:#ef6c00
    style GCP stroke:#2e7d32
```

## Firebase project

| Item | Value |
|---|---|
| Project id | `walletiq-46bf4` (set as `default` in `.firebaserc`) |
| Display name | WalletIQ **(live)**. Not shown to users. It can be renamed in the console; the id can't. |
| Project number | `499922381667` **(live)** |
| Default resource location | Not specified **(live)** |
| Console | https://console.firebase.google.com/project/walletiq-46bf4 |
| Billing plan | To confirm in the console (Spark or Blaze) |
| Environments | One project for both dev and prod. Separate projects are recommended before the Play launch ([deployment.md](deployment.md#firebase-project-setup-once-per-project)). |

The project kept the old name after the rename to Wallet@Ease; see [deployment.md](deployment.md#app-rename-walletiq-to-walletatease-2026-12-31).

### Android apps registered in the project

| Display name | Firebase App ID | Package | SHA fingerprints | Status |
|---|---|---|---|---|
| WalletIQ | `1:499922381667:android:0094dad1bc8b0980cf8156` | `com.app.walletiq` (old release) | 0 **(live)** | Old app. Remove once no tester needs it. |
| WalletIQDebug | `1:499922381667:android:fb66ea30e086b527cf8156` | `com.app.walletiq.dev` (old debug) | 2 (SHA-1 and SHA-256) **(live)** | Old app. Remove once no tester needs it. |
| Wallet@Ease Dev | `1:499922381667:android:03f753908cd969f1cf8156` | `com.sparkwave.walletatease.dev` (debug) | SHA-1 and SHA-256 of this machine's `debug.keystore` **(live)** | **Current** debug app. Added 2026-12-31. |
| Wallet@Ease | `1:499922381667:android:b66b5f49a18f12e2cf8156` | `com.sparkwave.walletatease` (release) | SHA-1 and SHA-256 of `walletatease-upload.jks` **(live)** | **Current** release app. Added 2026-12-31. Add the Play app signing key SHAs once Play is set up. |

The registered fingerprints were checked against `keytool` and `~/walletatease/keys/signing_fingerprints.txt` on 2026-12-31, and they match. Each `google-services.json` lists every app in the project, and the plugin picks the entry whose package matches the build.

### Config files (`google-services.json`)

| Build | Path | In git |
|---|---|---|
| debug | `app/src/debug/google-services.json` | No (git-ignored by `google-services.json` in `.gitignore`). Never print, copy or edit it. |
| release | `app/src/release/google-services.json` | No (git-ignored) |

- The Gradle plugin `com.google.gms.google-services` 4.6.0 reads them. `missingGoogleServicesStrategy = WARN`, so a missing file only warns, but a file without the current package fails the build (`No matching client found for package name …`).
- They generate `default_web_client_id`, which Google sign-in needs. Download them again after adding fingerprints or enabling a provider.
- Current files downloaded 2026-12-31 (debug 11:17, release 11:18), a few minutes after the fingerprints were added. At that point Firebase hadn't yet created the Android OAuth clients (type 1), so the files list only the web client (type 3). By 11:30 both new apps had an Android client with the certificate hash **(live, `firebase apps:sdkconfig`)**. Download both files again so they match.
- The previous files are kept next to them as `google-services-old-debug.json`. They aren't git-ignored, so move them out of the repo (for example to `~/walletatease/keys/`) or delete them.

## Authentication

| Item | Value |
|---|---|
| Providers | **Google** and **Email/Password** (project-wide) |
| Client SDK | `firebase-auth` (Firebase BoM 33.1.0) |
| Google sign-in | Credential Manager with `com.google.android.libraries.identity.googleid:googleid` 1.1.1. Uses the **web** OAuth client id (`default_web_client_id`). |
| Requirement | The signing key's SHA-1 and SHA-256 must be registered on the matching Android app. Without them sign-in fails with error 10 (DEVELOPER_ERROR). |
| Email verification | Used by the rebind rule and by invite acceptance (rules require a verified email). See [design/auth.md](design/auth.md). |
| Authorized domains | Expected to be the defaults (`walletiq-46bf4.firebaseapp.com`, `localhost`); not checked. The Android app doesn't depend on them. |

## Cloud Firestore

| Item | Value |
|---|---|
| Database | `(default)` **(live)** |
| Type and edition | Firestore Native, Standard **(live)** |
| Location | `nam5` (United States multi-region) **(live)**. It can't be changed after creation. |
| Created | 2026-12-26 **(live)** |
| Delete protection | Enabled **(live)** |
| Point-in-time recovery | Disabled **(live)**. The version retention period is 1 hour. |
| Composite indexes | None, and no field overrides **(live)**. The app's queries use single-field indexes only. |
| Client SDK | `firebase-firestore` (BoM 33.1.0) |
| Data layout | `ledgers/{ledgerId}` with sub-collections `members`, `categories`, `entries`, `recurring`, `budgets` and `settlements`, plus `invites/{ledgerId}_{emailLower}` and `users/{uid}`. Full layout: [design/sync.md](design/sync.md#firestore-data-layout). |
| Sync stamp | Every synced doc carries `updatedAt`, `updatedBy`, `serverUpdatedAt`, `deleted` and `schema = 12`. |

### Database creation

The production database was created on 2026-12-26 at 06:09 UTC **(live)**, most likely in the Firebase console (Build → Firestore Database → Create database). The repo has no CLI or Terraform script for it.

| Setting | Chosen value | Changeable later? |
|---|---|---|
| Database id | `(default)`, the one the Android SDK uses when no id is given | No (a named database would need a code change: `FirebaseFirestore.getInstance(app, "<id>")`) |
| Mode | Firestore **Native** (not Datastore mode) | No |
| Edition | **Standard** | No (create a new database) |
| Location | `nam5`, United States multi-region (Iowa and Oklahoma). The other US multi-region is `nam7`. | **No**, permanent |
| Starting rules | Replaced by `firestore.rules` (the start mode chosen in the wizard no longer matters) | Yes, by deploying the rules |
| Delete protection | Enabled **(live)**. The last database update was 2026-12-26 18:13 UTC, probably when this was turned on. | Yes |
| Point-in-time recovery | Disabled (version retention 1 hour) | Yes |
| Encryption | Google-managed keys (no CMEK) | No |
| Scheduled backups | None **(live)** | Yes |
| Existing backups | None **(live)** | — |
| TTL policies | None (no field overrides) **(live)** | Yes |

To check the settings again:

```bash
firebase firestore:databases:get "(default)" --project walletiq-46bf4
firebase firestore:backups:schedules:list --project walletiq-46bf4 --database "(default)"
```

To recreate the same database in a new project (for example a separate dev or prod project), run this only with explicit confirmation and after `firebase use <project>`:

```bash
firebase firestore:databases:create "(default)" --location nam5 --edition standard \
  --delete-protection ENABLED --point-in-time-recovery DISABLED
firebase deploy --only firestore:rules
```

Before real users arrive, consider turning on PITR (7-day recovery) and a daily backup schedule, for example `firebase firestore:backups:schedules:create --database "(default)" --recurrence DAILY --retention 7d`. Both add storage cost and need the Blaze plan.

### Security rules

| Item | Value |
|---|---|
| Source | `firestore.rules` (repo root) |
| Wiring | `firebase.json` → `firestore.rules` |
| Deploy | By hand: `firebase deploy --only firestore:rules`, only with explicit confirmation. The deployed copy can lag the repo. |
| Tests | `firestore-tests/` (Jest + `@firebase/rules-unit-testing` 3.x) against the emulator |
| Summary | [design/sync.md](design/sync.md#security-rules-summary) |

### Local emulator

| Item | Value |
|---|---|
| Firestore emulator | port `8080` |
| Emulator UI | port `4000` |
| Start | `firebase emulators:start --only firestore` (Node.js 18+, `npm install -g firebase-tools`) |
| Log | `firestore-debug.log` (repo root and `firestore-tests/`) |

## Crashlytics

| Item | Value |
|---|---|
| Gradle plugin | `com.google.firebase.crashlytics` 3.0.8 |
| SDK | `firebase-crashlytics` (BoM 33.1.0) |
| Data sent | Stack traces, device model, OS and app version. No finance data. |
| History | Starts again under each new Firebase app (crashes before the rename stay under `com.app.walletiq*`). |

## App Distribution

| Item | Value |
|---|---|
| Gradle plugin | `com.google.firebase.appdistribution` 5.3.1 |
| Target app | Taken from the build type's `google-services.json` |
| Tester groups | `firebase.distribution.groups` in `local.properties`, default `qa` (group **aliases**, comma-separated) |
| Credentials | Service-account key path in `firebase.distribution.credentials` (`local.properties`) or `FIREBASE_DISTRIBUTION_CREDENTIALS` (env) |
| Release notes | `distribution/release-notes.txt` |
| Upload | `./gradlew assembleDebug appDistributionUploadDebug`, only with explicit confirmation |
| After the rename | The new Firebase apps start with no testers. Add the `qa` group to them. |

## Google Cloud

The Firebase project **is** a Google Cloud project with the same id (`walletiq-46bf4`, number `499922381667`). Console: https://console.cloud.google.com/home/dashboard?project=walletiq-46bf4

| Item | Value |
|---|---|
| Owner account | The developer's personal Google account (not recorded here; see IAM in the console) |
| OAuth clients | Created automatically by Firebase: one **Web client** (its id becomes `default_web_client_id`) and one **Android client** per registered package + SHA-1. See APIs & Services → Credentials. |
| OAuth consent screen | Set up by Firebase for Google sign-in. Check the app name, support email and logo after the rename, because Google's account chooser shows the name from the consent screen. |
| Service account | One key for App Distribution, with the **Firebase App Distribution Admin** role. Key file: `~/walletatease/keys/walletiq-46bf4-<keyId>.json`. Read the account email in IAM → Service accounts; don't copy it out of the key file. |
| `gcloud` CLI | Not installed on the dev machine. Use the console or `firebase-tools`. |
| Enabled APIs | Expected: the ones Firebase enables for the products above (Identity Toolkit, Firestore, Crashlytics, App Distribution, Firebase Installations). Not checked; see APIs & Services → Enabled APIs. |

## Signing keys and fingerprints

All keys live **outside the repo** in `~/walletatease/keys/` (directory mode 700, files mode 600).

| File | What it is | Status |
|---|---|---|
| `debug.keystore` | Copy of this machine's `~/.android/debug.keystore` | SHA-1 and SHA-256 registered on Wallet@Ease Dev |
| `walletatease-upload.jks` | Release **upload** keystore | Created 2026-12-31. SHAs registered on the Wallet@Ease app. Not yet wired into `app/build.gradle.kts`. |
| `walletiq-46bf4-<keyId>.json` | App Distribution service-account key | In use |
| `signing_fingerprints.txt` | SHA-1 / SHA-256 for the debug and upload keys | Complete; Play app signing key still to add |

- **Back up** `walletatease-upload.jks` and its passwords somewhere safe (a password manager plus an offline copy). Losing it blocks Play updates unless Play App Signing resets the upload key.
- With Play App Signing, also register the **app signing key** fingerprints from Play Console (Setup → App integrity) on `com.sparkwave.walletatease`.
- Each developer machine has its own debug key, so register every machine's fingerprints.
- Suggested signing property names (nothing reads them yet): `walletatease.signing.storeFile`, `.storePassword`, `.keyAlias`, `.keyPassword`. See [deployment.md](deployment.md#release-signing-to-be-configured).

## Local machine configuration

| Setting | Where | Notes |
|---|---|---|
| `sdk.dir` | `local.properties` | Android SDK path |
| `firebase.distribution.credentials` | `local.properties` | Absolute path to the service-account key |
| `firebase.distribution.groups` | `local.properties` | Tester group aliases |
| `FIREBASE_DISTRIBUTION_CREDENTIALS` | environment (CI) | Fallback: used only when the `local.properties` value is missing or blank |
| Firebase CLI login | `firebase login` | Needed for rules deploys and emulator use |
| `local/` | repo root, git-ignored | Optional scratch for local-only files. Not present now: keys live in `~/walletatease/keys/`. |

`local.properties` is git-ignored and must never be committed.

## Not used

These aren't in the app's dependencies (checked in `app/build.gradle.kts` and `app/src`), so don't assume they're set up: Cloud Functions, Firebase Hosting, Cloud Storage, Remote Config, Analytics, Cloud Messaging, App Check and custom domains. Feature toggles are local ([design/feature_toggles.md](design/feature_toggles.md)), not Remote Config.

## Open items

- [x] Add the two Wallet@Ease Android apps and record their App IDs above (2026-12-31).
- [x] Register the debug and release SHA-1 and SHA-256, then download both `google-services.json` files again (2026-12-31).
- [ ] Move `google-services-old-debug.json` out of the repo, or delete them.
- [ ] Remove the old `com.app.walletiq*` Firebase apps once no tester needs them.
- [ ] Confirm the billing plan and record it.
- [ ] Rename the project display name and the OAuth consent-screen app name to Wallet@Ease (optional for the project name, recommended for the consent screen).
- [ ] Consider separate dev and prod Firebase projects before the Play launch.
- [ ] Consider turning on Firestore point-in-time recovery and a backup schedule before real users arrive.
- [ ] Host the privacy policy and terms at public https URLs (needed by Play; see [deployment.md](deployment.md#play-console-checklist)).
