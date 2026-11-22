const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const USER_A = "user_alice_123";
const USER_B = "user_bob_456";

let testEnv;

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

function validTimestamp() {
  return new Date(Date.now() - 1000);
}

function validProfileData() {
  const ts = validTimestamp();
  return {
    displayName: "أحمد علي",
    email: "ahmed@example.com",
    storeName: "متجر النور",
    currency: "ريال",
    lastSyncedAt: ts,
    updatedAt: ts,
  };
}

function validCustomerData() {
  return {
    accountNumber: "ACC-1001",
    fullName: "خالد محمد",
    phoneNumber: "0501234567",
    alternativePhone: "",
    address: "الرياض",
    notes: "عميل منتظم",
    status: "ACTIVE",
    netBalance: 1500.5,
    localUpdatedAtMillis: Date.now(),
    updatedAt: validTimestamp(),
  };
}

function validDebtData(withDueDate = true) {
  const base = {
    syncKey: "d_debt_key_1",
    customerName: "خالد محمد",
    amount: 750.0,
    status: "غير مدفوع",
    updatedAt: validTimestamp(),
  };
  if (withDueDate) {
    base.dueDateMillis = Date.now() + 86400000;
  }
  return base;
}

function validTransactionData(withDueDate = true) {
  const base = {
    customerAccountNumber: "ACC-1001",
    customerName: "خالد محمد",
    type: "DEBT",
    amount: 750.0,
    signedImpact: 750.0,
    currency: "ريال",
    title: "فاتورة مبيعات",
    notes: "آجل",
    transactionDateMillis: Date.now(),
    idempotencyKey: "tx_1001_1",
    reversed: false,
    updatedAt: validTimestamp(),
  };
  if (withDueDate) {
    base.dueDateMillis = Date.now() + 86400000;
  }
  return base;
}

test("unauthenticated users cannot read or write any user workspace documents", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(USER_A).get());
  await assertFails(
    unauthDb.collection("users").doc(USER_A).collection("customers").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(USER_A).collection("debts").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(USER_A)
      .collection("customers")
      .doc("c_ACC-1001")
      .set(validCustomerData())
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(USER_A)
      .collection("debts")
      .doc("d_debt_key_1")
      .set(validDebtData())
  );
});

test("owner can create, read, list, update, and delete own profile, customers, debts, and transactions", async () => {
  const userADb = testEnv.authenticatedContext(USER_A).firestore();

  const profileRef = userADb.collection("users").doc(USER_A);
  await assertSucceeds(profileRef.set(validProfileData()));
  await assertSucceeds(profileRef.get());

  const custRef = profileRef.collection("customers").doc("c_ACC-1001");
  await assertSucceeds(custRef.set(validCustomerData()));
  await assertSucceeds(custRef.get());
  await assertSucceeds(profileRef.collection("customers").get());
  await assertSucceeds(
    custRef.update({
      netBalance: 900.0,
      localUpdatedAtMillis: Date.now(),
      updatedAt: validTimestamp(),
    })
  );

  const debtRef = profileRef.collection("debts").doc("d_debt_key_1");
  await assertSucceeds(debtRef.set(validDebtData(false)));
  await assertSucceeds(debtRef.set(validDebtData(true)));
  await assertSucceeds(profileRef.collection("debts").get());
  await assertSucceeds(
    debtRef.update({
      status: "مدفوع",
      updatedAt: validTimestamp(),
    })
  );

  const txRef = profileRef.collection("transactions").doc("tx_1001_1");
  await assertSucceeds(txRef.set(validTransactionData(false)));
  await assertSucceeds(txRef.set(validTransactionData(true)));
  await assertSucceeds(profileRef.collection("transactions").get());

  await assertSucceeds(custRef.delete());
  await assertSucceeds(debtRef.delete());
  await assertSucceeds(txRef.delete());
});

test("cross-user access is strictly denied across all operations", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const userRef = adminDb.collection("users").doc(USER_A);
    await userRef.set(validProfileData());
    await userRef.collection("customers").doc("c_ACC-1001").set(validCustomerData());
    await userRef.collection("debts").doc("d_debt_key_1").set(validDebtData(false));
    await userRef.collection("transactions").doc("tx_1001_1").set(validTransactionData(false));
  });

  const userBDb = testEnv.authenticatedContext(USER_B).firestore();
  const userARef = userBDb.collection("users").doc(USER_A);

  await assertFails(userARef.get());
  await assertFails(userARef.collection("customers").doc("c_ACC-1001").get());
  await assertFails(userARef.collection("customers").get());
  await assertFails(userARef.collection("debts").get());
  await assertFails(userARef.collection("transactions").get());
  await assertFails(userARef.collection("customers").doc("c_2").set(validCustomerData()));
  await assertFails(userARef.collection("customers").doc("c_ACC-1001").delete());
});

test("malformed, future timestamp, unexpected id fields, and invalid enums are rejected", async () => {
  const userADb = testEnv.authenticatedContext(USER_A).firestore();
  const userRef = userADb.collection("users").doc(USER_A);

  // Extra unpermitted @DocumentId `id` field
  await assertFails(
    userRef.collection("customers").doc("c_ACC-1001").set({
      ...validCustomerData(),
      id: "c_ACC-1001",
    })
  );

  // Invalid customer status
  await assertFails(
    userRef.collection("customers").doc("c_ACC-1002").set({
      ...validCustomerData(),
      status: "DELETED",
    })
  );

  // Future timestamp (> request.time)
  await assertFails(
    userRef.collection("customers").doc("c_ACC-1003").set({
      ...validCustomerData(),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Negative debt amount
  await assertFails(
    userRef.collection("debts").doc("d_bad").set({
      ...validDebtData(),
      amount: -50,
    })
  );

  // Invalid debt status
  await assertFails(
    userRef.collection("debts").doc("d_bad_status").set({
      ...validDebtData(),
      status: "INVALID",
    })
  );

  // Zero/negative transaction amount or invalid type
  await assertFails(
    userRef.collection("transactions").doc("tx_bad_amount").set({
      ...validTransactionData(),
      amount: 0,
    })
  );
  await assertFails(
    userRef.collection("transactions").doc("tx_bad_type").set({
      ...validTransactionData(),
      type: "UNKNOWN_TYPE",
    })
  );
});

test("root users collection listing is denied", async () => {
  const userADb = testEnv.authenticatedContext(USER_A).firestore();
  await assertFails(userADb.collection("users").get());
});
