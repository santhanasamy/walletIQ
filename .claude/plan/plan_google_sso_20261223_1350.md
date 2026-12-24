# Plan: Google Sign-In + Sign-In Screen

Status: **Awaiting design approval**. Approach B (Firebase Auth) chosen by developer. Google-only first launch allowed, with a tip.
Created: 2026-12-23 13:50

## 1. Intent

Change the app's entry gate from a PIN-only lock screen to a **Sign-In screen** with two options:

- **Passcode login**, which is the existing PIN flow (PIN setup and entry, plus optional biometrics)
- **Sign in with Google**, which is new

Google sign-in is **another way to unlock the app** (user confirmed). It is not an account, backup or sync feature. All data stays on the device.

## 2. Current state (explored)

| Area | Today |
|---|---|
| Gate | `feature/authentication/LockScreen.kt`: `SecureApp()` shows `LedgerRoute` when unlocked, otherwise `LockScreen` |
| State | `feature/authentication/LockViewModel.kt`: `LockState`, PIN setup and verify, `unlock()` |
| Storage | `core/data/SettingsRepository.kt` `PinStore`: PBKDF2 hash in SharedPreferences `app_lock` |
| Wiring | `MainActivity.kt` (lines 19-20, 33, 64) |
| Tests | `app/src/test/.../ViewModelRegressionTest.kt:159` uses `LockViewModel(pins)` |
| Network | No INTERNET permission, no Firebase, no Google libraries. The README says "fully offline, no account" |
| Build | Single `:app` module, no version catalog, Hilt, Compose M3, minSdk 26 |

## 3. Goals / Non-goals / Anti-goals

**Goals**
- Rename the lock screen to `SignInScreen` (file, composable, ViewModel and state).
- On the Sign-In screen, show the app logo and name, a **Passcode login** button and a **Sign in with Google** button.
- Google sign-in works on a real device through Credential Manager.
- The first successful Google sign-in links that Google account to the app. Later Google sign-ins must use the same account, or they are rejected.

**Non-goals**
- Cloud backup, sync, multiple devices, a server or Firebase.
- Multiple users or profiles.
- Changes to the Room schema.

**Anti-goals** (each of these is a failure even if sign-in "works")
- Any other Google account can unlock the app.
- Finance data leaves the device.
- Existing PIN users get locked out or must re-enroll after the update.

## 4. Approaches

### A. Credential Manager + Sign in with Google, local only (Recommended)
- Libraries: `androidx.credentials:credentials`, `androidx.credentials:credentials-play-services-auth` and `com.google.android.libraries.identity.googleid:googleid`.
- The button uses `GetSignInWithGoogleOption(serverClientId)` and gets back a `GoogleIdTokenCredential`.
- The app reads `sub` from the ID token payload, checks the nonce, and stores a salted SHA-256 hash of `sub` as the linked account.
- **Pros:** Google's current recommended API. Small footprint: no Firebase and no `google-services.json`. Fits the app's offline, local-only design.
- **Cons:** There's no server to verify the token signature. That's acceptable here because the gate protects local data only, the same threat model as the PIN. Signing in needs internet.

### B. Firebase Authentication with the Google provider
- **Pros:** Firebase verifies the token server-side. It sets up a path to future cloud backup or sync.
- **Cons:** Adds the Firebase SDK, `google-services.json`, the google-services Gradle plugin and a Firebase project. It also sends identity data to Firebase, which contradicts "no account" in the README. That's too heavy for an unlock option.

### C. Legacy `play-services-auth` `GoogleSignInClient`
- **Cons:** Deprecated by Google and being removed. **Rejected.**

**Recommendation was A. The developer chose B (Firebase Authentication),** which keeps a path open to future backup or sync.

## 5. Design (Approach B: Firebase Authentication)

### 5.1 Renames
| Old | New |
|---|---|
| `LockScreen.kt` / `LockScreen()` | `SignInScreen.kt` / `SignInScreen()` |
| `LockViewModel` | `SignInViewModel` |
| `LockState` | `SignInState` |
| `SecureApp()` | unchanged (it is the root gate) |
| `PinStore` (SharedPreferences `app_lock`) | unchanged, so existing PINs keep working |

### 5.2 Sign-in flow
1. Credential Manager (`GetSignInWithGoogleOption(webClientId)`) returns a `GoogleIdTokenCredential`.
2. `FirebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))` returns a `FirebaseUser`. Firebase verifies the token on its server.
3. The app compares the Firebase `uid` with the linked uid.
   - No linked uid yet: the app links this uid and unlocks.
   - Same uid: unlock.
   - Different uid: the app calls `FirebaseAuth.signOut()` and shows the error "This Google account isn't linked to WalletIQ".
4. **Each app unlock needs a fresh Google sign-in.** The app never unlocks just because a Firebase session is cached. Without this rule, the gate wouldn't protect anything.

### 5.3 Screen behaviour
- **Default view (choice):** logo, app name, a **Passcode login** button (primary) and a **Sign in with Google** button (outlined, with the Google "G" mark).
- **Passcode login:** opens the existing PIN panel. It shows setup if no PIN is configured, otherwise entry. The Biometrics button stays here when enabled. A Back link returns to the choice view.
- **Sign in with Google:**
  - When the user cancels, the app stays on the screen without an error.
  - When there's no network or Play Services, the app shows a short error and Passcode login remains available.
- **First Google sign-in without a PIN (developer decision):** allowed. After unlock, a one-time snackbar tip says "Set a passcode too, so you can unlock offline." The tip has a Set up action that opens PIN setup.
- **Missing configuration:** if `google-services.json` or the web client ID is missing, the Google button is disabled and shows the hint "Google sign-in not configured".

### 5.4 New / changed code
- `core/data/GoogleAccountStore.kt`: `linked()`, `link(uid)`, `matches(uid)`. Stores a salted SHA-256 hash of the uid in SharedPreferences `app_lock`.
- `feature/authentication/GoogleAuthenticator.kt`: an interface with a `FirebaseGoogleAuthenticator` implementation.
  - It runs Credential Manager, then `signInWithCredential`, awaited with `kotlinx-coroutines-play-services` `await()`.
  - It returns a sealed result: `Success(uid, displayName)`, `Cancelled`, `NoCredential`, `Network` or `Error(msg)`.
  - The interface keeps the ViewModel testable.
- `SignInViewModel`: adds `mode` (Choice or Passcode), `showPasscode()`, `back()`, `signInWithGoogle(activity)`, and the linking and mismatch logic.
- `di/DataModule.kt`: provides `FirebaseAuth.getInstance()` and `CredentialManager.create(context)`, and binds `GoogleAuthenticator`.
- `AndroidManifest.xml`: adds `android.permission.INTERNET`.
- **Gradle:**
  - Root `build.gradle.kts`: `id("com.google.gms.google-services") version "<latest>" apply false`.
  - App module: applies the plugin and adds:
    - `platform("com.google.firebase:firebase-bom:<latest>")`
    - `com.google.firebase:firebase-auth`
    - `androidx.credentials:credentials`
    - `androidx.credentials:credentials-play-services-auth`
    - `com.google.android.libraries.identity.googleid:googleid`
    - `org.jetbrains.kotlinx:kotlinx-coroutines-play-services`
  - The builder must check that the google-services plugin is compatible with **AGP 9.5.3** and choose current stable versions.
  - Web client ID: use `default_web_client_id`, which the google-services plugin generates from `google-services.json`, so no extra config is needed.
- **`google-services.json`:** stays git-ignored, as it is today. The build must still pass without it, with the Google button disabled. If the plugin can't run without the file, apply it only when `app/google-services.json` exists.
- `README.md`: notes that Google sign-in is optional and uses Firebase Authentication for identity only. Finance data stays on the device.

### 5.5 One-time setup (developer, outside code)
1. Create or choose a Firebase project, then add an Android app with package `com.app.walletiq` and the SHA-1 of the debug and release keys.
2. Under Authentication, then Sign-in method, enable **Google**.
3. Download `google-services.json` into `app/`.

## 6. Testing
- **Unit tests (`SignInViewModel`)** with fake `GoogleAuthenticator` and stores:
  - first Google sign-in links the account and unlocks
  - the same account unlocks
  - a different account is rejected with an error
  - cancel shows no error
  - the PIN tests still pass after the rename
- **Unit tests (`GoogleAccountStore`):** link, match and mismatch.
- **Unit tests for the first sign-in without a PIN:** the passcode tip is shown once.
- **Compose previews:** choice view, passcode view and Google error.
- **Manual:** a real device with a Google account, and airplane mode (to check the error and that the passcode fallback works).

## 7. Decisions
- **Approach:** Firebase Authentication (developer).
- **Google-only first launch:** allowed, with a passcode tip (developer).
- **Fresh Google sign-in on every unlock; a cached Firebase session doesn't count:** builder call (security).

## 8. Left to the builder
- The exact spacing and styling of the Google button, within the existing `LedgerPanel` and M3 style.
- Error message wording, beyond the messages listed above.

## 9. Execution
- Subagent-driven development: one implementer and one reviewer per task, then a whole-branch review.
- Tasks:
  1. Renames, with tests green.
  2. `GoogleAccountStore` and its tests.
  3. Firebase and Credential Manager Gradle setup, the manifest change, `GoogleAuthenticator` and the DI binding.
  4. `SignInViewModel` Google flow, the passcode tip and its tests.
  5. `SignInScreen` UI and previews.
  6. README update.
- Ask for permission before any commit or push.

## 10. Post-build security decisions (2026-12-23, developer)
The whole-branch review found two bypasses in the original design. The developer decided:
- **Linking Google when a PIN already exists:** after Google succeeds, the user must enter the existing PIN once to confirm the link. A Google account links without a PIN only on a true first launch, when there is no PIN and no linked account.
- **Setting a PIN when Google is linked but no PIN exists:** "Passcode login" runs Google sign-in first and then opens PIN setup. Settings also offers "Set passcode" when no PIN exists, because the app is already unlocked there.
- **Google unlock strength:** While a Google session is remembered, anyone holding the unlocked phone can open WalletIQ without the account picker or passcode. The user must tap Sign out in Settings → Security before handing over the phone. Passcode and biometrics still protect installs with no remembered Google session. Accepted and documented in README.
- **Rule 4 (§5.2, fresh Google sign-in on every unlock):** superseded by `.claude/plan/plan_stay_signed_in_20261223_1610.md` (2026-12-23). A matching Google session is now remembered until the user signs out.
