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

function validReminder(userId, now = new Date(Date.now() - 1000)) {
  return {
    userId,
    title: "Dentist checkup",
    date: "2026-12-23",
    time: "09:30",
    notes: "Bring dental insurance card",
    category: "HEALTH",
    notificationEnabled: true,
    completed: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validAlarm(userId, now = new Date(Date.now() - 1000)) {
  return {
    userId,
    label: "Morning sunlight walk",
    hour: 7,
    minute: 15,
    repeatDays: [1, 2, 3, 4, 5],
    active: true,
    gentleChime: true,
    vibrate: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validChecklistItem(userId, now = new Date(Date.now() - 1000)) {
  return {
    userId,
    title: "Water balcony herbs",
    priority: "NORMAL",
    dueDate: "2026-12-22",
    reminderTime: "18:00",
    notifyTenMinBefore: true,
    alarmEnabled: true,
    completed: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validBirthday(userId, now = new Date(Date.now() - 1000)) {
  return {
    userId,
    personName: "Asha Rao",
    birthMonth: 5,
    birthDay: 14,
    birthYear: 1995,
    relationship: "Sister",
    notes: "Prefers jasmine tea",
    notifyHour: 7,
    notifyMinute: 0,
    notifyTwoDaysBefore: true,
    notifyOnDay: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validUserProfile(userId, now = new Date(Date.now() - 1000)) {
  return {
    userId,
    displayName: "Alice",
    email: "alice@example.com",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("reminders").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reminders")
      .doc("rem_1")
      .set(validReminder(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("alarms").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("checklist").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("birthdays").get()
  );
});

test("Owner can create, read, and update own user profile but cannot list or delete users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);

  // Valid create
  await assertSucceeds(aliceDoc.set(validUserProfile(ALICE_UID)));

  // Owner get succeeds
  await assertSucceeds(aliceDoc.get());

  // Listing all users is denied to prevent enumeration
  await assertFails(aliceDb.collection("users").get());

  // Valid update
  await assertSucceeds(
    aliceDoc.update({
      displayName: "Alice R.",
      email: "alice@example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete denied
  await assertFails(aliceDoc.delete());

  // Cross-user get/write denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Spoof",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can list empty subcollections and CRUD reminders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const remCol = aliceDb.collection("users").doc(ALICE_UID).collection("reminders");

  // Empty subcollection list must succeed
  await assertSucceeds(remCol.get());

  // Valid create
  await assertSucceeds(remCol.doc("rem_1").set(validReminder(ALICE_UID)));

  // Valid partial update (toggle completed)
  await assertSucceeds(
    remCol.doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field `id` on create
  await assertFails(
    remCol.doc("rem_2").set({
      ...validReminder(ALICE_UID),
      id: "rem_2",
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    remCol.doc("rem_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject invalid future timestamp
  await assertFails(
    remCol.doc("rem_3").set(validReminder(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Reject invalid category enum casing
  await assertFails(
    remCol.doc("rem_4").set({
      ...validReminder(ALICE_UID),
      category: "health",
    })
  );

  // Valid delete
  await assertSucceeds(remCol.doc("rem_1").delete());
});

test("Owner can CRUD alarms with validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const alarmsCol = aliceDb.collection("users").doc(ALICE_UID).collection("alarms");

  await assertSucceeds(alarmsCol.get());
  await assertSucceeds(alarmsCol.doc("alarm_1").set(validAlarm(ALICE_UID)));

  // Empty repeatDays (one-time alarm) succeeds
  await assertSucceeds(
    alarmsCol.doc("alarm_2").set({
      ...validAlarm(ALICE_UID),
      repeatDays: [],
    })
  );

  // Partial toggle active succeeds
  await assertSucceeds(
    alarmsCol.doc("alarm_1").update({
      active: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out-of-range hour fails
  await assertFails(
    alarmsCol.doc("alarm_bad").set({
      ...validAlarm(ALICE_UID),
      hour: 24,
    })
  );

  // Oversized repeatDays array fails
  await assertFails(
    alarmsCol.doc("alarm_bad2").set({
      ...validAlarm(ALICE_UID),
      repeatDays: [1, 2, 3, 4, 5, 6, 7, 1],
    })
  );

  await assertSucceeds(alarmsCol.doc("alarm_1").delete());
});

test("Owner can CRUD checklist items with optional fields omitted", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const listCol = aliceDb.collection("users").doc(ALICE_UID).collection("checklist");

  await assertSucceeds(listCol.get());

  // With optional fields
  await assertSucceeds(listCol.doc("todo_1").set(validChecklistItem(ALICE_UID)));

  // Without optional fields (matches Kotlin .filterValues { it != null })
  const minimal = {
    userId: ALICE_UID,
    title: "Read 20 pages",
    priority: "LOW",
    completed: false,
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  };
  await assertSucceeds(listCol.doc("todo_2").set(minimal));

  // Explicit null on optional dueDate is rejected
  await assertFails(
    listCol.doc("todo_bad").set({
      ...minimal,
      dueDate: null,
    })
  );

  // Partial update toggling alert flags succeeds
  await assertSucceeds(
    listCol.doc("todo_2").update({
      completed: true,
      notifyTenMinBefore: true,
      alarmEnabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject non-boolean alarmEnabled
  await assertFails(
    listCol.doc("todo_bad_alarm").set({
      ...minimal,
      alarmEnabled: "yes",
    })
  );

  // Cross-field spoof fails
  await assertFails(
    listCol.doc("todo_spoof").set({
      ...minimal,
      userId: BOB_UID,
    })
  );
});

test("Owner can CRUD birthdays with validation bounds and optional birthYear", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bdayCol = aliceDb.collection("users").doc(ALICE_UID).collection("birthdays");

  // Empty list must succeed
  await assertSucceeds(bdayCol.get());

  // Valid create with birthYear
  await assertSucceeds(bdayCol.doc("bday_1").set(validBirthday(ALICE_UID)));

  // Valid create with optional birthYear omitted
  const noYear = { ...validBirthday(ALICE_UID) };
  delete noYear.birthYear;
  await assertSucceeds(bdayCol.doc("bday_2").set(noYear));

  // Explicit null on optional birthYear is rejected
  await assertFails(
    bdayCol.doc("bday_null_year").set({
      ...noYear,
      birthYear: null,
    })
  );

  // Valid partial update changing notify time to 8:00 AM
  await assertSucceeds(
    bdayCol.doc("bday_1").update({
      notifyHour: 8,
      notifyMinute: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out-of-range birthMonth (13) fails
  await assertFails(
    bdayCol.doc("bday_bad_month").set({
      ...validBirthday(ALICE_UID),
      birthMonth: 13,
    })
  );

  // Out-of-range birthDay (32) fails
  await assertFails(
    bdayCol.doc("bday_bad_day").set({
      ...validBirthday(ALICE_UID),
      birthDay: 32,
    })
  );

  // Out-of-range notifyHour (24) fails
  await assertFails(
    bdayCol.doc("bday_bad_hour").set({
      ...validBirthday(ALICE_UID),
      notifyHour: 24,
    })
  );

  // Valid delete
  await assertSucceeds(bdayCol.doc("bday_1").delete());
});

test("Cross-user access is strictly denied across all collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("reminders")
      .doc("bob_rem")
      .set(validReminder(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("alarms")
      .doc("bob_alarm")
      .set(validAlarm(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("checklist")
      .doc("bob_todo")
      .set(validChecklistItem(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("birthdays")
      .doc("bob_bday")
      .set(validBirthday(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("reminders").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("reminders")
      .doc("bob_rem")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("alarms")
      .doc("bob_alarm")
      .update({ active: false, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("checklist")
      .doc("bob_todo")
      .delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("birthdays").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("birthdays")
      .doc("bob_bday")
      .update({ notifyHour: 9, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("birthdays")
      .doc("bob_bday")
      .delete()
  );
});

test("Daily tasks and customizable notification lead times obey rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const now = new Date(Date.now() - 1000);

  // Daily checklist item without dueDate succeeds
  await assertSucceeds(
    userDoc.collection("checklist").doc("daily_1").set({
      userId: ALICE_UID,
      title: "Morning stretch",
      priority: "NORMAL",
      dailyTask: true,
      reminderTime: "07:00",
      notifyTenMinBefore: true,
      notifyMinutesBefore: 15,
      alarmEnabled: true,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Pausing today and completing today succeed
  await assertSucceeds(
    userDoc.collection("checklist").doc("daily_1").update({
      pausedDate: "2026-12-23",
      lastCompletedDate: "2026-12-22",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out-of-range notifyMinutesBefore fails
  await assertFails(
    userDoc.collection("checklist").doc("daily_bad").set({
      userId: ALICE_UID,
      title: "Bad lead time",
      priority: "NORMAL",
      dailyTask: true,
      notifyMinutesBefore: 2000,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Custom notifyMinutesBefore on reminder & alarm succeed
  await assertSucceeds(
    userDoc.collection("reminders").doc("rem_lead").set({
      ...validReminder(ALICE_UID, now),
      notifyMinutesBefore: 30,
    })
  );
  await assertSucceeds(
    userDoc.collection("alarms").doc("alarm_lead").set({
      ...validAlarm(ALICE_UID, now),
      notifyMinutesBefore: 5,
    })
  );

  // Custom notifyDaysBefore on birthday: valid 3 succeeds, invalid 45 fails
  await assertSucceeds(
    userDoc.collection("birthdays").doc("bday_lead").set({
      ...validBirthday(ALICE_UID, now),
      notifyDaysBefore: 3,
    })
  );
  await assertFails(
    userDoc.collection("birthdays").doc("bday_lead_bad").set({
      ...validBirthday(ALICE_UID, now),
      notifyDaysBefore: 45,
    })
  );
});

