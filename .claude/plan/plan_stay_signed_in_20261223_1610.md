# Stay signed in with Google across restarts

**Status:** Implemented 2026-12-23 (not committed)
**Date:** 2026-12-23
**Supersedes:** rule 4 in `plan_google_sso_20261223_1350.md` ("Each app unlock needs a fresh Google sign-in")

## 1. Problem

After a force-kill and relaunch, WalletIQ shows the sign-in screen again. This was deliberate: the app signs out of Firebase straight after every Google check (`SignInViewModel.kt:128`, `:166`, `:196`), so no session survives. The developer now wants a Google sign-in to be remembered.

## 2. Decisions (developer, 2026-12-23)

- **Relaunch behaviour:** stay signed in. If a remembered Google user matches the linked account, open straight to the home screen.
- **Scope:** Google only. A passcode or biometric unlock is not remembered, so passcode-only users are still asked on every launch.
- **Sign out:** add a "Sign out" button in Settings → Security. It ends the Google session and shows the sign-in screen again.

## 3. Approaches

| Approach | How it works | Trade-off |
|---|---|---|
| **A. Firebase session (chosen)** | Stop calling `signOut()` after a good Google sign-in. On launch, read `FirebaseAuth.currentUser` and unlock if its uid matches the stored hash. | Uses Firebase's own encrypted, persisted session, tied to the real Google identity. Works offline, because `currentUser` is restored from disk. |
| B. Local "signed in" flag | Write a boolean to SharedPreferences after a Google unlock, and check it on launch. | Simpler, but anyone who can flip the flag skips sign-in. It isn't tied to the Google identity, and it duplicates state Firebase already keeps. |
| C. Grace period | Skip sign-in only if the last unlock was within N minutes. | The developer rejected this; they want the user to stay signed in until they sign out. |

## 4. Behaviour

On launch, `SignInViewModel` checks for a remembered Google session:

1. Google is available, an account is linked, and `currentUid()` matches the hash: the app starts unlocked and shows the home screen.
2. A Firebase user exists but doesn't match the linked account, or no account is linked: the app calls `signOut()` and shows the sign-in screen.
3. There is no Firebase user, or Google isn't configured: the app shows the sign-in screen, as it does today.

After a Google sign-in, the session is **kept** whenever the result unlocks the app:
- first link with no PIN
- the linked account matches
- "Passcode login" → Google → PIN setup or Skip
- the passcode tip, either choice
- LinkConfirm after the PIN is confirmed

The session is **still ended** with `signOut()` in these cases:
- the account doesn't match
- Back from LinkConfirm
- a Google result that arrives after the app is already unlocked

**Settings → Security → "Sign out":**
- It calls `SignInViewModel.signOut()`, which runs `authenticator.signOut()` and resets the state to locked (Choice mode).
- The button is always shown. For a passcode-only user it just locks the app.
- `SecureApp` passes it down through a `LocalSignOut` composition local, because `SecuritySettings` only has the `SettingsViewModel`.

**Security note** (updates I1 in the design §10): anyone holding the unlocked phone can open WalletIQ while a Google session exists. The passcode and biometrics still guard passcode-only installs. The session ends when the user taps Sign out, uninstalls, or clears app data.

## 5. Tasks (subagent-driven)

### Task 1: Remember the Google session

**Files:**
- `feature/authentication/GoogleAuthenticator.kt`
- `feature/authentication/SignInViewModel.kt`
- `feature/authentication/SignInScreen.kt`
- `FinancePreferences.kt` (SecuritySettings)

**Changes:**
- **Interface:** add `fun currentUid(): String?` to `GoogleAuthenticator`. In `FirebaseGoogleAuthenticator` it returns `auth.currentUser?.uid` when `available`, otherwise `null`.
- **Launch check:** `SignInViewModel` checks the session at construction, as described in §4. The initial state has `unlocked = true` when the session matches.
- **Keep the session:** remove `authenticator.signOut()` from the start of `onGoogleSuccess`. Call it only in the mismatch branch. The LinkConfirm-back call and the late-result call stay.
- **Sign out:** add `fun signOut()` to `SignInViewModel`. It cancels the pending job, clears `pinSetupAuthorized` and `pendingUid`, calls `authenticator.signOut()`, and sets `SignInState(configured = store.configured(), googleAvailable = …, passcodeNeedsGoogle = …)`, with `unlocked = false`.
- **UI:**
  - add `internal val LocalSignOut = staticCompositionLocalOf<(() -> Unit)?> { null }`
  - `SecureApp` provides `lock::signOut` around `LedgerRoute`
  - `SecuritySettings` shows `OutlinedButton("Sign out")` when the local is non-null
- **Keep as is:** CRLF line endings and the BOM in `SignInScreen.kt` and `SignInViewModel.kt`.

### Task 2: Tests and docs

**Tests:** update `SignInViewModelTest`. Any test that asserts `signOut()` after a successful Google sign-in now asserts the opposite. Add these:
- `launch with matching session starts unlocked`
- `launch with no session starts locked`
- `launch with mismatched session signs out and stays locked`
- `launch with session but no linked account signs out and stays locked`
- `launch with Google unavailable ignores session`
- `google success that unlocks keeps session` (signOut never called)
- `google mismatch signs out`
- `back from LinkConfirm signs out`
- `signOut resets to locked Choice and calls authenticator signOut`
- `passcode unlock does not create a session` (a new view model with `currentUid() == null` starts locked)

**Docs:**
- In `README.md` (authentication section): replace "every unlock needs a fresh sign-in" with the stay-signed-in behaviour and the Sign out button.
- In design doc §10: mark rule 4 as superseded by this plan.

**Verify:** `./gradlew :app:assembleDebug :app:testDebugUnitTest` passes.

## 6. Out of scope

- Remembering passcode or biometric unlocks.
- Session timeout, or re-locking after time in the background.
- Detecting a Google account removed from the device. The Firebase session stays until the user signs out.
