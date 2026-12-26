# Firestore Security Rules Tests

This directory contains unit tests for WalletIQ's Firestore security rules.

## Prerequisites

1. Install Node.js (v18 or later)
2. Install Firebase CLI globally:
   ```bash
   npm install -g firebase-tools
   ```

## Setup

1. Install dependencies:
   ```bash
   cd firestore-tests
   npm install
   ```

2. Start the Firestore emulator (from the project root):
   ```bash
   firebase emulators:start --only firestore
   ```
   
   The emulator will run on `localhost:8080`.

## Running Tests

With the emulator running, in a separate terminal:

```bash
cd firestore-tests
npm test
```

## Test Coverage

The tests verify:

- **Personal ledgers:** uid-as-id enforcement, single-member restriction, privacy
- **Shared ledgers:** UUID requirement, invite-based joining, member management
- **Ledger sub-collections:** member-only read/write access
- **Trip isolation:** members can only access ledgers they belong to
- **Server timestamp enforcement:** all writes must include serverUpdatedAt

## Deploying Rules

**IMPORTANT:** Rules deployment is a production action. Only deploy after:
1. All tests pass
2. Explicit user confirmation

Deploy with:
```bash
firebase deploy --only firestore:rules
```

The user must confirm the Firebase project target before deployment.
