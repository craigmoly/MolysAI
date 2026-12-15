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

test("Unauthenticated user cannot read or write profiles, threads, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("threads").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("messages").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      voice: "narrator",
      speakReplies: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update user profile; cross-user PII read/write and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      voice: "narrator",
      speakReplies: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial settings update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voice: "aurora",
      speakReplies: true,
      activeThreadId: "thread-1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field shadow update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid voice enum rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voice: "invalid_voice",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user PII read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can batch-create thread + messages and query them; orphan messages and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Batch create thread + message mirrors Kotlin ChatRepository.saveThread()
  const batch = aliceDb.batch();
  const threadRef = aliceDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread-1");
  const msgRef = aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg-1");
  batch.set(threadRef, {
    userId: ALICE_UID,
    title: "Ask clearly",
    clientUpdatedAt: 1734200000000,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(msgRef, {
    userId: ALICE_UID,
    threadId: "thread-1",
    role: "user",
    content: "Hello MolysAI",
    mode: "ask",
    files: [{ name: "notes.md", text: "Hello", truncated: false }],
    appTruncated: false,
    appDropped: false,
    imageDropped: false,
    failed: false,
    sources: [],
    clientCreatedAt: 1734200000000,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Subcollection queries succeed for owner
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("threads")
      .orderBy("clientUpdatedAt", "desc")
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .orderBy("clientCreatedAt", "asc")
      .get()
  );

  // Orphan message referencing non-existent thread fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg-orphan").set({
      userId: ALICE_UID,
      threadId: "missing-thread",
      role: "user",
      content: "Orphan",
      files: [],
      appTruncated: false,
      appDropped: false,
      imageDropped: false,
      failed: false,
      sources: [],
      clientCreatedAt: 1734200000001,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Extra @DocumentId 'id' field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread-bad").set({
      id: "thread-bad",
      userId: ALICE_UID,
      title: "Bad",
      clientUpdatedAt: 1734200000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread-future").set({
      userId: ALICE_UID,
      title: "Future",
      clientUpdatedAt: 1734200000000,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user thread/message read and delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("threads").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread-1").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg-1").delete());

  // Owner can delete own message and thread
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg-1").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread-1").delete());
});
