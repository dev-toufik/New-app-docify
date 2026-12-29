const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_001";
const BOB = "bob_uid_002";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write backup documents", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE).collection("documents").get());
  await assertFails(
    unauth.collection("users").doc(ALICE).collection("documents").doc("doc_1").set({
      userId: ALICE,
      title: "Nope",
      docType: "DOCUMENT",
      favorite: false,
      sensitive: false,
      pageCount: 1,
      byteSize: 1000,
      contentHash: "abcdef123456",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, list, and delete backed-up documents and pages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const created = new Date(Date.now() - 10000);
  const docRef = aliceDb.collection("users").doc(ALICE).collection("documents").doc("doc_1");

  await assertSucceeds(
    docRef.set({
      userId: ALICE,
      title: "Invoice 2026",
      folderName: "Receipts",
      docType: "DOCUMENT",
      favorite: true,
      sensitive: false,
      pageCount: 1,
      byteSize: 20480,
      contentHash: "sha256_deadbeef1234",
      ocrText: "Total $42.00",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    docRef.update({
      title: "Invoice 2026 Updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("documents").get());

  const pageRef = docRef.collection("pages").doc("page_0");
  await assertSucceeds(
    pageRef.set({
      userId: ALICE,
      orderIndex: 0,
      filterName: "ENHANCED_TEXT",
      rotationDegrees: 0,
      sideLabel: "NONE",
      imageBase64: "AAAA1234BBBB5678CCCC",
      ocrText: "Total $42.00",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(docRef.collection("pages").get());

  // Future timestamp rejected
  await assertFails(
    docRef.update({
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("documents").doc("doc_2").set({
      userId: ALICE,
      title: "Ghost",
      docType: "DOCUMENT",
      favorite: false,
      sensitive: false,
      pageCount: 1,
      byteSize: 100,
      contentHash: "hash123456",
      extraAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Immutable createdAt change rejected
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(pageRef.delete());
  await assertSucceeds(docRef.delete());
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const bobRef = ctx.firestore().collection("users").doc(BOB).collection("documents").doc("bob_doc");
    await bobRef.set({
      userId: BOB,
      title: "Bob ID",
      docType: "ID_CARD",
      favorite: false,
      sensitive: true,
      pageCount: 1,
      byteSize: 1000,
      contentHash: "bobhash123456",
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB).collection("documents").get());
  await assertFails(aliceDb.collection("users").doc(BOB).collection("documents").doc("bob_doc").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB).collection("documents").doc("bob_doc").delete()
  );
});

test("Backup settings validate owner and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const now = new Date(Date.now() - 1000);
  const settingsRef = aliceDb.collection("users").doc(ALICE).collection("settings").doc("backup");

  await assertSucceeds(
    settingsRef.set({
      userId: ALICE,
      autoBackupEnabled: false,
      totalDocuments: 2,
      totalBytes: 50000,
      lastBackupAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    settingsRef.update({
      autoBackupEnabled: true,
      totalDocuments: -5,
      updatedAt: now,
    })
  );
});
