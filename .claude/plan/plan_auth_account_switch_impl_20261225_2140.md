# Sign-in fix, account switching and rescue backup — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (- [ ]) syntax.

- **Goal:** Nobody gets locked out again. Sign-up is never blocked. A deleted-and-recreated account with a verified, matching email rebinds and keeps its data. Any other account goes through a full-screen Switch-account flow, and that flow erases nothing until a rescue backup has been written, read back and verified. The backup becomes format 10, which adds `preferences`, `places` and `meta`, and every export uses one file-name schema.
- **Architecture:** `SignInViewModel` no longer branches inline. It asks a pure `decideAccount(BindingCheck, Success)` what to do, then drives the new `Rebound`, `VerifyEmail` and `SwitchAccount` modes. The data-safety parts are hidden behind interfaces: `DataSafetyGate` (Plan 1 binds `BackupDataSafetyGate`), `AccountIdentity` (backed by `AccountBindingStore`), `BackupService` (builds, saves, verifies and restores) and `AccountDataEraser` (a restart-safe wipe). That way Plan 2 swaps one Hilt binding and changes no screen.
- **Tech Stack:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (raw SQL through `LedgerStore`), SharedPreferences, kotlinx-serialization-json (only for the new backup codec and verifier, so they can be unit-tested on the JVM), Firebase Auth, JUnit4, MockK, coroutines-test, Compose ui-test.
- **Spec:** `.claude/plan/plan_auth_account_switch_20261225_2124.md` (approved 2026-12-25 21:34).

## Global Constraints

- Paths are relative to `app/src/main/java/com/app/walletiq/`. Unit tests live in `app/src/test/java/com/app/walletiq/` and instrumented tests in `app/src/androidTest/java/com/app/walletiq/`, all in package `com.app.walletiq`.
- New `.kt` files are UTF-8 with a BOM and CRLF line endings. Edited files keep their current style: `GoogleAccountStore.kt` (which becomes `AccountBindingStore.kt`), `GoogleAuthenticator.kt` and `SignInViewModelTest.kt` have no BOM and use LF. The others listed in File Structure use BOM and CRLF.
- Write real `›`, `·`, `•` and `…` characters, never escape sequences.
- Every user-visible string goes in `res/values/strings.xml` as `<area>_<purpose>`, with positional args (`%1$s`). Counts use `<plurals>`.
- ViewModels expose `UiText`. Tests assert `UiText.Res(R.string.…)`.
- Composables take values and callbacks, never a ViewModel. `@Preview` functions go at the bottom of the file.
- Instrumented tests use JUnit assertions only. Kotlin `assert()` is banned.
- No Room schema change. The version stays at 11, and `app/schemas/**` is not touched.
- Every SharedPreferences write on the wipe path uses `commit()`, never `apply()`, so a process death can't reorder or drop writes.
- Persisted keys and values (`app_lock` keys, `PROVIDER_GOOGLE = "google"`, `PROVIDER_EMAIL = "password"`, backup JSON keys, `BackupKind` tokens) are data. Never localize them.
- The typed confirmation word is the constant `ERASE_WORD = "ERASE"`. It is case-sensitive and matched after `trim()`. It is not localized.
- Don't print or edit `google-services*.json`.
- Never run `appDistributionUploadDebug`.
- `connectedDebugAndroidTest` uninstalls the dev app when it finishes. Warn the user before running it.
- No `git commit` and no `git push`. Every commit needs its own explicit permission.
- No AI attribution anywhere.

## Review Focus

| # | Untested failure mode | Pinned by (owning task) |
|---|---|---|
| 1 | An email with `+`, `.`, unicode or nothing usable in its local part produces an illegal or unbounded file name | Task 1: `BackupFileNameTest.sanitisesPlusDotsAndUnicode`, `cutsTo20AndTrimsTrailingDash`, `fallsBackToAccountWhenLocalPartEmpty` |
| 2 | The user cancels the SAF picker during the rescue step, and the screen gets stuck "saving" or unlocks ERASE | Task 6: `SignInViewModelTest.rescuePickerCancelledKeepsEraseDisabled` |
| 3 | A format 9 file (or older) no longer restores after the upgrade, or restoring it clobbers the current preferences and places | Task 2: `BackupServiceTest.restoreFormatNineSkipsPreferencesAndPlaces` (JVM) and `LedgerDatabaseTest.formatNineBackupStillRestores` (device) |
| 4 | The process dies mid-wipe, leaving half-erased data still bound to the old account, or a bound account with no data | Task 5: `AccountDataEraserTest.failureMidWipeKeepsMarkerAndRetryFinishes`. Task 6: `SignInViewModelTest.launchWithPendingWipeFinishesEraseAndStaysLocked` |
| 5 | A recreated **unverified** email/password account with the victim's email rebinds and takes over the data | Task 4: `AccountDecisionTest.unverifiedEmailMatchNeverRebinds`. Task 6: `SignInViewModelTest.recreatedUnverifiedEmailDoesNotRebind` |

## File Structure

| File | C/M | Responsibility |
|---|---|---|
| `core/domain/backup/BackupModels.kt` | C | `BackupKind`, `BackupCounts` (`@Serializable`), `BackupFormat` (CURRENT = 10, SUPPORTED = 1..10) |
| `core/domain/account/AccountIdentity.kt` | C | Read-only facts about the bound account, used for file names and `meta` |
| `core/data/backup/BackupFileName.kt` | C | Pure file-name schema: `build`, `accountTag`, `uidHash6` |
| `core/data/backup/UnknownAccountIdentity.kt` | C (Task 1), D (Task 3) | Temporary `AccountIdentity` until the binding store implements it |
| `core/data/backup/BackupExtras.kt` | C | `@Serializable` `BackupPreferences`, `BackupPlace`, `BackupMeta`, `BackupAccount` and the `backupJson` instance |
| `core/data/backup/BackupVerifier.kt` | C | `countsOf`, `verify` (re-read check) and `VerifyResult` |
| `core/data/backup/BackupService.kt` | C | Builds format 10 (Room JSON + extras + meta), `saveVerified`, `restore`, `foreignOwner`, `fileName`, `RescueOutcome` |
| `core/data/database/LedgerStore.kt` | M | Writes format 10, restore accepts `BackupFormat.SUPPORTED`, `LEDGER_TABLES`, `counts()`, `clearAll()` |
| `core/domain/repository/LedgerRepository.kt` | M | Adds `counts()` and `eraseAll()` |
| `core/data/repository/RoomLedgerRepository.kt` | M | Implements both through `atomic {}`, so the invalidation tracker fires |
| `core/data/SettingsRepository.kt` | M | `financeSnapshot()`, `restoreFinance()`, `resetFinance()`. `PinStore.clear()` |
| `feature/reminders/PlaceReminders.kt` | M | `ReminderRepository.snapshot()`, `replaceAll()`, `removeAll()` |
| `feature/main/LedgerViewModel.kt` | M | Uses `BackupService` for backup and restore, plus `fileName(kind)` and `restoreOwner` |
| `feature/main/MainRoute.kt` | M | File names from `vm.fileName(...)`, and the foreign-owner line in the restore dialog |
| `core/data/GoogleAccountStore.kt` → `core/data/AccountBindingStore.kt` | M (rename) | Binding with `email_hash`, hint, hash6, file tag, `rebind`, `unbind`, `recordIdentity`, clearance and wipe markers. Implements `AccountIdentity` |
| `feature/authentication/GoogleAuthenticator.kt` | M | `Success.email` and `Success.emailVerified`, `sendEmailVerification()`, `reloadUser()`, a best-effort verification email on sign-up |
| `feature/authentication/AccountDecision.kt` | C | `BindingCheck`, `AccountDecision`, `decideAccount` |
| `core/domain/account/DataSafetyGate.kt` | C | `DataSafetyGate`, `SafetyAssessment` |
| `core/data/account/BackupDataSafetyGate.kt` | C | Plan 1 gate |
| `core/data/account/AccountDataEraser.kt` | C | The ordered, idempotent, marker-guarded wipe from §4.5 |
| `feature/authentication/SignInViewModel.kt` | M | Decision wiring, the new modes, `SwitchState`, the switch, rescue and verify actions, resuming a pending wipe |
| `feature/authentication/SwitchAccountScreen.kt` | C | The full-screen switch page and its previews |
| `feature/authentication/SignInScreen.kt` | M | Routes `SwitchAccount` mode, `VerifyEmailCard`, the `Rebound` dialog, `LocalSwitchAccount`, the rescue SAF launcher in `SecureApp` |
| `feature/settings/sections/SecuritySection.kt` | M | The "Switch account" row in the sign-out card |
| `di/DataModule.kt` | M | Binds `AccountIdentity`, `DataSafetyGate` and `Clock` |
| `res/values/strings.xml` | M | The new `backup_*`, `signin_switch_*`, `signin_rebind_*` and `settings_switch_account` strings. Removes three dead strings |
| Tests (unit) | C/M | `BackupFileNameTest`, `BackupVerifierTest`, `BackupServiceTest`, `AccountBindingStoreTest` (renamed from `GoogleAccountStoreTest`), `AccountDecisionTest`, `BackupDataSafetyGateTest`, `AccountDataEraserTest`, `SwitchStateTest`, `SignInViewModelTest`, `ViewModelRegressionTest` |
| Tests (instrumented) | C/M | `LedgerDatabaseTest`, `SwitchAccountScreenTest`, `AccountDataEraserDeviceTest`, `AccountBindingStoreDeviceTest` |
| `.claude/skills/walletiq-auth/SKILL.md`, `.claude/skills/walletiq-backup-restore/SKILL.md`, `CLAUDE.md` | C/M | Docs (Task 8) |

---

## Task 1: BackupFileName and the file-name schema in MainRoute

**Files**
- Create: `core/domain/backup/BackupModels.kt` (only `BackupKind` in this task), `core/domain/account/AccountIdentity.kt`, `core/data/backup/BackupFileName.kt`, `core/data/backup/UnknownAccountIdentity.kt`
- Modify: `feature/main/LedgerViewModel.kt`, `feature/main/MainRoute.kt` (lines 207 and 217), `di/DataModule.kt`, `app/src/test/java/com/app/walletiq/ViewModelRegressionTest.kt` (8 constructor calls)
- Test: `app/src/test/java/com/app/walletiq/BackupFileNameTest.kt`

**Interfaces**
- Consumes: `java.time.Clock` (provided in this task).
- Produces:
```kotlin
internal enum class BackupKind(val token: String, val extension: String) {
    Backup("backup", "json"), Rescue("rescue", "json"), Transactions("transactions", "csv")
}
internal interface AccountIdentity {
    fun fileTag(): String        // "<local>-<hash6>", "account-<hash6>" or "account"
    fun uidHash6(): String?
    fun emailHint(): String?
    fun provider(): String?
}
internal object BackupFileName {
    fun build(kind: BackupKind, account: String, scope: String, now: java.time.LocalDateTime, format: Int?): String
    fun accountTag(email: String?, uid: String?): String
    fun uidHash6(uid: String): String   // first 6 lowercase hex chars of SHA-256(uid UTF-8)
}
// LedgerViewModel
fun fileName(kind: BackupKind): String
```

**Decisions**
- `accountTag` has six steps:
  1. Take the local part with `substringBefore('@')`.
  2. Lowercase it with `Locale.ROOT`.
  3. Map every character outside `[a-z0-9]` to `-`.
  4. Collapse runs of `-` and trim `-` from both ends.
  5. `take(20)`, then `trimEnd('-')`.
  6. If the result is empty or the email is null, the local part is `account`. Then append `-<uidHash6(uid)>` when `uid != null`.
- `build` requires `(kind == Transactions) == (format == null)`. The timestamp pattern is `yyyyMMdd-HHmm`. `scope` is `"all"` in Plan 1.
- `LedgerViewModel.fileName(kind)` returns `BackupFileName.build(kind, identity.fileTag(), "all", LocalDateTime.now(clock), if (kind == Transactions) null else BackupFormat.CURRENT)`. The literal `10` is used until Task 2 adds `BackupFormat`.
- `UnknownAccountIdentity` returns `"account"` and nulls. Task 3 deletes it.

**Steps**
- [ ] Write the failing `BackupFileNameTest`. The hash values are the real SHA-256 prefixes: `uid-1` → `4a49ac`, `uid-2` → `afaec2`.
```kotlin
private val at = LocalDateTime.of(2026, 12, 25, 21, 24)
@Test fun buildsSpecExample() = assertEquals("walletiq_rescue_santhana-k-4a49ac_all_20261225-2124_f10.json",
    BackupFileName.build(BackupKind.Rescue, BackupFileName.accountTag("santhana.k@gmail.com", "uid-1"), "all", at, 10))
@Test fun sanitisesPlusDotsAndUnicode() {
    assertEquals("santhana-k-wallet-4a49ac", BackupFileName.accountTag("Santhana.K+wallet@Gmail.com", "uid-1"))
    assertEquals("jos-4a49ac", BackupFileName.accountTag("josé.ñ@x.com", "uid-1"))
}
@Test fun cutsTo20AndTrimsTrailingDash() {
    assertEquals("averyveryverylongema-4a49ac", BackupFileName.accountTag("averyveryverylongemailaddress@x.com", "uid-1"))
    assertEquals("abcdefghijklmnopqrs-4a49ac", BackupFileName.accountTag("abcdefghijklmnopqrs.tuv@x.com", "uid-1"))
}
@Test fun fallsBackToAccountWhenLocalPartEmpty() {
    assertEquals("account-4a49ac", BackupFileName.accountTag("+++@x.com", "uid-1"))
    assertEquals("account-afaec2", BackupFileName.accountTag(null, "uid-2"))
    assertEquals("account", BackupFileName.accountTag(null, null))
}
@Test fun csvHasNoFormat() = assertEquals("walletiq_transactions_account-4a49ac_all_20261225-2124.csv",
    BackupFileName.build(BackupKind.Transactions, "account-4a49ac", "all", at, null))
@Test fun padsTimestamp() = assertTrue(BackupFileName.build(BackupKind.Backup, "account", "all",
    LocalDateTime.of(2027, 1, 5, 7, 3), 10).contains("_20270105-0703_f10.json"))
@Test fun outputIsFileSystemSafe() = listOf("Ünïcødé+tag@x.com", "a.b@c", "@x.com", "😀@x.com").forEach {
    assertTrue(Regex("^walletiq_[a-z]+_[a-z0-9-]+_[a-z0-9-]+_\\d{8}-\\d{4}_f\\d+\\.json$")
        .matches(BackupFileName.build(BackupKind.Backup, BackupFileName.accountTag(it, "uid-1"), "all", at, 10)))
}
@Test(expected = IllegalArgumentException::class) fun csvRejectsFormat() { BackupFileName.build(BackupKind.Transactions, "account", "all", at, 10) }
```
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.BackupFileNameTest"`. Expected: FAIL (unresolved `BackupFileName`).
- [ ] Implement `BackupKind`, `AccountIdentity`, `BackupFileName` and `UnknownAccountIdentity` (`@Inject constructor()`).
- [ ] In `DataModule`, add `@Binds abstract fun identity(impl: UnknownAccountIdentity): AccountIdentity` and, in the companion, `@Provides fun clock(): Clock = Clock.systemDefaultZone()`.
- [ ] Change the `LedgerViewModel` constructor to `(repository, documents, identity: AccountIdentity, clock: Clock, saved)`. Add `fileName(kind)`.
- [ ] In `ViewModelRegressionTest`, pass `mockk<AccountIdentity>(relaxed = true), Clock.systemUTC()` at all 8 call sites.
- [ ] In `MainRoute`, change line 207 to `onExport = { exportLauncher.launch(vm.fileName(BackupKind.Transactions)) }` and line 217 to `onBackup = { backupLauncher.launch(vm.fileName(BackupKind.Backup)) }`. Remove the now-unused `LocalDate` import only if nothing else uses it.
- [ ] Run the test again. Expected: PASS.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 2: Backup format 10 (`preferences`, `places`, `meta`), restore 1–10, BackupVerifier

**Files**
- Create: `core/data/backup/BackupExtras.kt`, `core/data/backup/BackupVerifier.kt`, `core/data/backup/BackupService.kt`. Add `BackupCounts` and `BackupFormat` to `core/domain/backup/BackupModels.kt`.
- Modify: `core/data/database/LedgerStore.kt` (`backup()` line 321, `restore()` lines 351 and 362), `core/data/SettingsRepository.kt`, `feature/reminders/PlaceReminders.kt`, `feature/main/LedgerViewModel.kt`, `feature/main/MainRoute.kt` (line 303), `res/values/strings.xml`, `ViewModelRegressionTest.kt`
- Test: `BackupVerifierTest.kt`, `BackupServiceTest.kt` (JVM), `LedgerDatabaseTest.kt` (instrumented, new cases)

**Interfaces**
- Consumes: `AccountIdentity`, `BackupFileName`, `BackupKind`, `Clock` (Task 1). `LedgerRepository.backup()/restore()` and `LedgerDocuments.read/write` (existing).
- Produces:
```kotlin
@Serializable internal data class BackupCounts(val entries: Int, val rules: Int, val budgets: Int, val categories: Int)
internal object BackupFormat { const val CURRENT = 10; val SUPPORTED = 1..CURRENT; fun isSupported(format: Int) = format in SUPPORTED }
@Serializable internal data class BackupPreferences(val currency: String, val greetingName: String, val defaultCategory: String,
    val budgetThreshold: Int, val categoryColors: Map<String, Int>, val categoryOrder: List<String>)
@Serializable internal data class BackupPlace(val name: String, val category: String, val lat: Double, val lon: Double, val home: Boolean)
@Serializable internal data class BackupAccount(val emailHint: String?, val uidHash6: String?, val provider: String?)
@Serializable internal data class BackupMeta(val app: String = "WalletIQ", val appVersion: String, val kind: String,
    val exportedAt: String, val account: BackupAccount, val scope: String = "all", val counts: BackupCounts)
internal sealed interface VerifyResult { data object Ok : VerifyResult; data object Unreadable : VerifyResult
    data class CountMismatch(val expected: BackupCounts, val actual: BackupCounts) : VerifyResult }
internal object BackupVerifier { fun countsOf(root: JsonObject): BackupCounts; fun verify(raw: String, expected: BackupCounts): VerifyResult }
internal data class BackupDocument(val json: String, val counts: BackupCounts)
internal sealed interface RescueOutcome { data class Verified(val counts: BackupCounts) : RescueOutcome; data class Failed(val reason: UiText) : RescueOutcome }
internal class BackupService @Inject constructor(repository: LedgerRepository, documents: LedgerDocuments, settings: SettingsRepository,
    places: ReminderRepository, identity: AccountIdentity, clock: Clock, io: CoroutineDispatcher) {
    fun fileName(kind: BackupKind): String
    suspend fun build(kind: BackupKind): Result<BackupDocument>
    suspend fun saveVerified(uri: String, kind: BackupKind): RescueOutcome
    suspend fun restore(raw: String): Result<Unit>
    fun foreignOwner(raw: String): String?
}
// SettingsRepository
fun financeSnapshot(): BackupPreferences
fun restoreFinance(value: BackupPreferences)
// ReminderRepository
fun snapshot(): List<ReminderPlace>
fun replaceAll(places: List<BackupPlace>)
// LedgerViewModel
val restoreOwner: StateFlow<String?>
```

**Decisions**
- **Where the counts come from.** `countsOf` counts four things: the `entries` array, the `rules` array, the keys of the `budgets` object and the `customCategories` array. Both the builder and the verifier use this one function, so they can't drift apart. In `meta.counts`, `categories` therefore means custom categories. The spec's `38` was only an illustration.
- **Building.** `LedgerStore.backup()` still writes the Room part with org.json, and the format becomes `BackupFormat.CURRENT`. `BackupService.build` then:
  1. parses that Room JSON with `Json.parseToJsonElement`
  2. adds `preferences`, `places` and `meta`
  3. encodes the result with `Json { prettyPrint = true }`

  This keeps the new logic in kotlinx, which runs on the JVM. org.json is only a stub in JVM unit tests.
- **`meta` values.**
  - `appVersion = BuildConfig.VERSION_NAME` (`"1.3"`, or `"1.3-dev"` in debug)
  - `kind = kind.token`
  - `exportedAt` = `OffsetDateTime.now(clock).truncatedTo(SECONDS)` formatted with `ISO_OFFSET_DATE_TIME`, so the seconds are always printed
  - `account = BackupAccount(identity.emailHint(), identity.uidHash6(), identity.provider())`
- **`preferences`** holds the `finance_preferences` keys `currency`, `greeting_name`, `default_category`, `budget_threshold`, `category_color:*` and `category_order`. `biometrics` is excluded: it's a device choice, and a new PIN is required anyway.
- **`places`** holds `ReminderRepository.snapshot()` mapped to `BackupPlace`. The `last:` and `away:` runtime keys are not exported.
- **Restore** has four steps. If `repository.restore` fails, nothing else is touched.
  1. Parse the format with kotlinx. A parse failure, or a format outside `SUPPORTED`, returns `Result.failure` before any write.
  2. Call `repository.restore(raw)`. This is the existing transactional Room replace. `LedgerStore` ignores the new keys.
  3. Only if `format >= 10`, call `settings.restoreFinance(...)`, which clears the existing `category_color:*` keys, writes the rest and reloads the state.
  4. Then call `places.replaceAll(...)`. It removes every place and its geofence, writes new `place:<uuid>` records, and calls `restorePlaceAlerts(context)`, which registers the geofences only when `canMonitor`. `MainActivity.onResume` retries later.

  Restoring format 9 or older leaves the preferences and places as they are.
- **`saveVerified`**:
  1. `build`
  2. `documents.write(uri, json, emptyList(), "")`
  3. `documents.read(uri)`
  4. `BackupVerifier.verify(raw, document.counts)`

  Each step maps to a failure reason: build → `backup_rescue_error_build`, write → `ledger_error_write_file`, read or `Unreadable` → `backup_rescue_error_reread`, `CountMismatch` → `backup_rescue_error_mismatch`.
- **`verify`** returns `Unreadable` on a parse error or `format != CURRENT`. It returns `CountMismatch` when `countsOf(file)` or `meta.counts` differs from `expected`.
- **Manual Settings backups also use `saveVerified`**, so the file is always re-read.
- **`foreignOwner(raw)`** returns `meta.account.emailHint ?: meta.account.uidHash6` only when both the file's `uidHash6` and `identity.uidHash6()` are non-null and differ. Otherwise, including format < 10 or a parse error, it returns null.
- **`LedgerViewModel` changes.**
  - The constructor becomes `(repository, documents, backups: BackupService, saved)`. `identity` and `clock` move into `BackupService`, and `fileName` delegates to `backups.fileName`.
  - `export(uri, csv=false, …)` calls `backups.saveVerified(uri, BackupKind.Backup)`. CSV keeps `documents.write`.
  - `read(uri)` sets `restoreOwner.value = backups.foreignOwner(raw)`.
  - `confirmRestore(true)` calls `backups.restore(json)`. Both outcomes clear `restoreOwner`.
- **`MainRoute` line 303.** The dialog text becomes a `Column`: `ledger_restore_warning`, then `backup_meta_other_account` with the owner when `restoreOwner != null`.
- **`LedgerStore.restore`** replaces `require(format in 1..9)` with `require(BackupFormat.isSupported(format))`. Line 362's table list becomes `LEDGER_TABLES`, a private top-level `listOf(...)` with the same 8 names. Task 5 reuses it.
- **Strings:**
  - `backup_meta_other_account`: "This backup belongs to %1$s. Import it into your account?"
  - `backup_rescue_error_build`: "Couldn't create the backup. Try again."
  - `backup_rescue_error_reread`: "The saved file couldn't be read back. Save it again."
  - `backup_rescue_error_mismatch`: "The saved file is incomplete. Save it again."

**Steps**
- [ ] Write the failing `BackupVerifierTest`. Use a fixture string `TEN` that has 2 entries, 1 rule, 1 budget key, 1 custom category and `meta.counts = {2,1,1,1}`.
```kotlin
@Test fun matchingFileIsOk() = assertEquals(VerifyResult.Ok, BackupVerifier.verify(TEN, BackupCounts(2, 1, 1, 1)))
@Test fun truncatedFileIsUnreadable() = assertEquals(VerifyResult.Unreadable, BackupVerifier.verify(TEN.dropLast(40), BackupCounts(2, 1, 1, 1)))
@Test fun countMismatchFails() = assertEquals(VerifyResult.CountMismatch(BackupCounts(3, 1, 1, 1), BackupCounts(2, 1, 1, 1)),
    BackupVerifier.verify(TEN, BackupCounts(3, 1, 1, 1)))
@Test fun tamperedMetaFails() = assertTrue(BackupVerifier.verify(TEN.replace("\"entries\": 2", "\"entries\": 5"), BackupCounts(2, 1, 1, 1)) is VerifyResult.CountMismatch)
@Test fun olderFormatIsUnreadableForRescue() = assertEquals(VerifyResult.Unreadable, BackupVerifier.verify(TEN.replace("\"format\": 10", "\"format\": 9"), BackupCounts(2, 1, 1, 1)))
@Test fun formatRange() { assertTrue(BackupFormat.isSupported(1)); assertTrue(BackupFormat.isSupported(10)); assertFalse(BackupFormat.isSupported(11)); assertFalse(BackupFormat.isSupported(0)) }
```
- [ ] Write the failing `BackupServiceTest`. Mock `LedgerRepository`, `LedgerDocuments`, `SettingsRepository` and `ReminderRepository` with mockk, use a fake `AccountIdentity` (`"santhana-k-4a49ac"`, `"4a49ac"`, `"sa•••@gmail.com"`, `"google"`), and use `Clock.fixed(Instant.parse("2026-12-26T02:24:05Z"), ZoneId.of("America/New_York"))`. `ROOM_JSON` is a canned Room JSON string with `"format": 10`, 2 entries, 1 rule, 1 budget and 1 custom category.
```kotlin
@Test fun buildAddsMetaPreferencesAndPlaces() = runTest {
    val doc = service.build(BackupKind.Rescue).getOrThrow()
    val root = Json.parseToJsonElement(doc.json).jsonObject
    assertEquals(10, root["format"]!!.jsonPrimitive.int)
    val meta = backupJson.decodeFromJsonElement<BackupMeta>(root["meta"]!!)
    assertEquals("rescue", meta.kind); assertEquals("2026-12-25T21:24:05-05:00", meta.exportedAt)
    assertEquals(BackupAccount("sa•••@gmail.com", "4a49ac", "google"), meta.account)
    assertEquals(BackupCounts(2, 1, 1, 1), meta.counts); assertEquals(doc.counts, meta.counts)
    assertEquals("EUR", root["preferences"]!!.jsonObject["currency"]!!.jsonPrimitive.content)
    assertEquals(1, root["places"]!!.jsonArray.size)
}
@Test fun fileNameUsesIdentityAndClock() = assertEquals("walletiq_rescue_santhana-k-4a49ac_all_20261225-2124_f10.json", service.fileName(BackupKind.Rescue))
@Test fun saveVerifiedRereadsTheFile() = runTest { /* write ok, read returns the written json */ assertEquals(RescueOutcome.Verified(BackupCounts(2, 1, 1, 1)), service.saveVerified("content://x", BackupKind.Rescue)) }
@Test fun saveVerifiedFailsOnTruncatedReread() = runTest { /* read returns json.dropLast(40) */
    assertEquals(RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_reread)), service.saveVerified("content://x", BackupKind.Rescue)) }
@Test fun saveVerifiedFailsWhenWriteFails() = runTest { /* write returns failure */
    assertEquals(RescueOutcome.Failed(UiText.Res(R.string.ledger_error_write_file)), service.saveVerified("content://x", BackupKind.Rescue)) }
@Test fun restoreFormatNineSkipsPreferencesAndPlaces() = runTest {
    assertTrue(service.restore(FORMAT9).isSuccess)
    coVerify(exactly = 1) { repository.restore(FORMAT9) }
    verify(exactly = 0) { settings.restoreFinance(any()); places.replaceAll(any()) }
}
@Test fun restoreFormatTenAppliesPreferencesAndPlaces() = runTest { service.restore(TEN_FULL).getOrThrow()
    verify { settings.restoreFinance(match { it.currency == "EUR" && it.categoryOrder == listOf("Food") }) }
    verify { places.replaceAll(listOf(BackupPlace("Market", "Groceries", 12.97, 77.59, false))) } }
@Test fun failedRoomRestoreTouchesNothingElse() = runTest { coEvery { repository.restore(any()) } returns Result.failure(IllegalArgumentException())
    assertTrue(service.restore(TEN_FULL).isFailure); verify(exactly = 0) { settings.restoreFinance(any()); places.replaceAll(any()) } }
@Test fun unsupportedFormatFailsBeforeAnyWrite() = runTest { assertTrue(service.restore(TEN_FULL.replace("\"format\": 10", "\"format\": 11")).isFailure)
    coVerify(exactly = 0) { repository.restore(any()) } }
@Test fun foreignOwnerOnlyWhenHashesDiffer() { assertNull(service.foreignOwner(TEN_FULL /* uidHash6 4a49ac */))
    assertEquals("jo•••@gmail.com", service.foreignOwner(TEN_FULL.replace("4a49ac", "afaec2").replace("sa•••", "jo•••"))); assertNull(service.foreignOwner(FORMAT9)) }
```
- [ ] Add a test to `ViewModelRegressionTest`, `readOfForeignBackupExposesOwner`. Use `coEvery { documents.read("content://b") } returns Result.success("{}")` and `every { backups.foreignOwner("{}") } returns "jo•••@gmail.com"`. After `vm.read("content://b"); advanceUntilIdle()`, assert `assertEquals("jo•••@gmail.com", vm.restoreOwner.value)`. Update all 8 constructor calls to `LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), handle)`.
- [ ] Add these instrumented `LedgerDatabaseTest` cases:
  - `backupIsFormatTen`: `assertEquals(10, JSONObject(repo.backup().getOrThrow()).getInt("format"))`.
  - `formatNineBackupStillRestores`: take a backup, then `put("format", 9)`. `restore` succeeds, `assertEquals(1, db.ledger().entries().size)`.
  - `formatElevenIsRejectedAndDataKept`: `restore` returns `isFailure` and the entry count is unchanged.
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.BackupVerifierTest" --tests "com.app.walletiq.BackupServiceTest" --tests "com.app.walletiq.ViewModelRegressionTest"`. Expected: FAIL (unresolved symbols).
- [ ] Implement the models, `BackupExtras` (`internal val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }`), `BackupVerifier`, `BackupService`, the `SettingsRepository` and `ReminderRepository` additions, the `LedgerStore` format changes and `LEDGER_TABLES`, the `LedgerViewModel` and `MainRoute` changes, and the strings.
- [ ] Run the same command. Expected: PASS.
- [ ] Run `./gradlew :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL. If a device is attached, warn the user that the run uninstalls the dev app, then run `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.LedgerDatabaseTest` and read the XML results. Otherwise Task 7 runs it.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 3: AccountBindingStore (email hash, hint, rebind, unbind, markers)

**Files**
- Rename: `core/data/GoogleAccountStore.kt` → `core/data/AccountBindingStore.kt`, and `GoogleAccountStoreTest.kt` → `AccountBindingStoreTest.kt` (`git mv`, keeping no BOM and LF)
- Delete: `core/data/backup/UnknownAccountIdentity.kt`
- Modify: `feature/authentication/SignInViewModel.kt` (import and type only), `SignInViewModelTest.kt` (type only), `di/DataModule.kt`

**Interfaces**
- Consumes: `AccountIdentity`, `BackupFileName.accountTag/uidHash6` (Task 1).
- Produces. The `app_lock` file keeps its existing keys (`google_uid_salt`, `google_uid_hash`, `account_provider`, `passcode_tip_shown`) and gains `email_hash`, `email_hint`, `uid_hash6`, `file_tag`, `switch_clearance` and `wipe_pending`.
```kotlin
internal class AccountBindingStore @Inject constructor(@ApplicationContext context: Context) : AccountIdentity {
    fun linked(): Boolean
    fun link(uid: String, provider: String = PROVIDER_GOOGLE, email: String? = null)   // new salt; writes uid+email hashes, hint, hash6, tag
    fun rebind(uid: String, email: String)       // new salt, same provider; data and PIN untouched
    fun recordIdentity(uid: String, email: String?)  // backfill for legacy bindings; no-op unless matches(uid) && no email_hash
    fun unbind()                                 // removes every binding key + tip + clearance; keeps PinStore keys and wipe_pending
    fun linkedWithEmail(): Boolean
    fun matches(uid: String): Boolean
    fun matchesEmail(email: String?): Boolean    // false for null or when no email_hash is stored
    fun tipShown(): Boolean; fun markTipShown()
    fun setSwitchClearance(); fun switchCleared(): Boolean; fun clearSwitchClearance()
    fun markWipePending(); fun wipePending(): Boolean; fun clearWipePending()   // commit()
    override fun fileTag(): String               // stored file_tag ?: "account"
    override fun uidHash6(): String?; override fun emailHint(): String?
    override fun provider(): String?             // account_provider, or PROVIDER_GOOGLE when linked without one
    companion object {
        const val PROVIDER_GOOGLE = "google"; const val PROVIDER_EMAIL = "password"
        internal fun hashUid(uid: String, salt: ByteArray): String
        internal fun hashEmail(email: String, salt: ByteArray): String   // hashUid(email.trim().lowercase(Locale.ROOT), salt)
        internal fun maskEmail(email: String): String
    }
}
```

**Decisions**
- **One salt.** `google_uid_salt` salts both hashes. `link` and `rebind` regenerate it and rewrite both hashes, which is why `rebind` takes the email.
- **`maskEmail`.** If the local part has more than 2 characters, keep the first 2. Otherwise keep the first 1. Then add `•••@` and the domain. Without an `@` the result is `•••`.
- **`unbind`, the marker methods and `link`** use `commit()`. The other writes keep `apply()`.
- **Hilt.** `DataModule` binds `AccountIdentity` to `AccountBindingStore` (`@Binds abstract fun identity(impl: AccountBindingStore): AccountIdentity`).

**Steps**
- [ ] Extend `AccountBindingStoreTest`, keeping `hashUidIsDeterministicAndSaltSensitive`:
```kotlin
@Test fun emailHashIgnoresCaseAndSpaces() { val s = ByteArray(24) { 1 }
    assertEquals(AccountBindingStore.hashEmail("sam@example.com", s), AccountBindingStore.hashEmail(" Sam@Example.COM ", s))
    assertNotEquals(AccountBindingStore.hashEmail("sam@example.com", s), AccountBindingStore.hashEmail("sam2@example.com", s)) }
@Test fun masksEmail() { assertEquals("sa•••@gmail.com", AccountBindingStore.maskEmail("santhana@gmail.com"))
    assertEquals("j•••@x.com", AccountBindingStore.maskEmail("jo@x.com")); assertEquals("•••", AccountBindingStore.maskEmail("bad")) }
```
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.AccountBindingStoreTest"`. Expected: FAIL (unresolved `AccountBindingStore`).
- [ ] Rename the class and file, then implement the API above.
- [ ] Update the `SignInViewModel` constructor parameter to `binding: AccountBindingStore`, along with all `google.` references inside the VM. In the test, keep the variable name `google` and change only its type. Add `every { google.link(any(), any(), any()) } just Runs` to `createVm`.
- [ ] Delete `UnknownAccountIdentity` and rebind it in DI.
- [ ] Run the test again. Expected: PASS.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 4: Authenticator `email`/`emailVerified`, and `decideAccount`

**Files**
- Create: `feature/authentication/AccountDecision.kt`
- Modify: `feature/authentication/GoogleAuthenticator.kt`, plus `FakeAuthenticator` in `SignInViewModelTest.kt`
- Test: `AccountDecisionTest.kt`

**Interfaces**
- Produces:
```kotlin
data class Success(val uid: String, val displayName: String?, val email: String? = null, val emailVerified: Boolean = false) : GoogleSignInResult
// GoogleAuthenticator (interface defaults, like signInWithEmail)
suspend fun sendEmailVerification(): UiText? = UiText.Res(R.string.signin_error_email_unavailable)   // null = sent
suspend fun reloadUser(): GoogleSignInResult = GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_unavailable))
internal data class BindingCheck(val bound: Boolean, val uidMatches: Boolean, val emailMatches: Boolean, val pinConfigured: Boolean)
internal enum class AccountDecision { Bind, LinkConfirm, Unlock, Rebind, VerifyEmail, SwitchAccount }
internal fun decideAccount(binding: BindingCheck, result: GoogleSignInResult.Success): AccountDecision
```

**Decisions**
- **`decideAccount` order:**
  - `!bound && !pin` → Bind
  - `!bound && pin` → LinkConfirm (rule 9)
  - `uidMatches` → Unlock
  - `emailMatches && emailVerified` → Rebind
  - `emailMatches` → VerifyEmail
  - otherwise → SwitchAccount
- **Firebase Google** returns `Success(user.uid, user.displayName, user.email, emailVerified = true)`. Google accounts count as verified (spec rule 5).
- **Email** returns `user.isEmailVerified`. When `create == true`, call `user.sendEmailVerification()` once, best-effort (`runCatching`, failures ignored), so a later rebind is possible.
- **`reloadUser()`** calls `auth.currentUser?.reload()?.await()` and returns a fresh `Success`. Failures go through `mapEmailFailure`, and no user gives `Error(signin_error_email_generic)`.
- **`sendEmailVerification()`** returns `signin_error_no_internet` on network failure and `signin_error_email_generic` on anything else.
- **`FakeAuthenticator`** gains `var verificationError: UiText? = null`, `var reloadResult: GoogleSignInResult`, `var verificationSentCount` and `var reloadCount`.

**Steps**
- [ ] Write the failing `AccountDecisionTest`:
```kotlin
private fun ok(verified: Boolean) = GoogleSignInResult.Success("u2", null, "sam@example.com", verified)
@Test fun unboundWithoutPinBinds() = assertEquals(AccountDecision.Bind, decideAccount(BindingCheck(false, false, false, false), ok(true)))
@Test fun unboundWithPinNeedsLinkConfirm() = assertEquals(AccountDecision.LinkConfirm, decideAccount(BindingCheck(false, false, false, true), ok(true)))
@Test fun sameUidUnlocks() = assertEquals(AccountDecision.Unlock, decideAccount(BindingCheck(true, true, false, true), ok(false)))
@Test fun verifiedEmailMatchRebinds() = assertEquals(AccountDecision.Rebind, decideAccount(BindingCheck(true, false, true, true), ok(true)))
@Test fun unverifiedEmailMatchNeverRebinds() = assertEquals(AccountDecision.VerifyEmail, decideAccount(BindingCheck(true, false, true, false), ok(false)))
@Test fun differentAccountSwitches() { assertEquals(AccountDecision.SwitchAccount, decideAccount(BindingCheck(true, false, false, true), ok(true)))
    assertEquals(AccountDecision.SwitchAccount, decideAccount(BindingCheck(true, false, false, true), ok(false))) }
@Test fun noEmailOnBoundMismatchSwitches() = assertEquals(AccountDecision.SwitchAccount,
    decideAccount(BindingCheck(true, false, false, true), GoogleSignInResult.Success("u2", null)))
```
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.AccountDecisionTest"`. Expected: FAIL.
- [ ] Implement `AccountDecision.kt`, the authenticator changes and the fake's additions.
- [ ] Run the test again. Expected: PASS. Then run `--tests "com.app.walletiq.GoogleAuthenticatorMappingTest"`. Expected: PASS, because the default args keep the old call sites compiling.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 5: DataSafetyGate, BackupDataSafetyGate, AccountDataEraser

**Files**
- Create: `core/domain/account/DataSafetyGate.kt`, `core/data/account/BackupDataSafetyGate.kt`, `core/data/account/AccountDataEraser.kt`
- Modify: `core/domain/repository/LedgerRepository.kt`, `core/data/repository/RoomLedgerRepository.kt`, `core/data/database/LedgerStore.kt`, `core/data/SettingsRepository.kt` (`resetFinance`, `PinStore.clear`), `feature/reminders/PlaceReminders.kt` (`removeAll`), `di/DataModule.kt`
- Test: `BackupDataSafetyGateTest.kt`, `AccountDataEraserTest.kt`

**Interfaces**
- Consumes: `BackupCounts`, `LEDGER_TABLES` (Task 2), `AccountBindingStore` markers (Task 3).
- Produces:
```kotlin
internal interface DataSafetyGate { suspend fun assess(): SafetyAssessment }
internal sealed interface SafetyAssessment {
    data object NothingToLose : SafetyAssessment
    data object Safe : SafetyAssessment
    data class SyncRequired(val pending: Int) : SafetyAssessment
    data class BackupRequired(val reason: Reason) : SafetyAssessment { enum class Reason { SyncUnavailable, Offline, AccountUnavailable } }
}
internal class BackupDataSafetyGate @Inject constructor(ledger: LedgerRepository, places: ReminderRepository) : DataSafetyGate
@Singleton internal class AccountDataEraser @Inject constructor(ledger: LedgerRepository, settings: SettingsRepository,
    places: ReminderRepository, pins: PinStore, binding: AccountBindingStore, io: CoroutineDispatcher) {
    suspend fun erase(): Result<Unit>
    fun pending(): Boolean
}
// LedgerRepository
suspend fun counts(): Result<BackupCounts>
suspend fun eraseAll(): Result<Unit>
// LedgerStore
fun counts(): BackupCounts        // COUNT(*) of entries, recurring, budgets, custom_categories
fun clearAll()                    // delete from every LEDGER_TABLES table
// SettingsRepository / PinStore / ReminderRepository
fun resetFinance()                // finance.edit().clear().commit(); state reloaded from read()
fun clear()                       // PinStore: remove "salt", "hash"; commit()
fun removeAll()                   // every place: remove(place) logic, then prefs clear().commit(), registered.clear()
```

**Decisions**
- **`BackupDataSafetyGate.assess`** returns `NothingToLose` only when every count is 0 and `places.snapshot().isEmpty()`. Otherwise it returns `BackupRequired(Reason.SyncUnavailable)`. A failure from `counts()` also returns `BackupRequired`, the safe default.
- **`AccountDataEraser.erase` order (idempotent):**
  1. `binding.markWipePending()`
  2. `ledger.eraseAll()` (one Room transaction through `atomic {}`, so `invalidationTracker` refreshes the UI)
  3. `settings.resetFinance()`
  4. `places.removeAll()`
  5. `pins.clear()`
  6. `binding.unbind()`
  7. `binding.clearWipePending()`

  Steps 3–7 run on `io`. Any failure returns `Result.failure` straight away, and the marker stays set. Every step is safe to repeat, so a later `erase()` finishes the job.
- **`appearance` and DataStore `chart_display` are never touched.**
- **Hilt:** `DataModule` adds `@Binds abstract fun gate(impl: BackupDataSafetyGate): DataSafetyGate`.

**Steps**
- [ ] Write the failing `BackupDataSafetyGateTest` (mockk):
```kotlin
@Test fun emptyLedgerHasNothingToLose() = runTest { coEvery { ledger.counts() } returns Result.success(BackupCounts(0, 0, 0, 0)); every { places.snapshot() } returns emptyList()
    assertEquals(SafetyAssessment.NothingToLose, gate.assess()) }
@Test fun anyEntryNeedsBackup() = runTest { coEvery { ledger.counts() } returns Result.success(BackupCounts(1, 0, 0, 0)); every { places.snapshot() } returns emptyList()
    assertEquals(SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable), gate.assess()) }
@Test fun placesAloneNeedBackup() = runTest { coEvery { ledger.counts() } returns Result.success(BackupCounts(0, 0, 0, 0))
    every { places.snapshot() } returns listOf(ReminderPlace("place:1", "Home", "", 1.0, 2.0, true)); assertTrue(gate.assess() is SafetyAssessment.BackupRequired) }
@Test fun countFailureNeedsBackup() = runTest { coEvery { ledger.counts() } returns Result.failure(IllegalStateException()); every { places.snapshot() } returns emptyList()
    assertTrue(gate.assess() is SafetyAssessment.BackupRequired) }
```
- [ ] Write the failing `AccountDataEraserTest` (mockk, relaxed `settings`/`places`/`pins`/`binding`, `StandardTestDispatcher` as `io`):
```kotlin
@Test fun eraseRunsInOrderAndClearsMarkerLast() = runTest { coEvery { ledger.eraseAll() } returns Result.success(Unit)
    assertTrue(eraser.erase().isSuccess)
    verifyOrder { binding.markWipePending(); settings.resetFinance(); places.removeAll(); pins.clear(); binding.unbind(); binding.clearWipePending() }
    coVerify(exactly = 1) { ledger.eraseAll() } }
@Test fun failureMidWipeKeepsMarkerAndRetryFinishes() = runTest {
    coEvery { ledger.eraseAll() } returns Result.failure(IllegalStateException("disk")) andThen Result.success(Unit)
    assertTrue(eraser.erase().isFailure)
    verify(exactly = 1) { binding.markWipePending() }
    verify(exactly = 0) { settings.resetFinance(); pins.clear(); binding.unbind(); binding.clearWipePending() }
    assertTrue(eraser.erase().isSuccess); verify(exactly = 1) { binding.unbind(); binding.clearWipePending() } }
@Test fun neverTouchesAppearance() = runTest { coEvery { ledger.eraseAll() } returns Result.success(Unit); eraser.erase()
    verify(exactly = 0) { settings.update(any()) } }
```
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.BackupDataSafetyGateTest" --tests "com.app.walletiq.AccountDataEraserTest"`. Expected: FAIL.
- [ ] Implement the interfaces, the store and repository additions and the DI binding.
- [ ] Run the same command. Expected: PASS.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 6: SignInViewModel rewiring, SwitchAccountScreen and the Settings entry

**Files**
- Create: `feature/authentication/SwitchAccountScreen.kt`, `SwitchStateTest.kt`
- Modify: `feature/authentication/SignInViewModel.kt`, `feature/authentication/SignInScreen.kt`, `feature/settings/sections/SecuritySection.kt`, `res/values/strings.xml`, `SignInViewModelTest.kt`

**Interfaces**
- Consumes: `decideAccount`/`BindingCheck` (Task 4), `DataSafetyGate`, `AccountDataEraser` (Task 5), `BackupService.saveVerified/fileName`, `RescueOutcome` (Task 2), `AccountBindingStore` (Task 3), `GoogleAuthenticator.sendEmailVerification/reloadUser` (Task 4).
- Produces:
```kotlin
internal enum class SignInMode { Choice, Passcode, PasscodeTip, LinkConfirm, Rebound, VerifyEmail, SwitchAccount }
internal const val ERASE_WORD = "ERASE"
internal enum class SwitchOrigin { Settings, SignIn }
internal enum class RescueStatus { NotStarted, Saving, Verified, Failed }
internal data class SwitchState(
    val origin: SwitchOrigin, val fromHint: String?, val toHint: String?,
    val assessment: SafetyAssessment? = null, val cleared: Boolean = false,
    val rescue: RescueStatus = RescueStatus.NotStarted, val rescueCounts: BackupCounts? = null,
    val rescueError: UiText? = null, val confirmText: String = "",
    val erasing: Boolean = false, val wipeStarted: Boolean = false
) {
    val dataSafe: Boolean get() = cleared || rescue == RescueStatus.Verified ||
        assessment == SafetyAssessment.NothingToLose || assessment == SafetyAssessment.Safe
    val canErase: Boolean get() = origin == SwitchOrigin.SignIn && dataSafe && confirmText.trim() == ERASE_WORD && !erasing
    val canContinue: Boolean get() = origin == SwitchOrigin.Settings && dataSafe
    val canCancel: Boolean get() = !erasing && !wipeStarted
    val canSaveRescue: Boolean get() = !dataSafe && rescue != RescueStatus.Saving && assessment != null
}
// SignInState: remove `deviceLinked`; add `switch: SwitchState? = null`, `verifyHint: String? = null`
internal class SignInViewModel @Inject constructor(
    private val store: PinStore, private val binding: AccountBindingStore, private val authenticator: GoogleAuthenticator,
    private val gate: DataSafetyGate, private val eraser: AccountDataEraser, private val backups: BackupService,
    private val io: CoroutineDispatcher)
fun beginSwitch()                 // Settings → Switch account (session live)
fun setSwitchConfirm(value: String)
fun startRescue(): String         // sets rescue = Saving, returns backups.fileName(BackupKind.Rescue)
fun saveRescue(uri: String)
fun rescueCancelled()
fun continueSwitch()              // Settings origin only
fun confirmErase()                // SignIn origin only
fun cancelSwitch()
fun acknowledgeRebind()
fun sendVerification()
fun checkVerification()
fun switchInsteadOfVerify()
internal val LocalSwitchAccount = staticCompositionLocalOf<(() -> Unit)?> { null }   // SignInScreen.kt
@Composable internal fun SwitchAccountScreen(state: SwitchState, message: UiText?, actions: SwitchAccountActions)
internal data class SwitchAccountActions(val onSaveBackup: () -> Unit = {}, val onConfirmChange: (String) -> Unit = {},
    val onErase: () -> Unit = {}, val onContinue: () -> Unit = {}, val onCancel: () -> Unit = {})
```

**Decisions (ViewModel)**
- **Removals.** Delete the sign-up blocks at `SignInViewModel.kt` lines 133–138 and 150. Delete the strings `signin_error_signup_linked`, `signin_error_account_not_linked` and `signin_error_email_not_linked`. Delete `SignInState.deviceLinked` and its three writes.
- **Init.** If `eraser.pending()` is true, the start state is `busy = true`, `unlocked = false`, and `checkRememberedSession()` is skipped. It then launches `eraser.erase()`. Success calls `authenticator.signOut()` and `showChoice()`. Failure sets `message = signin_switch_error_erase` and `busy = false`.
- **`onAccountSuccess(result, forSetup, provider)`** builds `BindingCheck(binding.linked(), binding.matches(uid), binding.matchesEmail(result.email), store.configured())` and branches on `decideAccount`:
  - **Bind:** `binding.link(uid, provider, email)`, then `postUnlock()`.
  - **LinkConfirm:** as today. `pendingEmail` is kept alongside `pendingUid`, and the correct PIN calls `binding.link(uid, pendingProvider, pendingEmail)`.
  - **Unlock:** `binding.recordIdentity(uid, email)`, then today's matching branch (`forSetup` → PIN setup, otherwise `postUnlock()`).
  - **Rebind:** `binding.rebind(uid, email!!)`, then `mode = Rebound`. `acknowledgeRebind()` calls `postUnlock()`.
  - **VerifyEmail:** `mode = VerifyEmail` and `verifyHint = maskEmail(email)`. The session stays live.
    - `sendVerification()` → `notice = signin_rebind_sent(hint)` or `message = error`.
    - `checkVerification()` → `reloadUser()`. A verified `Success` goes to Rebind. Otherwise `message = signin_rebind_not_verified`.
    - `switchInsteadOfVerify()` → SwitchAccount with the same pending account.
    - `back()` in VerifyEmail signs out and calls `showChoice()`.
  - **SwitchAccount:**
    1. Keep `pendingSwitch = PendingAccount(uid, provider, email)`. It's in memory only.
    2. Set `mode = SwitchAccount` and `switch = SwitchState(SignIn, binding.emailHint(), email?.let(::maskEmail), cleared = binding.switchCleared())`.
    3. Launch `gate.assess()` on the VM scope and store the result in `switch.assessment`.
    4. Don't sign out. The new session stays live until Cancel or Erase.
- **`unlock()`** also calls `binding.clearSwitchClearance()`. Every way back into the bound account's data voids an earlier Settings clearance.
- **`beginSwitch()`** (unlocked only) sets `unlocked = false`, `mode = SwitchAccount` and `switch = SwitchState(Settings, binding.emailHint(), null)`, then runs the assessment. It doesn't sign out.
- **Rescue.**
  - `saveRescue(uri)` sets `rescue = Saving` and calls `backups.saveVerified(uri, BackupKind.Rescue)`. `Verified(counts)` sets `rescue = Verified` and `rescueCounts = counts`. `Failed(reason)` sets `rescue = Failed` and `rescueError = reason`, which offers a retry.
  - `rescueCancelled()` only resets `Saving` back to `NotStarted`. It sets no message.
  - `startRescue()` sets `Saving` before the picker opens, so the button stays disabled while the picker is showing. Every picker result then ends in `saveRescue` or `rescueCancelled`.
- **`continueSwitch()`** requires `canContinue`. It calls `binding.setSwitchClearance()` and `authenticator.signOut()`, then goes to `showChoice()` with `notice = signin_switch_notice_sign_in_other`.
- **`confirmErase()`** requires `canErase` and a `pendingSwitch`.
  1. Set `erasing = true` and `wipeStarted = true`.
  2. Call `eraser.erase()`.
  3. **On success:** `binding.link(p.uid, p.provider, p.email)` and `pendingSwitch = null`, then `postUnlock()`. PIN and tip were cleared, so this lands on PasscodeTip.
  4. **On failure:** set `erasing = false` and `message = signin_switch_error_erase`. Cancel stays hidden because `wipeStarted` is true.
- **`cancelSwitch()`** requires `canCancel`.
  - SignIn origin: `authenticator.signOut()`, `pendingSwitch = null`, `showChoice()`.
  - Settings origin: `unlock()`. The session is still live.
- **`SignInScreen.BackHandler`** for SwitchAccount mode calls `cancelSwitch` when `canCancel`.

**Decisions (UI)**
- **`SecureApp`.**
  - If `state.mode == SwitchAccount`, render `SwitchAccountScreen(state.switch!!, state.message, …)` instead of `SignInScreen`.
  - The rescue launcher is `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri == null) lock.rescueCancelled() else lock.saveRescue(uri.toString()) }`, and `onSaveBackup = { launcher.launch(lock.startRescue()) }`.
  - When unlocked, also provide `LocalSwitchAccount provides lock::beginSwitch`.
- **`SwitchAccountScreen`.**
  - Layout: a single `Column(verticalScroll)` that isn't `ScreenContent`, with `widthIn(max = 420.dp)` and `navigationBarsPadding`.
  - Header: the `AppGlyph.Person` icon, then the title `signin_switch_title`. The warning is `signin_switch_warning(from, to)` for the SignIn origin and `signin_switch_warning_settings(from)` for Settings. A null hint becomes `signin_switch_unknown_account`.
  - **Step 1 card** (`PanelCard`):
    - `NothingToLose` → `signin_switch_nothing_to_lose`
    - `cleared` → `signin_switch_already_saved`
    - otherwise `signin_switch_backup_body`, a primary button `signin_switch_save_backup` (enabled when `canSaveRescue`), the status text `signin_switch_backup_saving`, the plural `backup_rescue_verified` (count = entries) or `rescueError`
  - When `assessment == null`, show a `CircularProgressIndicator`.
  - **Step 2 card:**
    - SignIn origin: `OutlinedTextField` labelled `signin_switch_type_erase(ERASE_WORD)`, with tag `switch_erase_field`, and an error-coloured `Button` `signin_switch_erase`, with tag `switch_erase_button`, enabled when `canErase`. While erasing it shows `signin_switch_erasing`. If `!state.cleared && toHint != null`, show `signin_switch_next_time`.
    - Settings origin: `Button` `signin_switch_continue`, with tag `switch_continue_button`, enabled when `canContinue`.
  - **Footer:** a `TextButton` `common_cancel`, with tag `switch_cancel_button`, visible when `canCancel`.
  - **Test tags** also include `switch_rescue_button`.
  - **Previews** at the bottom: SignIn not started; SignIn verified + ERASE typed; rescue failed; Settings nothing-to-lose; dark erasing.
- **`SignInScreen`.**
  - The `VerifyEmail` mode shows a private `VerifyEmailCard`: `signin_rebind_verify_title`, `signin_rebind_verify_message`, buttons `signin_rebind_send`, `signin_rebind_check` and `signin_rebind_use_other`, then Back.
  - The `Rebound` mode shows an `AlertDialog` (`signin_rebind_title` and `signin_rebind_message`, confirm button uses the new string `common_continue`: "Continue").
  - `SignInActions` gains `onSendVerification`, `onCheckVerification`, `onSwitchInstead` and `onAcknowledgeRebind`.
  - Add previews for VerifyEmail and Rebound.
- **`SecuritySection.SignOutSection`:** if `LocalSwitchAccount.current` isn't null, add a `SettingsRow(title = settings_switch_account, glyph = AppGlyph.Person, onClick = it)` above Sign out, in the same `PanelCard`.
- **Strings (plain wording):**
  - `signin_switch_title`: "Switch account"
  - `signin_switch_warning`: "This device has WalletIQ data for %1$s. Signing in as %2$s erases it from this device."
  - `signin_switch_warning_settings`: "Save the WalletIQ data for %1$s before you switch. It is erased from this device when the other account signs in."
  - `signin_switch_unknown_account`: "your previous account"
  - `signin_switch_backup_body`: "Save a backup file first. You can import it later from Settings › Restore JSON backup."
  - `signin_switch_save_backup`: "Save rescue backup"
  - `signin_switch_backup_saving`: "Saving and checking the backup…"
  - `backup_rescue_verified` (plurals): "Backup saved and checked · %1$d transaction" / "… · %1$d transactions"
  - `signin_switch_nothing_to_lose`: "There's no data on this device to back up."
  - `signin_switch_already_saved`: "Your backup was saved before you signed out."
  - `signin_switch_type_erase`: "Type %1$s to confirm"
  - `signin_switch_erase`: "Erase and continue"
  - `signin_switch_erasing`: "Erasing…"
  - `signin_switch_continue`: "Continue to sign in"
  - `signin_switch_next_time`: "Next time, use Settings › Switch account to save everything first."
  - `signin_switch_notice_sign_in_other`: "Backup saved. Sign in with the account you want to use."
  - `signin_switch_error_erase`: "Couldn't erase the data. Try again."
  - `signin_rebind_title`: "Welcome back"
  - `signin_rebind_message`: "Your account was re-created. Your data on this device is kept."
  - `signin_rebind_verify_title`: "Verify your email"
  - `signin_rebind_verify_message`: "This email owns the data on this device. Verify it to keep that data."
  - `signin_rebind_send`: "Send verification email"
  - `signin_rebind_sent`: "Verification email sent to %1$s"
  - `signin_rebind_check`: "I've verified it"
  - `signin_rebind_not_verified`: "This email isn't verified yet. Open the link in the email, then try again."
  - `signin_rebind_use_other`: "Erase and use this account instead"
  - `settings_switch_account`: "Switch account"
  - `common_continue`: "Continue"

**Steps**
- [ ] Write the failing `SwitchStateTest`:
```kotlin
private val base = SwitchState(SwitchOrigin.SignIn, "sa•••@gmail.com", "jo•••@gmail.com", SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable))
@Test fun eraseNeedsVerifiedBackupAndExactWord() {
    assertFalse(base.copy(confirmText = "ERASE").canErase)
    assertFalse(base.copy(rescue = RescueStatus.Verified, confirmText = "erase").canErase)
    assertTrue(base.copy(rescue = RescueStatus.Verified, confirmText = " ERASE ").canErase)
    assertFalse(base.copy(rescue = RescueStatus.Failed, confirmText = "ERASE").canErase) }
@Test fun nothingToLoseOrClearedSkipsBackup() { assertTrue(base.copy(assessment = SafetyAssessment.NothingToLose, confirmText = "ERASE").canErase)
    assertTrue(base.copy(cleared = true, confirmText = "ERASE").canErase) }
@Test fun settingsOriginContinuesNeverErases() { val s = base.copy(origin = SwitchOrigin.Settings, toHint = null, rescue = RescueStatus.Verified, confirmText = "ERASE")
    assertTrue(s.canContinue); assertFalse(s.canErase) }
@Test fun cancelHiddenOnceWipeStarted() = assertFalse(base.copy(wipeStarted = true).canCancel)
```
- [ ] Update `SignInViewModelTest`:
  - `createVm` adds `gate` (`coEvery { gate.assess() } returns BackupRequired(SyncUnavailable)`), `eraser` (`every { eraser.pending() } returns false`, `coEvery { eraser.erase() } returns Result.success(Unit)`) and `backups` (`every { backups.fileName(BackupKind.Rescue) } returns "walletiq_rescue_x.json"`).
  - It also stubs `google.emailHint()` to return `"sa•••@gmail.com"`, `google.matchesEmail(any())` to return `false` and `google.switchCleared()` to return `false`.
  - The constructor becomes `SignInViewModel(pins, google, authenticator, gate, eraser, backups, dispatcher)`.
- [ ] Replace these four tests:
  - `linkedDeviceCannotSwitchToSignUp` → `boundDeviceOpensSignUp`: `toggleSignUp()`, then `assertTrue(state.signUp)` and `assertNull(state.message)`.
  - `linkedDeviceRejectsSignUpWithoutCallingFirebase` → `signUpOnBoundDeviceGoesToSwitchAccount`: `nextEmailResult = Success("u2", null, "new@example.com", false)`, then `assertEquals(1, authenticator.emailSignInCount)`, `assertEquals(true, authenticator.lastCreate)`, `assertEquals(SignInMode.SwitchAccount, state.mode)` and `assertEquals("ne•••@example.com", state.switch?.toHint)`.
  - `otherAccountRejected` → `otherAccountGoesToSwitchAccount`: `next = Success("u2", "Other", "jo@gmail.com", true)`, then mode `SwitchAccount`, `assertEquals(0, authenticator.signOutCount)`, `assertEquals("sa•••@gmail.com", state.switch?.fromHint)` and `assertTrue(state.switch?.assessment is SafetyAssessment.BackupRequired)`.
  - `emailSignInMismatchedUidSignsOutAndShowsError` → `emailSignInOtherAccountGoesToSwitchAccount`: the same assertions, with `signOutCount == 0`.
- [ ] Extend `launchWithMismatchedSessionSignsOutAndStaysLocked`: after the existing assertions, `vm.signInWithGoogle(activity)` with `next = Success("u2", null, "jo@gmail.com", true)` gives mode `SwitchAccount`. That's the not-blocked check.
- [ ] Add these tests:
```kotlin
@Test fun recreatedVerifiedEmailRebindsAndKeepsData() = runTest { createVm(pinConfigured = true, googleLinked = true)
    every { google.matchesEmail("sam@example.com") } returns true; authenticator.next = GoogleSignInResult.Success("u9", "Sam", "sam@example.com", true)
    vm.signInWithGoogle(activity); advanceUntilIdle()
    assertEquals(SignInMode.Rebound, vm.state.value.mode); verify { google.rebind("u9", "sam@example.com") }; coVerify(exactly = 0) { eraser.erase() }
    vm.acknowledgeRebind(); assertTrue(vm.state.value.unlocked) }
@Test fun recreatedUnverifiedEmailDoesNotRebind() = runTest { createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
    every { google.matchesEmail("sam@example.com") } returns true
    authenticator.nextEmailResult = GoogleSignInResult.Success("u9", null, "sam@example.com", false)
    vm.setEmail("sam@example.com"); vm.setPassword("password123"); vm.submitEmail(); advanceUntilIdle()
    assertEquals(SignInMode.VerifyEmail, vm.state.value.mode); verify(exactly = 0) { google.rebind(any(), any()) }
    authenticator.reloadResult = GoogleSignInResult.Success("u9", null, "sam@example.com", false); vm.checkVerification(); advanceUntilIdle()
    assertEquals(UiText.Res(R.string.signin_rebind_not_verified), vm.state.value.message); verify(exactly = 0) { google.rebind(any(), any()) }
    authenticator.reloadResult = GoogleSignInResult.Success("u9", null, "sam@example.com", true); vm.checkVerification(); advanceUntilIdle()
    assertEquals(SignInMode.Rebound, vm.state.value.mode) }
@Test fun eraseDisabledUntilRescueVerified() = runTest { /* switch as above */ vm.setSwitchConfirm("ERASE"); vm.confirmErase(); advanceUntilIdle()
    coVerify(exactly = 0) { eraser.erase() } }
@Test fun rescuePickerCancelledKeepsEraseDisabled() = runTest { /* switch */ vm.startRescue(); assertEquals(RescueStatus.Saving, vm.state.value.switch?.rescue)
    vm.rescueCancelled(); vm.setSwitchConfirm("ERASE")
    assertEquals(RescueStatus.NotStarted, vm.state.value.switch?.rescue); assertNull(vm.state.value.message)
    assertFalse(vm.state.value.switch!!.canErase); coVerify(exactly = 0) { backups.saveVerified(any(), any()) } }
@Test fun rescueFailureShowsReasonAndKeepsEraseDisabled() = runTest { coEvery { backups.saveVerified("content://r", BackupKind.Rescue) } returns
    RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_mismatch)); /* switch */ vm.saveRescue("content://r"); advanceUntilIdle()
    assertEquals(RescueStatus.Failed, vm.state.value.switch?.rescue); assertEquals(UiText.Res(R.string.backup_rescue_error_mismatch), vm.state.value.switch?.rescueError) }
@Test fun verifiedRescueThenEraseBindsNewAccountAndPromptsPasscode() = runTest {
    coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0)); /* switch to u2 jo@gmail.com */
    vm.saveRescue("content://r"); advanceUntilIdle(); every { pins.configured() } returns false; vm.setSwitchConfirm("ERASE"); vm.confirmErase(); advanceUntilIdle()
    coVerify(exactly = 1) { eraser.erase() }; verify { google.link("u2", AccountBindingStore.PROVIDER_GOOGLE, "jo@gmail.com") }
    assertEquals(SignInMode.PasscodeTip, vm.state.value.mode) }
@Test fun cancelSwitchLeavesDataAndBinding() = runTest { /* switch */ vm.cancelSwitch(); advanceUntilIdle()
    assertEquals(1, authenticator.signOutCount); assertEquals(SignInMode.Choice, vm.state.value.mode)
    coVerify(exactly = 0) { eraser.erase() }; verify(exactly = 0) { google.unbind(); google.link(any(), any(), any()); google.rebind(any(), any()) } }
@Test fun eraseFailureKeepsScreenAndHidesCancel() = runTest { coEvery { eraser.erase() } returns Result.failure(IllegalStateException())
    /* switch + verified + ERASE */ vm.confirmErase(); advanceUntilIdle()
    assertEquals(UiText.Res(R.string.signin_switch_error_erase), vm.state.value.message); assertFalse(vm.state.value.switch!!.canCancel)
    verify(exactly = 0) { google.link(any(), any(), any()) } }
@Test fun settingsSwitchSavesThenSignsOutWithClearance() = runTest { createVm(pinConfigured = true, googleLinked = true); vm.unlock()
    coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(1, 0, 0, 0))
    vm.beginSwitch(); advanceUntilIdle(); assertEquals(SwitchOrigin.Settings, vm.state.value.switch?.origin); assertEquals(0, authenticator.signOutCount)
    vm.saveRescue("content://r"); advanceUntilIdle(); vm.continueSwitch()
    verify { google.setSwitchClearance() }; assertEquals(1, authenticator.signOutCount)
    assertEquals(UiText.Res(R.string.signin_switch_notice_sign_in_other), vm.state.value.notice) }
@Test fun clearanceSkipsRescueOnLoginPath() = runTest { createVm(pinConfigured = true, googleLinked = true); every { google.switchCleared() } returns true
    authenticator.next = GoogleSignInResult.Success("u2", null, "jo@gmail.com", true); vm.signInWithGoogle(activity); advanceUntilIdle()
    vm.setSwitchConfirm("ERASE"); assertTrue(vm.state.value.switch!!.canErase) }
@Test fun unlockClearsSwitchClearance() = runTest { createVm(pinConfigured = true, googleLinked = true); vm.enter("1234"); advanceUntilIdle()
    verify { google.clearSwitchClearance() } }
@Test fun passcodeUnlocksOffline() = runTest { createVm(pinConfigured = true, googleLinked = true); authenticator.currentUidValue = null
    vm.showPasscode(activity); vm.enter("1234"); advanceUntilIdle(); assertTrue(vm.state.value.unlocked); assertEquals(0, authenticator.signInCount) }
@Test fun launchWithPendingWipeFinishesEraseAndStaysLocked() = runTest {
    createVm(pinConfigured = true, googleLinked = true, wipePending = true, sessionUid = "u1"); advanceUntilIdle()
    coVerify(exactly = 1) { eraser.erase() }; assertFalse(vm.state.value.unlocked); assertFalse(vm.state.value.busy) }
```
  `createVm` gains two parameters. `wipePending: Boolean = false` stubs `eraser.pending()`. `sessionUid: String? = null` sets `currentUidValue` before construction. The pending-wipe test passes `sessionUid = "u1"` (a matching session) and asserts it still doesn't unlock.
- [ ] Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.SwitchStateTest" --tests "com.app.walletiq.SignInViewModelTest"`. Expected: FAIL.
- [ ] Implement the VM, the screen, `SignInScreen`/`SecureApp` and `SecuritySection`, and the strings, including removing the three dead ones.
- [ ] Run the same command. Expected: PASS. Every existing LinkConfirm test still passes, with `link(any(), any(), any())` in its verifications.
- [ ] Run `./gradlew :app:lintDebug` and fix any unused-resource or missing-translation findings these changes introduce.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 7: Instrumented tests (Switch screen, eraser, binding store)

**Files**
- Create: `SwitchAccountScreenTest.kt`, `AccountDataEraserDeviceTest.kt`, `AccountBindingStoreDeviceTest.kt` (`androidTest`)

**Interfaces**
- Consumes: `SwitchAccountScreen`/`SwitchState`/test tags (Task 6), `AccountDataEraser` (Task 5), `AccountBindingStore` (Task 3), `RoomLedgerRepository(db, LedgerStore(db), Dispatchers.IO)` (the `LedgerDatabaseTest` pattern).

**Decisions**
- The screen test uses `createComposeRule()` and `WalletIQTheme`, with no Hilt.
- The eraser test builds its dependencies by hand on `targetContext`, with an in-memory Room database. In `@Before` it clears `app_lock`, `finance_preferences`, `expense_places` and `appearance`.
- JUnit assertions only.

**Steps**
- [ ] Write `SwitchAccountScreenTest`:
  - `eraseDisabledUntilBackupVerified`: render the SignIn-origin state with `BackupRequired`. Type `ERASE` into `switch_erase_field`, then `onNodeWithTag("switch_erase_button").assertIsNotEnabled()`. Re-render with `rescue = Verified` and `confirmText = "ERASE"`, then `assertIsEnabled()`.
  - `wrongWordKeepsEraseDisabled`: with `Verified` and `"erase"` → not enabled.
  - `cancelHiddenAfterWipeStarted`: `onNodeWithTag("switch_cancel_button").assertDoesNotExist()`.
  - `settingsOriginShowsContinueNotErase`: `switch_continue_button` exists, and `switch_erase_button` does not.
  - `rescueButtonCallsBack`: click `switch_rescue_button`, then `assertEquals(1, clicks)`.
- [ ] Write `AccountDataEraserDeviceTest.erasesAccountDataButKeepsAppearance`:
  1. Seed one entry and one budget in Room, `finance_preferences` `currency=EUR`, one `place:1` record, a PIN (`PinStore.set("1234")`), a binding (`link("u1", PROVIDER_EMAIL, "sam@example.com")`) and `appearance` `dark=true`.
  2. Call `eraser.erase().getOrThrow()`.
  3. Assert `assertEquals(BackupCounts(0, 0, 0, 0), repo.counts().getOrThrow())`, `assertTrue(finance.all.isEmpty())`, `assertTrue(places.all.keys.none { it.startsWith("place:") })`, `assertFalse(pins.configured())`, `assertFalse(binding.linked())`, `assertFalse(binding.wipePending())` and `assertTrue(appearance.getBoolean("dark", false))`.
- [ ] Write `AccountBindingStoreDeviceTest`:
  - `linkStoresEmailIdentity`: `matchesEmail("SAM@example.com")`, `emailHint() == "sa•••@example.com"`, `uidHash6() == "4a49ac"` for `"uid-1"`, `fileTag() == "sam-4a49ac"`.
  - `rebindKeepsEmailAndPin`: after `PinStore.set` and `rebind("uid-2", "sam@example.com")`, `matches("uid-2")`, `!matches("uid-1")`, `matchesEmail("sam@example.com")` and `pins.configured()` all hold.
  - `unbindKeepsPinKeysAndWipeMarker`: `markWipePending()`, then `unbind()`. `!linked()`, `wipePending()` and `pins.configured()` all hold.
  - `legacyBindingBackfillsOnlyOnUidMatch`: write only `google_uid_salt`/`google_uid_hash` through `link("uid-1")` with no email. `recordIdentity("uid-2", "x@y.z")` leaves `matchesEmail("x@y.z")` false. `recordIdentity("uid-1", "x@y.z")` makes it true.
- [ ] Run `./gradlew :app:compileDebugAndroidTestKotlin`. Expected: BUILD SUCCESSFUL.
- [ ] Tell the user that `connectedDebugAndroidTest` uninstalls the dev app and wipes its data, and get their go-ahead. Then run `./gradlew :app:connectedDebugAndroidTest`. Expected: every test passes. Check the XML in `app/build/outputs/androidTest-results/connected/**`, including the Task 2 `LedgerDatabaseTest` cases, and confirm the new classes actually ran. "BUILD SUCCESSFUL" alone isn't enough.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 8: Skills `walletiq-auth` and `walletiq-backup-restore`, and the CLAUDE.md pointers

**Files**
- Create: `.claude/skills/walletiq-auth/SKILL.md`, `.claude/skills/walletiq-backup-restore/SKILL.md`
- Modify: `CLAUDE.md`

**Decisions**
- Both skills use front matter like `walletiq-budget-logic` (`name` and a `description` listing the trigger topics).
- Both describe the **current** behaviour, with paths relative to `app/src/main/java/com/app/walletiq/`.
- **`walletiq-auth`** covers:
  - the providers (Google through Credential Manager, Firebase email/password, verification email on sign-up)
  - binding and the `app_lock` key table (binding keys and PinStore keys, plus which ones `unbind` keeps)
  - the unlock state machine as a Mermaid `stateDiagram-v2`, copied from spec §4.1 and extended with `Rebound` and `VerifyEmail`
  - quick unlock (offline, needs a bound device and a PIN)
  - the `decideAccount` table
  - why rebind needs verification
  - the two ways into SwitchAccount and the clearance flag
  - the wipe order and the `wipe_pending` resume
  - the §4.5 wipe table
  - a list mapping each rule to the tests that pin it (test class and method names from Tasks 3–7)
- **`walletiq-backup-restore`** covers:
  - the format history 1–10. Reconstruct 1–9 from the `restore()` guards: 3 adds `customCategories`, 4 adds rule `income`, 5 adds custom-category objects with icons, 6 adds `hiddenCategories`, 7 adds `deletedCategories`, 9 adds `categoryIcons`. Format 8 has no restore guard, so state "no reader-visible change" unless the git history shows one. 10 adds `preferences`, `places` and `meta`. Leave a placeholder row for Plan 2's 11.
  - the `meta` schema and the `counts` definition
  - restore semantics: a full Room replace, preferences and places applied only for format ≥ 10, and the order and failure isolation
  - `migratedCategoryName` mapping
  - the rescue flow and verify-by-reread
  - the §4.4 file-name schema with the `accountTag` rules and examples from `BackupFileNameTest`
  - "How to add format N+1": bump `BackupFormat.CURRENT`, guard the new keys with `format >= N+1`, keep `SUPPORTED` starting at 1, add a round trip and an "N still restores" test, and update this skill
- **`CLAUDE.md` edits:**
  - Rewrite the "Unlock rules" bullets to match rules 2–8.
  - Change "`PinStore` and `GoogleAccountStore`" to "`PinStore` and `AccountBindingStore`".
  - Add "Auth: read the `walletiq-auth` skill before changing sign-in, binding, passcode or biometrics." under Architecture.
  - Add "Backup/restore: read the `walletiq-backup-restore` skill before changing backup JSON, restore or export file names." under Domain conventions.

**Steps**
- [ ] Write both skills and the CLAUDE.md edits.
- [ ] Validate every Mermaid block with mermaid `parse()` (Node + jsdom, or `npx -y @mermaid-js/mermaid-cli -i <file> -o /tmp/x.svg`). Any `flowchart` must start with the `%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%` line and contain no `<br>`. The rendered SVG must have no `<br` and no `<foreignObject`.
- [ ] Check that every class, method and test named in the skills exists: `grep` each one in `app/src`.
- [ ] Checkpoint: run `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL. Do not commit.

---

## Task 9: Whole-branch verification

**Steps**
- [ ] Run a whole-branch review (superpowers:requesting-code-review) against the spec, §4.1 rules 1–9, the §4.5 wipe table and this plan's Review Focus table. Fix the findings, with one reviewer per fix.
- [ ] Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL, with no test failures in `app/build/test-results/testDebugUnitTest/*.xml`.
- [ ] Run `./gradlew :app:compileDebugAndroidTestKotlin`. Expected: BUILD SUCCESSFUL.
- [ ] Grep for leftovers. `grep -rn "GoogleAccountStore\|signin_error_signup_linked\|expense-backup-\|\"expenses-\"" app/src` → no hits. `grep -rn "format in 1..9" app/src` → no hits.
- [ ] Check the encoding: new `.kt` files start with `efbbbf` and contain CRLF. `AccountBindingStore.kt`, `GoogleAuthenticator.kt` and `SignInViewModelTest.kt` stay without a BOM and with LF.
- [ ] Do a manual smoke test on a device. These are the user's reported cases:
  1. Deleted-account device → sign in → SwitchAccount → save the rescue file → ERASE → bound to the new account. Then Settings → Restore that file, which shows the other-account warning.
  2. "Create account" on a bound device → SwitchAccount.
  3. Settings → Switch account → backup → sign in with another Google account → ERASE only.
- [ ] Report the results to the user, then ask separately for permission to commit and for permission to push. Do not commit.
