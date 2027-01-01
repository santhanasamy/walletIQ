# Backlogs in `Wallet@Ease`

## Must improvements

### Ledger switcher/selector screen
    [x] Show the Ledger switcher button at the left to always.
    [x] Inside the screen, Create new Shared ledger & Create new Trip Ledger should check the 
        online sync account (Gmail or Email/Password) availability. If the user didn't sign-in by 
        using the online sync account show the warning and redirect (Some thing like learn more) the user to InfoScreen(Right Pager)
        where they can see the requirements and prerequsit to setup ledgers.
    [x] THis will improve the user experience and user will aware of the flows to create shared/trip ledger.

## Application name change(Due to the existing applications in the same name in Google Play)
    [x] Finalize the appname as "Wallet@Ease"
    [x] Change the package name appropriately. I am thinking some thig like "com.sparkwave.walletatease".(Need suggestion/ Correction)
        - Check the need for changing the package name
        - Or is that good enough to change only the "namespace" in build.gradle.kts to reduce the change radius.
    [x] Rename all the places.
    [x] Generate/Update the google play assets accordingly.
        - [x] Play store descriptions (May be include like simple & easy to use ledgers/wallets for personal, trip, shared etc.,)
        - [ ] Image assets update (templates renamed; PNGs to regenerate)
    [x] Update all the application name references and paths.
    [ ] Any other dependencies needs to be updated like google-play, firebase (waiting for new Firebase Android apps + google-services.json) 

## common Improvements
[ ] Record who created each entry (`created_by`) so reset "Only me / Choose" in shared ledgers is exact instead of matching the last editor (`updated_by`). See [data_reset.md](design/data_reset.md#known-limitations).
[ ] Server-side purge of deleted ledgers' sub-collections (Cloud Function). Hard reset Delete removes only `ledgers/{id}`; its sub-collection docs stay in Firestore, unreadable. See [data_reset.md](design/data_reset.md#known-limitations).
[✓] Show which account the Personal ledger syncs to — **Part 1 shipped:** one-time account-link notice (S1), status line under Online sync (S2), Ledger Details row (S3), first-sync confirmation (S4). See [auth.md](design/auth.md#which-account-is-my-personal-ledger-linked-to). **Part 2 (planned):** a guided in-app flow to move the Personal ledger to a different account. Today only the manual backup, Switch account, restore flow exists. See [auth.md](design/auth.md#moving-the-personal-ledger-to-a-different-account).

## CI/CD and Play deployment (one-time setup)
[ ] **Play Console setup for beta deployment:** Complete the one-time tasks that need the app owner (see `docs/deployment.md` "Google Play beta deployment"):
  - [ ] Create the Play Console app and complete store listing (app name, short/full description, screenshots, icon, feature graphic).
  - [ ] Enroll in Play App Signing and register the **app signing key** SHA-1/SHA-256 in Firebase (critical for Google sign-in on Play installs).
  - [ ] Host the privacy policy on a public https URL and enter it in Play Console. Update `PRIVACY_URL` and `TERMS_URL` in `core/legal/LegalDocuments.kt` and bump `LegalDocuments.VERSION`.
  - [ ] Complete the data safety form, content rating, target audience, app access and ads declarations.
  - [ ] Create a Google Cloud service account with "Release Manager" or "Release Editor" role in Play Console. Download its JSON key and add it as `PLAY_SERVICE_ACCOUNT_JSON` to the `google-play` GitHub Environment.
  - [ ] Build the first signed AAB locally (`./gradlew :app:bundleRelease`) and upload it manually to the internal testing track in Play Console. The CI workflow can upload after the first manual upload.
  - [ ] Create the shared team debug keystore, add it as `DEBUG_KEYSTORE_B64` and register its SHA-1/SHA-256 on the `.dev` Firebase app (QA builds then upgrade in place and Google sign-in works).
  - [ ] Beta rollout through the tracks: internal (`internal`) → closed testing (`alpha`) → open testing (`beta`) → production. A personal developer account created after 13 Nov 2023 must run a closed test with at least 12 testers for 14 days and apply for production access before Open testing and Production unlock.
  - [ ] Configure GitHub Environments `firebase-qa`, `firebase-prod` and `google-play` with required reviewers and the secrets listed in `docs/deployment.md` "Environments and secrets". Limit `firebase-prod` and `google-play` to the `main` branch and `v*` tags (Deployment branches and tags).

## Pending big features (Should be implemented latter)
[ ] Receipt scanning feature while adding transactions.
 