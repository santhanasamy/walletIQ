# Trips

Part of the [Wallet@Ease design](README.md). Related: [ledgers.md](ledgers.md) (a trip is a `TRIP` ledger), [sync.md](sync.md), [budgets_categories.md](budgets_categories.md).

## HLD

### Purpose

A trip is its own ledger with dates, a currency, participants, a payer per expense, five split modes, balances, settle-up, a trip-wide budget and a Trip details page. Participants can be invited people who haven't joined yet, because everything references the **member id**, never the uid.

| Concept | Storage |
|---|---|
| Trip | `ledgers` row, `type = TRIP`, `start_date`, `end_date`, `currency`, `archived` |
| Participant | `ledger_members` row. Its `id` (the member id) is what payers, splits and settlements reference, **never the uid**, so an INVITED person can pay or share at once. |
| Expense | `entries` row with `paid_by_member_id` and `split_mode` |
| Shares | `entry_splits` (`member_id`, `share_cents`, `share_weight`), embedded in the entry's sync payload |
| Settle-up | `settlements` row (`from_member_id`, `to_member_id`, `cents`, `date`, `note`), soft-deletable |
| Trip budget | `budgets` row with `category_id = 'trip:total'` (UI pseudo-category `TRIP_TOTAL_BUDGET = "__TRIP_TOTAL__"`) |

### Flow: balances and suggested transfers

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph IN["INPUT"]
        direction TB
        I1["`**Entries**
        cents and payer member`"]
        I2["`**Splits**
        share_cents per member`"]
        I3["`**Settlements**
        from, to, cents`"]
        I1 --> I2
        I2 --> I3
    end
    subgraph NET["NET BALANCE"]
        direction TB
        N1["`**Plus paid**
        payer gets the entry amount`"]
        N2["`**Minus share**
        each member loses its share`"]
        N3["`**Settlements**
        payer plus, receiver minus`"]
        N1 --> N2
        N2 --> N3
    end
    subgraph SIMP["SIMPLIFY"]
        direction TB
        P1["`**Largest creditor**
        most positive balance`"]
        P2["`**Largest debtor**
        most negative balance`"]
        P3["`**Transfer the smaller**
        repeat until zero`"]
        P1 --> P2
        P2 --> P3
    end
    subgraph OUT["OUTPUT"]
        direction TB
        O1["`**TripBalances**
        net per member and transfers`"]
        O2["`**Settle up**
        prefilled settlement`"]
        O1 --> O2
    end
    IN --> NET
    NET --> SIMP
    SIMP --> OUT
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class I1,I2,I3 inp
    class N1,N2,N3,P1,P2,P3 calc
    class O1,O2 out
    style IN stroke:#1565c0
    style NET stroke:#616161
    style SIMP stroke:#616161
    style OUT stroke:#e65100
```

### Screens

| Screen | File | Behaviour |
|---|---|---|
| **New trip** | `feature/trips/NewTripFlow.kt` `NewTripDialog` | Name, icon (`TripIconPicker`), dates, currency, optional participants (email plus optional name, `ParticipantFields`). `CollaborationViewModel.createTrip` runs `createLedger(TRIP)` then `invite(EDITOR)` per participant; failed invites are counted and shown as a plural snackbar. The new trip becomes active. Disabled while sync is off. |
| **Trip Home** | `feature/home/TripHomeScreen.kt`, `feature/trips/TripHomeSection.kt` | `TripHeaderCard` (dates, total, your balance, opens details), `TripBalancesCard` (who owes whom, Settle up hidden when archived), archived notice. The invite banner or the verify-email banner shows on trip Home too. |
| **Trip details** | `feature/trips/TripDetailsScreen.kt` | Full-screen page: details card (owner edit, `TripEditDialog` with `TripIconPicker` and date pickers; `validateTripEdit`), whole-trip summary (`tripSummary`), budget card (`trip:total`), participants (add with name, rename, remove; status chips), balances and settle up, actions (archive or unarchive, delete for the owner, leave for members). Opened from the Switch Ledger row menu (**Edit** for the owner, **Details** for a member; the trip is selected first) or the Home header. |
| **Entry editor** | `feature/transactioneditor/TripSplitSection.kt`, `EditorViewModel` | Trip ledgers add **Paid by** chips and a **Split** section with live validation. The default payer is the current user's member row (`tripMembers.find { it.uid == currentUserUid }`). Amount inputs show the currency symbol prefix once typed ([budgets_categories.md](budgets_categories.md#money-format)). |
| **Transactions** | `feature/trips/TripSplitSummary.kt` | Row subtitle "Paid by X · split N ways" and your share. The range filter defaults to **All Time** while a trip is active. |
| **Reports** | `feature/reports/components/TripPersonReport.kt` | Per-person paid and share for trips. |
| **Budget** | `feature/budget/BudgetScreen.kt` | Trip budget or the empty state "Set a trip budget". |
| **Settle up** | `feature/trips/SettleUpDialog.kt` | Pre-filled from the suggested transfers; `LedgerViewModel.saveSettlement` writes a `settlements` row. |

<img src="../images/new_trip.png" alt="New trip" width="30%">

*New trip dialog, first step: trip name, icon, dates and currency*

<img src="../images/trip_home.png" alt="Trip Home" width="30%">

*Trip ledger Home showing balances and who owes whom*

<img src="../images/trip_details.png" alt="Trip details" width="30%">

*Trip details page with the details card, trip summary, per-person paid and share, and the trip budget card*

<img src="../images/settle_up.png" alt="Settle up" width="30%">

*Settle up dialog pre-filled with a suggested transfer*

## LLD

### Repository API

`LedgerRepository`: `saveTripEntry(entry, paidByMemberId, splits, acceptDuplicate)`, `getEntrySplits`, `saveSettlement`, `deleteSettlement`, flows `tripMembers`, `tripBalances`, `tripEntrySplits`, `tripSummary`, `tripSettlements`, and `tripSpentByPerson` / `tripPaidByPerson`. All flows are Room invalidation flows combined with the active ledger id.

### Split rules (`core/model/trip/SplitRules.kt`)

| Mode | Input | Validation | Rounding |
|---|---|---|---|
| `NONE` | none | personal expense in a trip | n/a |
| `EQUAL` | selected participants | at least one participant, amount above 0 | `total / n` each; the remainder cents go one each to the first members in ascending **member id** order |
| `EXACT` | cents per person | sum must equal the amount (`ExactSumMismatch`) | none |
| `PERCENT` | whole percent per person | each 0 to 100, total exactly 100 (`PercentSumInvalid`) | floor per person, remainder in member id order |
| `SHARES` | weights such as 2:1:1 | every weight at least 1 (`InvalidWeight`) | floor per person, remainder in member id order |

- Every share is integer cents and the shares always add up to the amount. `RoomLedgerRepository.saveTripEntry` also requires `splits.sum == entry.cents`, a non-blank payer and at least one split.
- **Plan vs code:** the plan said leftovers follow the members' sort order. The code sorts by member id (a UUID): deterministic on every device, but looks arbitrary to users.
- **Split mode is inferred, not stored from the UI (R10).** `saveTripEntry` derives `split_mode` from the shares: all weights 0 and equal shares means EQUAL; weights summing to 100 means PERCENT; any weights means SHARES; otherwise EXACT. So an equal split with leftover cents (34, 33, 33) is stored as **EXACT**, and a SHARES split whose weights happen to sum to 100 is stored as **PERCENT**. Re-opening the editor shows the wrong mode.

### Balances (`core/model/trip/Balances.kt`)

- **Formula:** `net(m) = Σ paid by m − Σ m's shares + Σ settlements m paid − Σ settlements m received`. Positive means the member is owed money.
- **Simplify:** greedy, largest creditor against largest debtor, at most n − 1 transfers.
- **Input:** `LedgerStore.entriesWithSplits()` returns every live entry of the trip, **income included**, and `settlements()` every live settlement. Members include INVITED and REMOVED rows.
- **Income (R4):** `calculateNetBalances` ignores `income`. A refund (income) entry with a payer is treated like an expense, so the "payer" is credited instead of debited. The plan said income should count as a negative expense. `tripSummary` (whole-trip totals) uses the `...ExpenseOnly` queries and excludes income, so the summary and the balances disagree when a trip has income.
- **Payer without splits (R8):** an entry with a payer but no splits shifts the totals away from zero. The editor prevents it, but synced data from another client could contain it.

### Trip details rules

- **Trip icon:** there is no free-text emoji field. `feature/trips/TripIconPicker.kt` shows the current icon in a circle; tapping it opens a grid of travel emoji plus a "Use first letter" choice. A blank choice means auto: `tripDefaultIcon(name)` takes the first grapheme of the trimmed name (via `BreakIterator`), uppercases a single letter or digit, and falls back to `T` for a blank name. On save, a blank icon is stored as that derived value. `validateTripEdit` no longer requires an emoji.
- **Archived trips:** Home hides Settle up and shows a notice. Archive is not enforced by the repository or the rules (L17).
- **Participant names:** `memberDisplayName(name, email)` falls back to the part of the email before `@`. On accept, the owner's chosen name wins, then the invitee's profile name, then the email prefix.
- **Owner-only actions** (`TripDetailsScreen`): editing the trip (`canEdit = isOwner && !archived`), adding and removing participants, archive and delete. Any member may rename their own row (owners rename anyone); owners and EDITORs may set the trip budget while it isn't archived. Members see the details, balances and Leave.
- **Recurring in trips:** nothing hides recurring rules for trip ledgers. **Plan vs code:** the trip plan hid recurring in trips for v1.
- **Trip categories:** every trip gets the full built-in catalog. **Plan vs code:** the plan wanted a `tripPreset`.
- **VIEWER:** the UI always invites as EDITOR.

### Trip sync

- A trip syncs like any ledger: the ledger document, members, entries with embedded splits, settlements and `budgets/trip:total`.
- Splits reference member ids, so they are valid on every device as soon as the member rows are pulled. Until then, the editor on another device can't show the names (R9).
- An entry and its splits are replaced together on pull, so a split edit on one device and an amount edit on another resolve to one whole version (LWW).
- Removing a participant who already has splits or settlements leaves those rows pointing at a REMOVED member. Balances still count them.
- Backups (format 11) don't carry members, splits, payers, settlements or the trip budget ([backup_restore.md](backup_restore.md)).

### Invariants

- Shares are integer cents and always sum to the entry amount.
- Payers, splits and settlements reference member ids, never uids.
- `trip:total` is a reserved budget id; no category row has it.

### Tests

- Unit: `SplitRulesTest`, `BalancesTest`, `TripRepositoryTest`, `TripValidationTest`, `TripDefaultIconTest` (in `app/src/test/java/com/sparkwave/walletatease/trip/`), `TripAggregationTest`, `EditorTripSplitTest`, `ParticipantNameTest`, `CollaborationViewModelTripTest`, `TripSyncTest`.

### Known limitations

| # | Severity | Risk | Where | Suggested fix |
|---|---|---|---|---|
| **R4** | Medium | Income is treated as an expense in trip balances; summary and balances disagree. | `Balances.calculateNetBalances` | Subtract income from the payer's credit, or exclude it consistently. |
| **R8** | Low | Payer without splits breaks the zero-sum. | `Balances` | Ignore or flag such entries. |
| **R10** | Low | Split mode is inferred from shares, so EQUAL with leftover cents becomes EXACT and SHARES summing to 100 becomes PERCENT. | `RoomLedgerRepository.saveTripEntry` | Pass the chosen `SplitMode` through. |

Tests that would pin these: a refund in `BalancesTest` (R4, R8); split mode survives a round trip (R10).
