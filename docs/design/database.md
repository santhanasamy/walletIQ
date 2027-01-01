# Database (Room v13 and local stores)

Part of the [Wallet@Ease design](README.md). Related: [sync.md](sync.md) (how the sync columns are used), [backup_restore.md](backup_restore.md).

## HLD

### Purpose

Room (`expenses.db`) is the single source of truth for ledger data on the device. Schema v13 adds a sync quarantine table for rejected writes. Schema v12 made every row ledger-scoped, UUID-keyed and change-tracked so it can sync without id collisions. Preferences and device state live in SharedPreferences and DataStore, outside Room.

| Principle | Implementation |
|---|---|
| **Text UUID ids** | Every new row id is a lowercase random UUID (`randomUuid()`, `UuidUtils.kt`). This replaces v11's auto-increment `Long` ids so two devices never collide. |
| **Personal ledger id = Firebase uid** | It starts as the placeholder `local-personal` and is re-keyed to the uid by `LedgerOwnership.adopt(uid)` ([ledgers.md](ledgers.md#ownership-and-the-personal-ledger-id)). |
| **Shared and trip ids** | Random UUIDs. `firestore.rules` requires the UUID format for them (`isUuid`), so nobody can squat a uid-shaped id. |
| **Built-in category ids** | `b:<key>` (`builtinCategoryId`). The key comes from `assets/catelog_categories_default.json`. The same id is used in every ledger, so built-ins never duplicate across devices. **Plan vs code:** the plan said `b_<key>`. |
| **Deterministic recurring occurrences** | A posted occurrence's entry id is `uuidv5(rule.id, date)`. Two devices posting the same occurrence create the same id, so the upsert merges them. (`uuidv5` SHA-1 hashes the concatenated UTF-8 bytes and sets the v5 bits. It is deterministic but does not use an RFC namespace UUID.) |
| **`ledger_id` on every synced row** | Scoping, sync and security all key on it. `LedgerStore` reads and writes only the active ledger. |
| **Soft deletes** | A delete sets `deleted = 1` and the tombstone syncs. Firestore rules have no `delete` for sub-collections, so hard deletes are impossible server-side. |
| **Change tracking** | Six sync columns on every synced table. |
| **Splits travel with their entry** | `entry_splits` has no sync columns. The rows are embedded in the entry's sync payload. |
| **No foreign keys** | SQLite has no FK constraints. Every relationship is enforced in code, so orphans are possible (for example a split pointing at a member row that never synced). |

### Flow: how a write reaches Room

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph CALL["CALLER"]
        direction TB
        C1["`**ViewModel**
        LedgerViewModel, EditorViewModel`"]
        C2["`**LedgerRepository**
        RoomLedgerRepository`"]
        C1 --> C2
    end
    subgraph STORE["LEDGERSTORE"]
        direction TB
        L1["`**Active ledger id**
        ActiveLedgerStore`"]
        L2["`**Name to id**
        lazy ensureLedgerSeeded`"]
        L3["`**Raw SQL upsert**
        one transaction`"]
        L1 --> L2
        L2 --> L3
    end
    subgraph ROW["ROW STATE"]
        direction TB
        W1["`**dirty 1**
        the sync outbox`"]
        W2["`**updated_at now**
        used by LWW`"]
        W3["`**local_rev plus 1**
        guards markClean`"]
        W1 --> W2
        W2 --> W3
    end
    subgraph OUT["AFTER THE WRITE"]
        direction TB
        O1["`**Invalidation Flow**
        every tab redraws`"]
        O2["`**scheduleExpeditedSync**
        no-op while sync is off`"]
        O1 --> O2
    end
    CALL --> STORE
    STORE --> ROW
    ROW --> OUT
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef data fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class C1,C2 inp
    class L1,L2,L3 calc
    class W1,W2,W3 data
    class O1,O2 out
    style CALL stroke:#1565c0
    style STORE stroke:#616161
    style ROW stroke:#2e7d32
    style OUT stroke:#e65100
```

### Screens

No screens of its own; every tab reads the active ledger from Room.

## LLD

### Tables (schema v13)

Source: `app/schemas/com.sparkwave.walletatease.core.data.database.ExpenseDatabase/13.json` (Room names the folder after the database class, so it moved with the package rename) and `V13Entities.kt` / `V12Entities.kt`. `@Database(version = 13)` in `ExpenseDatabase.kt`. "S" in the last column means the table has the six sync columns.

| Table | Primary key | Columns (type, default) | Sync |
|---|---|---|---|
| `ledgers` | `id` | `type` TEXT (PERSONAL, SHARED, TRIP), `name` TEXT, `emoji` TEXT ('🏠'), `color` TEXT (''), `owner_uid` TEXT, `currency` TEXT ('USD'), `default_category_id` TEXT (NULL), `start_date` TEXT (NULL), `end_date` TEXT (NULL), `archived` INTEGER (0) | S |
| `ledger_members` | (`ledger_id`, `id`) | `uid` TEXT ('', blank while INVITED), `email_lower` TEXT (''), `display_name` TEXT (''), `role` TEXT ('EDITOR'), `status` TEXT ('ACTIVE') | S |
| `categories` | (`ledger_id`, `id`) | `parent_id` TEXT (NULL), `name` TEXT (full `"Parent › Child"`), `icon` TEXT ('🏷️'), `color` TEXT (''), `sort_order` INTEGER (0), `hidden` INTEGER (0), `builtin_key` TEXT (NULL) | S |
| `entries` | `id` | `ledger_id` TEXT, `cents` INTEGER, `category_id` TEXT, `note` TEXT, `description` TEXT, `date` TEXT (ISO), `income` INTEGER, `recurring_id` TEXT (NULL), `occurrence_date` TEXT (NULL), `paid_by_member_id` TEXT (NULL), `split_mode` TEXT ('NONE') | S |
| `entry_splits` | (`entry_id`, `member_id`) | `share_cents` INTEGER (0), `share_weight` INTEGER (0) | embedded in the entry |
| `recurring` | `id` | `ledger_id`, `cents`, `category_id`, `note`, `start_date`, `frequency` (persisted key such as "Weekly"), `active`, `end_date` (NULL), `income`, `effective_on` (NULL) | S |
| `budgets` | (`ledger_id`, `category_id`) | `cents` INTEGER. `category_id = 'trip:total'` is a trip's overall budget. | S |
| `settlements` | `id` | `ledger_id`, `from_member_id`, `to_member_id`, `cents`, `date`, `note` ('') | S |
| `sync_state` | (`ledger_id`, `collection`) | `cursor_ms` INTEGER (0), `last_success_at` INTEGER (0), `last_error` TEXT (NULL) | local only |
| `sync_quarantine` | (`ledger_id`, `collection`, `row_id`) | `local_rev` INTEGER, `reason` TEXT (PERMISSION_DENIED, INVALID, VIEWER, REMOVED), `detail` TEXT (NULL), `rejected_at` INTEGER | local only |

**Notes on keys**

- `entries`, `recurring` and `settlements` are keyed by `id` alone, **not** by (`ledger_id`, `id`). An id therefore identifies one row across all ledgers. This matters for restore (R7, [backup_restore.md](backup_restore.md#known-limitations)).
- `categories` and `ledger_members` are keyed per ledger, because built-in ids (`b:food`) repeat in every ledger.
- `budgets` uses the category id as its document id in Firestore, so one budget per category per ledger.

### Sync columns

| Column | Type, default | Meaning |
|---|---|---|
| `created_at` | INTEGER, 0 | Client epoch ms when the row was created. |
| `updated_at` | INTEGER, 0 | Client epoch ms of the last local change. Used by last-writer-wins. |
| `updated_by` | TEXT, `''` | uid of the last writer. Breaks ties. The adapter overwrites it with the current uid on push. |
| `deleted` | INTEGER, 0 | Tombstone flag. |
| `dirty` | INTEGER, **1** | 1 means a local change not yet pushed. The default is 1, so any insert that forgets it is pushed. |
| `local_rev` | INTEGER, 0 | Incremented on every local write. `markClean` clears `dirty` only when `local_rev` still equals the value read before the push, so an edit made during a push is never lost. |

### Indexes

| Index | Columns | Declared by | Purpose |
|---|---|---|---|
| `index_entries_ledger_id_date` | (`ledger_id`, `date`) | Room `@Index` | Month views |
| `index_entries_ledger_id_dirty` | (`ledger_id`, `dirty`) | Room | Dirty scan |
| `index_entries_category_id` | (`category_id`) | Room | Category in use, re-pointing |
| `index_categories_ledger_id_dirty` | (`ledger_id`, `dirty`) | Room | Dirty scan |
| `index_recurring_ledger_id_dirty` | (`ledger_id`, `dirty`) | Room | Dirty scan |
| `index_settlements_ledger_id_dirty` | (`ledger_id`, `dirty`) | Room | Dirty scan |
| `idx_categories_unique_name` | UNIQUE (`ledger_id`, `lower(name)`) WHERE `deleted = 0` | `createCustomIndexes` | No two live categories with the same full name, case-insensitive |
| `idx_entries_recurring_occurrence` | UNIQUE (`recurring_id`, `occurrence_date`) WHERE `recurring_id IS NOT NULL` | `createCustomIndexes` | One posted entry per rule and date |

- `createCustomIndexes` runs from `RoomDatabase.Callback.onCreate` and on **every** `onOpen`, after Room has validated the schema (Room cannot declare expression or partial indexes). It is idempotent.
- **Self-repair:** if the category index fails because of duplicates, it de-duplicates first (built-in `b:` ids win, then the smaller id), re-points entries, rules, child categories and budgets to the winner, drops a loser's budget when the winner already has one, tombstones the loser, and retries.
- **Not present:** no `(ledger_id, dirty)` index on `ledgers`, `ledger_members` or `budgets` (small tables).

### Entity-relationship diagram

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
erDiagram
    ledgers ||--o{ ledger_members : has
    ledgers ||--o{ categories : has
    ledgers ||--o{ entries : has
    ledgers ||--o{ recurring : has
    ledgers ||--o{ budgets : has
    ledgers ||--o{ settlements : has
    ledgers ||--o{ sync_state : tracks
    categories ||--o{ categories : "parent of"
    categories ||--o{ entries : classifies
    categories ||--o{ recurring : classifies
    categories ||--o| budgets : limits
    recurring ||--o{ entries : posts
    entries ||--o{ entry_splits : "split into"
    ledger_members ||--o{ entry_splits : owes
    ledger_members ||--o{ entries : "paid by"
    ledger_members ||--o{ settlements : "from or to"
    ledgers {
        TEXT id PK "uid or UUID"
        TEXT type "PERSONAL SHARED TRIP"
        TEXT name
        TEXT emoji
        TEXT color
        TEXT owner_uid
        TEXT currency
        TEXT default_category_id
        TEXT start_date "trip only"
        TEXT end_date "trip only"
        INTEGER archived
    }
    ledger_members {
        TEXT ledger_id PK
        TEXT id PK "member id"
        TEXT uid "blank while invited"
        TEXT email_lower
        TEXT display_name
        TEXT role "OWNER EDITOR VIEWER"
        TEXT status "INVITED ACTIVE REMOVED"
    }
    categories {
        TEXT ledger_id PK
        TEXT id PK "b key or UUID"
        TEXT parent_id FK
        TEXT name "full path name"
        TEXT icon
        TEXT color
        INTEGER sort_order
        INTEGER hidden
        TEXT builtin_key
    }
    entries {
        TEXT id PK "UUID or uuidv5"
        TEXT ledger_id FK
        INTEGER cents
        TEXT category_id FK
        TEXT note
        TEXT description
        TEXT date
        INTEGER income
        TEXT recurring_id FK
        TEXT occurrence_date
        TEXT paid_by_member_id FK
        TEXT split_mode
    }
    entry_splits {
        TEXT entry_id PK
        TEXT member_id PK
        INTEGER share_cents
        INTEGER share_weight
    }
    recurring {
        TEXT id PK
        TEXT ledger_id FK
        INTEGER cents
        TEXT category_id FK
        TEXT note
        TEXT start_date
        TEXT frequency
        INTEGER active
        TEXT end_date
        INTEGER income
        TEXT effective_on
    }
    budgets {
        TEXT ledger_id PK
        TEXT category_id PK "or trip total"
        INTEGER cents
    }
    settlements {
        TEXT id PK
        TEXT ledger_id FK
        TEXT from_member_id FK
        TEXT to_member_id FK
        INTEGER cents
        TEXT date
        TEXT note
    }
    sync_state {
        TEXT ledger_id PK
        TEXT collection PK
        INTEGER cursor_ms
        INTEGER last_success_at
        TEXT last_error
    }
```

- **Not shown:** the six sync columns, present on every table except `entry_splits` and `sync_state`.
- **Logical keys only:** none of the FK lines exist in SQLite.
- **`trip:total`:** a reserved `budgets.category_id`. No category row has that id (`TRIP_TOTAL_BUDGET_ID`, `core/model/Ledger.kt`).

### Row lifecycle

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
stateDiagram-v2
    [*] --> DirtyNew: local insert, dirty 1
    DirtyNew --> Clean: push ok and local_rev unchanged
    DirtyNew --> DirtyNew: edited during push, local_rev plus 1
    Clean --> DirtyEdit: local edit, local_rev plus 1
    DirtyEdit --> Clean: push ok and local_rev unchanged
    Clean --> Clean: remote record applied, dirty 0
    DirtyEdit --> Clean: remote newer wins
    DirtyEdit --> DirtyEdit: local newer kept
    Clean --> Tombstone: local delete, deleted 1, dirty 1
    Tombstone --> CleanTombstone: push ok
    CleanTombstone --> Clean: restore or recurring regenerate revives it
    CleanTombstone --> [*]: ledger left, deleted or wiped, hard delete
```

### Migration history

| Version | Change (from `ExpenseDatabase.kt` `upgradeLegacy`, `upgradeToV11`, `MigrationV12.kt`) |
|---|---|
| 1 | `entries` (auto-increment id, `category` name), `budgets` (`category` PK) |
| 2 | `recurring` and `recurring_occurrences` |
| 3 | `recurring.end_date` |
| 4 | `custom_categories` |
| 5 | `recurring.income` |
| 6 | `custom_categories.icon` (for 4 and 5) |
| 7 | `hidden_categories` |
| 8 | `deleted_categories` |
| 9 | `entries.description`, `recurring.effective_on`; then the NOT NULL rebuild of legacy tables |
| 10 | (rebuild only) |
| 11 | `category_icons`; built-in renames (`Dining` to `Eat Out`, `Utilities › Gas` to `Utilities › Home Gas`) via `categoryRenamePairs`; custom categories that collide with new built-ins are folded into them |
| 12 | Ledgers, members, id-based categories, UUID ids, splits, settlements, `sync_state` |
| **13** | `sync_quarantine` table for dead-letter rejected writes (`MigrationV13.kt`) |

**Upgrade paths:** `MIGRATION_12_13` (`MigrationV13.kt`) first calls `dropCustomIndexes(db)`, because an existing v12 install already has the custom partial and expression indexes that `onOpen` created and Room's schema validation would reject them. It then creates the `sync_quarantine` table and its `index_sync_quarantine_ledger_id` index. `onOpen` recreates the custom indexes after validation (`createCustomIndexes`). Legacy paths: `Migration(1..10, 13)` runs `upgradeLegacy(v)`, `upgradeToV11`, `upgradeToV12`, then `MIGRATION_12_13`. `Migration(11, 13)` runs `MIGRATION_11_12`, then `MIGRATION_12_13`. `Migration(12, 13)` runs only `MIGRATION_12_13`. There is no `fallbackToDestructiveMigration`.

**v11 tables (from `11.json`):** `entries`(id AI, cents, category, note, date, income, description), `recurring`(id AI, ..., end_date, income, effective_on), `recurring_occurrences`(recurring_id, date, entry_id), `budgets`(category PK, cents), `custom_categories`(name_key PK, name, icon), `hidden_categories`(name PK), `deleted_categories`(name_key PK), `category_icons`(name_key PK, name, icon).

**`upgradeToV12(db, context)`**, in one transaction:

1. Creates `ledgers` with one row: `local-personal`, PERSONAL, name "Personal", blank owner, currency read from the `finance_preferences` SharedPreferences.
2. Creates an empty `ledger_members`.
3. Builds `categories`: built-ins from the catalog with `b:<key>` ids (applying v11's hidden set, deleted keys as `deleted = 1` and `category_icons`), income built-ins, then custom categories as UUIDs with `parent_id` resolved from the `"Parent › Child"` name. A custom name that differs from a built-in only by case is mapped to the built-in id instead of being inserted.
4. Creates `entries_v12` with new UUIDs, maps category names to ids, and folds `recurring_occurrences` into `recurring_id` + `occurrence_date` (occurrence entries get the deterministic `uuidv5` id).
5. Creates `recurring_v12`, `budgets_v12`, `entry_splits`, `settlements` and `sync_state`.
6. Drops the eight v11 tables and renames the `_v12` tables.
7. Creates the Room-declared indexes. The two partial indexes follow in `onOpen`.
8. Every migrated row is `dirty = 1`, so the first sync uploads everything.

**Fresh installs** never run the migration. `onCreate` only creates indexes, so there is **no ledger row at all** until the first write. `LedgerStore.categoryNameToId` lazily calls `ensureLedgerSeeded(activeLedgerId)` when a name lookup misses.

**Plan vs code:** the plan moved `category_color` and `category_order` from SharedPreferences into `categories.color` and `categories.sort_order`. The migration doesn't do it. Colour and order are still in `finance_preferences`, shared by every ledger and **not synced**.

**Changing the schema:** the project is in development. A schema change without a version bump crashes old installs on launch until the app is uninstalled or its data is cleared. `app/schemas/**` is off limits unless asked.

### Local stores outside Room

| Store | Kind | Keys | Owner class | Cleared by the account wipe? |
|---|---|---|---|---|
| `expenses.db` | Room | the nine tables above | `ExpenseDatabase` | Yes, `LedgerStore.clearAll` hard-deletes all nine, then re-seeds `local-personal` |
| `appearance` | SharedPreferences | `dark`, `follow_system`, `palette` | `SettingsRepository` | No (device setting) |
| `finance_preferences` | SharedPreferences | `currency`, `greeting_name`, `default_category`, `budget_threshold`, `biometrics` (default true), `category_order`, category colours | `SettingsRepository` | Yes, `resetFinance()` |
| `app_lock` | SharedPreferences | PIN: `hash`, `salt` (`PinStore`, PBKDF2). Binding: `google_uid_salt`, `google_uid_hash`, `email_hash`, `email_hint`, `account_provider`, `uid_hash6`, `file_tag`, `passcode_tip_shown`, `switch_clearance`, `wipe_pending`. Legal: `terms_accepted_version` (`TermsAcceptanceStore`) | `PinStore`, `AccountBindingStore`, `TermsAcceptanceStore` | PIN cleared, binding and `terms_accepted_version` removed by `unbind()`, `wipe_pending` cleared last |
| `account_notices` | SharedPreferences | `link_notice_uid6`, `first_sync_uid6`, `link_notice_kind` | `SharedPrefsAccountNoticeStore` | No (by design, keyed by `uid_hash6`) |
| `expense_places` | SharedPreferences | saved places and geofences | `feature/reminders/PlaceReminders.kt` | Yes, `removeAll()` |
| `active_ledger` | SharedPreferences | `active_ledger_id` (default `local-personal`) | `ActiveLedgerStore` | Reset to `local-personal` by `clearAll` |
| `sync_prefs` | SharedPreferences | `sync_enabled` (default false) | `SyncController` | **No** (R3, [auth.md](auth.md#known-limitations)) |
| `chart_display` | DataStore Preferences (migrated from SharedPreferences) | chart options | `DataStoreChartPreferences` | No (device setting) |
| WorkManager DB | WorkManager | `sync_periodic`, `sync_expedited` | `SyncController` | No |

### Ledger seeding (`LedgerStore.ensureLedgerSeeded`)

- Idempotent, in one transaction. Inserts the ledger row if missing (emoji 🏠, currency **USD**, the given owner, `dirty` and `updated_at` as passed), then inserts every built-in expense category, child and income category that is missing. It is insert-only: it never revives a deleted built-in.
- Refuses to create `local-personal` when another PERSONAL ledger already exists (so an adopted device never grows a second personal ledger).
- **Callers:** lazy seeding in `categoryNameToId`; `SyncController.claimPersonalLedger`; remote discovery (`dirty = 0`, `updatedAt = 0`); `createLedger` (owner, dirty); `accept` (invitee, clean); legacy restore; `clearAll`.
- **Plan vs code:** the trip plan wanted trips seeded from a `tripPreset` (Food, Transport, Stay, Activities, Shopping, Other). Not implemented: every ledger, trips included, gets the full built-in catalog.

### Tests

- Instrumented: `MigrationV12Test` (every upgrade path to 12), `LedgerDatabaseTest` (store behaviour, restore, budgets, categories).
- Unit: `CategoryIdMappingTest`, `CategoryRenameMapTest`, `SyncEngineTest` (dirty and `local_rev` handling).

### Known limitations

- No foreign keys: orphans are possible (splits pointing at an unsynced member, rows of a removed category).
- Colour and order of categories are global (`finance_preferences`), not per ledger and not synced.
- `default_category_id` exists on `ledgers` and syncs, but the app still reads `default_category` from `finance_preferences`.
