# Firestore Security Rules Tests

This directory contains unit tests for Wallet@Ease's Firestore security rules (`../firestore.rules`).

## How it works

The tests never touch the real Firebase project. They run against the **local Firestore emulator**, which runs the same rules engine as production. The `@firebase/rules-unit-testing` library loads `firestore.rules` into the emulator, and each test then acts as a chosen user and checks whether a read or write is allowed.

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph S1["RULES : repo root"]
        direction TB
        R1["`**firestore.rules**
        the file under test`"]
    end
    subgraph S2["TEST : jest"]
        direction TB
        T1["`**Seed data**
        rules disabled`"] --> T2["`**Act as a user**
        authenticatedContext`"] --> T3["`**Assert**
        allowed or denied`"]
    end
    subgraph S3["EMULATOR : 127.0.0.1:8080"]
        direction TB
        E1["`**Rules engine**
        same as production`"] --> E2["`**In-memory data**
        per project id`"]
    end
    S1 --> S2
    S2 --> S3

    classDef input fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef test fill:#fff3e0,stroke:#ef6c00,color:#e65100
    classDef emu fill:#eeeeee,stroke:#616161,color:#212121
    class R1 input
    class T1,T2,T3 test
    class E1,E2 emu
    style S1 stroke:#1565c0
    style S2 stroke:#ef6c00
    style S3 stroke:#616161
```

Each test follows three steps:

1. **Seed:** write the "before" state with `testEnv.withSecurityRulesDisabled(...)`, which skips the rules the way an admin would.
2. **Act:** get a client for a user with `testEnv.authenticatedContext('some-uid', { email, email_verified })`, or `unauthenticatedContext()` for a signed-out user, and do the read or write the app would do.
3. **Assert:** `assertSucceeds(promise)` passes only if the rules allow it. `assertFails(promise)` passes only if they deny it.

Some rules need care in tests:

- Writes must set `updatedBy` to the caller's uid and `serverUpdatedAt` to `FieldValue.serverTimestamp()`, because the `stamped()` rule checks them.
- Payloads should match what the app really sends (`core/sync/tables/*Table.kt` and `FirestoreSyncAdapter.push()`). A test that seeds or writes a shape the app never produces can pass while the app fails.

## Prerequisites

1. Node.js v18 or later.
2. Firebase CLI: `npm install -g firebase-tools`.
3. **JDK 25 or later** for the emulator (current firebase-tools refuses older Java). On this machine:
   ```bash
   export JAVA_HOME=/opt/homebrew/opt/openjdk@25
   ```

## Setup

```bash
cd firestore-tests
npm install
```

## Running tests

1. Start the emulator from the project root:
   ```bash
   firebase emulators:start --only firestore
   ```
   It listens on `127.0.0.1:8080` (emulator UI on `localhost:4000`).

2. In a separate terminal:
   ```bash
   cd firestore-tests
   npm test                                     # every *.test.js, including test_sample/
   npm test -- rules.test.js                    # the main suite only
   npm test -- test_sample/test1                       # one folder
   npm test -- -t "owner can change"            # tests whose name matches
   ```

Or start the emulator, run the tests and stop it in one command (fails if port 8080 is already in use):

```bash
firebase emulators:exec --only firestore "cd firestore-tests && npm test"
```

`PERMISSION_DENIED` lines in the output are normal. They're the emulator logging the writes that `assertFails` tests deliberately get denied. Read the `✓` / `✕` lines and the `Tests:` summary instead.

## Layout

| Path | Purpose |
|---|---|
| `rules.test.js` | The main suite, covering every rule area below |
| `test_sample` | Scratch reproductions of specific bugs. Each `test_sample` has a test file and a README explaining the bug. Move a scenario into `rules.test.js` once its fix lands. |
| `test_sample` | The owner "rename member" sync push denied because of `createdAt` (see its README) |

## Test coverage (`rules.test.js`)

- **Personal ledgers:** uid-as-id enforcement, single-member restriction, privacy
- **Shared ledgers:** UUID requirement, invite-based joining, member management
- **Ledger sub-collections:** member-only read/write access
- **Trip isolation:** members can only access ledgers they belong to
- **Server timestamp enforcement:** all writes must include serverUpdatedAt

## Deploying rules

**IMPORTANT:** Deploying rules is a production action. Only deploy after:
1. All tests pass
2. Explicit user confirmation

Deploy with:
```bash
firebase deploy --only firestore:rules
```

The user must confirm the Firebase project target before deployment.
