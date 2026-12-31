# Wallet@Ease design (core HLD)

- **Updated:** 2026-12-26 (docs restructure; describes the code at commit `c22dc36`).
- **Status:** living design document. Start here, then open the topic doc for the area you are changing.
- **Source of truth:** the code under `app/src/main/java/com/sparkwave/walletatease/`, `firestore.rules` and `app/schemas/`. Plans give intent only. Where code and plan differ, the docs say **Plan vs code**.
- **Path convention:** code paths are relative to `app/src/main/java/com/sparkwave/walletatease/` unless they start at the repo root. References use file and function names, not line numbers.
- **Shape of every topic doc:** `## HLD` (purpose, one flow diagram, screens) and `## LLD` (classes and files, key code paths, invariants, tests, known limitations).
- **Risk ids:** `R1`…`R15` (code review risks) and `L1`…`L17` (sync limitations) are defined in the "Known limitations" section of the topic doc that owns them; other docs cite them by id.

## Topic docs

| Doc | What it covers |
|---|---|
| [architecture.html](architecture.html) | Interactive architecture diagram (archify), code-backed at commit `0e8e617` |
| [database.md](database.md) | Room v12 schema, sync columns, indexes, migrations, local stores, ledger seeding |
| [sync.md](sync.md) | Local-first sync: contract, Firestore layout, cycle, realtime coordinator, triggers, conflicts, errors, rules summary |
| [sync_failures_recovery.md](sync_failures_recovery.md) | When sync fails: app behaviour per failure, what the user should do, the quarantine and Couldn't sync page (Retry, Discard), conflict resolution, the last resort (Backup and reset, planned), developer troubleshooting |
| [ledgers.md](ledgers.md) | Ledger types and roles, ownership and the personal ledger id, Switch Ledger sheet and V1, Ledger Details, invites and membership |
| [feature_toggles.md](feature_toggles.md) | Feature toggles: JSON definitions, overrides, App Toggles page, how to add a toggle, remote provider seam |
| [data_reset.md](data_reset.md) | Reset Data (Settings page 10): soft reset (transactions and settle-ups, person scope), hard reset (Empty, Delete, Leave), warning and RESET gate, network handling, known limits |
| [trips.md](trips.md) | Trip ledgers: participants, split rules, balances, settle-up, trip screens, trip sync |
| [auth.md](auth.md) | Sign-in, binding, unlock state machine, passcode, rebind, Switch account, wipe, Terms gate |
| [backup_restore.md](backup_restore.md) | Backup formats 1–11, `meta`, restore, rescue backup, file-name schema, CSV export (full and range) |
| [budgets_categories.md](budgets_categories.md) | Budget rules and surfaces, categories, recurring, place reminders, money format |
| [security.md](security.md) | Security model, legal pages and WebView hardening, data-safety summary |
| [testing.md](testing.md) | Test layers, commands, runner, results, suites per area |
| [../deployment.md](../deployment.md) | Build types, Firebase config, SHA registration, App Distribution, rules deploy, signing, Play Console |
| [../external_services.md](../external_services.md) | Inventory of external services: Firebase project and apps, Firestore, Auth, Crashlytics, App Distribution, Google Cloud, keys and local settings |

The backlog lives in [../backlogs.md](../backlogs.md).

## HLD

### What the app is

Wallet@Ease started as an offline, single-user finance app. It is now a **local-first, optionally synced, multi-ledger** app for Android 8.0+ (single `:app` module, package `com.sparkwave.walletatease`; Kotlin, Compose, Material 3, Hilt, Room, WorkManager, Firebase Auth, Cloud Firestore, Crashlytics).

| Capability | Summary | Doc |
|---|---|---|
| **Ledgers** | Every row belongs to a ledger: `PERSONAL` (one per account), `SHARED` (household) or `TRIP`. All five tabs, recurring, categories, budgets and backup work on the **active** ledger. | [ledgers.md](ledgers.md) |
| **Optional sync** | Room stays the source of truth. When sync is on, a backend-neutral `SyncEngine` pushes changed rows to Cloud Firestore and pulls other devices' changes. | [sync.md](sync.md) |
| **Connected accounts** | Shared and trip ledgers have members, invited by email; Firestore rules enforce membership. | [ledgers.md](ledgers.md) |
| **Trips** | A `TRIP` ledger with participants, a payer per expense, five split modes, balances, settle-up, a trip budget and a Trip details page. | [trips.md](trips.md) |
| **Safer sign-in** | Binding by uid and email hash, rebind after an account is recreated, Switch account that makes data safe before it wipes, one-time Terms acceptance. | [auth.md](auth.md) |
| **Backups and exports** | Verified JSON backups of the active ledger; CSV export of all entries (Settings) or of the Transactions filter range. | [backup_restore.md](backup_restore.md) |

**Privacy.** Finance data stays on the device only while sync is **off** and no shared ledger or trip is used. With sync on, ledger rows are stored in Firestore in plain form (no end-to-end encryption). See [security.md](security.md).

### Architecture

The interactive, code-backed diagram is [architecture.html](architecture.html) (open it in a browser; it is a single standalone file). The Mermaid version below is the fallback.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph UI["UI : feature/*"]
        direction TB
        U0["`**MainActivity / SecureApp**
        theme, sign-in and Terms gates`"]
        U1["`**MainRoute / MainScaffold**
        shell, dialogs, file launchers`"]
        U2["`**Screens**
        plain values and callbacks`"]
        U3["`**ViewModels**
        Ledger, Collaboration, Settings, SignIn, Terms`"]
        U0 --> U1
        U1 -->|values and callbacks| U2
        U1 -->|calls| U3
        U2 ~~~ U3
    end
    subgraph DOM["DOMAIN : core/domain, core/model"]
        direction TB
        D1["`**LedgerRepository**
        scoped to the active ledger`"]
        D2["`**CollaborationService**
        ledgers, invites, members`"]
        D3["`**Pure rules**
        SplitRules, Balances, BudgetRules`"]
        D1 ~~~ D2
        D2 ~~~ D3
    end
    subgraph DATA["DATA : core/data"]
        direction TB
        R1["`**RoomLedgerRepository**
        write, then schedule sync`"]
        R2["`**LedgerStore**
        raw SQL on Room v12`"]
        R3["`**ActiveLedgerStore**
        selected ledger id`"]
        R4["`**LedgerOwnership**
        personal ledger id re-key`"]
        R1 --> R2
        R2 ~~~ R3
        R3 ~~~ R4
    end
    subgraph SYNC["SYNC CORE : core/sync"]
        direction TB
        S1["`**SyncController**
        enable, syncNow, WorkManager`"]
        S2["`**SyncEngine**
        push dirty, pull since cursor`"]
        S3["`**SyncTable mappers**
        row to record, LWW apply`"]
        S4["`**RealtimeSyncCoordinator**
        foreground listeners, debounced sync`"]
        S1 --> S2
        S2 --> S3
        S3 ~~~ S4
    end
    subgraph ADP["ADAPTERS : core/sync/firestore, fake"]
        direction TB
        A1["`**FirestoreSyncAdapter**
        row push and pull`"]
        A2["`**FirestoreCollaborationService**
        membership writes`"]
        A3["`**FakeSyncAdapter**
        in-memory, unit tests`"]
        A1 ~~~ A2
        A2 ~~~ A3
    end
    UI --> DOM
    DOM --> DATA
    DATA --> SYNC
    SYNC --> ADP
    classDef ui fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef dom fill:#f3e5f5,stroke:#6a1b9a,color:#4a148c
    classDef data fill:#f5f5f5,stroke:#616161,color:#212121
    classDef sync fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef adp fill:#fff3e0,stroke:#e65100,color:#bf360c
    class U0,U1,U2,U3 ui
    class D1,D2,D3 dom
    class R1,R2,R3,R4 data
    class S1,S2,S3,S4 sync
    class A1,A2,A3 adp
    style UI stroke:#1565c0
    style DOM stroke:#6a1b9a
    style DATA stroke:#616161
    style SYNC stroke:#2e7d32
    style ADP stroke:#e65100
```

**Boundary rules and the places they leak**

- `SyncEngine` sees only `SyncAdapter` and the `SyncTable` mappers. An adapter sees only `SyncRecord`s, never Room.
- Only `core/sync/firestore/` imports `com.google.firebase.firestore`.
- **Leaks:** `FirestoreCollaborationService` writes Room directly with raw SQL (create, leave, delete, edit). `SyncController`, `LedgerStore` and both Firestore classes depend on `feature/authentication/GoogleAuthenticator` (a feature-layer type used from core).

### Screens

<img src="../images/home.png" alt="Home" width="30%">

*Home screen with the available balance, income, expenses, budget remaining and quick actions*

<img src="../images/calendar_expanded.png" alt="Calendar expanded" width="30%">

*Calendar view with daily expense totals*

<img src="../images/calendar_collapsed.png" alt="Calendar collapsed" width="30%">

*Collapsed calendar: one week strip with daily totals and the selected day*

The per-area screens are listed in each topic doc.

## LLD

### Package map

| Area | Location |
|---|---|
| App entry | `MainActivity.kt`, `WalletAtEaseApplication.kt`, `TypeAliases.kt` (root package holds only these) |
| Sign-in and Terms gates | `feature/authentication/SignInScreen.kt` (`SecureApp`), `feature/legal/*`, `core/legal/*`, `feature/accountlink/*` |
| Room schema v12 | `core/data/database/V12Entities.kt`, `ExpenseDatabase.kt`, `MigrationV12.kt`, `UuidUtils.kt` |
| Ledger SQL (about 2,000 lines) | `core/data/database/LedgerStore.kt` |
| Repository | `core/domain/repository/LedgerRepository.kt`, `core/data/repository/RoomLedgerRepository.kt` |
| Active ledger, ownership | `core/data/ActiveLedgerStore.kt`, `core/data/LedgerOwnership.kt` |
| Sync core | `core/sync/SyncController.kt`, `SyncEngine.kt`, `SyncWorker.kt`, `SyncAdapter.kt`, `SyncTable.kt`, `SyncStatus.kt`, `RealtimeSyncCoordinator.kt`, `tables/*Table.kt` |
| Firestore adapter | `core/sync/firestore/FirestoreSyncAdapter.kt`, `FirestoreCollaborationService.kt`, `JsonConverter.kt`, `MemberPushFields.kt` |
| Sync quarantine | `core/sync/quarantine/SyncQuarantineStore.kt`, `QuarantineReleaseOnUpdate.kt`; Couldn't sync page in `feature/settings/syncissues/` (Settings page 8) |
| Collaboration domain | `core/domain/collab/CollaborationService.kt`, `TripValidation.kt` |
| Feature toggles | `core/featuretoggle/FeatureToggles.kt`, `LocalFeatureToggles.kt`; `assets/feature_toggles.json`; App Toggles page in `feature/settings/apptoggles/` (Settings page 9). Docs: [feature_toggles.md](feature_toggles.md) |
| Data reset | `core/datareset/` (`ResetModels.kt`, `ResetPlanner.kt`, `DataResetService.kt`, `LocalDataResetService.kt`); Reset Data page in `feature/settings/reset/` (`ResetDataScreen.kt`, `ResetDialogs.kt`, `DataResetViewModel.kt`, Settings page 10). Docs: [data_reset.md](data_reset.md) |
| Developer Settings card (QA / debug build only) | `feature/settings/sections/DeveloperSettingsSection.kt`, `DemoDataViewModel.kt`: **App Toggles** (opens page 9), seeder bound by `app/src/debug/.../demo/DebugDemoModule.kt` (optional binding, absent in release): **Send test crash**, **Load demo data** with a blocking progress dialog, refused with "Demo data is already on this device" when already loaded |
| Trip maths | `core/model/trip/SplitRules.kt`, `Balances.kt`, `Split.kt`, `SplitMode.kt`, `Settlement.kt` |
| Ledger and trip models | `core/model/LedgerModels.kt` (`LedgerType`, `LedgerInfo`, `Member`, `MemberRole`, `MemberStatus`), `core/model/Ledger.kt` (`TRIP_TOTAL_BUDGET`) |
| Ledger UI | `feature/main/LedgerSwitcher.kt`, `feature/main/components/LedgerIllustrations.kt`, `feature/ledgers/LedgerDetailsScreen.kt`, `LedgerDetailsRouting.kt`, `MainRoute.kt`, `MainScaffold.kt`, `LedgerViewModel.kt` |
| Trip UI | `feature/trips/*` (`NewTripFlow`, `TripDetailsScreen`, `TripHomeSection`, `SettleUpDialog`, `ParticipantFields`, `TripSplitSummary`, `TripIconPicker`), `feature/home/TripHomeScreen.kt`, `feature/transactioneditor/TripSplitSection.kt`, `feature/reports/components/TripPersonReport.kt` |
| Transactions filter and export | `feature/transactions/TransactionFilter.kt`, `feature/transactions/components/TransactionFilterChips.kt`, `ExportConfirmDialog.kt` |
| Connected accounts UI | `feature/settings/connectedaccounts/*` (Settings page 5), `feature/home/components/InviteBanner.kt` |
| Backup and export | `core/data/backup/*`, `core/domain/backup/BackupModels.kt`, `core/data/LedgerDocuments.kt` |
| Account switch | `core/data/account/*`, `core/domain/account/*`, `feature/authentication/*` |
| Shared UI | `core/designsystem/` (`WalletAtEaseTheme`, `ExpensePalette`, `AppIcon`/`AppGlyph`, `ScreenContent`, `PanelCard`, `SectionTitle`, `MonthSwitcher`), `core/ui/components/`, `core/ui/Money.kt` |
| Security rules | `firestore.rules`, `firebase.json`, `firestore-tests/rules.test.js` |

### Dependency injection

`di/DataModule.kt` (Hilt, `SingletonComponent`):

| Binding | Implementation | Scope |
|---|---|---|
| `LedgerRepository` | `RoomLedgerRepository` | Singleton |
| `ChartPreferences` | `DataStoreChartPreferences` (DataStore `chart_display`) | Singleton |
| `GoogleAuthenticator` | `FirebaseGoogleAuthenticator` | Singleton |
| `AccountIdentity` | `AccountBindingStore` | unscoped |
| `ErrorReporter` | `FirebaseErrorReporter` (Crashlytics) | Singleton |
| `DataSafetyGate` | `SyncDataSafetyGate` (falls back to `BackupDataSafetyGate`) | unscoped |
| `SyncAdapter` | `FirestoreSyncAdapter` (`FakeSyncAdapter` is test-only) | Singleton |
| `CollaborationService` | `FirestoreCollaborationService` | Singleton |
| `DataResetService` | `LocalDataResetService` | Singleton |
| `ExpenseDatabase` | `Room.databaseBuilder(..., "expenses.db")` with `migrations(context)` and `callback()` | Singleton |
| `CoroutineDispatcher` | `Dispatchers.IO` | unscoped |
| `Clock` | `Clock.systemDefaultZone()` | unscoped |

- `SyncController`, `SyncEngine`, `LedgerStore`, `LedgerOwnership`, `ActiveLedgerStore`, `RealtimeSyncCoordinator` and `TermsAcceptanceStore` are `@Singleton` classes with `@Inject` constructors.
- **Cycles are broken with `dagger.Lazy`:** `FirestoreCollaborationService` takes `Lazy<SyncController>`, and `SyncController` takes `Lazy<RealtimeSyncCoordinator>`.
- `SyncWorker` is a `@HiltWorker`. `WalletAtEaseApplication` implements `Configuration.Provider` with the `HiltWorkerFactory`.

### App start

```mermaid
sequenceDiagram
    participant OS as Android
    participant App as WalletAtEaseApplication
    participant Act as MainActivity
    participant Gate as SecureApp
    participant SVM as SignInViewModel
    participant TVM as TermsViewModel
    participant Main as MainRoute
    participant Ctl as SyncController
    OS->>App: onCreate
    App->>App: install category catalog and icon packs
    App->>App: realtimeSyncCoordinator.initialize
    OS->>Act: onCreate
    Act->>Gate: theme locals, then SecureApp
    Gate->>SVM: create
    Note over SVM: wipe_pending set, finish the wipe first
    Note over SVM: remembered Firebase session with bound uid, unlocked
    SVM-->>Gate: Locked or Unlocked
    Gate->>TVM: once unlocked, refresh accepted version
    Note over Gate: accepted version below LegalDocuments.VERSION, show TermsAcceptanceScreen
    Gate->>Main: show MainRoute once unlocked and accepted
    Main->>Ctl: requestBackgroundSync, a no-op when sync is off
    Act->>Main: onResume calls ledger.resume, posts due recurring
```

- `MainActivity` sets up `LocalAppearance` and `LocalSettings`, then hands over to `SecureApp` (`feature/authentication/SignInScreen.kt`).
- **Terms gate:** after unlock, `SecureApp` asks `TermsViewModel` whether the account accepted the current `LegalDocuments.VERSION`. If not, it shows `TermsAcceptanceScreen` (or one of the two legal documents) and returns before `MainRoute`. The gate never changes the `SignInViewModel` state. Details in [auth.md](auth.md#terms-acceptance-gate).
- `MainRoute` queues one background sync at first composition (`LaunchedEffect(Unit) { settingsViewModel.requestBackgroundSync() }`) so ledgers shared from other devices are discovered after unlock.
- `MainRoute` also refreshes email verification on every `ON_RESUME` (`collaborationViewModel.refreshVerification()`).

### Navigation

There is no Navigation-Compose. `LedgerViewModel` keeps the state in `SavedStateHandle`:

| Key | Values | Opened by |
|---|---|---|
| `tab` | 0 Home, 1 Transactions, 2 Calendar, 3 Reports, 4 Budget | `navigate(tab)` (also closes Settings, the category editor, Trip details and Ledger Details) |
| `settings` + `page` | 0 main, 2 categories, 3 recurring, 4 location reminders, 5 connected accounts, **6 Privacy Policy**, **7 Terms & Conditions**, **8 Couldn't sync**, **9 App Toggles**, **10 Reset Data** | `openSettings(page)`, `closeSettings()` |
| `categoryEditorOpen` | full-screen category editor | `openCategoryEditor()`, `closeCategoryEditor()` |
| `tripDetails` | full-screen Trip details (trip ledgers only) | `openTripDetails()`, `closeTripDetails()`. `selectLedger()` closes it, so the switcher selects the trip first and then opens details. |
| `ledgerDetails` | the **ledger id** (String or null) shown on the full-screen Ledger Details page (personal or shared) | `openLedgerDetails(id)`, `closeLedgerDetails()`. Opening does **not** switch the active ledger. |
| `settingsFocus` | one-shot Settings row to scroll to and highlight (`SETTINGS_FOCUS_ONLINE_SYNC` = the Online sync switch), or null | `openSettings(page, focus)`; cleared by `settingsFocusShown()` after the scroll and flash, and by `closeSettings()`. Used by the sync note link in the ledger-type guide (Switch Ledger → Learn more). |
| `txFilter`, `txFrom`, `txTo` | Transactions range: `TxRange` name (`THIS_MONTH`, `PREVIOUS_MONTH`, `ALL_TIME`, `CUSTOM`) and inclusive ISO dates | `setTxFilter(filter)`. `selectLedger()` clears all three so the per-ledger default re-applies (All Time for a trip, This Month otherwise). |
| `query`, `day`, `month`, `range` | Transactions search, Calendar day, selected month, Reports range | `search`, `selectDay`, `month`, `range` |

- **`back()` order:** Ledger Details, then Trip details, then the category editor, then a Settings sub-page, then Settings, then a non-Home tab.
- One `BackHandler` in `MainRoute` is active while any of those is open and calls `vm.back()`.
- `MainRoute` closes an open Ledger Details page when the ledger list has loaded and the id no longer resolves (`shouldCloseDetails`, `feature/ledgers/LedgerDetailsRouting.kt`).
- **Plan vs code:** `TripSettingsScreen.kt` was removed, as the Trip details plan intended.

### Plan versus code (all areas)

| Plan item | Plan | Code | Doc |
|---|---|---|---|
| Built-in ids | `b_<key>` | `b:<key>` | [database.md](database.md) |
| Realtime | cursor-scoped `observe` on the active ledger while foreground; write debounce 2 s | full-collection listeners on all local ledgers, 800 ms debounce, serialized `syncNow`, foreground start triggers a sync | [sync.md](sync.md) |
| Expedited job | expedited after writes | regular one-time job | [sync.md](sync.md) |
| Conflict clock | HLC upgrade path | client wall clock | [sync.md](sync.md) |
| Merge both | lists duplicate-looking rules | plain union by id | [sync.md](sync.md) |
| Category colour and order | moved into `categories` | still in `finance_preferences` | [budgets_categories.md](budgets_categories.md) |
| Trip categories | `tripPreset` | full catalog | [trips.md](trips.md) |
| Recurring in trips | hidden in v1 | available | [trips.md](trips.md) |
| Split remainder | member sort order | member id order | [trips.md](trips.md) |
| Refunds in trips | negative expense | treated as expense | [trips.md](trips.md) |
| Backup | format 11 with ledgers, members, splits; per-ledger `scope` | format 11 with the active ledger only, no members, splits or trip budget; scope `all` (range scope only for Transactions CSV) | [backup_restore.md](backup_restore.md) |
| Docs | `docs/architecture/README.md`, skills `walletiq-sync`, `walletiq-data-model`, `walletiq-trips` | `docs/design/` topic docs; three slim skills point at them | this doc |
| Trip details | full page, remove `TripSettingsScreen` | done | [trips.md](trips.md) |
