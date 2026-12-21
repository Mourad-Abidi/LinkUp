const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write /users or cloud_notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const pastTime = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      email: "unauth@gmail.com",
      accountNumber: 1,
      storageUsedBytes: 1024,
      createdAt: pastTime,
      updatedAt: pastTime,
    })
  );
});

test("Authenticated owner: valid UserProfile create & partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Matches CloudSyncRepository.syncUserProfile create payload (no @DocumentId `id`)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Mercer",
      email: "alice@gmail.com",
      accountNumber: 1,
      storageUsedBytes: 4096,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Matches CloudSyncRepository.syncUserProfile update payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M.",
      email: "alice@gmail.com",
      accountNumber: 1,
      storageUsedBytes: 8192,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation, future timestamp, or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Alice cannot read or write Bob's profile or cloud_notes", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@gmail.com",
      accountNumber: 2,
      storageUsedBytes: 2048,
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("cloud_notes")
      .doc("bob_note_1")
      .set({
        userId: BOB_UID,
        title: "Private Bob Note",
        content: "Secret backup log",
        category: "note",
        pinned: false,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({ displayName: "Hacked" })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("cloud_notes").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("cloud_notes")
      .doc("bob_note_1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("cloud_notes")
      .doc("bob_note_1")
      .delete()
  );
});

test("Authenticated owner: CloudNote create (with & without optional tag), query, togglePin, update & delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create without optional `tag` (mirrors .filterValues { it != null })
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .set({
        userId: ALICE_UID,
        title: "Backup Vault List",
        content: "Encrypted archive manifest",
        category: "backup",
        pinned: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create with optional `tag`
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_2")
      .set({
        userId: ALICE_UID,
        title: "Pinned Bookmark",
        content: "Important link",
        category: "bookmark",
        pinned: true,
        tag: "work",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Exact Kotlin query: collection("users").document(uid).collection("cloud_notes").orderBy("updatedAt", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Action: togglePin
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .update({
        pinned: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Action: edit note details
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .update({
        title: "Updated Backup List",
        content: "Synced cleanly",
        category: "note",
        pinned: true,
        tag: "cloud",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject explicit `null` tag, invalid enum casing, oversized title, and `@DocumentId` `id` inside body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("bad_null_tag")
      .set({
        userId: ALICE_UID,
        title: "Null tag",
        content: "Body",
        category: "note",
        pinned: false,
        tag: null,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("bad_enum")
      .set({
        userId: ALICE_UID,
        title: "Wrong enum",
        content: "Body",
        category: "NOTE",
        pinned: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("bad_id_field")
      .set({
        id: "bad_id_field",
        userId: ALICE_UID,
        title: "Extra id key",
        content: "Body",
        category: "note",
        pinned: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Delete note
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .delete()
  );
});

test("Advertisements: active-only read access for all users; inactive reads, unfiltered lists, and all client writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("advertisements").doc("ad_active_1").set({
      mediaType: "banner",
      title: "Upgrade Storage",
      description: "Fast cloud sync",
      mediaUrl: "https://example.com/banner.jpg",
      ctaLabel: "Learn More",
      targetUrl: "https://example.com/offer",
      priority: 1,
      rotationSeconds: 8,
      active: true,
    });
    await db.collection("advertisements").doc("ad_inactive_1").set({
      mediaType: "banner",
      title: "Draft Ad",
      active: false,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Active ad get + filtered list (mirrors ExploreAdRepository query) succeed
  await assertSucceeds(unauthDb.collection("advertisements").doc("ad_active_1").get());
  await assertSucceeds(aliceDb.collection("advertisements").doc("ad_active_1").get());
  await assertSucceeds(
    unauthDb.collection("advertisements").where("active", "==", true).get()
  );
  await assertSucceeds(
    aliceDb.collection("advertisements").where("active", "==", true).get()
  );

  // Inactive ad get and unfiltered list fail
  await assertFails(unauthDb.collection("advertisements").doc("ad_inactive_1").get());
  await assertFails(aliceDb.collection("advertisements").doc("ad_inactive_1").get());
  await assertFails(unauthDb.collection("advertisements").get());
  await assertFails(aliceDb.collection("advertisements").get());

  // All client writes fail
  await assertFails(
    unauthDb.collection("advertisements").doc("ad_hack").set({ active: true })
  );
  await assertFails(
    aliceDb.collection("advertisements").doc("ad_hack").set({ active: true })
  );
  await assertFails(
    aliceDb.collection("advertisements").doc("ad_active_1").update({ title: "Tampered" })
  );
  await assertFails(
    aliceDb.collection("advertisements").doc("ad_active_1").delete()
  );
});
