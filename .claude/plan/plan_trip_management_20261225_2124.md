# Plan: Trip management (shared trip expenses with splits)

- **Created:** 2026-12-25 21:24
- **Status:** Approved 2026-12-25 23:19 (code first, review + test at the end)
- **Order:** Plan 3 of 3. It depends on Plan 2 (`plan_sync_connected_accounts_20261225_2124.md`): ledgers, sync, invites, and schema v12, which already contains the trip tables.

## 1. Why

- **The feature:** a trip whose participants record purchases and expenses, split any expense between them, and see who owes whom.
- **Reuse:** it should feel like the rest of the app, using the same transaction editor, category add/edit and lists.
- **Main rule:** trip participants see **only that trip's data**. Nothing else of anyone's syncs to them.

## 2. Decisions (user)

| Topic | Decision |
|---|---|
| Participants | Each one has a WalletIQ account, or an email address they'll use to create one (Google or email/password) |
| Data boundary | Only trip data is shared. A trip is its own ledger (`type = TRIP`) with its own member list, enforced by the Firestore rules from Plan 2 §5.5. |
| UX | Reuse the existing transaction and category UI |

## 3. Goals, non-goals, anti-goals

**Goals**
- **Trip setup:** create a trip (name, emoji, dates, currency) and add participants by email.
- **Adding expenses:** record who paid and how it's split:
  - **Equally** among the selected people.
  - **Exact amounts** per person.
  - **Percentages.**
  - **Shares** (weights), e.g. 2:1:1.
- **Balances:** each person's balance (paid − owed), a "who owes whom" list with the fewest transfers, and **Settle up** to record payments.
- **Lifecycle:** trips can be archived, which makes them read-only. They stay listed under *Past trips*.

**Non-goals (v1)**
- Multiple currencies within one trip (one currency per trip).
- Receipt photos.
- Payment integrations.
- Participants without an account or email.
- Automatically copying "my share" into the personal ledger (see open question §9).

**Anti-goals**
- Any personal-ledger row, category or budget becoming visible to a trip participant.
- Balances that don't sum to zero, or cents lost to rounding.
- Someone who was invited but hasn't joined being unable to appear in splits.

## 4. Approaches considered

| # | Approach | Trade-off | Decision |
|---|---|---|---|
| A | **A trip is a ledger** (`TRIP`). It reuses the v12 tables (`entries` + `entry_splits`, `ledger_members`, `settlements`), the switcher, sync and invites. | Almost no new infrastructure. The isolation comes from the existing per-ledger rules. | **Recommended** |
| B | Trip tables separate from ledgers (`trips`, `trip_expenses`) | Sharper separation, but a second sync path, duplicated editors and duplicated rules. | Rejected |
| C | Trip expenses tagged inside the personal ledger, with only those rows shared | It breaks the "only trip data" boundary at the document level. The rules can't safely filter rows inside one ledger. | Rejected |

## 5. HLD

### 5.1 Participants

- **Members:** each one is a row in `ledger_members` with its own `id`, the **participant id**.
  - **Invited:** `uid = null`, `status = INVITED`, and `email_lower` is set.
  - **On accepting:** `uid` is filled in and `status = ACTIVE`. This uses the Plan 2 invite flow with a verified email.
  - **No duplicate participant.** The invite document carries this `memberId`, so the invitee updates the existing row instead of creating a new one (Plan 2 §5.5).
- **Splits and payers reference `member_id`, never `uid`.** That lets someone who hasn't joined yet still be the payer or part of a split right away.
- **Who manages members:** the organizer (`OWNER`) can add and remove participants. Removing someone who appears in an expense or settlement isn't allowed. They're marked `status = LEFT` and stay in the history.
- **Display name:** taken from their profile once they've joined, otherwise from the part of the email before the `@`.

### 5.2 Split engine (pure Kotlin, `core/model/trip/SplitRules.kt`)

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph IN["INPUT"]
        direction TB
        I1["`**Amount**
        integer cents`"]
        I2["`**Mode**
        EQUAL, EXACT, PERCENT, SHARES`"]
        I3["`**Participants**
        member ids + values`"]
        I1 --> I2
        I2 --> I3
    end
    subgraph CALC["SPLIT"]
        direction TB
        C1["`**Base shares**
        floor of each portion`"]
        C2["`**Remainder cents**
        one each, by member sort order`"]
        C3["`**Validate**
        sum equals amount`"]
        C1 --> C2
        C2 --> C3
    end
    subgraph BAL["BALANCES"]
        direction TB
        B1["`**Net per member**
        paid minus owed plus settlements`"]
        B2["`**Simplify debts**
        greedy largest creditor and debtor`"]
        B1 --> B2
    end
    subgraph OUT["OUTPUT"]
        direction TB
        O1["`**Who owes whom**
        fewest transfers`"]
        O2["`**Settle up**
        writes a settlement row`"]
        O1 --> O2
    end
    IN --> CALC
    CALC --> BAL
    BAL --> OUT
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class I1,I2,I3 inp
    class C1,C2,C3,B1,B2 calc
    class O1,O2 out
    style IN stroke:#1565c0
    style CALC stroke:#616161
    style BAL stroke:#616161
    style OUT stroke:#e65100
```

**Rules:**
- **Sums always match.** All splits are integer cents, and their total always equals the amount. Leftover cents go one at a time, in member sort order, so every device computes the same result.
- **Validation:**
  - EXACT: the amounts must add up to the total. The UI shows the difference live ("₹40 left to assign").
  - PERCENT: the percentages must add up to 100.
  - SHARES: every weight must be at least 1.
- **Balances:** `net(m) = Σ paid by m − Σ m's share + Σ settlements m paid − Σ settlements m received`. The nets always sum to 0, and a property test checks this.
- **Simplifying debts:** the greedy algorithm repeatedly matches the largest creditor with the largest debtor, which produces at most n − 1 transfers.
- **Income entries** in trips (e.g. a refund) count as negative expenses and are split the same way.

### 5.3 Data (already in schema v12 from Plan 2)

| Table | Trip use |
|---|---|
| `ledgers` | `type = TRIP`, `start_date`, `end_date`, `currency`, `archived` |
| `ledger_members` | The participants (§5.1) |
| `categories` | Each trip has its own set, seeded from a trip preset in `categories.json` (new `"tripPreset"` key: Food, Transport, Stay, Activities, Shopping, Other). Edited with the same category editor. |
| `entries` | `paid_by_member_id` and `split_mode` |
| `entry_splits` | `member_id`, `share_cents`, `share_weight` (for SHARES/PERCENT), embedded in the entry document when synced |
| `settlements` | Settle-up payments between members |

- **Schema version:** if Plan 2 shipped these exactly as designed, **no schema version bump is needed**. If anything is missing, a small v13 migration is added.
- **Recurring and budgets in trips:** recurring rules are hidden in trip ledgers in v1. A trip budget (one total, plus optional per-category limits through the existing `budgets` table) is supported.

### 5.4 UI

The active ledger decides how the app behaves. When it's a trip:

| Tab | In a trip |
|---|---|
| **Home** | Trip summary card (dates, total spent, *your* balance: "You're owed ₹1,250" / "You owe ₹300"), a "Who owes whom" list, a **Settle up** button, recent expenses |
| **Transactions** | The same list. Each row also shows "Paid by Asha · split 4 ways" and your share. |
| **Calendar** | The same view (spending by day across the trip dates) |
| **Reports** | The same views, plus *spending by person* and *by category* |
| **Budget** | The trip budget, if one is set. Otherwise an empty state offering "Set a trip budget". |

**Entry editor** (the existing full-screen editor, `feature/transactioneditor/`). Trip ledgers add one section below the amount:
- **Paid by:** a single-select row of participant chips, defaulting to "You".
- **Split:** a segmented control (Equal · Exact · % · Shares), then one row per participant with a checkbox and a value field. Values fill in live, and there's a validation line at the bottom.

**Trip settings**, opened from the switcher row's "⋯" or from Settings → Trips:
- Name, emoji, dates and currency.
- **Participants:** invite by email (with Pending / Joined chips) and remove.
- Archive trip, and Delete trip (owner only, and only when there are no other members' expenses, or after confirming).

**Creating a trip:** "+ New trip" in the switcher sheet starts a 2-step flow:
1. Name, emoji, dates and currency.
2. Add participants by email (this step can be skipped).

The new trip becomes the active ledger right away.

**Settle up:** choose who pays whom (pre-filled from the suggested transfers), the amount and a date. This writes a `settlements` row.

**All strings** go in `strings.xml` (`trip_*`) and use plurals ("split %1$d ways").

## 6. LLD

| Area | Location | Notes |
|---|---|---|
| Split / balance rules | `core/model/trip/SplitRules.kt`, `core/model/trip/Balances.kt` | Pure functions with exhaustive unit tests and property tests |
| Repository | `LedgerRepository` | `saveTripEntry(entry, payer, splits)` (or extend `save`, builder's call), `settle(...)`, plus `balances` and `members` flows |
| Collaboration | `CollaborationService` (Plan 2) | `createLedger(TRIP, …)` and `invite`, reused as-is |
| Sync | `EntriesTable` (Plan 2) | Embeds the splits array in the entry. Add `SettlementsTable` if it isn't already shipped. |
| Rules | `firestore.rules` | No new rules. `TRIP` ledgers use the generic member rule. Add an emulator test: a trip member is denied on the organizer's personal ledger. |
| UI | `feature/trips/` (new): `TripHomeSection`, `SettleUpScreen`, `TripSettingsScreen`, `NewTripFlow`, `SplitEditor` | Screens take plain values and callbacks (project convention). Previews go at the bottom of each file. |
| Catalog | `assets/categories.json` | Add `tripPreset`. The names are persisted keys and are never localised. |

## 7. Tests

- **Unit:**
  - split modes, rounding and remainder distribution
  - validation failures
  - balances sum to zero (property test)
  - debt simplification is optimal on known cases and produces at most n − 1 transfers
  - settlement effects
  - an invited member can be in splits
  - a removed member with history becomes `LEFT`
- **Engine with `FakeSyncAdapter`:** an entry and its splits sync atomically; a participant's device receives only the trip ledger.
- **Rules (emulator):** isolation tests, as in §6.
- **Instrumented:**
  - the split editor's live validation
  - the new-trip flow
  - settle up
  - Home in trip mode
- **Manual:** 3 accounts on 2 emulators plus 1 device. Run a trip, split and settle up, and confirm nobody sees anyone's personal ledger.

## 8. Documentation deliverables

1. **`.claude/skills/walletiq-trips/SKILL.md`:**
   - trip = ledger, participants and member ids
   - split modes and rounding, the balance formula and debt simplification
   - the UI surfaces, and the isolation guarantees with the tests that pin them
2. **`docs/architecture/README.md`:** add the Trips section.
3. **`walletiq-data-model` skill:** note how trips use the tables.
4. **`CLAUDE.md`:** add a pointer to the trips skill.

## 9. Open questions (user's call, can be answered before Plan 3 starts)

- **When a participant leaves or is removed, do they keep read-only access to the trip's history?**
  - **Default:** no. They're taken out of `memberUids`, which removes their access and deletes their local copy. The history still shows their name, because the member row stays with `status = LEFT`.
  - **The alternative:** keep them as read-only viewers. That needs the reserved `VIEWER` role and a rule that allows reads but not writes.

- **Should a trip expense also show up in your personal ledger as "your share"?** For example, Personal → Travel, ₹1,250 "Goa trip (your share)".
  - **Default:** not in v1. Trips stay fully separate.
  - **If wanted later:** a one-way local copy that is never synced to the trip, so the boundary holds.

## 10. Tasks (subagent-driven, a reviewer after each)

1. `SplitRules` and `Balances`, with tests.
2. Repository: trip entry save, settlements, the balances and members flows, with tests.
3. Sync: splits embedded in entries and `SettlementsTable`, with fake-adapter tests and rules emulator tests.
4. The new-trip flow and trip settings (participants, invites).
5. Entry editor: the Paid by and Split sections.
6. Home in trip mode, Settle up, the Reports by-person view, the trip budget.
7. Instrumented tests, then the docs and skills, then a whole-branch review and the full build and test run.
