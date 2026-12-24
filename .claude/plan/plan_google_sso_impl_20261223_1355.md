# Google Sign-In + Sign-In Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the PIN-only lock screen with a Sign-In screen offering **Passcode login** and **Sign in with Google**. Google sign-in uses Firebase Authentication.

**Architecture:**
- Credential Manager returns a Google ID token.
- Firebase Auth exchanges the token for a `FirebaseUser`, and Firebase verifies the token on its server.
- The Firebase `uid` is hashed and stored locally as the single linked account.
- `SignInViewModel` drives a two-mode screen (Choice or Passcode) inside the existing `SecureApp` gate.
- All finance data stays on the device.

**Tech Stack:** Kotlin 2.2.21, AGP 9.5.3, Gradle 9.9.4, Compose M3, Hilt 2.57.2, Firebase Auth (BoM), androidx.credentials, googleid, and kotlinx-coroutines-play-services.

**Spec:** `.claude/plan/plan_google_sso_20261223_1350.md` (approved design)

**Phasing (developer instruction):** **Phase 1 builds the whole feature** (Tasks 1-5). Each of those tasks is checked by compiling and running the *existing* tests. **Phase 2 is test creation** (Task 6). Do not write new tests in Phase 1.

## Global Constraints

- **Package and namespace:** `com.app.walletiq`. minSdk 26, compileSdk 36, JVM 17. No version catalog: add versions inline, following the existing style.
- **Existing uncommitted work:** the working tree has uncommitted edits to `LockScreen.kt` that extract a stateless `LockScreen(...)` and add `@Preview`s. **Build on them and keep them.** Don't revert or reset that file, `gradle-wrapper.properties` or `gradle-daemon-jvm.properties`.
- **Existing PINs:** `PinStore` and its SharedPreferences file `app_lock` (keys `hash` and `salt`) must not change, so existing PINs keep working.
- **`google-services.json`:** it's git-ignored and **absent**. The build must pass without it, and the Google button must then be disabled with the text "Google sign-in not configured".
- **Every unlock needs a fresh Google sign-in.** Never unlock just because `FirebaseAuth.currentUser` is non-null.
- **Mismatched account:** a different Google account must never unlock. Call `signOut()`, then show "This Google account isn't linked to WalletIQ".
- **Cancel:** when the user cancels the Google sheet, return to the Choice view with no error message.
- **No commits.** Do not `git commit` or `git push`. The developer approves each commit separately. Leave changes in the working tree.
- **No attribution:** no AI attribution in code comments.

## Review Focus

1. **App launched with no `google-services.json`:** no crash at startup (Hilt must not call `FirebaseAuth.getInstance()` eagerly) and the Google button is disabled. *Pinned:* Task 3 Step 4 (manual run) and Task 6 `googleUnavailableDisablesButton`.
2. **Upgrade from the current version with a PIN set:** the user taps Passcode login, the existing PIN works and the passcode tip never appears. *Pinned:* Task 6 `existingPinStillUnlocks`.
3. **Double-tapping the Google button:** only one Credential Manager request runs at a time (`googleBusy` guard). *Pinned:* Task 6 `googleSignInIgnoredWhileBusy`.
4. **Rotating the screen during Google sign-in:** the ViewModel survives, the result still applies and nothing leaks the Activity. Pass the Activity per call and never store it. *Pinned:* the reviewer checks Task 3 code.
5. **Airplane mode:** the user sees "No internet connection. Use Passcode login." and Passcode login still works. *Pinned:* Task 6 `networkErrorShowsMessage`.

---

## Phase 1: Build

### Task 1: Rename the Lock screen to a Sign-In screen (no behaviour change)

**Files:**
- Rename: `app/src/main/java/com/app/walletiq/feature/authentication/LockScreen.kt` to `SignInScreen.kt` (use `git mv`; keep its current uncommitted content)
- Rename: `app/src/main/java/com/app/walletiq/feature/authentication/LockViewModel.kt` to `SignInViewModel.kt`
- Modify: `app/src/main/java/com/app/walletiq/MainActivity.kt:19,33,64`
- Modify: `app/src/test/java/com/app/walletiq/ViewModelRegressionTest.kt:10,159`

**Interfaces:**
- Produces:
  - `internal data class SignInState(...)`, with the same fields as `LockState`
  - `internal class SignInViewModel @Inject constructor(store: PinStore)`
  - `@Composable internal fun SignInScreen(...)`, with the same parameters as `LockScreen` today
  - `SecureApp(activity, lock: SignInViewModel, ...)`, keeping its name
  - Preview function names: `SignInScreen*Preview`

- [ ] **Step 1:** Do the renames above, updating every reference (`grep -rn "LockViewModel\|LockState\|LockScreen" app/src` must return nothing). In `MainActivity`, rename the property `lock` to `signIn`.
- [ ] **Step 2:** Fix the mojibake label `"PIN (4â€“8 digits)"` to `"PIN (4–8 digits)"`.
- [ ] **Step 3:** Run `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL and all existing tests pass.

### Task 2: `GoogleAccountStore`

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/data/GoogleAccountStore.kt`

**Interfaces:**
- Produces: `internal class GoogleAccountStore @Inject constructor(@ApplicationContext context: Context)`, with:
  - `fun linked(): Boolean`
  - `fun link(uid: String)`
  - `fun matches(uid: String): Boolean`
  - `fun tipShown(): Boolean`
  - `fun markTipShown()`

- [ ] **Step 1:** Implement it with the same SharedPreferences file `app_lock`, using new keys `google_uid_hash`, `google_uid_salt` and `passcode_tip_shown`.
  - `link` stores a SHA-256 hash of the salt bytes followed by the uid as UTF-8, with a 24-byte `SecureRandom` salt and Base64 NO_WRAP encoding, matching `PinStore`'s style.
  - `matches` compares with `MessageDigest.isEqual`. It returns false if nothing is linked.
- [ ] **Step 2:** Run `./gradlew :app:compileDebugKotlin`. Expected: BUILD SUCCESSFUL.

### Task 3: Firebase and Credential Manager setup and `GoogleAuthenticator`

**Files:**
- Modify: `build.gradle.kts` (root)
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/app/walletiq/feature/authentication/GoogleAuthenticator.kt`
- Modify: `app/src/main/java/com/app/walletiq/di/DataModule.kt`

**Interfaces:**
- Produces:
```kotlin
internal sealed interface GoogleSignInResult {
    data class Success(val uid: String, val displayName: String?) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data object NoCredential : GoogleSignInResult   // no Google account on device
    data object Network : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}
internal interface GoogleAuthenticator {
    val available: Boolean                          // false when Firebase/web client id not configured
    suspend fun signIn(activity: Activity): GoogleSignInResult
    fun signOut()
}
internal class FirebaseGoogleAuthenticator @Inject constructor(@ApplicationContext context: Context) : GoogleAuthenticator
```

- [ ] **Step 1: Root Gradle.** Add `id("com.google.gms.google-services") version "<v>" apply false`.
  - Use the newest stable google-services plugin that supports AGP 9.x (4.4.4 or later).
  - Check AGP 9 compatibility in the plugin's release notes and record the version you used in your report.
- [ ] **Step 2: App Gradle.**
  - Apply the plugin only when the config file exists: `if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")`.
  - Add these dependencies, each at its current stable version:
    - `platform("com.google.firebase:firebase-bom:<v>")`
    - `com.google.firebase:firebase-auth`
    - `androidx.credentials:credentials`
    - `androidx.credentials:credentials-play-services-auth`
    - `com.google.android.libraries.identity.googleid:googleid`
    - `org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2`
- [ ] **Step 3: Manifest.** Add `<uses-permission android:name="android.permission.INTERNET" />`.
- [ ] **Step 4: Implement `FirebaseGoogleAuthenticator`.**
  - **`available`:** true only when `FirebaseApp.getApps(context).isNotEmpty()` and the resource `default_web_client_id` exists. Look up the resource with `resources.getIdentifier("default_web_client_id", "string", packageName) != 0`, because the resource only exists when google-services ran.
  - **Lazy Firebase:** get `FirebaseAuth.getInstance()` lazily and only when `available`. No Firebase call may happen during injection.
  - **`signIn`:**
    1. Build a `GetCredentialRequest` with `GetSignInWithGoogleOption.Builder(webClientId).build()`.
    2. Call `CredentialManager.create(activity).getCredential(activity, request)`.
    3. Require `CustomCredential` with type `GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL`, and parse it with `GoogleIdTokenCredential.createFrom(data)`.
    4. Call `FirebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()`.
    5. Return `Success(user.uid, user.displayName)`.
  - **Exception mapping:**

    | Exception | Result |
    |---|---|
    | `GetCredentialCancellationException` | `Cancelled` |
    | `NoCredentialException` | `NoCredential` |
    | `FirebaseNetworkException`, `GetCredentialInterruptedException`, `IOException` | `Network` |
    | `CancellationException` | rethrow |
    | anything else | `Error("Google sign-in failed. Try again.")` |

  - **Activity:** never store `activity` in a field.
  - **`signOut()`:** calls `FirebaseAuth.signOut()` when `available`.
- [ ] **Step 5: DI.** In `DataModule`, add `@Binds @Singleton abstract fun googleAuth(impl: FirebaseGoogleAuthenticator): GoogleAuthenticator`.
- [ ] **Step 6: Build and run.**
  - Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL, with no `google-services.json` present.
  - If an emulator or device is attached (`adb devices`), install the build and launch it. Confirm there's no crash and that `adb logcat` shows no `FirebaseApp` / `IllegalStateException`.

### Task 4: `SignInViewModel` Google flow, modes and passcode tip

**Files:**
- Modify: `app/src/main/java/com/app/walletiq/feature/authentication/SignInViewModel.kt`
- Modify: `app/src/test/java/com/app/walletiq/ViewModelRegressionTest.kt:159` (constructor args only)

**Interfaces:**
- Consumes:
  - `GoogleAccountStore` (Task 2)
  - `GoogleAuthenticator`, `GoogleSignInResult` (Task 3)
- Produces:
```kotlin
internal enum class SignInMode { Choice, Passcode, PasscodeTip }
internal data class SignInState(
    val configured: Boolean, val unlocked: Boolean = false,
    val pin: String = "", val confirmation: String = "", val message: String = "", val busy: Boolean = false,
    val mode: SignInMode = SignInMode.Choice,
    val googleAvailable: Boolean = false, val googleBusy: Boolean = false)
internal class SignInViewModel @Inject constructor(
    store: PinStore, google: GoogleAccountStore, authenticator: GoogleAuthenticator) : ViewModel()
// new public functions:
fun showPasscode()                       // mode = Passcode, clears message
fun back()                               // mode = Choice, clears pin/confirmation/message
fun signInWithGoogle(activity: Activity) // no-op if googleBusy or !googleAvailable
fun acceptPasscodeTip()                  // markTipShown(); mode = Passcode (configured=false → setup)
fun dismissPasscodeTip()                 // markTipShown(); unlock()
```

- [ ] **Step 1: Build the Google flow in `signInWithGoogle`.** It sets `googleBusy = true`, calls `authenticator.signIn(activity)` in `viewModelScope`, then sets `googleBusy = false` and handles the result:

  | Result | Behaviour |
  |---|---|
  | `Success`, not `google.linked()` | `google.link(uid)`, then go to **post-unlock** |
  | `Success`, `google.matches(uid)` | go to **post-unlock** |
  | `Success`, other uid | `authenticator.signOut()`; message = "This Google account isn't linked to WalletIQ" |
  | `Cancelled` | no message, mode stays `Choice` |
  | `NoCredential` | message = "No Google account found on this device." |
  | `Network` | message = "No internet connection. Use Passcode login." |
  | `Error(m)` | message = `m` |

  **Post-unlock:** if `!store.configured() && !google.tipShown()`, set mode to `PasscodeTip`. Otherwise call `unlock()`.

  (This places the tip on the Sign-In screen as a dialog before entering the app, not as a snackbar in the ledger. That's a builder call: it keeps `LedgerRoute` untouched.)
- [ ] **Step 2: Initial state and `unlock()`.**
  - The initial state sets `googleAvailable = authenticator.available` and `configured = store.configured()`.
  - `unlock()` keeps `googleAvailable`.
  - After a wrong PIN, the existing reset (`LockState(true, message=...)`) must keep `mode = Passcode` and `googleAvailable`. Use `copy` rather than building a new state.
- [ ] **Step 3: Existing test.** Update the `LockViewModel(pins)` construction in `ViewModelRegressionTest` to `SignInViewModel(pins, mockk(relaxed = true), mockk(relaxed = true))`. Make sure `every { authenticator.available } returns false` is not needed, since relaxed returns false.
- [ ] **Step 4:** Run `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL and all existing tests pass.

### Task 5: `SignInScreen` UI, wiring and README

**Files:**
- Modify: `app/src/main/java/com/app/walletiq/feature/authentication/SignInScreen.kt`
- Create: `app/src/main/res/drawable/ic_google_g.xml` (vector of the multicolour Google "G" mark, per Google's sign-in branding guidelines)
- Modify: `README.md`

**Interfaces:**
- Consumes: `SignInState`, `SignInMode`, and the `SignInViewModel` functions (Task 4).
- Produces: `SignInScreen(state, showBiometrics, onPinChange, onConfirmChange, onSubmit, onBiometrics, onPasscode, onGoogle, onBack, onAcceptTip, onDismissTip)`

- [ ] **Step 1: Screen layout.** Keep the existing header (logo and app name) and the gradient background. Below the header, a `LedgerPanel` shows content based on `state.mode`:
  - **`Choice` view:**
    - `SectionTitle("Sign in")`.
    - A `Button` **"Passcode login"**, full width, that calls `onPasscode`.
    - An `OutlinedButton` with the `ic_google_g` icon (18.dp) and the text **"Sign in with Google"**, full width. It's enabled when `googleAvailable && !googleBusy`, and shows a small `CircularProgressIndicator` while `googleBusy`.
    - If `!googleAvailable`, the `bodySmall` text "Google sign-in not configured".
    - `message` in the error colour.
  - **`Passcode` view:** the existing PIN panel, unchanged, plus a `TextButton("Back")` that calls `onBack`.
  - **`PasscodeTip` view:**
    - The `Choice` content stays visible.
    - Plus an `AlertDialog` with:
      - title "Set a passcode too?"
      - text "Set a passcode too, so you can unlock offline."
      - confirm button "Set up passcode", which calls `onAcceptTip`
      - dismiss button "Not now", which calls `onDismissTip`
- [ ] **Step 2: Back key.** Add `BackHandler(enabled = state.mode == SignInMode.Passcode) { onBack() }`.
- [ ] **Step 3: Wiring.** Connect `SecureApp`: `onGoogle = { lock.signInWithGoogle(activity) }` and the other new callbacks.
- [ ] **Step 4: Previews.**
  - Update the existing previews so they still compile. The enter-PIN, set-up and error previews use `mode = Passcode`.
  - Add `SignInScreenChoicePreview` (googleAvailable = true).
  - Add `SignInScreenGoogleUnavailablePreview` (googleAvailable = false).
  - Add `SignInScreenTipPreview` (mode = PasscodeTip).
- [ ] **Step 5: README.** In the privacy or security section, replace the "no account" wording with:
  - "Sign in with a passcode or with Google. Google sign-in uses Firebase Authentication to confirm your identity only. Your finance data never leaves the device. Google sign-in needs internet. Passcode login works offline."
  - Add a "Google sign-in setup" section listing the three steps from spec §5.5.
- [ ] **Step 6: Build.** Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 7: Manual run** (if a device or emulator is attached).
  - Install and launch: the Choice view appears and the Google button is disabled with the hint.
  - Passcode login opens PIN entry or setup, and Back returns.
  - Take a screenshot with `adb exec-out screencap -p > /tmp/signin.png` and attach the path to your report.

---

## Phase 2: Test creation (starts after the Phase 1 whole-branch review)

### Task 6: Unit tests

**Files:**
- Create: `app/src/test/java/com/app/walletiq/SignInViewModelTest.kt`
- Create: `app/src/test/java/com/app/walletiq/GoogleAccountStoreTest.kt` (Robolectric isn't in the project. Pull out a pure `internal fun hashUid(uid: String, salt: ByteArray): String` from `GoogleAccountStore` in a companion object, and test that function only.)

**Interfaces:**
- Consumes: everything from Tasks 2-4.
- Test setup:
  - `StandardTestDispatcher` with `Dispatchers.setMain`, `mockk<PinStore>()`, `mockk<GoogleAccountStore>(relaxed = true)` and a hand-written `FakeAuthenticator(var available: Boolean, var next: GoogleSignInResult)` that counts `signIn` and `signOut` calls.
  - Pass the Activity as `mockk<Activity>(relaxed = true)`.

- [ ] **Step 1:** Write these tests, each with its assertions:

  | Test | Assertions |
  |---|---|
  | `firstGoogleSignInLinksAndUnlocksWhenPinExists` | PIN configured, `linked()` false, Success("u1") → `link("u1")` called, `unlocked` |
  | `firstGoogleSignInWithoutPinShowsTip` | `configured()` false, `tipShown()` false → mode `PasscodeTip`, not unlocked |
  | `dismissTipUnlocks` | → `markTipShown()` called, `unlocked` |
  | `acceptTipOpensPasscodeSetup` | → mode `Passcode`, `configured` false, not unlocked |
  | `tipNotShownTwice` | `tipShown()` true → unlocked directly |
  | `sameAccountUnlocks` | `linked()` true, `matches("u1")` true → unlocked, `link` not called |
  | `otherAccountRejected` | `matches` false → not unlocked, `signOut` count 1, message "This Google account isn't linked to WalletIQ" |
  | `cancelShowsNoError` | Cancelled → message "", mode Choice, not unlocked |
  | `networkErrorShowsMessage` | Network → message "No internet connection. Use Passcode login." |
  | `noCredentialShowsMessage` | NoCredential → message "No Google account found on this device." |
  | `googleSignInIgnoredWhileBusy` | the fake suspends on a `CompletableDeferred`; two calls → `signIn` count 1 |
  | `googleUnavailableDisablesButton` | available false → `googleAvailable` false; `signInWithGoogle` → `signIn` count 0 |
  | `existingPinStillUnlocks` | configured true, `verify("1234")` true → showPasscode, enter("1234"), advanceUntilIdle → unlocked, mode never `PasscodeTip` |
  | `wrongPinKeepsPasscodeMode` | verify false, `checkPin()` → message "Incorrect PIN", mode Passcode |
  | `backReturnsToChoice` | showPasscode, enter("12"), back → mode Choice, pin "" |
  | `hashUidIsDeterministicAndSaltSensitive` | same input → equal; different salt → different; different uid → different |
  | **Added after the security fix wave (spec §10):** | |
  | `unlinkedGoogleWithExistingPinRequiresPinToLink` | PIN configured, `linked()` false, Success("u1") → mode `LinkConfirm`, not unlocked, `link` not called |
  | `linkConfirmCorrectPinLinksAndUnlocks` | then enter correct PIN → `link("u1")` called, unlocked, no tip |
  | `linkConfirmWrongPinDoesNotLink` | verify false → message "Incorrect PIN", mode `LinkConfirm`, `link` never called |
  | `linkConfirmBackDiscardsPendingLink` | back() → mode Choice, `link` never called, `signOut` called |
  | `googleOnlyNoPinCannotSetPinWithoutGoogle` | `linked()` true, `configured()` false; enter/confirm "1234", checkPin → `pins.set` never called, message "Sign in with Google first to set a passcode" |
  | `googleOnlyPasscodeLoginRunsGoogleThenSetup` | same state; passcode-login action → `signIn` called; Success matching → mode Passcode, `configured` false; create PIN → `pins.set("1234")`, unlocked |
  | `firebaseSignedOutAfterSuccessfulUnlock` | match path → `signOut` count 1 |
  | `unlockKeepsRealConfiguredFlag` | Google-only unlock → `state.configured` false |
  | `mapSignInFailureTable` (in `GoogleAuthenticatorMappingTest.kt`) | each exception in the fix-brief table → expected result; `CancellationException` is rethrown |
  | `settingsSetsFirstPasscodeWithoutCurrentPin` | `SettingsViewModel` with `pins.configured()` false → save new PIN → `pins.set` called, message "Passcode set", `verify` never called |

- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest`. Expected: all tests pass, including the existing ones.
- [ ] **Step 3:** Run `./gradlew :app:jacocoTestReport`, if the task exists, and report the line coverage for `feature/authentication` and `GoogleAccountStore`.

---

## Developer setup to try Google sign-in on a device (after Phase 1)

1. In the Firebase console, add the Android app `com.app.walletiq` and the SHA-1 of the debug key (`./gradlew signingReport`).
2. Under Authentication, then Sign-in method, enable Google.
3. Put `google-services.json` in `app/` and rebuild.
