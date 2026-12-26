# Plan: Online sync, ledgers and connected accounts

- **Created:** 2026-12-25 21:24
- **Status:** Approved 2026-12-25 23:19 (code first, review + test at the end)
- **Order:** Plan 2 of 3.
  - **Depends on:** Plan 1 (`plan_auth_account_switch_20261225_2124.md`).
  - **Enables:** Plan 3 (`plan_trip_management_20261225_2124.md`).

## 1. Why

- **Optional sync.** Users can turn online sync on or off in **Settings → Data management**.
- **Connected accounts:**
  1. Two people with different logins (for example a husband and wife) share a ledger and work on it together.
  2. One account is signed in on several devices at once.
  3. A **Connected accounts** settings page adds more people to the same data.
- **Trips are coming next** (Plan 3). Trip participants must see **only** that trip's data. The data model has to make that boundary something the server enforces.
- **A future web app may read the data on the server.** That rules out end-to-end encryption for now.

## 2. Decisions already made (by the user)

| Topic | Decision |
|---|---|
| Backend | **Cloud Firestore** |
| Source of truth | **Room** stays the source of truth. Sync is a pluggable adapter. |
| Ledger model | **Personal + shared.** Each user keeps a private personal ledger and can join shared ledgers. A trip is a ledger too. |
| Ledger switch | Switches the **whole app** (Home, Transactions, Calendar, Reports, Budget, recurring, categories). The switcher UI must be clean. |
| Account switch | Wipe on change, after **forcing a sync first**. If sync is impossible, a verified **rescue backup** is required (Plan 1). |
| Server readability | Readable by the server (no end-to-end encryption), so a future web app can use it. |
| Invites | Every participant has a WalletIQ account, or an email address they'll use to create one. |

## 3. Goals, non-goals, anti-goals

**Goals**
- Pluggable sync: `SyncAdapter` interface → `FirestoreSyncAdapter`. A fake adapter and future adapters (Supabase, a custom server) plug in without touching the UI or Room code.
- Schema v12 that makes sync and sharing simple:
  - UUID ids
  - a `ledger_id` on every row
  - change tracking
  - soft deletes
  - id-based categories
  - recurring postings with fixed (deterministic) ids
  - trip-ready member and split tables
- Offline first. Every write goes to Room, and sync catches up later.
- Near-real-time updates between devices while the app is open, and periodic catch-up in the background.
- The free Firestore plan (Spark) covers personal and household use.

**Non-goals (v1)**
- End-to-end encryption.
- A combined "all ledgers" report.
- Syncing device preferences (theme, chart modes, passcode) and place reminders (location stays on the device).
- Field-level merging. v1 uses last-writer-wins per row.
- Cloud Functions (they need the paid Blaze plan). Everything is done with security rules.

**Anti-goals**
- A user reading any ledger they aren't a member of. This must be enforced by **server rules**, not just hidden in the UI.
- Duplicate rows after two devices sync, especially recurring postings and built-in categories.
- Losing local edits because a remote change silently overwrote a newer local one.
- The UI or ViewModels importing Firestore.

## 4. Approaches considered

### 4.1 Backend

| Option | Free tier | Fit | Decision |
|---|---|---|---|
| **Cloud Firestore** | 1 GiB storage, 50k reads, 20k writes, 20k deletes per day | Same Firebase project and Auth. Per-document security rules support membership checks, and there's a web SDK for the future site. | **Chosen** |
| Firebase Realtime Database | 1 GB stored, 10 GB/month downloaded | Cheapest for frequent tiny writes. But it's a single JSON tree with weak querying, and per-ledger rules get clumsy. | Rejected |
| Supabase (Postgres + RLS) | 500 MB database, then about $25/month | Row-level security fits ledgers and SQL suits a web app. It accepts Firebase Auth tokens, but it's a second vendor. | Future adapter |
| Self-hosted (Ktor + Postgres) | Hosting cost only | Full control, most work. | Future adapter |

**Rough cost check.** Assume a household of 2 people, 4 devices and about 20 changes a day:
- **Writes:** about 20 per day.
- **Reads:** about 20 changes × 4 listening devices, plus reads made by the rules. That's well under 1k per day.
- **Conclusion:** thousands of such households fit inside the free tier.

### 4.2 Sync architecture

| # | Approach | Trade-off | Decision |
|---|---|---|---|
| A | **Room source of truth, change tracking on rows, a backend-neutral `SyncEngine`, and a pluggable `SyncAdapter`** | More code than B, but full control and a swappable backend. It also fits the current design: the UI already redraws from Room's change tracking. | **Chosen** |
| B | Firestore offline cache as the database, dropping Room for synced data | Least code, but locked in to Firebase, a rewrite of `LedgerStore`, and it breaks the adapter goal. | Rejected |
| C | A third-party sync engine (PowerSync or ElectricSQL on Postgres) | Robust conflict handling, but it replaces Room with its own client and locks in that vendor. | Rejected |

### 4.3 Connected accounts model

| # | Approach | Trade-off | Decision |
|---|---|---|---|
| A | **Ledgers with member lists, invited by email.** Every row belongs to a ledger, and rules check membership. | One model covers personal, household and trip. The server enforces the boundary. | **Chosen** |
| B | Account linking: the partner signs into the same account | No real multi-user support, no per-person attribution, and the trip isolation goal can't be met. | Rejected |
| C | Per-user data with copy-on-share | Duplicate data and painful conflicts. | Rejected |

## 5. HLD

### 5.1 Layering (clean architecture)

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph UI["UI : feature/*"]
        direction TB
        U1["`**Screens**
        plain values + callbacks`"]
        U2["`**ViewModels**
        LedgerViewModel, SyncSettingsViewModel`"]
        U1 --> U2
    end
    subgraph DOM["DOMAIN : core/domain"]
        direction TB
        D1["`**LedgerRepository**
        scoped to active ledger`"]
        D2["`**SyncController**
        enable, status, syncNow`"]
        D3["`**CollaborationService**
        ledgers, invites, members`"]
    end
    subgraph DATA["DATA : core/data"]
        direction TB
        R1["`**RoomLedgerRepository**
        writes mark rows dirty`"]
        R2["`**LedgerStore**
        Room SQL, schema v12`"]
        R1 --> R2
    end
    subgraph SYNC["SYNC CORE : core/sync"]
        direction TB
        S1["`**SyncEngine**
        push dirty, pull since cursor`"]
        S2["`**SyncTable mappers**
        row to SyncRecord`"]
        S3["`**SyncWorker**
        WorkManager`"]
        S1 --> S2
        S2 --> S3
    end
    subgraph ADP["ADAPTERS : core/sync/*"]
        direction TB
        A1["`**FirestoreSyncAdapter**
        only place importing Firestore`"]
        A2["`**FakeSyncAdapter**
        in-memory, tests`"]
        A3["`**Future adapters**
        Supabase, custom server`"]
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
    class U1,U2 ui
    class D1,D2,D3 dom
    class R1,R2 data
    class S1,S2,S3 sync
    class A1,A2,A3 adp
    style UI stroke:#1565c0
    style DOM stroke:#6a1b9a
    style DATA stroke:#616161
    style SYNC stroke:#2e7d32
    style ADP stroke:#e65100
```

**Dependency rules:**
- **Import boundary:** only `core/sync/firestore/` may import `com.google.firebase.firestore`. A unit test (`ArchitectureBoundaryTest`) scans the source files and fails on any other import.
- **Engine boundary:** `SyncEngine` depends only on the `SyncAdapter` interface and on `SyncTable` mappers. It never touches Firestore types.
- **Adapter boundary:** an adapter never sees Room, only `SyncRecord`s.
- **Adapter selection:** Hilt binds one adapter (`@Binds SyncAdapter ← FirestoreSyncAdapter`). Swapping backends means changing one binding, plus one new adapter class and its tests.
- **Future option:** moving `core/sync/firestore` into its own Gradle module once a second adapter exists. Not needed now.

### 5.2 Ledgers

| Ledger type | Id | Members | Created by |
|---|---|---|---|
| `PERSONAL` | **The Firebase uid** of the owner. It's fixed and the same on every device of that account, and it can't be squatted (rules require `ledgerId == auth.uid`). | Owner only, never shareable | Automatically, at bind |
| `SHARED` | Random UUID | Owner + invited editors | Settings → Connected accounts |
| `TRIP` | Random UUID | Participants (Plan 3) | Plan 3 |

- **Sync off:** only the personal ledger exists, and it stays fully local.
- **Shared and trip ledgers need sync on**, because they're online by nature.
- **Migration placeholder.** The v12 migration can't know the uid, so it creates the personal ledger with the placeholder id `local-personal`. At the first unlock with an account, `LedgerOwnership.adopt(uid)` re-keys `ledger_id` from `local-personal` to the uid in every table, in one transaction, before any sync runs.
- **Ledger ids can't collide.** Shared and trip ledger ids must be lowercase UUIDs (the rules check the format). Firebase uids are 28 alphanumeric characters, so nobody can create a shared ledger that squats someone's personal ledger id.
- **Rebind (Plan 1, a recreated account with the same verified email).**
  - Locally, `LedgerOwnership.adopt(newUid)` re-keys the personal ledger from the old uid to the new one and marks every row dirty. The next sync uploads it as a fresh personal ledger.
  - The old server copy is orphaned. Its owner uid no longer exists, so nobody can read it. Cleaning it up is out of scope for v1.
  - Shared-ledger memberships held by the old uid are lost, so the user has to be **re-invited**. The rebind message says so.
- **Two devices with data on the same account** (first time sync is turned on).
  - **Cloud copy already has data, and so does this device:** the app asks:
    - **Use cloud data:** this device's personal data is replaced by the cloud copy, after a rescue backup is offered.
    - **Merge both:** the union of both sets.
  - **During a merge:**
    - **Categories with the same parent and name** (case-insensitive) collapse into the one with the smaller id. Rows pointing at the other are re-pointed and it is tombstoned, so every device ends up with the same result.
    - **Built-ins** never duplicate, because their ids are fixed.
    - **Everything else** is kept. Duplicate-looking recurring rules are listed afterwards so the user can delete one.
  - **Cloud copy is empty:** this device uploads.
  - **Device is empty:** it downloads.

### 5.3 Firestore data layout

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph ROOT["ROOT COLLECTIONS"]
        direction TB
        F1["`**users/{uid}**
        displayName, emailLower`"]
        F2["`**ledgers/{ledgerId}**
        type, name, ownerUid, memberUids, roles`"]
        F3["`**invites/{ledgerId}_{emailLower}**
        role, invitedBy, status`"]
    end
    subgraph SUB["LEDGER SUB-COLLECTIONS"]
        direction TB
        G1["`**members/{memberId}**
        uid, email, displayName, role, status`"]
        G2["`**categories/{categoryId}**`"]
        G3["`**entries/{entryId}**
        splits embedded as array`"]
        G4["`**recurring/{ruleId}**`"]
        G5["`**budgets/{categoryId}**`"]
        G6["`**settlements/{id}**
        trip only`"]
    end
    ROOT --> SUB
    classDef root fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef sub fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    class F1,F2,F3 root
    class G1,G2,G3,G4,G5,G6 sub
    style ROOT stroke:#1565c0
    style SUB stroke:#2e7d32
```

- **Common fields on every synced document:** `updatedAt` (client epoch ms), `updatedBy` (uid), `deleted` (bool), `serverUpdatedAt` (`FieldValue.serverTimestamp()`) and `schema` (int).
- **Local cache off.** The Firestore SDK's own persistent cache is **disabled**, because Room is the store and two caches would be wasteful.

### 5.4 Sync flow

```mermaid
sequenceDiagram
    participant UI as UI
    participant Repo as Repository
    participant Room as Room
    participant Eng as SyncEngine
    participant Adp as SyncAdapter
    participant FS as Firestore
    UI->>Repo: save entry
    Repo->>Room: upsert, dirty=1, updated_at, local_rev+1
    Room-->>UI: Flow emits, screen updates
    Note over Eng: trigger: write debounce 2s, app foreground, WorkManager 15 min, Sync now
    Eng->>Room: read dirty rows for ledger
    Eng->>Adp: push(records)
    Adp->>FS: batched set, max 500
    FS-->>Adp: ok
    Eng->>Room: dirty=0 where local_rev unchanged
    Eng->>Adp: pull(ledger, since cursor)
    Adp->>FS: query serverUpdatedAt > cursor
    FS-->>Adp: changed docs
    Adp-->>Eng: records + new cursor
    Eng->>Room: apply with conflict rule, save cursor
    Room-->>UI: Flow emits remote changes
```

**Rules:**
1. **Writes mark rows.** Every local write sets `dirty = 1`, `updated_at = now`, `updated_by = uid` and `local_rev = local_rev + 1`. Deletes set `deleted = 1` (a soft delete) and are synced like any other change.
2. **Push.** The engine pushes dirty rows per ledger. A row's `dirty` flag is cleared only if its `local_rev` hasn't changed since the push started, so an edit made during a push isn't lost.
3. **Pull.** Pulls are per (ledger, collection), using the `serverUpdatedAt > cursor` cursor. Each pull starts **30 s before** the cursor, because pending server timestamps can arrive out of order. Applying a record twice is harmless (idempotent).
4. **Conflicts: last writer wins per row.**
   - Incoming wins unless the local row is dirty **and** `local.updated_at > remote.updatedAt`.
   - Ties go to the larger `updated_by` (compared as strings), so every device makes the same choice.
   - Clock skew is a known limitation of v1. The upgrade path is a hybrid logical clock (HLC) on the same column.
5. **Realtime.** While the app is in the foreground, `adapter.observe(activeLedger, since = cursor)` feeds the same apply path. It's a Firestore snapshot listener on `serverUpdatedAt > cursor` per collection, never a full-collection listener, because the Firestore cache is off and a full listener would re-read the whole ledger every time the app comes to the foreground.
   - **Timestamps are enforced.** The rules (§5.5) require `serverUpdatedAt == request.time` and `updatedBy == request.auth.uid` on every write, so a client can't write an old timestamp that the cursors would never pick up.
6. **Background.** A periodic WorkManager job (every 15 min, network required) and a one-off expedited job after writes. Both need sync turned on.
7. **Losing access.** If the server refuses with *permission denied* on a **shared or trip** ledger, and that ledger's document confirms you're no longer in `memberUids` (you were removed, or you left), the engine deletes that ledger's local copy and tells the user.
   - **The personal ledger is never deleted locally** because of a server error. Sync stops and shows the error instead.
   - **Any other permission denial** (rules mistake, expired token) stops sync for that ledger and leaves the data alone.
8. **Expired session.** When the session is invalid (account deleted or disabled), sync stops and shows "Sign in again to sync". Local use carries on through passcode and fingerprint (Plan 1).

### 5.5 Security rules (sketch; final version in `firestore.rules`)

This version was revised after the builder check, which found an invite hijack, personal-ledger sharing and squatting, and unenforced timestamps.

```
function signedIn() { return request.auth != null; }
function ledgerAt(l) { return get(/databases/$(database)/documents/ledgers/$(l)).data; }
function isMember(l) { return signedIn() && request.auth.uid in ledgerAt(l).memberUids; }
function isOwner(l)  { return signedIn() && ledgerAt(l).ownerUid == request.auth.uid; }
function emailLower() { return request.auth.token.email.lower(); }
function isUuid(id) { return id.matches('^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'); }
function invitePath(l) { return /databases/$(database)/documents/invites/$(l + '_' + emailLower()); }
// invite must exist at the deterministic id, be PENDING, and point at this ledger
function pendingInvite(l) {
  return request.auth.token.email_verified == true && exists(invitePath(l))
    && get(invitePath(l)).data.status == 'PENDING' && get(invitePath(l)).data.ledgerId == l;
}
// server-controlled cursor fields on every write
function stamped() {
  return request.resource.data.updatedBy == request.auth.uid
    && request.resource.data.serverUpdatedAt == request.time;
}
function onlyKeys(keys) {
  return request.resource.data.diff(resource.data).affectedKeys()
    .hasOnly(keys.concat(['updatedAt','updatedBy','serverUpdatedAt']));
}

match /ledgers/{l} {
  allow read: if isMember(l);
  allow create: if signedIn() && stamped()
    && request.resource.data.ownerUid == request.auth.uid
    && request.resource.data.memberUids == [request.auth.uid]
    && ((request.resource.data.type == 'PERSONAL' && l == request.auth.uid)
        || (request.resource.data.type in ['SHARED', 'TRIP'] && isUuid(l)));
  allow update: if stamped() && (
      // owner edits; type/owner immutable; PERSONAL stays single-member
      (isOwner(l)
        && request.resource.data.type == resource.data.type
        && request.resource.data.ownerUid == resource.data.ownerUid
        && (resource.data.type != 'PERSONAL' || request.resource.data.memberUids == [request.auth.uid]))
      // invitee joins: adds only self, with the invite's role
      || (resource.data.type != 'PERSONAL' && pendingInvite(l) && onlyKeys(['memberUids', 'roles'])
        && request.resource.data.memberUids == resource.data.memberUids.concat([request.auth.uid])
        && request.resource.data.roles.diff(resource.data.roles).affectedKeys().hasOnly([request.auth.uid])
        && request.resource.data.roles[request.auth.uid] == get(invitePath(l)).data.role)
      // non-owner member leaves: removes only self
      || (isMember(l) && !isOwner(l) && onlyKeys(['memberUids', 'roles'])
        && request.resource.data.memberUids == resource.data.memberUids.removeAll([request.auth.uid])
        && request.resource.data.roles.diff(resource.data.roles).affectedKeys().hasOnly([request.auth.uid])));
  allow delete: if isOwner(l) && resource.data.type != 'PERSONAL';
  match /{coll}/{doc} {
    allow read: if isMember(l);
    allow create, update: if isMember(l) && stamped();   // deletes are soft (deleted = true)
  }
}
match /invites/{id} {
  allow create: if isOwner(request.resource.data.ledgerId)
    && id == request.resource.data.ledgerId + '_' + request.resource.data.emailLower
    && ledgerAt(request.resource.data.ledgerId).type != 'PERSONAL'
    && request.resource.data.status == 'PENDING';
  allow read: if signedIn() && (resource.data.emailLower == emailLower() || isOwner(resource.data.ledgerId));
  allow update: if signedIn() && request.auth.token.email_verified == true
    && resource.data.emailLower == emailLower() && resource.data.status == 'PENDING'
    && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['status'])
    && request.resource.data.status in ['ACCEPTED', 'DECLINED'];
  allow delete: if isOwner(resource.data.ledgerId);
}
match /users/{uid} { allow read, write: if request.auth.uid == uid; }
```

- **Accepting an invite is one batched write.** It updates the ledger (adding yourself) and sets the invite to `ACCEPTED`. In a batch, `get()` sees the state from *before* the batch, so the invite still reads as `PENDING` while the ledger update is checked.
- **The invite carries `memberId`.** The owner creates the `members/{memberId}` row with status `INVITED` at the same time as the invite (Plan 3 needs this row for splits). The invitee then fills in `uid` and sets `ACTIVE` on that same row, so no duplicate member is created.
- **Who can see what:**
  - **Personal ledger:** the rules keep its member list at the owner alone, block invites to it, and block squatting its id, so no other account can ever read it.
  - **Trip ledgers:** these are separate documents with their own member lists, so a trip participant can't reach anything outside the trip.
- **Testing:** rules are tested with the Firebase Emulator and `@firebase/rules-unit-testing` (Node), in a `firebase/` folder.
- **Deploying:** `firebase deploy --only firestore:rules` is an outward-facing action and is **only run with explicit user confirmation**.

### 5.6 Connected accounts flow

```mermaid
sequenceDiagram
    participant A as Owner device
    participant FS as Firestore
    participant B as Invitee device
    A->>FS: create ledgers/L (SHARED), memberUids [A]
    A->>FS: create invites/L_bob@x.com
    Note over B: Bob signs in, email verified
    B->>FS: query invites where emailLower == bob@x.com
    FS-->>B: invite to "Home" from Alice
    B->>FS: update ledgers/L memberUids + [B], invite accepted
    B->>FS: write members/{memberId} uid B
    FS-->>A: listener: Bob joined
    B->>FS: pull ledger L
```

- **Settings → Connected accounts** (new sub-page, `page = 5`):
  - Each shared ledger is listed with its members (name, email, role, status).
  - **Invite by email.**
  - **Remove member** (owner only).
  - **Leave ledger** (non-owner). This removes the local copy.
  - **Rename** and **Delete ledger** (owner only).
- **Pending invites** show as a banner on Home ("Alice invited you to Home"), with **Join** and **Decline**.
- **Unverified email/password accounts** see "Verify your email to accept invites", with a resend button.
- **Roles in v1:** `OWNER` and `EDITOR`. `VIEWER` is reserved in the schema but not offered in the UI yet.

### 5.7 Ledger switcher UI (clean)

- **Top bar:** the title becomes a pill showing the active ledger's emoji and name, plus a chevron (e.g. `🏠 Home ▾`). It shows **only when more than one ledger exists**. Otherwise the top bar looks the same as today.
- **Tapping the pill** opens a Material 3 modal bottom sheet:
  - **Sections:** *Personal* (one row), *Shared*, and *Trips* (Plan 3). Each row shows the emoji, the name, member avatars (up to 3 initials plus "+n"), and a check mark on the active ledger.
  - **Footer actions:** "+ New shared ledger" and "+ New trip" (Plan 3). Both are disabled with a hint when sync is off.
  - **Status:** a small sync dot on a row when it has pending or failed changes.
- **Switching:**
  - The active ledger is stored in `SavedStateHandle` and persisted to prefs (it's restored on launch).
  - Every tab redraws from the scoped `ledger` Flow.
  - A 150 ms crossfade on the content plays. There's no navigation change.
- **Ledger colour:** each shared ledger has a colour accent, taken from the palette and stored on the ledger. It appears as a thin top-bar underline, so it's always clear which ledger you're editing.

### 5.8 Settings → Data management

| Control | Behaviour |
|---|---|
| **Sync** switch | Off by default. Turning it on: explains that data is stored in the cloud and readable by the WalletIQ service, requires a live session, does the first upload, and shows progress. Turning it off: stops syncing. Local data stays and is editable. Shared ledgers show "Sync is off: others won't see your changes". |
| Status | "Synced 2 min ago", "3 changes waiting", "Offline", "Sign in again to sync" |
| **Sync now** | Runs the expedited job |
| Backup / Restore / Export CSV | As today, using the Plan 1 file-name schema. `scope` can be `all` or one ledger. |

**Docs and copy to update:** turning sync on changes the product promise, so these must change:
- `CLAUDE.md` / README ("Finance data never leaves the device").
- The in-app privacy text, which becomes "…never leaves the device unless you turn on sync".

## 6. Schema v12 (LLD)

### 6.1 Principles

1. **Ids.** Rows have **TEXT UUID** ids. Recurring postings use a fixed id, `uuidv5(rule_id + ":" + date)`.
   - **Built-in categories** use the fixed id `b_<key>`, unique within a ledger.
   - **`categories.json` gains an explicit `"key"`** on every category and sub-category (e.g. `"key": "food"`, `"key": "food_tea_coffee"`). It's lowercase ASCII with `_` only, so it's a valid Firestore document id.
   - **The key is a persisted key** and must never be renamed. Display names can change; keys can't.
   - Today's names contain `/` and `›`, which is why they can't be used as ids.
2. **`ledger_id` on every synced row.** Sync, security and scoping all key on it.
3. **Sync columns on every synced table:** `created_at INTEGER, updated_at INTEGER, updated_by TEXT, deleted INTEGER NOT NULL DEFAULT 0, dirty INTEGER NOT NULL DEFAULT 1, local_rev INTEGER NOT NULL DEFAULT 0`.
4. **Categories by id**, with `parent_id`. A rename becomes a one-row update and is no longer rewritten across entries, rules and budgets. The repository still exposes `"Parent › Child"` **names** to the domain, so `BudgetRules` and `BudgetRollup` keep working unchanged.
5. **Five category tables merge into one `categories` table:** custom, hidden, deleted (now `deleted = 1`), icons, and the `category_color` / `category_order` prefs.
6. **`recurring_occurrences` is dropped.** An entry carries `recurring_id` and `occurrence_date`, with a unique index on them. Two devices posting the same occurrence produce the **same id**, and the upsert merges them.
7. **Trip-ready now** (`ledger_members`, `entry_splits`, `settlements`, payer columns), so Plan 3 needs no heavy migration.

### 6.2 ERD

```mermaid
erDiagram
    ledgers ||--o{ ledger_members : has
    ledgers ||--o{ categories : has
    ledgers ||--o{ entries : has
    ledgers ||--o{ recurring : has
    ledgers ||--o{ budgets : has
    ledgers ||--o{ settlements : has
    categories ||--o{ categories : parent
    categories ||--o{ entries : classifies
    categories ||--o{ budgets : limits
    recurring ||--o{ entries : posts
    entries ||--o{ entry_splits : splits
    ledger_members ||--o{ entry_splits : owes
    ledgers {
        TEXT id PK
        TEXT type
        TEXT name
        TEXT emoji
        TEXT color
        TEXT owner_uid
        TEXT currency
        TEXT default_category_id
        TEXT start_date
        TEXT end_date
        INTEGER archived
    }
    ledger_members {
        TEXT ledger_id PK
        TEXT id PK
        TEXT uid
        TEXT email_lower
        TEXT display_name
        TEXT role
        TEXT status
    }
    categories {
        TEXT ledger_id PK
        TEXT id PK
        TEXT parent_id
        TEXT name
        TEXT icon
        TEXT color
        INTEGER sort_order
        INTEGER hidden
        TEXT builtin_key
    }
    entries {
        TEXT id PK
        TEXT ledger_id
        INTEGER cents
        TEXT category_id
        TEXT note
        TEXT description
        TEXT date
        INTEGER income
        TEXT recurring_id
        TEXT occurrence_date
        TEXT paid_by_member_id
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
        TEXT ledger_id
        INTEGER cents
        TEXT category_id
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
        TEXT category_id PK
        INTEGER cents
    }
    settlements {
        TEXT id PK
        TEXT ledger_id
        TEXT from_member_id
        TEXT to_member_id
        INTEGER cents
        TEXT date
        TEXT note
    }
```

- **Sync columns:** omitted from the diagram for readability. They're on every table except `entry_splits`.
- **Splits sync with their entry.** `entry_splits` is local-only storage. Splits are embedded in the entry document, so an entry and its splits change together, and editing a split marks its entry dirty.
- **Local-only table:** `sync_state(ledger_id, collection, cursor_ms, last_success_at, last_error, PK(ledger_id, collection))`.
- **Indexes:**
  - `entries(ledger_id, date)`
  - `entries(ledger_id, dirty)`
  - unique `entries(recurring_id, occurrence_date)` where `recurring_id IS NOT NULL`
  - unique `categories(ledger_id, parent_id, lower(name))` where `deleted = 0`
  - `*(ledger_id, dirty)` on every synced table
- **Partial and expression indexes.** The two unique indexes above (`WHERE …` and `lower(name)`) can't be declared in Room's `@Index`.
  - They're created with raw SQL from **one** function, `createSyncIndexes(db)`.
  - It's called from both `upgradeToV12` and `RoomDatabase.Callback.onCreate`, so fresh and migrated installs end up with the same schema.
  - An instrumented test compares `sqlite_master` on both kinds of install.
- **Merging categories when names collide.** The `lower(name)` unique index would reject a remote category with the same name as a local one. `CategoriesTable.apply` therefore handles that collision first, using the merge rule in §5.2 (keep the smaller id, re-point rows to it, tombstone the other).

### 6.3 Migration v11 → v12

All of this runs in one transaction, in `ExpenseDatabase.kt` (`upgradeToV12`):

1. Create `ledgers` with one row: `local-personal`, `PERSONAL`. The currency comes from `finance_preferences`; the migration helper reads the prefs before the database opens and passes the value in.
2. Build `categories`:
   - Built-ins from `categories.json`, with id `b:<key>`.
   - Custom rows as UUIDs, with `parent_id` resolved from `"Parent › Child"`.
   - Apply hidden, deleted (to `deleted = 1`) and icons.
   - Copy `category_color:*` and `category_order` from the prefs, then remove those keys.
3. Create the new `entries`. Each one gets a new UUID, has its `category` name mapped to a `category_id`, and takes its `recurring_id` and `occurrence_date` from the old `recurring_occurrences`. A temporary `old_id → new_id` map table is used for this.
4. Do the same for `recurring` and `budgets`.
5. Drop the old tables, including `recurring_occurrences`.
6. Mark every row `dirty = 1`, so the first sync uploads everything.

**Other migration notes:**
- **Older versions.** The paths from v1–v9 change from `Migration(v, 11)` to `Migration(v, 12)` and run `upgradeLegacy`, then `upgradeToV11`, then `upgradeToV12`.
- **Schema export.** `app/schemas/.../12.json` is generated by the build. `app/schemas/**` is off limits unless asked, **so approving this plan counts as permission for the generated `12.json` only.**
- **Backup format 11.** It carries ledgers, members, category ids, UUID ids and splits. Restore still accepts 1–10 and maps old Long ids to new UUIDs exactly the way the migration does.

### 6.4 Domain model changes

- `Entry.id`, `RecurringRule.id`: `Long` → `String`. This is a mechanical change across `SaveResult.Saved(id: String)`, `delete(id: String)`, the ViewModels and the tests. `TypeAliases.kt` is unchanged.
- New: `Ledger` (renamed from today's aggregate `Ledger` → `LedgerData`, decided by the builder), `LedgerInfo(id, type, name, emoji, color, members)`, `Member`, `SyncStatus`.
- `LedgerRepository`:
  - Gains `ledgers: Flow<List<LedgerInfo>>`, `activeLedgerId: StateFlow<String>` and `select(ledgerId)`.
  - Existing methods act on the active ledger.
  - The `ledger` flow filters on `ledger_id` and `deleted = 0`.
- **Category names in the domain stay `"Parent › Child"`.** The repository maps ids to names when reading, and names to ids when writing. The budget skill's storage section gets updated, and its rules don't change.

## 7. LLD: sync core

```kotlin
// core/sync/SyncAdapter.kt  (backend-neutral contract)
interface SyncAdapter {
    val name: String                                     // "firestore", "fake"
    suspend fun push(ledgerId: String, records: List<SyncRecord>): PushResult
    suspend fun pull(ledgerId: String, collection: String, since: SyncCursor?): PullPage
    fun observe(ledgerId: String): Flow<List<SyncRecord>>
    suspend fun ledgersForCurrentUser(): List<RemoteLedger>
}

data class SyncRecord(
    val collection: String,          // "entries", "categories", ...
    val ledgerId: String,
    val id: String,
    val updatedAt: Long,
    val updatedBy: String,
    val deleted: Boolean,
    val payload: JsonObject,         // kotlinx-serialization, schema-versioned
)

// core/sync/SyncTable.kt  (one per synced table, Room <-> SyncRecord)
interface SyncTable {
    val collection: String
    fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long /*local_rev*/>>
    fun apply(db: SupportSQLiteDatabase, record: SyncRecord)   // obeys LWW rule
    fun markClean(db: SupportSQLiteDatabase, id: String, rev: Long)
}

// core/domain/collab/CollaborationService.kt  (membership is not row sync)
interface CollaborationService {
    suspend fun createLedger(type: LedgerType, name: String, emoji: String): String
    suspend fun invite(ledgerId: String, email: String, role: Role)
    fun pendingInvites(): Flow<List<Invite>>
    suspend fun accept(invite: Invite); suspend fun decline(invite: Invite)
    suspend fun removeMember(ledgerId: String, memberId: String)
    suspend fun leave(ledgerId: String)
}
```

**Packages:**
- `core/sync/`: `SyncEngine`, `SyncAdapter`, `SyncRecord`, `SyncTable` (+ `EntriesTable`, `CategoriesTable`, …), `SyncWorker` (Hilt-Work) and `SyncController`.
- `core/sync/firestore/`: `FirestoreSyncAdapter` and `FirestoreCollaborationService`.
- `core/sync/fake/`: `FakeSyncAdapter`, an in-memory "server" used by unit tests. Two engines sharing one fake reproduce two devices.

**Data safety on account switch:**
- `SyncDataSafetyGate` replaces Plan 1's `BackupDataSafetyGate` in DI.
- **Settings → Switch account** (the old session is still live): it runs `syncNow()`, then returns `Safe` once there are zero dirty rows. If that isn't possible (offline or the sync fails), it returns `BackupRequired`.
- **Login screen** (the new account has already signed in, so the old session is gone): it returns `Safe` only if there are zero dirty rows. Otherwise it returns `BackupRequired`. See Plan 1 §4.1 rule 8.
- `BackupRequired` leads to Plan 1's rescue backup.

**New dependencies (Firebase BoM 33.1.0):**
- `firebase-firestore`
- `androidx.work:work-runtime-ktx`
- `androidx.hilt:hilt-work`

## 8. Tests

- **Unit, migration:** the v11→v12 SQL runs against a fixture database. Checked: ids remapped, categories built, occurrences folded into entries, prefs moved.
- **Unit, the engine with `FakeSyncAdapter` and two simulated devices:**
  - create, edit and delete propagate
  - the last-writer-wins tie-break
  - an edit during a push isn't lost
  - recurring posts the same occurrence on both devices and ends up with exactly one entry
  - built-in categories never duplicate
  - a permission-denied ledger is removed locally
- **Unit, the scoped repository:** switching ledgers changes every query, and writes land in the active ledger.
- **Unit, `ArchitectureBoundaryTest`:** no Firestore import outside `core/sync/firestore`.
- **Rules (emulator, Node):**
  - non-members are denied
  - the personal ledger can't be shared, and its id must equal the uid
  - an invitee can add only themselves, only with a verified email and a matching invite
  - a trip member can't read another ledger
- **Instrumented:**
  - the Room migration test, using `MigrationTestHelper` with exported schemas 11 → 12
  - the ledger switcher sheet
  - Data management toggle states
- **Manual check:** two emulators on the same account, and two emulators on different accounts sharing a ledger.

## 9. Documentation deliverables

1. **`docs/architecture/README.md`.** The project HLD:
   - layers, modules and packages
   - the data flow, the auth → ledger → sync relationship, and the diagrams above
2. **`.claude/skills/walletiq-sync/SKILL.md`:**
   - the sync contract, the record and payload schema, and the last-writer-wins rule
   - cursors, triggers and error handling
   - **how to add a new synced table** and **how to add a new adapter** (as checklists)
3. **`.claude/skills/walletiq-data-model/SKILL.md`:**
   - the v12 schema, the id rules (UUID, `b:<key>`, uuidv5 occurrences, personal = uid)
   - soft deletes, scoping by `ledger_id`, and the migration recipe
4. **`walletiq-backup-restore` skill:** add format 11 and the per-ledger `scope`.
5. **`walletiq-budget-logic` skill:** update the storage section (category ids, `ledger_id`). The rules stay the same.
6. **`CLAUDE.md`:**
   - update Data, Room (v12) and the privacy line
   - add pointers to the sync and data-model skills

## 10. Phases and tasks (subagent-driven, a reviewer after each task)

1. **Schema v12** (no behaviour change, single personal ledger):
   - the migration
   - the `LedgerStore` rewrite to ids and soft deletes
   - the domain ids `Long` → `String`
   - repository name↔id mapping
   - backup format 11
   - tests
2. **Ledger scoping and the switcher UI.** Do this locally first, using a debug-only "create local shared ledger" to test the switcher.
3. **The sync core** (`SyncEngine`, `SyncTable`s, `FakeSyncAdapter`, `SyncWorker`, `SyncController`) and the two-device tests.
4. **The Firestore adapter**, plus `firestore.rules` + emulator tests and Settings → Data management. Deploying the rules needs the user's go-ahead.
5. **Connected accounts:** `CollaborationService`, the invite banner, the Connected accounts page and email verification.
6. **`SyncDataSafetyGate`**, wired into the Plan 1 switch flow.
7. **Docs and skills**, the `CLAUDE.md` updates, a whole-branch review, then `assembleDebug` + `testDebugUnitTest` + the instrumented suite.

## 11. Risks

| Risk | Mitigation |
|---|---|
| Migration v12 corrupts data on existing installs | A fixture-based migration test, a `MigrationTestHelper` test, and a forced backup prompt before the upgrade (shown once after the update) |
| The `Long` → `String` id change touches many files | Phase 1 is done on its own branch with no behaviour change. The full test suite has to pass before Phase 2 starts. |
| Clock skew breaks last-writer-wins | Acceptable for v1. The HLC upgrade path is documented in the sync skill. |
| Reads made by the rules add cost | Each document access costs one `get()`. Fine on the free tier. Membership can be denormalised into custom claims later. |
| The privacy promise changes | Sync is opt-in, the toggle explains it, and the copy and docs are updated |
