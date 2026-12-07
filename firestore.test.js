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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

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

test("Default deny: unauthenticated reads & writes are blocked", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE).collection("tasks").get());
  await assertFails(unauth.collection("users").doc(ALICE).collection("subjects").get());
  await assertFails(
    unauth.collection("users").doc(ALICE).collection("tasks").doc("t1").set({
      title: "Sneaky task",
      priority: "HIGH",
      durationMin: 30,
      autoSchedule: true,
      pinned: false,
      completed: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice's data", async () => {
  const t = pastDate();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE).collection("tasks").doc("alice_task").set({
      title: "Private study block",
      priority: "HIGH",
      durationMin: 60,
      autoSchedule: true,
      pinned: false,
      completed: false,
      createdAt: t,
      updatedAt: t,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("tasks").doc("alice_task").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("tasks").doc("alice_task").update({
      completed: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE).collection("tasks").doc("alice_task").delete());
});

test("Settings: owner creates and updates preferences; rejects invalid hours or extra keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const t = pastDate(10000);
  const prefsRef = aliceDb.collection("users").doc(ALICE).collection("settings").doc("preferences");

  await assertSucceeds(
    prefsRef.set({
      gradingScale: "DE_1_6",
      activeSemester: "2026/27 Term 1",
      workDayStartMin: 480,
      workDayEndMin: 1260,
      bufferMin: 10,
      weatherCity: "Berlin",
      weatherLat: 52.52,
      weatherLon: 13.405,
      useFahrenheit: false,
      useDynamicColor: true,
      themeMode: "SYSTEM",
      weekParityMode: "A",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Partial update succeeds (including daily calories)
  await assertSucceeds(
    prefsRef.update({
      gradingScale: "DE_ABITUR_15",
      bufferMin: 15,
      dailyCaloriesConsumed: 1450,
      dailyCaloriesGoal: 2400,
      caloriesDateEpochDay: 20794,
      updatedAt: pastDate(1000),
    })
  );

  // Out-of-range calorie goal rejected
  await assertFails(
    prefsRef.update({
      dailyCaloriesGoal: 100,
      updatedAt: pastDate(1000),
    })
  );

  // Negative calories rejected
  await assertFails(
    prefsRef.update({
      dailyCaloriesConsumed: -50,
      updatedAt: pastDate(1000),
    })
  );

  // Invalid window (end <= start) rejected
  await assertFails(
    prefsRef.update({
      workDayStartMin: 1200,
      workDayEndMin: 600,
      updatedAt: pastDate(1000),
    })
  );

  // Wrong settings doc id rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("settings").doc("other_doc").set({
      gradingScale: "DE_1_6",
      activeSemester: "Term 1",
      workDayStartMin: 480,
      workDayEndMin: 1260,
      bufferMin: 10,
      weatherCity: "Berlin",
      weatherLat: 52.52,
      weatherLon: 13.405,
      useFahrenheit: false,
      useDynamicColor: true,
      themeMode: "SYSTEM",
      weekParityMode: "A",
      createdAt: t,
      updatedAt: t,
    })
  );
});

test("Tasks: owner CRUD, partial toggle, reschedule, ghost-field & future-timestamp denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const t = pastDate(10000);
  const tasksCol = aliceDb.collection("users").doc(ALICE).collection("tasks");

  // Empty list succeeds (rules do not reference existing() on user-scoped list)
  await assertSucceeds(tasksCol.get());

  // Valid create (no @DocumentId `id` field, optional null keys omitted)
  await assertSucceeds(
    tasksCol.doc("task_1").set({
      title: "Linear Algebra sheet 4",
      priority: "URGENT",
      durationMin: 60,
      dueEpochDay: 20795,
      autoSchedule: true,
      pinned: false,
      completed: false,
      scheduledDateEpochDay: 20793,
      scheduledStartMin: 900,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Partial toggle completion
  await assertSucceeds(
    tasksCol.doc("task_1").update({
      completed: true,
      updatedAt: pastDate(1000),
    })
  );

  // Partial reschedule/pin
  await assertSucceeds(
    tasksCol.doc("task_1").update({
      scheduledDateEpochDay: 20794,
      scheduledStartMin: 600,
      pinned: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field / @DocumentId `id`
  await assertFails(
    tasksCol.doc("task_ghost").set({
      id: "task_ghost",
      title: "Bad doc",
      priority: "LOW",
      durationMin: 30,
      autoSchedule: false,
      pinned: false,
      completed: false,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    tasksCol.doc("task_1").update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    tasksCol.doc("task_future").set({
      title: "Future task",
      priority: "MEDIUM",
      durationMin: 30,
      autoSchedule: false,
      pinned: false,
      completed: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Calendar Events: valid create, update, delete; rejects endMin <= startMin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const t = pastDate(10000);
  const eventsCol = aliceDb.collection("users").doc(ALICE).collection("events");

  await assertSucceeds(
    eventsCol.doc("evt_1").set({
      title: "Physics Midterm",
      location: "Hall B",
      dateEpochDay: 20795,
      startMin: 540,
      endMin: 660,
      eventType: "EXAM",
      colorIndex: 2,
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertFails(
    eventsCol.doc("evt_bad").set({
      title: "Backwards event",
      dateEpochDay: 20795,
      startMin: 660,
      endMin: 540,
      eventType: "PERSONAL",
      colorIndex: 0,
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(eventsCol.doc("evt_1").delete());
});

test("Subjects, Grades & ClassSlots: relational parent existence check enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const t = pastDate(10000);
  const subjectsCol = aliceDb.collection("users").doc(ALICE).collection("subjects");
  const gradesCol = aliceDb.collection("users").doc(ALICE).collection("grades");
  const slotsCol = aliceDb.collection("users").doc(ALICE).collection("classSlots");

  // Orphan grade without existing subject fails
  await assertFails(
    gradesCol.doc("g_orphan").set({
      subjectId: "subj_missing",
      title: "Quiz 1",
      category: "WRITTEN",
      score: 1.7,
      entryWeight: 1.0,
      dateEpochDay: 20790,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Create valid subject
  await assertSucceeds(
    subjectsCol.doc("subj_math").set({
      name: "Mathematics",
      semester: "2026/27 Term 1",
      teacher: "Dr. Weber",
      colorIndex: 0,
      creditWeight: 1.0,
      targetGrade: 1.7,
      writtenWeight: 50,
      oralWeight: 30,
      homeworkWeight: 20,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Grade referencing existing subject succeeds
  await assertSucceeds(
    gradesCol.doc("g_1").set({
      subjectId: "subj_math",
      title: "Calculus Exam",
      category: "WRITTEN",
      score: 1.3,
      entryWeight: 2.0,
      dateEpochDay: 20790,
      notes: "Strong integration section",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Updating grade subjectId is forbidden (immutable parent reference)
  await assertFails(
    gradesCol.doc("g_1").update({
      subjectId: "subj_other",
      updatedAt: pastDate(1000),
    })
  );

  // ClassSlot referencing existing subject succeeds
  await assertSucceeds(
    slotsCol.doc("slot_1").set({
      subjectId: "subj_math",
      dayOfWeek: 1,
      startMin: 510,
      endMin: 600,
      room: "R204",
      weekParity: "ALL",
      createdAt: t,
      updatedAt: t,
    })
  );
});
