# Testing

Part of the [Wallet@Ease design](README.md). Each topic doc lists the tests that encode its rules; this doc covers the layers, commands and how to read results.

## HLD

### Purpose

Pure rules and ViewModels are covered by fast JVM tests; Room, Compose UI and the device stores by instrumented tests; Firestore security rules by emulator tests. Two-device sync is simulated in JVM tests with an in-memory server.

### Flow: the standard check

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph JVM["JVM : every change"]
        direction TB
        J1["`**assembleDebug**
        compile the app`"]
        J2["`**testDebugUnitTest**
        rules, ViewModels, sync sim`"]
        J1 --> J2
    end
    subgraph DEV["DEVICE : UI or Room change"]
        direction TB
        D1["`**compileDebugAndroidTestKotlin**
        no device needed`"]
        D2["`**connectedDebugAndroidTest**
        uninstalls the app after`"]
        D1 --> D2
    end
    subgraph RULES["RULES : firestore.rules change"]
        direction TB
        R1["`**Firestore emulator**
        port 8080`"]
        R2["`**npm test**
        firestore-tests`"]
        R1 --> R2
    end
    subgraph READ["READ RESULTS"]
        direction TB
        X1["`**XML results**
        androidTest-results/connected`"]
        X2["`**Not the banner**
        BUILD SUCCESSFUL can hide zero tests`"]
        X1 --> X2
    end
    JVM --> DEV
    DEV --> RULES
    RULES --> READ
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef sync fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class J1,J2 inp
    class D1,D2 calc
    class R1,R2 sync
    class X1,X2 out
    style JVM stroke:#1565c0
    style DEV stroke:#616161
    style RULES stroke:#2e7d32
    style READ stroke:#e65100
```

### Screens

No screens. `UIScreenshotTest`, `BudgetScreenshotTest`, `BudgetRollupScreenshotTest`, `BudgetVersusActualScreenshotTest` and `ManageCategoriesScreenshotTest` render screens on a device.

## LLD

### Commands

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest        # build + all unit tests (the standard check)
./gradlew :app:testDebugUnitTest --tests "com.sparkwave.walletatease.SignInViewModelTest"   # one test class
./gradlew :app:testDebugUnitTest --tests "com.sparkwave.walletatease.SignInViewModelTest.someTestName"  # one test
./gradlew :app:compileDebugAndroidTestKotlin                # compile-check instrumented tests without a device
./gradlew :app:connectedDebugAndroidTest                    # instrumented tests (needs a device or emulator)
./gradlew :app:lintDebug
```

Rules tests (see `firestore-tests/README.md`):

```bash
firebase emulators:start --only firestore     # from the repo root, port 8080
cd firestore-tests && npm install && npm test  # in a second terminal
```

### Runner and conventions

- **Runner:** `com.sparkwave.walletatease.TrackerTestRunner` (set as `testInstrumentationRunner`), which runs instrumented tests with Hilt.
- **Compose UI tests** use `createComposeRule()` (ui-test-junit4). `espresso-core` is pinned to 3.7.0, because 3.5.x breaks on API 35+.
- **Assertions:** use JUnit assertions (`assertTrue`, `assertEquals`, …). Kotlin `assert()` is a no-op on Android, so a test built on it can never fail.
- **Assets in JVM tests:** `src/main/assets` is a `test` resource dir in `app/build.gradle.kts`, so JVM tests read `catelog_categories_default.json` through the class loader.
- **`androidTest` assets** include `app/schemas` so `MigrationV12Test` can open every exported schema.
- **ViewModel messages** are asserted as `UiText.Res(R.string.…)`.
- **Data loss warning:** `connectedDebugAndroidTest` uninstalls the app when it finishes, which wipes the dev app's local data on the device. Run it before taking screenshots or demo data.
- **Results:** read `app/build/outputs/androidTest-results/connected/**/*.xml`. "BUILD SUCCESSFUL" can appear even when no test ran.

### Suites by layer

| Layer | Tooling | Suites |
|---|---|---|
| JVM unit | `./gradlew :app:testDebugUnitTest` | Sync (`sync/`): `SyncEngineTest`, `TwoDeviceSyncTest`, `TripSyncTest`, `LedgerDiscoveryTest`, `SyncAccountGuardTest`, `RealtimeSyncCoordinatorTest`, `JsonConverterTest`. Trips (`trip/`): `SplitRulesTest`, `BalancesTest`, `TripRepositoryTest`, `TripValidationTest`, `TripDefaultIconTest`; plus `TripAggregationTest`, `EditorTripSplitTest`, `ParticipantNameTest`, `CollaborationViewModelTripTest`, `CollaborationServiceTest`. Ledgers: `LedgerOwnershipTest`, `LedgerNavigationTest`. Auth: `AccountDecisionTest`, `SignInViewModelTest`, `SwitchStateTest`, `AccountBindingStoreTest`, `AccountDataEraserTest`, `BackupDataSafetyGateTest`, `SyncDataSafetyGateTest`, `GoogleAuthenticatorMappingTest`, `EmailFailureMappingTest`. Legal: `LegalDocumentsTest`, `TermsAcceptanceStoreTest`, `TermsViewModelTest`. Backup: `BackupFileNameTest`, `BackupServiceTest`, `BackupVerifierTest`, `BackupVerifierFormatTest`, `BackupFormatElevenTest`, `BackupRoundTripTest`, `TransactionFilterTest`. Budgets and categories: `BudgetRulesTest`, `BudgetRollupTest`, `ForecastRegressionTest`, `ViewModelRegressionTest`, `CategoryCatalogTest`, `CategoryRenameMapTest`, `CategoryIdMappingTest`. UI text and format: `MoneyFormatTest`, `TitleCaseStringsTest`, `CalendarWeekTest`, `ReportsDefaultRangeTest`. Settings: `SettingsViewModelTest`, `SettingsCleanupTest`. |
| Two-device simulation | `FakeSyncAdapter`, an in-memory server shared by two engines | propagation, LWW tie-break, edit during push, recurring posted on both devices, built-ins not duplicated, trip entries with splits |
| Instrumented | `TrackerTestRunner` (Hilt), `createComposeRule`, `./gradlew :app:connectedDebugAndroidTest` | Room: `MigrationV12Test`, `LedgerDatabaseTest`, `LedgerFlowTest`. Auth: `AccountBindingStoreDeviceTest`, `AccountDataEraserDeviceTest`, `SwitchAccountScreenTest`, `TermsAcceptanceScreenTest`. Ledgers: `LedgerSwitcherSheetTest`, `LedgerDetailsScreenTest`. Legal: `LegalDocumentScreenTest`. Budget UI: `BudgetCategoryListTest`, `BudgetGroupRowTest`. Calendar: `CalendarCollapseTest`. Categories and settings: `CategoryEditorScreenTest`, `ManageCategoriesScreenTest`, `SettingsScreenNavigationTest`, `SettingsRowTest`. Screenshot tests. |
| Security rules | Firebase Emulator (port 8080) with `@firebase/rules-unit-testing` and Jest (`firestore-tests/`, `npm test`) | about 40 tests: personal ledger, shared create, join and leave, discovery query, sub-collections, trip isolation, batch accept, viewer read-only, unverified email, re-invite, member renames, server timestamp enforcement |

### Tests that would pin the known gaps

Second-device first sync keeps cloud built-in customisations (R1); `isEmpty` across all ledgers in the gate (R2); `erase()` disables sync (R3); a refund in `BalancesTest` (R4, R8); a personal `PermissionDenied` maps to a non-retrying worker result (R5); restore into another ledger doesn't move rows (R7); `invite` makes the member visible locally (R9); split mode survives a round trip (R10); re-invite after decline in `rules.test.js` (L13).

### CI runs

GitHub Actions runs the checks automatically:

- **`android-ci.yml`** runs on every pull request and push: `assembleDebug`, `testDebugUnitTest`, `lintDebug` and Firestore rules tests (emulator). See `.github/workflows/` and `docs/deployment.md` "CI/CD with GitHub Actions".
- **`android-instrumented.yml`** runs instrumented tests (`connectedDebugAndroidTest`) on an API 35 emulator nightly at 2 AM UTC. Takes about 15 minutes. Results are uploaded as XML artifacts.

The rules tests need the Firebase CLI and a running emulator locally, but CI runs them in the `firestore-rules` job with Node.js 20 and `firebase-tools@13`.
