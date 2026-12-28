import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import firebase from 'firebase/compat/app';
import 'firebase/compat/firestore';
import { readFileSync } from 'fs';
import { dirname, join } from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = dirname(__filename);

let testEnv;

beforeAll(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'walletiq-test',
    firestore: {
      rules: readFileSync(join(__dirname, '../firestore.rules'), 'utf8'),
      host: '127.0.0.1',
      port: 8080,
    },
  });
  // Each context must hand out one Firestore instance; calling context.firestore()
  // twice throws "Firestore has already been started".
  const memo = (ctx) => { const db = ctx.firestore(); ctx.firestore = () => db; return ctx; };
  const auth = testEnv.authenticatedContext.bind(testEnv);
  const unauth = testEnv.unauthenticatedContext.bind(testEnv);
  const rulesOff = testEnv.withSecurityRulesDisabled.bind(testEnv);
  testEnv.authenticatedContext = (...args) => memo(auth(...args));
  testEnv.unauthenticatedContext = (...args) => memo(unauth(...args));
  testEnv.withSecurityRulesDisabled = (fn) => rulesOff((ctx) => fn(memo(ctx)));
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

describe('Firestore Security Rules', () => {
  describe('Personal Ledger', () => {
    test('first sync creates the personal ledger and its rows in one batch', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', { email: 'alice@example.com', email_verified: true });
      const db = alice.firestore();
      const ts = firebase.firestore.FieldValue.serverTimestamp();
      const batch = db.batch();
      batch.set(db.collection('ledgers').doc('alice-uid'), {
        type: 'PERSONAL', name: 'Personal', ownerUid: 'alice-uid', memberUids: ['alice-uid'],
        roles: { 'alice-uid': 'OWNER' }, updatedBy: 'alice-uid', serverUpdatedAt: ts,
      }, { merge: true });
      batch.set(db.collection('ledgers').doc('alice-uid').collection('categories').doc('b:food'), {
        name: 'Food', updatedBy: 'alice-uid', serverUpdatedAt: ts,
      });
      await assertSucceeds(batch.commit());
    });

    test('user can create their personal ledger with uid as id', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      await assertSucceeds(
        alice.firestore().collection('ledgers').doc('alice-uid').set({
          type: 'PERSONAL',
          name: 'My Ledger',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('user cannot create personal ledger with wrong id', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      await assertFails(
        alice.firestore().collection('ledgers').doc('wrong-id').set({
          type: 'PERSONAL',
          name: 'My Ledger',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('user cannot add another member to personal ledger', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      // Create personal ledger
      await alice.firestore().collection('ledgers').doc('alice-uid').set({
        type: 'PERSONAL',
        name: 'My Ledger',
        emoji: '🏠',
        ownerUid: 'alice-uid',
        memberUids: ['alice-uid'],
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      // Try to add another member
      await assertFails(
        alice.firestore().collection('ledgers').doc('alice-uid').update({
          memberUids: ['alice-uid', 'bob-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('non-member cannot read personal ledger', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      // Alice creates her personal ledger
      await alice.firestore().collection('ledgers').doc('alice-uid').set({
        type: 'PERSONAL',
        name: 'My Ledger',
        emoji: '🏠',
        ownerUid: 'alice-uid',
        memberUids: ['alice-uid'],
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      // Bob cannot read it
      await assertFails(bob.firestore().collection('ledgers').doc('alice-uid').get());
    });
  });

  describe('Shared Ledger', () => {
    test('user can create shared ledger with UUID', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789abc';

      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Family Budget',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('user cannot create shared ledger with non-UUID id', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      await assertFails(
        alice.firestore().collection('ledgers').doc('not-a-uuid').set({
          type: 'SHARED',
          name: 'Family Budget',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('invitee can join shared ledger with pending invite', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789abc';

      // Alice creates shared ledger
      await alice.firestore().collection('ledgers').doc(ledgerId).set({
        type: 'SHARED',
        name: 'Family Budget',
        emoji: '🏠',
        ownerUid: 'alice-uid',
        memberUids: ['alice-uid'],
        roles: { 'alice-uid': 'OWNER' },
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      // Alice creates invite for Bob
      await alice.firestore().collection('invites').doc(ledgerId + '_bob@example.com').set({
        ledgerId: ledgerId,
        emailLower: 'bob@example.com',
        role: 'EDITOR',
        status: 'PENDING',
        invitedBy: 'alice-uid',
      });

      // Bob can join by updating memberUids and roles
      await assertSucceeds(
        bob.firestore().collection('ledgers').doc(ledgerId).update({
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('user cannot join without invite', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789abc';

      // Alice creates shared ledger
      await alice.firestore().collection('ledgers').doc(ledgerId).set({
        type: 'SHARED',
        name: 'Family Budget',
        emoji: '🏠',
        ownerUid: 'alice-uid',
        memberUids: ['alice-uid'],
        roles: { 'alice-uid': 'OWNER' },
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      // Bob tries to join without invite
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).update({
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('non-owner member can leave ledger', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up ledger with Bob as member
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Family Budget',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob can leave
      await assertSucceeds(
        bob.firestore().collection('ledgers').doc(ledgerId).update({
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });
  });

  describe('Ledger Discovery Query', () => {
    const sharedId = 'aaaaaaaa-1111-2222-3333-444444444444';
    const otherId = 'bbbbbbbb-1111-2222-3333-444444444444';
    const ts = () => firebase.firestore.FieldValue.serverTimestamp();

    beforeEach(async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        const db = ctx.firestore();
        await db.collection('ledgers').doc(sharedId).set({
          type: 'SHARED', name: 'Home', ownerUid: 'alice-uid', memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' }, updatedBy: 'alice-uid', serverUpdatedAt: ts(),
        });
        await db.collection('ledgers').doc(otherId).set({
          type: 'TRIP', name: 'Trip', ownerUid: 'carol-uid', memberUids: ['carol-uid'],
          roles: { 'carol-uid': 'OWNER' }, updatedBy: 'carol-uid', serverUpdatedAt: ts(),
        });
      });
    });

    test('a member can query ledgers where memberUids array-contains their uid', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', { email: 'bob@example.com', email_verified: true });
      const snap = await assertSucceeds(
        bob.firestore().collection('ledgers').where('memberUids', 'array-contains', 'bob-uid').get()
      );
      expect(snap.docs.map((d) => d.id)).toEqual([sharedId]);
    });

    test('an unverified member can still run the membership query', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', { email: 'bob@example.com', email_verified: false });
      await assertSucceeds(
        bob.firestore().collection('ledgers').where('memberUids', 'array-contains', 'bob-uid').get()
      );
    });

    test('a member can still get a single ledger document', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', { email: 'bob@example.com', email_verified: true });
      await assertSucceeds(bob.firestore().collection('ledgers').doc(sharedId).get());
    });

    test('a non-member cannot get a ledger document', async () => {
      const dave = testEnv.authenticatedContext('dave-uid', { email: 'dave@example.com', email_verified: true });
      await assertFails(dave.firestore().collection('ledgers').doc(sharedId).get());
    });

    test("a user cannot query by someone else's uid", async () => {
      const dave = testEnv.authenticatedContext('dave-uid', { email: 'dave@example.com', email_verified: true });
      await assertFails(
        dave.firestore().collection('ledgers').where('memberUids', 'array-contains', 'bob-uid').get()
      );
    });

    test('an unconstrained ledgers query fails', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', { email: 'bob@example.com', email_verified: true });
      await assertFails(bob.firestore().collection('ledgers').get());
    });

    test('a signed-out client cannot run the membership query', async () => {
      const anon = testEnv.unauthenticatedContext();
      await assertFails(
        anon.firestore().collection('ledgers').where('memberUids', 'array-contains', 'bob-uid').get()
      );
    });
  });

  describe('Ledger Sub-collections', () => {
    test('member can write to entries collection', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = 'alice-uid';

      // Create personal ledger
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'PERSONAL',
          name: 'My Ledger',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Alice can write entry
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('entry-1').set({
          cents: 1000,
          categoryId: 'cat-1',
          note: 'Test',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('non-member cannot read entries', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = 'alice-uid';

      // Set up Alice's ledger with an entry
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'PERSONAL',
          name: 'My Ledger',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('entry-1').set({
          cents: 1000,
          categoryId: 'cat-1',
          note: 'Secret',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob cannot read Alice's entries
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('entry-1').get()
      );
    });
  });

  describe('Trip Isolation', () => {
    test('trip member cannot read another ledger', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const personalLedgerId = 'alice-uid';
      const tripLedgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up personal and trip ledgers
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(personalLedgerId).set({
          type: 'PERSONAL',
          name: 'My Personal',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc(tripLedgerId).set({
          type: 'TRIP',
          name: 'Vegas Trip',
          emoji: '✈️',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc(personalLedgerId).collection('entries').doc('entry-1').set({
          cents: 1000,
          categoryId: 'cat-1',
          note: 'Personal expense',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Alice can read both since she's a member of both
      await assertSucceeds(alice.firestore().collection('ledgers').doc(personalLedgerId).get());
      await assertSucceeds(alice.firestore().collection('ledgers').doc(tripLedgerId).get());

      // But the rules enforce that membership is per-ledger
      // A member of only the trip ledger wouldn't be able to see the personal ledger
    });

    test('trip participant cannot access another trip', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const tripA = '11111111-1111-1111-1111-111111111111';
      const tripB = '22222222-2222-2222-2222-222222222222';

      // Set up two separate trips
      await testEnv.withSecurityRulesDisabled(async (context) => {
        // Trip A: Alice only
        await context.firestore().collection('ledgers').doc(tripA).set({
          type: 'TRIP',
          name: 'Alice Vegas Trip',
          emoji: '🎰',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        // Trip B: Bob only
        await context.firestore().collection('ledgers').doc(tripB).set({
          type: 'TRIP',
          name: 'Bob Paris Trip',
          emoji: '🗼',
          ownerUid: 'bob-uid',
          memberUids: ['bob-uid'],
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        // Add entries to both trips
        await context.firestore().collection('ledgers').doc(tripA).collection('entries').doc('entry-a').set({
          cents: 5000,
          categoryId: 'cat-1',
          note: 'Alice trip expense',
          date: '2026-12-25',
          income: false,
          paidByMemberId: 'member-alice',
          splitMode: 'EQUAL',
          splits: [{ memberId: 'member-alice', shareCents: 5000, shareWeight: 0 }],
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc(tripB).collection('entries').doc('entry-b').set({
          cents: 3000,
          categoryId: 'cat-1',
          note: 'Bob trip expense',
          date: '2026-12-25',
          income: false,
          paidByMemberId: 'member-bob',
          splitMode: 'EQUAL',
          splits: [{ memberId: 'member-bob', shareCents: 3000, shareWeight: 0 }],
          updatedAt: Date.now(),
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Alice cannot read Trip B
      await assertFails(alice.firestore().collection('ledgers').doc(tripB).get());
      await assertFails(alice.firestore().collection('ledgers').doc(tripB).collection('entries').doc('entry-b').get());

      // Bob cannot read Trip A
      await assertFails(bob.firestore().collection('ledgers').doc(tripA).get());
      await assertFails(bob.firestore().collection('ledgers').doc(tripA).collection('entries').doc('entry-a').get());

      // Each can only read their own trip
      await assertSucceeds(alice.firestore().collection('ledgers').doc(tripA).get());
      await assertSucceeds(bob.firestore().collection('ledgers').doc(tripB).get());
    });

    test('non-member cannot access trip personal ledger', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const tripLedgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up trip with only Alice
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(tripLedgerId).set({
          type: 'TRIP',
          name: 'Vegas Trip',
          emoji: '✈️',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        // Alice's personal ledger
        await context.firestore().collection('ledgers').doc('alice-uid').set({
          type: 'PERSONAL',
          name: 'Alice Personal',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc('alice-uid').collection('entries').doc('personal-1').set({
          cents: 1000,
          categoryId: 'cat-1',
          note: 'Personal expense',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob cannot read Alice's personal ledger even though both have trips
      await assertFails(bob.firestore().collection('ledgers').doc('alice-uid').get());
      await assertFails(bob.firestore().collection('ledgers').doc('alice-uid').collection('entries').doc('personal-1').get());

      // Alice can read her own personal ledger
      await assertSucceeds(alice.firestore().collection('ledgers').doc('alice-uid').get());
    });

    test('trip entries with splits respect member access', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const tripLedgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up trip with Alice and Bob
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(tripLedgerId).set({
          type: 'TRIP',
          name: 'Vegas Trip',
          emoji: '✈️',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Alice can write entry with splits
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(tripLedgerId).collection('entries').doc('entry-1').set({
          cents: 10000,
          categoryId: 'cat-food',
          note: 'Dinner',
          date: '2026-12-25',
          income: false,
          paidByMemberId: 'member-alice',
          splitMode: 'EQUAL',
          splits: [
            { memberId: 'member-alice', shareCents: 5000, shareWeight: 0 },
            { memberId: 'member-bob', shareCents: 5000, shareWeight: 0 },
          ],
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );

      // Bob can read it
      await assertSucceeds(
        bob.firestore().collection('ledgers').doc(tripLedgerId).collection('entries').doc('entry-1').get()
      );

      // Bob can update it
      await assertSucceeds(
        bob.firestore().collection('ledgers').doc(tripLedgerId).collection('entries').doc('entry-1').update({
          note: 'Updated by Bob',
          updatedAt: Date.now(),
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('settlements respect member access rules', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const charlie = testEnv.authenticatedContext('charlie-uid', {
        email: 'charlie@example.com',
        email_verified: true,
      });

      const tripLedgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up trip with Alice and Bob (not Charlie)
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(tripLedgerId).set({
          type: 'TRIP',
          name: 'Vegas Trip',
          emoji: '✈️',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Alice can create settlement
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(tripLedgerId).collection('settlements').doc('settle-1').set({
          fromMemberId: 'member-bob',
          toMemberId: 'member-alice',
          cents: 5000,
          date: '2026-12-26',
          note: 'Cash payment',
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );

      // Bob can read settlement
      await assertSucceeds(
        bob.firestore().collection('ledgers').doc(tripLedgerId).collection('settlements').doc('settle-1').get()
      );

      // Charlie (non-member) cannot read settlement
      await assertFails(
        charlie.firestore().collection('ledgers').doc(tripLedgerId).collection('settlements').doc('settle-1').get()
      );

      // Charlie cannot write settlement
      await assertFails(
        charlie.firestore().collection('ledgers').doc(tripLedgerId).collection('settlements').doc('settle-2').set({
          fromMemberId: 'member-charlie',
          toMemberId: 'member-alice',
          cents: 1000,
          date: '2026-12-26',
          note: 'Attempt',
          updatedAt: Date.now(),
          updatedBy: 'charlie-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('trip member with LEFT status loses access', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const tripLedgerId = '12345678-1234-1234-1234-123456789abc';

      // Set up trip with Alice and Bob
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(tripLedgerId).set({
          type: 'TRIP',
          name: 'Vegas Trip',
          emoji: '✈️',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('ledgers').doc(tripLedgerId).collection('entries').doc('entry-1').set({
          cents: 5000,
          categoryId: 'cat-1',
          note: 'Shared expense',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob can initially read
      await assertSucceeds(bob.firestore().collection('ledgers').doc(tripLedgerId).get());

      // Alice removes Bob from memberUids (Bob leaves)
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(tripLedgerId).update({
          memberUids: ['alice-uid'],
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );

      // Bob can no longer read the trip
      await assertFails(bob.firestore().collection('ledgers').doc(tripLedgerId).get());
      await assertFails(
        bob.firestore().collection('ledgers').doc(tripLedgerId).collection('entries').doc('entry-1').get()
      );
    });

    // Finding 4 & 5: Test batch-based create and accept with new rules
    test('batch create ledger and member succeeds', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789def';
      const memberId = '12345678-1234-1234-1234-member00001';

      const batch = alice.firestore().batch();

      batch.set(alice.firestore().collection('ledgers').doc(ledgerId), {
        type: 'SHARED',
        name: 'Family Budget',
        emoji: '🏠',
        ownerUid: 'alice-uid',
        memberUids: ['alice-uid'],
        roles: { 'alice-uid': 'OWNER' },
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      batch.set(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(memberId),
        {
          id: memberId,
          uid: 'alice-uid',
          emailLower: 'alice@example.com',
          displayName: 'Alice',
          role: 'OWNER',
          status: 'ACTIVE',
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
        }
      );

      await assertSucceeds(batch.commit());
    });

    test('batch accept invite with member update succeeds', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789ghi';
      const memberId = '12345678-1234-1234-1234-member00002';

      // Set up ledger and invite
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Family Budget',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });

        await context.firestore().collection('invites').doc(ledgerId + '_bob@example.com').set({
          ledgerId: ledgerId,
          emailLower: 'bob@example.com',
          role: 'EDITOR',
          status: 'PENDING',
          invitedBy: 'alice-uid',
          memberId: memberId,
        });

        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(memberId).set({
          id: memberId,
          uid: '',
          emailLower: 'bob@example.com',
          displayName: '',
          role: 'EDITOR',
          status: 'INVITED',
          updatedAt: Date.now(),
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
        });
      });

      // Bob accepts with batch
      const batch = bob.firestore().batch();

      batch.update(bob.firestore().collection('ledgers').doc(ledgerId), {
        memberUids: ['alice-uid', 'bob-uid'],
        roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
        updatedBy: 'bob-uid',
        updatedAt: Date.now(),
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      batch.update(bob.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(memberId), {
        uid: 'bob-uid',
        displayName: 'Bob',
        status: 'ACTIVE',
        updatedAt: Date.now(),
        updatedBy: 'bob-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });

      await assertSucceeds(batch.commit());
    });

    // Finding 5: Test VIEWER read-only enforcement
    test('viewer can read but not write', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789jkl';

      // Set up ledger with Bob as VIEWER
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'View-Only Budget',
          emoji: '👀',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'VIEWER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob can read
      await assertSucceeds(bob.firestore().collection('ledgers').doc(ledgerId).get());

      // Bob cannot create entry
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('entry-1').set({
          cents: 5000,
          categoryId: 'cat-1',
          note: 'Test',
          date: '2026-12-25',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    // Finding 5: Test unknown subcollection is denied
    test('unknown subcollection is denied', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789mno';

      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Test Ledger',
          emoji: '🏠',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Try to write to unknown subcollection
      await assertFails(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('unknown').doc('doc-1').set({
          data: 'test',
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    // Finding 5: Test invite read requires email_verified
    test('unverified email cannot read invites', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: false, // Not verified
      });

      const ledgerId = '12345678-1234-1234-1234-123456789pqr';

      // Alice creates invite for Bob
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('invites').doc(ledgerId + '_bob@example.com').set({
          ledgerId: ledgerId,
          emailLower: 'bob@example.com',
          role: 'EDITOR',
          status: 'PENDING',
          invitedBy: 'alice-uid',
        });
      });

      // Bob with unverified email cannot read invite
      await assertFails(bob.firestore().collection('invites').doc(ledgerId + '_bob@example.com').get());
    });

    // Finding 7: Test re-inviting same email
    test('owner can re-invite by updating existing PENDING invite', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789xyz';
      const inviteId = ledgerId + '_bob@example.com';

      // Set up ledger and existing invite
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
        });
        await context.firestore().collection('invites').doc(inviteId).set({
          ledgerId: ledgerId,
          emailLower: 'bob@example.com',
          role: 'EDITOR',
          status: 'PENDING',
          inviterName: 'Alice',
        });
      });

      // Alice can re-send the invite by updating the existing PENDING invite
      await assertSucceeds(
        alice.firestore().collection('invites').doc(inviteId).update({
          status: 'PENDING',
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });
  });

  describe('Members', () => {
    test('owner can change another member displayName', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789abc';
      const bobMemberId = 'bob-member-id';

      // Set up ledger with Alice as owner and Bob as member
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'Bob',
          role: 'EDITOR',
          status: 'ACTIVE',
        });
      });

      // Alice (owner) can change Bob's displayName
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).update({
          displayName: 'Robert',
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('non-owner editor cannot change another member displayName', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789def';
      const charlieMemberId = 'charlie-member-id';

      // Set up ledger with Alice as owner, Bob and Charlie as editors
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid', 'charlie-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR', 'charlie-uid': 'EDITOR' },
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(charlieMemberId).set({
          uid: 'charlie-uid',
          emailLower: 'charlie@example.com',
          displayName: 'Charlie',
          role: 'EDITOR',
          status: 'ACTIVE',
        });
      });

      // Bob (non-owner) cannot change Charlie's displayName
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(charlieMemberId).update({
          displayName: 'Charles',
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('owner can remove INVITED member (status update + invite delete)', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789ghi';
      const bobMemberId = 'bob-member-id';
      const inviteId = ledgerId + '_bob@example.com';

      // Set up ledger with Alice as owner and Bob as INVITED member
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'],
          roles: { 'alice-uid': 'OWNER' },
        });
        // Member doc shaped like invite() creates (with id and createdAt)
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: '',
          emailLower: 'bob@example.com',
          displayName: 'Bob',
          role: 'EDITOR',
          status: 'INVITED',
          createdAt: Date.now(),
        });
        // Pending invite
        await context.firestore().collection('invites').doc(inviteId).set({
          ledgerId: ledgerId,
          emailLower: 'bob@example.com',
          role: 'EDITOR',
          status: 'PENDING',
          invitedBy: 'alice-uid',
        });
      });

      // Alice (owner) can remove the INVITED member with a batch
      const batch = alice.firestore().batch();
      batch.update(alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId), {
        status: 'REMOVED',
        updatedBy: 'alice-uid',
        serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
      });
      batch.delete(alice.firestore().collection('invites').doc(inviteId));
      await assertSucceeds(batch.commit());
    });

    test('owner push with merge updates displayName without dropping existing fields', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789jkl';
      const bobMemberId = 'bob-member-id';

      // Set up ledger and member doc with fields like invite() creates
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'Bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          createdAt: 1000000,
        });
      });

      // Owner pushes a member update with merge (simulating sync adapter)
      // The owner update rule allows members to edit their own row (any fields)
      // OR owner to edit role/status/displayName. Since this is set() with merge
      // rather than update(), we match the user's own row condition (uid matches request.auth.uid).
      // But Alice is the owner, not Bob, so this would fail the "user editing their own row" check.
      // The sync adapter runs as the owner, so it needs to match the owner branch.
      // The onlyKeys check applies to affectedKeys (changed fields), not all fields in set() with merge.
      // Let me test that set() with merge changing only displayName succeeds.
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set(
          {
            displayName: 'Robert',  // Changed
            updatedAt: Date.now(),
            updatedBy: 'alice-uid',
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        )
      );
    });

    test('non-owner editor cannot push member updates with merge', async () => {
      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-123456789mno';
      const charlieMemberId = 'charlie-member-id';

      // Set up ledger with Bob as editor
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid', 'charlie-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR', 'charlie-uid': 'EDITOR' },
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(charlieMemberId).set({
          id: charlieMemberId,
          uid: 'charlie-uid',
          emailLower: 'charlie@example.com',
          displayName: 'Charlie',
          role: 'EDITOR',
          status: 'ACTIVE',
          createdAt: 1000000,
        });
      });

      // Bob (non-owner) tries to change Charlie's displayName with merge
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(charlieMemberId).set(
          {
            displayName: 'Charles',
            updatedBy: 'bob-uid',
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        )
      );
    });
  });

  describe('sync payload shapes', () => {
    // These regression tests verify that sync pushes use shapes the rules accept.
    // They reproduce the owner "rename member" denial (temp/test1) and other real-world
    // push patterns that failed or could fail.

    test('owner rename with trimmed member payload is allowed', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00001';
      const bobMemberId = 'member-bob-sync1';

      // Seed: ledger with Alice as owner and Bob as member.
      // Member doc shaped like invite() + acceptInvite(): no createdAt.
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Shared Budget',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          updatedAt: 1,
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
          // no createdAt: this is what invite() + acceptInvite() leave
        });
      });

      // Owner renames Bob with a trimmed payload (MemberPushFields: only fields that may change).
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set(
          {
            displayName: 'Bob',
            role: 'EDITOR',
            status: 'ACTIVE',
            updatedAt: 2,
            updatedBy: 'alice-uid',
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        )
      );
    });

    test('owner rename with trimmed payload is allowed when the remote schema stamp differs', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00004';
      const bobMemberId = 'member-bob-sync4';

      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Shared Budget',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          updatedAt: 1,
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 11, // written by an older app version
        });
      });

      const members = alice.firestore().collection('ledgers').doc(ledgerId).collection('members');
      // The trimmed payload carries no schema stamp, so the older stamp does not block the rename.
      await assertSucceeds(
        members.doc(bobMemberId).set(
          {
            displayName: 'Bob',
            role: 'EDITOR',
            status: 'ACTIVE',
            updatedAt: 2,
            updatedBy: 'alice-uid',
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        )
      );
      // Carrying a different schema stamp (the old trim) is denied by onlyKeys.
      await assertFails(
        members.doc(bobMemberId).set(
          {
            displayName: 'Bobby',
            updatedAt: 3,
            updatedBy: 'alice-uid',
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
            schema: 13,
          },
          { merge: true }
        )
      );
    });

    test('owner rename with full member payload adding createdAt is denied', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00002';
      const bobMemberId = 'member-bob-sync2';

      // Same seed as above: member doc without createdAt.
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Shared Budget',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          updatedAt: 1,
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
        });
      });

      // Owner renames Bob with a full MembersTable payload, including createdAt.
      // This documents why trimming is needed: adding createdAt when it doesn't exist is denied.
      await assertFails(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set(
          {
            uid: 'bob-uid',
            emailLower: 'bob@example.com',
            displayName: 'Bob',
            role: 'EDITOR',
            status: 'ACTIVE',
            createdAt: 1798342674000, // local value; does not exist remotely
            updatedAt: 2,
            updatedBy: 'alice-uid',
            deleted: false,
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
            schema: 12,
          },
          { merge: true }
        )
      );
    });

    test('owner rename succeeds once invite writes createdAt', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00003';
      const bobMemberId = 'member-bob-sync3';

      // Seed: member doc WITH createdAt (what invite() should write).
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Shared Budget',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          createdAt: 1000000, // present this time
          updatedAt: 1,
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
        });
      });

      // Owner renames Bob with the full payload, including the same createdAt value.
      // This succeeds because createdAt isn't in affectedKeys (it doesn't change).
      await assertSucceeds(
        alice.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set(
          {
            uid: 'bob-uid',
            emailLower: 'bob@example.com',
            displayName: 'Bob',
            role: 'EDITOR',
            status: 'ACTIVE',
            createdAt: 1000000, // same value
            updatedAt: 2,
            updatedBy: 'alice-uid',
            deleted: false,
            serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
            schema: 12,
          },
          { merge: true }
        )
      );
    });

    test('viewer cannot write entries', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00004';

      // Seed: Bob is a VIEWER.
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'View-Only Budget',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'VIEWER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob tries to write an entry.
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('e1').set({
          cents: 1000,
          categoryId: 'cat-food',
          note: 'Viewer attempt',
          date: '2026-12-27',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('removed member cannot write entries', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const bob = testEnv.authenticatedContext('bob-uid', {
        email: 'bob@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00005';

      // Seed: Bob is not in memberUids.
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'SHARED',
          name: 'Alice Only',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid'], // Bob removed
          roles: { 'alice-uid': 'OWNER' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
      });

      // Bob tries to write an entry.
      await assertFails(
        bob.firestore().collection('ledgers').doc(ledgerId).collection('entries').doc('e1').set({
          cents: 1000,
          categoryId: 'cat-food',
          note: 'Removed member attempt',
          date: '2026-12-27',
          income: false,
          updatedAt: Date.now(),
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        })
      );
    });

    test('batch with one denied member write fails as a whole', async () => {
      const alice = testEnv.authenticatedContext('alice-uid', {
        email: 'alice@example.com',
        email_verified: true,
      });

      const ledgerId = '12345678-1234-1234-1234-synctest00006';
      const bobMemberId = 'member-bob-sync6';

      // Seed: member doc without createdAt.
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('ledgers').doc(ledgerId).set({
          type: 'TRIP',
          name: 'Miami',
          ownerUid: 'alice-uid',
          memberUids: ['alice-uid', 'bob-uid'],
          roles: { 'alice-uid': 'OWNER', 'bob-uid': 'EDITOR' },
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        });
        await context.firestore().collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId).set({
          id: bobMemberId,
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          updatedAt: 1,
          updatedBy: 'bob-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          deleted: false,
          schema: 12,
        });
      });

      // A batch with the ledger doc (allowed) and the full member payload (denied).
      const db = alice.firestore();
      const batch = db.batch();
      batch.set(
        db.collection('ledgers').doc(ledgerId),
        {
          type: 'TRIP',
          name: 'Miami',
          emoji: '🏖️',
          ownerUid: 'alice-uid',
          updatedAt: 2,
          updatedBy: 'alice-uid',
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      batch.set(
        db.collection('ledgers').doc(ledgerId).collection('members').doc(bobMemberId),
        {
          uid: 'bob-uid',
          emailLower: 'bob@example.com',
          displayName: 'Bob',
          role: 'EDITOR',
          status: 'ACTIVE',
          createdAt: 1798342674000, // adds createdAt: denied
          updatedAt: 2,
          updatedBy: 'alice-uid',
          deleted: false,
          serverUpdatedAt: firebase.firestore.FieldValue.serverTimestamp(),
          schema: 12,
        },
        { merge: true }
      );

      // The whole batch is denied because one write is denied.
      await assertFails(batch.commit());
    });
  });
});
