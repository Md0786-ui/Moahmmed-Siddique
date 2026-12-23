const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_tabani_01";
const BOB_UID = "bob_merchant_02";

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

test("Unauthenticated user cannot read or write stock items or transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("stock_items").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("stock_transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("stock_items").doc("item_1").set({
      userId: ALICE_UID,
      name: "Chana Dal",
      nameLower: "chana dal",
      bagWeightKg: 30,
      totalKg: 165,
      unitLabel: "Katta",
      notes: "",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
});

test("Authenticated owner: valid stock_items create, partial update, and stock_transactions create succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const itemsCol = aliceDb.collection("users").doc(ALICE_UID).collection("stock_items");
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("stock_transactions");

  // Create Chana Dal: 30 kg katta, 5.15 = 165 kg
  await assertSucceeds(
    itemsCol.doc("chana_dal_1").set({
      userId: ALICE_UID,
      name: "Chana Dal",
      nameLower: "chana dal",
      bagWeightKg: 30,
      totalKg: 165,
      unitLabel: "Katta",
      notes: "Godown A",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Opening transaction
  await assertSucceeds(
    txCol.doc("tx_open_1").set({
      userId: ALICE_UID,
      itemId: "chana_dal_1",
      itemName: "Chana Dal",
      itemNameLower: "chana dal",
      txType: "OPENING",
      bagWeightKg: 30,
      deltaKg: 165,
      inputNotation: "5.15",
      pudaCount: 0,
      pudaWeightKg: 0,
      balanceAfterKg: 165,
      balanceAfterNotation: "5.15",
      remarks: "Initial stock",
      entryYear: 2026,
      entryEpochMs: Date.now() - 5000,
      createdAt: created,
    })
  );

  // Partial update: minus 0.5 (5 kg) -> 160 kg (5.10)
  await assertSucceeds(
    itemsCol.doc("chana_dal_1").update({
      totalKg: 160,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Puda addition transaction: Badam 3 pude x 5 kg = 15 kg (separate Puda stock)
  await assertSucceeds(
    itemsCol.doc("badam_1").set({
      userId: ALICE_UID,
      name: "Badam",
      nameLower: "badam",
      bagWeightKg: 15,
      totalKg: 45,
      pudaCount: 3,
      pudaWeightKg: 5,
      unitLabel: "Katta",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Puda-only minus into negative: 3 pude - 4 pude = -1 pude, Katta totalKg stays 45
  await assertSucceeds(
    itemsCol.doc("badam_1").update({
      pudaCount: -1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Add 8 pude from -1 pude -> +7 pude
  await assertSucceeds(
    itemsCol.doc("badam_1").update({
      pudaCount: 7,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Katta totalKg can also go negative
  await assertSucceeds(
    itemsCol.doc("chana_dal_1").update({
      totalKg: -15,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    txCol.doc("tx_puda_add").set({
      userId: ALICE_UID,
      itemId: "badam_1",
      itemName: "Badam",
      itemNameLower: "badam",
      txType: "PUDA_ADD",
      bagWeightKg: 15,
      deltaKg: 40,
      inputNotation: "8 Pude x 5 kg",
      pudaCount: 8,
      pudaWeightKg: 5,
      balanceAfterKg: 80,
      balanceAfterNotation: "3.0 + 7P",
      remarks: "Puda added from minus",
      entryYear: 2026,
      entryEpochMs: Date.now() - 2000,
      createdAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    txCol.doc("tx_puda_1").set({
      userId: ALICE_UID,
      itemId: "badam_1",
      itemName: "Badam",
      itemNameLower: "badam",
      txType: "PUDA_OUT",
      bagWeightKg: 15,
      deltaKg: -20,
      inputNotation: "4 Pude x 5 kg",
      pudaCount: 4,
      pudaWeightKg: 5,
      balanceAfterKg: -5,
      balanceAfterNotation: "0.0 (-1P)",
      remarks: "Only Puda deducted into minus",
      entryYear: 2036,
      entryEpochMs: Date.now() - 1000,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Subcollection list queries succeed for owner
  await assertSucceeds(itemsCol.get());
  await assertSucceeds(txCol.where("entryYear", "==", 2026).get());
});

test("Rejects invalid payloads, ghost fields, immutable edits, future timestamps, and out-of-range years", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nowPast = new Date(Date.now() - 10000);
  const itemsCol = aliceDb.collection("users").doc(ALICE_UID).collection("stock_items");
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("stock_transactions");

  await assertSucceeds(
    itemsCol.doc("item_valid").set({
      userId: ALICE_UID,
      name: "Badam",
      nameLower: "badam",
      bagWeightKg: 15,
      totalKg: 45,
      unitLabel: "Katta",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Rejects @DocumentId 'id' inside data body
  await assertFails(
    itemsCol.doc("item_with_id").set({
      id: "item_with_id",
      userId: ALICE_UID,
      name: "Badam",
      nameLower: "badam",
      bagWeightKg: 15,
      totalKg: 45,
      unitLabel: "Katta",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Rejects immutable createdAt modification
  await assertFails(
    itemsCol.doc("item_valid").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects extreme out-of-range totalKg
  await assertFails(
    itemsCol.doc("item_valid").update({
      totalKg: -10000001,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects future createdAt timestamp
  await assertFails(
    itemsCol.doc("item_future").set({
      userId: ALICE_UID,
      name: "Future Item",
      nameLower: "future item",
      bagWeightKg: 10,
      totalKg: 10,
      unitLabel: "Katta",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: nowPast,
    })
  );

  // Rejects year outside 2025..2036
  await assertFails(
    txCol.doc("tx_bad_year").set({
      userId: ALICE_UID,
      itemId: "item_valid",
      itemName: "Badam",
      itemNameLower: "badam",
      txType: "ADD",
      bagWeightKg: 15,
      deltaKg: 15,
      inputNotation: "1.0",
      pudaCount: 0,
      pudaWeightKg: 0,
      balanceAfterKg: 60,
      balanceAfterNotation: "4.0",
      entryYear: 2024,
      entryEpochMs: Date.now() - 1000,
      createdAt: nowPast,
    })
  );

  // Rejects transaction update (immutable audit ledger)
  await assertSucceeds(
    txCol.doc("tx_immut").set({
      userId: ALICE_UID,
      itemId: "item_valid",
      itemName: "Badam",
      itemNameLower: "badam",
      txType: "ADD",
      bagWeightKg: 15,
      deltaKg: 15,
      inputNotation: "1.0",
      pudaCount: 0,
      pudaWeightKg: 0,
      balanceAfterKg: 45,
      balanceAfterNotation: "3.0",
      entryYear: 2025,
      entryEpochMs: Date.now() - 1000,
      createdAt: nowPast,
    })
  );
  await assertFails(txCol.doc("tx_immut").update({ deltaKg: 999 }));
});

test("Cross-user isolation: Alice cannot read or modify Bob's inventory or ledger", async () => {
  const nowPast = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("stock_items").doc("bob_item").set({
      userId: BOB_UID,
      name: "Bob Chana",
      nameLower: "bob chana",
      bagWeightKg: 50,
      totalKg: 100,
      unitLabel: "Katta",
      createdAt: nowPast,
      updatedAt: nowPast,
    });
    await db.collection("users").doc(BOB_UID).collection("stock_transactions").doc("bob_tx").set({
      userId: BOB_UID,
      itemId: "bob_item",
      itemName: "Bob Chana",
      itemNameLower: "bob chana",
      txType: "OPENING",
      bagWeightKg: 50,
      deltaKg: 100,
      inputNotation: "2.0",
      pudaCount: 0,
      pudaWeightKg: 0,
      balanceAfterKg: 100,
      balanceAfterNotation: "2.0",
      entryYear: 2026,
      entryEpochMs: Date.now() - 5000,
      createdAt: nowPast,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("stock_items").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("stock_items").doc("bob_item").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("stock_items").doc("bob_item").update({ totalKg: 0, updatedAt: nowPast }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("stock_transactions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("stock_transactions").doc("bob_tx").delete());
});
