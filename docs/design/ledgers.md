# Ledgers

Part of the [Wallet@Ease design](README.md). Related: [trips.md](trips.md) (trip ledgers), [sync.md](sync.md) (membership writes, discovery), [database.md](database.md).

## HLD

### Purpose

Every row belongs to a ledger. The user picks the **active** ledger in the Switch Ledger sheet, and every tab, recurring rule, category, budget and backup works on it. Shared and trip ledgers have members invited by email; the personal ledger is private.

| Type | Id | Members | Created by | Rules |
|---|---|---|---|---|
| `PERSONAL` | Firebase uid (`local-personal` until adopted) | owner only (rules force `memberUids == [uid]`) | migration, lazy seeding, wipe re-seed, `claimPersonalLedger` | Can't be shared, deleted or archived. |
| `SHARED` | random UUID | owner plus invited members | Switch Ledger, "New shared ledger" (`CreateSharedLedgerDialog`) | Needs sync on. |
| `TRIP` | random UUID | organizer plus participants | Switch Ledger, "New trip" (`NewTripDialog`) | Needs sync on. Dates, currency, archive ([trips.md](trips.md)). |

`LedgerRepository.createDebugLedger` / `LedgerStore.createLocalSharedLedger` creates a local-only SHARED ledger owned by `debug-owner`. It is debug-only; such a ledger can never sync (its owner isn't a real uid).

| Role | Authoritative in | Can do |
|---|---|---|
| `OWNER` | `ledgers/{L}.ownerUid` and `roles[uid]` | everything: edit, invite, remove, archive, delete |
| `EDITOR` | `roles[uid]` | read and write all rows, rename own member row, leave |
| `VIEWER` | `roles[uid]` | read only (rules: `!isViewerAfter`). Not offered in the UI. |

The `role` on a member row is display data. The rules always read the ledger document's `roles` map.

**Viewer guard on the device.** The app refuses a viewer's writes locally too, because the rules would reject them anyway:

- **Data layer (the real guard):** `LedgerStore.isActiveLedgerReadOnly()` is true when the active ledger is `SHARED` or `TRIP` and the local `ledger_members` row for the signed-in uid has `role = 'VIEWER'`. A missing row, a signed-out user or a `PERSONAL` ledger is never read-only. Every user write (entries, trip entries, categories and icons, recurring rules, budgets, settlements, and a JSON restore, which shows "You can only view this ledger.") calls `requireWritable()` first and throws `ReadOnlyLedgerException`; `generateDue` returns early instead, so a viewer never posts recurring payments. Sync's own writes (`SyncTable.apply`, `markClean`) are not guarded, so a viewer still receives every change.
- **UI gate (convenience):** `LedgerRepository.activeLedgerReadOnly` re-emits on ledger switches and `ledgers`/`ledger_members` changes; `LedgerViewModel.canEdit` is its inverse. While it is false, `MainRoute` hides the add button and the calendar day's add action, and ignores taps that open the entry, budget, category, recurring or settle-up editors or a delete. Rows stay visible.
- **Message:** a refused write that reaches `LedgerViewModel` shows `ledger_error_read_only` ("You can only view this ledger.").

### Flow: switching and managing a ledger

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph OPEN["OPEN"]
        direction TB
        P1["`**Ledger pill**
        top bar, active ledger`"]
        P2["`**Switch Ledger sheet**
        Personal, Shared, Trips`"]
        P1 --> P2
    end
    subgraph PICK["ROW ACTIONS"]
        direction TB
        K1["`**Tap row**
        selectLedger, tabs redraw`"]
        K2["`**Owner menu**
        Edit, Delete`"]
        K3["`**Member menu**
        Details, Leave`"]
        K1 ~~~ K2
        K2 ~~~ K3
    end
    subgraph DEST["DESTINATION"]
        direction TB
        D1["`**Trip**
        select trip, open Trip Details`"]
        D2["`**Personal or Shared**
        Ledger Details by id`"]
        D3["`**Confirm dialog**
        delete or leave`"]
        D1 ~~~ D2
        D2 ~~~ D3
    end
    subgraph SVC["SERVICE"]
        direction TB
        S1["`**editLedger**
        local-first, then sync`"]
        S2["`**invite, removeMember**
        Firestore batch`"]
        S3["`**deleteLedger, leave**
        online, then local purge`"]
        S1 ~~~ S2
        S2 ~~~ S3
    end
    OPEN --> PICK
    PICK --> DEST
    DEST --> SVC
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef ui fill:#e8f5e9,stroke:#2e7d32,color:#1b5e20
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class P1,P2 inp
    class K1,K2,K3 calc
    class D1,D2,D3 ui
    class S1,S2,S3 out
    style OPEN stroke:#1565c0
    style PICK stroke:#616161
    style DEST stroke:#2e7d32
    style SVC stroke:#e65100
```

### Screens

- **Switch Ledger sheet** (`LedgerSwitcherSheet`): header, three sections, education cards, row menus. When the `ledger_switcher_fullscreen_v1` toggle is turned off (it is on by default), this sheet shows.
- **Switch Ledger V1** (`LedgerSwitcherScreenV1`): full-screen page with Personal section (explanation, Learn more), tabbed Shared/Trips sections with empty states and Learn more links, and a pinned bottom action bar for creating new ledgers. The ledger-type guide is a full-screen pager with 3 pages (Personal, Shared, Trip), opened from Learn more links with the correct initial page; the Shared and Trip pages offer Enable sync (same path as the sync-required dialog) while sync is off. When the toggle is on, the ledger pill opens V1 instead of the sheet.
- **Ledger Details** (full screen, personal or shared): details card, members, manage section.
- **Connected accounts** (Settings page 5): unchanged; lists ledgers and invites.

<img src="../images/switch_ledger.png" alt="Switch Ledger" width="30%">

*Switch Ledger sheet showing Personal, Shared, and Trips sections*

<img src="../images/ledger_details.png" alt="Ledger Details" width="30%">

*Ledger Details screen for a shared ledger with members and management options*

## LLD

### Classes and files

| Class or function | File | Role |
|---|---|---|
| `LedgerSwitcherPill`, `LedgerSwitcherSheet`, `LedgerSwitcherContent`, `LedgerRow`, `EducationCard`, `CreateSharedLedgerDialog` | `feature/main/LedgerSwitcher.kt` | the sheet; `LedgerActionDialogs` and `LedgerMenuItem` made `internal` for V1 reuse |
| `LedgerSwitcherScreenV1`, `LedgerTypeInfoScreen` | `feature/main/ledgerswitcher/LedgerSwitcherScreenV1.kt`, `LedgerTypeInfoPager.kt` | full-screen V1 switcher; full-screen ledger-type guide (Personal, Shared, Trip) built on the onboarding `IllustratedPager` (same illustrations and per-page colours), with Enable sync on the Shared and Trip pages while sync is off |
| `tripMetaLine`, `activeMemberCount`, `memberInitials` | `feature/main/ledgerswitcher/LedgerMeta.kt` | pure formatting helpers for V1 cards |
| `LedgerBadgeArt`, `SharedLedgerArt`, `TripLedgerArt` | `feature/main/components/LedgerIllustrations.kt` | Canvas badges for the switcher sheet and V1 cards, drawn with palette colours (follow dark mode, no image assets) |
| `LedgerDetailsScreen` | `feature/ledgers/LedgerDetailsScreen.kt` | full-screen details for personal and shared ledgers (values and callbacks only) |
| `isLedgerOwner`, `resolveDetailsLedger`, `shouldCloseDetails` | `feature/ledgers/LedgerDetailsRouting.kt` | pure routing rules |
| `LedgerViewModel.openLedgerDetails`, `closeLedgerDetails`, `selectLedger` | `feature/main/LedgerViewModel.kt` | SavedStateHandle key `ledgerDetails` |
| `CollaborationViewModel` | `feature/settings/connectedaccounts/CollaborationViewModel.kt` | create, edit, invite, remove, leave, delete, pending invites |
| `CollaborationService` / `FirestoreCollaborationService` | `core/domain/collab/`, `core/sync/firestore/` | membership writes |
| `ActiveLedgerStore` | `core/data/ActiveLedgerStore.kt` | selected ledger id |
| `LedgerOwnership` | `core/data/LedgerOwnership.kt` | personal ledger id re-key |
| `InviteBanner` | `feature/home/components/InviteBanner.kt` | Home banner for the first pending invite |

### Ownership and the personal ledger id

- **`ActiveLedgerStore`:** `active_ledger_id` in the `active_ledger` file, exposed as a `StateFlow`, default `local-personal`. `LedgerStore` reads it on every query, so every tab redraws when it changes.
- **`LedgerOwnership.adopt(uid)`** re-keys `local-personal` to the uid. It is called after an account sign-in (`SignInViewModel.postUnlock`) and when sync is enabled. It:
  1. changes `ledgers.id` and `owner_uid` to the uid,
  2. moves `ledger_id` in `ledger_members`, `categories`, `entries`, `recurring`, `budgets`, `settlements`,
  3. marks every row of those tables dirty (`local_rev` + 1),
  4. deletes the old ledger's `sync_state`,
  5. updates the active selection if it pointed at the old id.
- **`LedgerOwnership.rebind(oldUid, newUid)`** does the same from the old uid to the new uid (recreated account, [auth.md](auth.md)).
- **Safety:** re-keying refuses when the target id already exists, so two ledgers are never silently merged.
- **When it doesn't run:** a passcode or fingerprint unlock, or a remembered-session unlock at launch, does not adopt. On a fresh install the personal ledger row is created lazily as `local-personal` at the first write and stays that way until the next account sign-in or sync enable.

### Switch Ledger sheet (V0)

- **When shown:** when the `ledger_switcher_fullscreen_v1` feature toggle is off.
- **Pill:** `LedgerSwitcherPill` in the top bar shows the active ledger.
- **Header:** `LedgerBadgeArt` beside the Title Case title "Switch Ledger" and the subtitle "Choose where new transactions go".
- **Three sections, always shown:** Personal, Shared, Trips. Each row shows emoji, name, member summary ("Only you" or a member count) and a check mark on the active ledger. Archived ledgers are listed (`allLedgers()` doesn't filter `archived`).
  - **Personal:** the personal row plus the note "Your private ledger. It can't be shared."
  - **Shared, empty:** an education card (`SharedLedgerArt`, "Share a Ledger", body about household sharing and cloud sync) that holds the "New shared ledger" action.
  - **Trips, empty:** an education card (`TripLedgerArt`, "Track a Trip", body about dates, participants, budget, splits and settle-up) that holds the "New trip" action.
  - **Non-empty section:** the rows, then the same create action below them (one placement per section).
- **Sync off:** both create actions are disabled and show `collab_sync_required_hint`.
- **Row menu** (`LedgerRow`; `isOwner = isLedgerOwner(ledger, currentUid)`):

| Ledger | Owner sees | Non-owner sees |
|---|---|---|
| Personal | **Edit** | no menu |
| Shared | **Edit**, **Delete** | **Details**, **Leave** |
| Trip | **Edit**, **Delete** | **Details**, **Leave** |

- **Edit / Details routing** (`MainRoute`): a trip is selected first and then `openTripDetails()` runs (`selectLedger()` closes Trip details, so the order matters); a personal or shared ledger opens `openLedgerDetails(ledger.id)` without switching the active ledger.
- **Removed menu items:** "Trip details" and "Add member" (Trip details stays reachable from trip Home; members are managed on the details screens). The old `EditLedgerDialog` is gone.
- **Delete / Leave** open `ConfirmLedgerDialog`, then `deleteLedger` or `leave`.
- **Fallback:** when sync finds you were removed from the active ledger, the controller selects your personal ledger. Leaving from Trip details also selects the personal ledger.
- **Ownership check quirk:** `isOwner = ownerUid.isBlank() || ownerUid == currentUid`. A blank owner (unadopted `local-personal`, a lazily seeded ledger) is treated as yours, which is right for the personal ledger but would also show owner actions on any row that arrived without an owner.

### Switch Ledger V1 (full screen)

- **When shown:** when the `ledger_switcher_fullscreen_v1` feature toggle is on (the default; Settings → Developer Settings → App Toggles). The pill opens V1 as a full-screen page (like Ledger Details / Trip details) instead of the sheet.
- **Top bar:** back arrow, title "Ledgers".
- **Personal section:** title "Personal" with a "Learn more" text button, an explanation ("Your default ledger. Only you can see it, and it works offline."), and the personal ledger card. A full-width divider separates it from the tabs below.
- **Tabs:** "Shared (N)" and "Trips (N)" with count badges, each with an icon (Person / Calendar).
- **Shared / Trips tab content:** an explanation line, a "Learn more" text button, the ledger cards (or an empty state card with art, title, 3 benefit bullets and a "Learn more" button).
- **Ledger cards:** emoji tile, name, one meta line (role · members, or trip dates · currency), Archived badge, "✓ In use" pill, ⋯ menu (same items and rules as the sheet).
- **Bottom action bar:** pinned, one primary button ("New shared ledger" or "New trip" depending on the selected tab). The button stays enabled; when tapped while signed out or sync is off, it shows a warning dialog instead of creating. The dialog explains the requirement ("Shared ledgers and trips need an online account" when signed out, "…need Online sync" when sync is off) and offers "Learn more" (opens the guide at the matching page: 1 for Shared, 2 for Trip) and "Cancel". When signed in and sync is off, the dialog also shows "Enable sync" (same first-sync merge path as the sync-required dialog).
- **Learn more:** opens the info pager at the correct initial page (0 Personal, 1 Shared, 2 Trip).
- **Info pager:** `ModalBottomSheet` with a `HorizontalPager` of 3 pages, page dots, and a "Continue" or "Done" button. Each page has an art illustration (canvas-drawn like the switcher screen), title, 1-line summary, and 3 short bullets. Content from `ledger_info_*` strings. When signed out, the Shared and Trip pages show "Sign in to sync" instead of "Enable sync"; tapping it calls `LocalSignOut`, which locks the app and returns to the sign-in screen.
- **Behaviour:** identical to the sheet (select, Edit/Delete for owners, Details/Leave for members, same confirm dialogs reused through `LedgerActionDialogs`). Selecting a ledger / create / details call `onBack()` to close V1, like the sheet dismisses.
- **Back:** closes V1 and stays on the current tab (doesn't leave the app).
- **Layout:** content max 720dp wide on tablets, like other full-screen pages.
- **Pill placeholder:** while `activeLedger == null` (the first load), `MainScaffold` shows a pill-shaped loading placeholder (same size as `LedgerSwitcherPill`, no text, not clickable, testTag `ledger_pill_placeholder`) in the TopAppBar title slot instead of the app name. This keeps the left slot always occupied by the switcher UI.

### Ledger Details screen

- **Navigation:** SavedStateHandle key `ledgerDetails` holds the ledger id; `back()` closes it before anything else; `navigate(tab)` clears it. `resolveDetailsLedger(id, ledgers)` returns null for a missing id, a ledger that is gone, or a trip. `MainRoute` calls `closeLedgerDetails()` when `shouldCloseDetails(id, ledgers, loaded)` is true; it waits for the ledger list to load, so a page restored after process death isn't dropped.
- **Details card:** emoji avatar, name, type (Personal or Shared), owner. Owners get an inline name and emoji edit (`onSave` → `collaborationViewModel.editLedger`).
  - **Personal only:** a "Linked account" row (testTag `ledger_details_account`) below Owner, showing the masked email and a second line with the sync status without the email (e.g. "Synced 2 minutes ago", "Online sync is off", "Sign in to sync"). This is S3 from [auth.md](auth.md#which-account-is-my-personal-ledger-linked-to).
  - **Personal only:** the "can't be shared" note.
- **Members card (shared only):** member rows with status, pending invites, "Invite member" for owners (`AddParticipantDialog` → `invite`), remove for owners (never the OWNER row).
- **Manage card:** Delete (owner, shared) or Leave (non-owner), each with a confirm dialog.
- **Read-only for non-owners:** no edit, no invite, no remove, no delete; details, members and Leave are shown. Trip Details applies the same rule through its own `isOwner`.

### Invites and membership

```mermaid
sequenceDiagram
    participant A as Owner device
    participant FS as Firestore
    participant B as Invitee device
    A->>FS: batch create ledgers/L and members/m0 for the owner
    A->>FS: batch create invites/L_bob and members/m1 INVITED
    Note over A: no local m1 row until A pulls members
    Note over B: Bob signed in, email verified
    B->>FS: snapshot listener on invites for his email, PENDING
    FS-->>B: invite to L, realtime
    Note over B: Home banner shows the first pending invite
    B->>FS: one batch, ledger memberUids plus B and roles.B
    B->>FS: same batch, members/m1 uid B and ACTIVE
    B->>FS: same batch, invite ACCEPTED
    B->>B: seed L locally, clean, updated_at 0
    B->>B: enable sync if off, then schedule a sync
    B->>FS: next sync pulls all of L
    Note over A: A learns of the join on its next pull of members
```

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
stateDiagram-v2
    [*] --> INVITED: owner invites by email
    INVITED --> ACTIVE: invitee accepts, uid filled in
    INVITED --> REMOVED: owner removes, invite deleted
    ACTIVE --> REMOVED: owner removes, uid out of memberUids
    ACTIVE --> LeftLocally: member leaves
    LeftLocally --> [*]: local copy deleted, row stays ACTIVE remotely
    REMOVED --> [*]
```

- **Removing an INVITED member** (blank uid): one batch sets the member row REMOVED and deletes the pending invite; then the local row is set REMOVED (clean).
- **Removing an ACTIVE member:** `arrayRemove` on `memberUids`, delete `roles.<uid>`, member row REMOVED. The removed person's next sync is denied, the membership check confirms it, and their local copy is purged ([sync.md](sync.md#error-handling)).
- **Declined invites** stay as `DECLINED`. Re-inviting the same email fails (L13).
- **Invite banner:** `MainRoute` shows only the **first** pending invite on Home (personal, shared and trip Home). Unverified email accounts see the verify-email banner instead. The listener is retried with exponential backoff (2 s doubling, capped at 60 s) by `CollaborationViewModel.pendingInvites`; a rules denial reads as "no invites".

### Edit, delete and leave

- **Edit** (`editLedger`, `editTrip`): local-first, owner check against the local `owner_uid` (blank counts as owner), then a scheduled sync. The ledger document push needs `isOwner` on the server.
- **Delete** (`deleteLedger`): owner and type come from the local row, so a ledger whose create never reached Firestore can still be removed. Remote delete only if the document exists and is owned. Then a hard delete of every local row and its `sync_state`. Other members find out on their next sync (denied, then purged), unless they have unsynced changes, in which case they keep an error (`Cannot access ledger with unsynced changes`) until they discard or the data is lost.
- **Leave** (`leave`): owner can't leave. Removes self from `memberUids`/`roles` on the server, then deletes the local ledger through `deleteLocalLedger` (every row with `entry_splits`, `sync_state` and quarantine entries; the same helper `deleteLedger` uses).

### Ledger lifecycle

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
stateDiagram-v2
    [*] --> LocalOnly: migration or first write seeds local-personal
    LocalOnly --> Adopted: account sign-in or enable sync, id becomes uid
    Adopted --> Synced: first push accepted
    [*] --> Created: createLedger SHARED or TRIP, online
    [*] --> Discovered: found by discovery or invite accept
    Created --> Synced
    Discovered --> Synced: first pull
    Synced --> Synced: edits pushed and pulled
    Synced --> Archived: owner archives a trip
    Archived --> Synced: owner unarchives
    Synced --> Deleted: owner deletes, ledger doc removed
    Synced --> Purged: member removed or leaves
    Deleted --> Purged: other members denied on next sync
    Purged --> [*]
```

### Invariants

- The UI always works on the active ledger; Ledger Details is the only screen that shows another ledger, and it never switches the active one.
- Personal ledgers are never shared, deleted, archived or invited to.
- Re-keying (`adopt`, `rebind`) never overwrites an existing ledger id.
- Member ids, not uids, are what payers, splits and settlements reference.

### Tests

- Unit: `LedgerNavigationTest` (`ledgerDetails` key, `back()` order, routing helpers), `LedgerOwnershipTest`, `CollaborationServiceTest`, `ParticipantNameTest`, `LedgerDiscoveryTest`, `TitleCaseStringsTest`.
- Instrumented: `LedgerSwitcherSheetTest` (three sections, education cards, owner and member menus), `LedgerDetailsScreenTest` (owner and read-only modes), `LedgerFlowTest`.

### Known limitations

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R9** | Medium | New participants don't appear on the owner's device until the next pull; invite, create, remove and leave never schedule a sync. | `FirestoreCollaborationService.invite` and friends | Insert the INVITED member row locally (clean) and schedule a sync. |
| **R11** | Fixed | `leave` now deletes `sync_state`, `entry_splits` and quarantine entries with the ledger (`deleteLocalLedger`, `LocalLedgerRemovalTest`). | `leave` | None. |
| **R12** | Low | Re-invite after decline or leave is denied by the rules (L13). | `invite`, invites update rule | Delete and recreate the invite, or allow owner DECLINED/ACCEPTED to PENDING. |
| **R15** | Low | Server leftovers after delete, leave and rebind (L10). | collaboration service | Admin clean-up or recursive client delete. |

Tests that would pin these: `invite` makes the member visible locally (R9); re-invite after decline in `rules.test.js` (L13).
