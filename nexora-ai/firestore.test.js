const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write conversations or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "Test",
      language: "en",
      lastMessagePreview: "Hello",
      messageCount: 1,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );
});

test("Authenticated owner can batch-create conversation and message, update, query, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  const msg1Ref = convRef.collection("messages").doc("msg_1");
  const msg2Ref = convRef.collection("messages").doc("msg_2");

  // Batch create conversation + first user message (mirrors Kotlin repository)
  const batch = aliceDb.batch();
  batch.set(convRef, {
    userId: ALICE_UID,
    title: "Kotlin Coroutines Help",
    language: "en",
    lastMessagePreview: "Explain Flow vs StateFlow",
    messageCount: 1,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(msg1Ref, {
    userId: ALICE_UID,
    conversationId: "conv_1",
    role: "user",
    content: "Explain Flow vs StateFlow",
    language: "en",
    orderIndex: 0,
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batch.commit());

  // Add model response message with hinglish + optional attachmentLabel test on follow-up user message
  const now2 = new Date(Date.now() - 2000);
  await assertSucceeds(
    msg2Ref.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "model",
      content: "StateFlow is a hot state-holder flow.",
      language: "hinglish",
      attachmentLabel: "Image attached",
      orderIndex: 1,
      createdAt: now2,
      updatedAt: now2,
    })
  );

  // Rename conversation (action 1)
  await assertSucceeds(
    convRef.update({
      title: "Flow & StateFlow Guide",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Update conversation metadata (action 2)
  await assertSucceeds(
    convRef.update({
      lastMessagePreview: "StateFlow is a hot state-holder flow.",
      messageCount: 2,
      language: "hi",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Regenerate model message content
  await assertSucceeds(
    msg2Ref.update({
      content: "Updated regenerated markdown response.",
      language: "en",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Query conversations ordered by updatedAt and messages ordered by orderIndex
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );
  await assertSucceeds(
    convRef.collection("messages").orderBy("orderIndex", "asc").get()
  );

  // Delete message and conversation
  await assertSucceeds(msg1Ref.delete());
  await assertSucceeds(msg2Ref.delete());
  await assertSucceeds(convRef.delete());
});

test("Rejects cross-user access, ghost fields, @DocumentId id fields, orphan messages, and bad timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_alice").set({
      userId: ALICE_UID,
      title: "Private Chat",
      language: "en",
      lastMessagePreview: "Secret",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user read/write/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_alice").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_alice").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_alice").delete()
  );

  // Shadow/ghost field & @DocumentId id field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_bad_id").set({
      id: "conv_bad_id",
      userId: ALICE_UID,
      title: "Bad ID",
      language: "en",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_ghost").set({
      userId: ALICE_UID,
      title: "Ghost",
      language: "en",
      lastMessagePreview: "",
      messageCount: 0,
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_alice").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Orphan message without parent conversation rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("nonexistent_conv")
      .collection("messages")
      .doc("msg_orphan")
      .set({
        userId: ALICE_UID,
        conversationId: "nonexistent_conv",
        role: "user",
        content: "Orphan",
        language: "en",
        orderIndex: 0,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_future").set({
      userId: ALICE_UID,
      title: "Future",
      language: "en",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
