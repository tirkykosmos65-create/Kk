const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ADMIN_UID = "admin_super_1";
const ADMIN_EMAIL = "tirkykosmos65@gmail.com";
const OWNER_A_UID = "owner_alpha_1";
const OWNER_B_UID = "owner_beta_2";
const MEMBER_1_UID = "member_one_1";
const MEMBER_2_UID = "member_two_2";
const GYM_A_ID = "gym_alpha_001";
const MEMBER_DOC_ID = "mem_001";

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function validRemindersConfig() {
  return {
    enabled: false,
    whatsappEnabled: true,
    smsEnabled: true,
    messageTemplate: "Hi [Member Name], your gym fee of [Amount] is due on [Due Date].",
    expiryTemplate: "Hi [Member Name], your membership expires on [Due Date].",
    daysBeforeFirst: 7,
    daysBeforeSecond: 3,
    overdueIntervalDays: 3,
    sendTimeUtc: "09:00",
  };
}

function validGymPayload(ownerUid, status = "pending") {
  const ts = pastDate(5000);
  return {
    name: "Apex Iron Fitness",
    status,
    ownerUid,
    ownerName: "Owner Alpha",
    ownerEmail: "alpha@example.com",
    address: "100 Steel Ave, Downtown",
    phone: "+15550101234",
    remindersConfig: validRemindersConfig(),
    memberCount: 0,
    activeMemberCount: 0,
    totalConfirmedRevenue: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMemberPayload(gymId, ownerUid, extra = {}) {
  const ts = pastDate(5000);
  return {
    gymId,
    ownerUid,
    name: "Jordan Blake",
    phone: "+15550199999",
    address: "42 Oak Street",
    joiningDate: "2026-12-01",
    planName: "Monthly Pro",
    planPrice: 79,
    startDate: "2026-12-01",
    expiryDate: "2026-12-31",
    pendingFees: 79,
    status: "active",
    qrCode: `IRONPULSE:${gymId}:${MEMBER_DOC_ID}`,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

// ---------------------------------------------------------------------------
// 1. Unauthenticated Denial
// ---------------------------------------------------------------------------
test("Unauthenticated users are blocked from all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(OWNER_A_UID).get());
  await assertFails(db.collection("gyms").get());
  await assertFails(db.collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID)));
  await assertFails(db.collection("gyms").doc(GYM_A_ID).collection("members").get());
});

// ---------------------------------------------------------------------------
// 2. Role Isolation & Self-Signup Guard (NEVER allow self-signup as admin or member!)
// ---------------------------------------------------------------------------
test("Self-signup: owner succeeds; super_admin & member self-signup strictly denied", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_A_UID, {
    email: "alpha@example.com",
    email_verified: true,
  }).firestore();
  const ts = pastDate();

  // Valid owner self-signup
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_A_UID).set({
      role: "owner",
      displayName: "Owner Alpha",
      email: "alpha@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot escalate own role after signup
  await assertFails(
    ownerDb.collection("users").doc(OWNER_A_UID).update({
      role: "super_admin",
      updatedAt: pastDate(500),
    })
  );

  // Fresh user CANNOT self-signup as super_admin
  const attackerDb = testEnv.authenticatedContext("attacker_1", {
    email: "attacker@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    attackerDb.collection("users").doc("attacker_1").set({
      role: "super_admin",
      displayName: "Evil",
      email: "attacker@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Fresh user CANNOT self-signup as member
  await assertFails(
    attackerDb.collection("users").doc("attacker_1").set({
      role: "member",
      displayName: "Fake Member",
      email: "attacker@example.com",
      gymId: GYM_A_ID,
      memberId: MEMBER_DOC_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Email spoofing test: matching admin email with email_verified: false MUST fail!
  const spoofDb = testEnv.authenticatedContext("spoof_1", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofDb.collection("users").doc("spoof_1").set({
      role: "super_admin",
      displayName: "Spoofed Admin",
      email: ADMIN_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(spoofDb.collection("gyms").get());
});

// ---------------------------------------------------------------------------
// 3. Gym Registration, Pending Lock & Super Admin Approval
// ---------------------------------------------------------------------------
test("Gym lifecycle: owner creates pending only, cannot self-approve, locked until Super Admin approves", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_A_UID, {
    email: "alpha@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Cannot create gym already approved
  await assertFails(
    ownerDb.collection("gyms").doc("gym_cheat").set(validGymPayload(OWNER_A_UID, "approved"))
  );

  // Valid pending gym creation
  await assertSucceeds(
    ownerDb.collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "pending"))
  );

  // Owner cannot self-approve
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).update({
      status: "approved",
      updatedAt: pastDate(500),
    })
  );

  // Pending gym owner CANNOT add members yet
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID)
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID))
  );

  // Owner's filtered query matches rules; unfiltered query fails
  await assertSucceeds(
    ownerDb.collection("gyms").where("ownerUid", "==", OWNER_A_UID).get()
  );
  await assertFails(ownerDb.collection("gyms").get());

  // Super Admin lists all gyms and approves GYM_A_ID
  await assertSucceeds(adminDb.collection("gyms").get());
  await assertSucceeds(
    adminDb.collection("gyms").doc(GYM_A_ID).update({
      status: "approved",
      statusNote: "Verified business phone",
      updatedAt: pastDate(500),
    })
  );

  // Now approved owner CAN add a member (without @DocumentId "id" key!)
  await assertSucceeds(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID)
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID))
  );

  // Shadow Update / @DocumentId "id" field injection rejected
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("members").doc("mem_bad")
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID, { id: "mem_bad" }))
  );
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID)
      .update({ ghostField: true, updatedAt: pastDate(200) })
  );

  // Future timestamp rejected
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("members").doc("mem_future")
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID, { createdAt: new Date(Date.now() + 60000) }))
  );
});

// ---------------------------------------------------------------------------
// 4. Multi-Tenant Isolation Between Owners
// ---------------------------------------------------------------------------
test("Cross-gym isolation: Owner B cannot read or mutate Owner A's gym or members", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "approved"));
    await db.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID)
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID));
  });

  const ownerBDb = testEnv.authenticatedContext(OWNER_B_UID).firestore();
  await assertFails(ownerBDb.collection("gyms").doc(GYM_A_ID).get());
  await assertFails(ownerBDb.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID).get());
  await assertFails(
    ownerBDb.collection("gyms").doc(GYM_A_ID).collection("members").where("ownerUid", "==", OWNER_A_UID).get()
  );
  await assertFails(
    ownerBDb.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID).delete()
  );
});

// ---------------------------------------------------------------------------
// 5. Payment Verification Integrity (NO fake success, webhook-only gateway!)
// ---------------------------------------------------------------------------
test("Payments: Cash/UPI require 2-step confirmation; gateway locked unverified; paid is terminal", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "approved"));
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_A_UID).firestore();
  const paymentsCol = ownerDb.collection("gyms").doc(GYM_A_ID).collection("payments");
  const ts = pastDate(5000);

  const basePay = {
    gymId: GYM_A_ID,
    ownerUid: OWNER_A_UID,
    memberId: MEMBER_DOC_ID,
    memberName: "Jordan Blake",
    memberPhone: "+15550199999",
    planName: "Monthly Pro",
    amount: 79,
    receiptNo: "IP-20261204-001",
    paymentDate: "2026-12-04",
    gatewayVerified: false,
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner CANNOT directly create a paid cash payment (must start pending_confirmation)
  await assertFails(
    paymentsCol.doc("pay_cheat").set({ ...basePay, method: "cash", status: "paid" })
  );

  // Valid cash payment creation -> pending_confirmation
  await assertSucceeds(
    paymentsCol.doc("pay_cash_1").set({ ...basePay, method: "cash", status: "pending_confirmation" })
  );

  // Owner confirms receipt -> transitions to paid
  await assertSucceeds(
    paymentsCol.doc("pay_cash_1").update({
      status: "paid",
      confirmedByUid: OWNER_A_UID,
      confirmedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Terminal state lock: owner CANNOT re-edit a paid payment
  await assertFails(
    paymentsCol.doc("pay_cash_1").update({
      status: "failed",
      updatedAt: pastDate(100),
    })
  );

  // Gateway payment MUST start unverified
  await assertFails(
    paymentsCol.doc("pay_gw_cheat").set({ ...basePay, method: "gateway", status: "paid", gatewayVerified: true })
  );
  await assertSucceeds(
    paymentsCol.doc("pay_gw_1").set({
      ...basePay,
      method: "gateway",
      status: "unverified",
      gatewayOrderId: "order_abc123",
    })
  );

  // Owner CANNOT manually confirm or mark gateway payment paid (webhook only!)
  await assertFails(
    paymentsCol.doc("pay_gw_1").update({
      status: "paid",
      confirmedByUid: OWNER_A_UID,
      confirmedAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    paymentsCol.doc("pay_gw_1").update({
      status: "paid",
      gatewayVerified: true,
      updatedAt: pastDate(200),
    })
  );
});

// ---------------------------------------------------------------------------
// 6. Fee Reminders Honesty & Server-Only System Status
// ---------------------------------------------------------------------------
test("Reminders: client cannot forge 'sent' or mutate server system/reminderStatus", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "approved"));
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_A_UID).firestore();
  const remCol = ownerDb.collection("gyms").doc(GYM_A_ID).collection("reminders");
  const ts = pastDate(2000);

  const baseRem = {
    gymId: GYM_A_ID,
    ownerUid: OWNER_A_UID,
    memberId: MEMBER_DOC_ID,
    memberName: "Jordan Blake",
    memberPhone: "+15550199999",
    expiryDate: "2026-12-31",
    stage: "manual",
    channel: "whatsapp",
    amountDue: 79,
    message: "Hi Jordan Blake, fee $79 due 2026-12-31.",
    dedupeKey: "mem_001_2026-12-31_manual_1",
    triggeredBy: "manual",
    createdAt: ts,
    updatedAt: ts,
  };

  // Client CANNOT fake status: 'sent'
  await assertFails(remCol.doc("rem_fake").set({ ...baseRem, status: "sent" }));

  // Honest skipped_unconfigured succeeds
  await assertSucceeds(
    remCol.doc("rem_honest").set({
      ...baseRem,
      status: "skipped_unconfigured",
      errorMessage: "Backend not deployed",
    })
  );

  // Client CANNOT write system/reminderStatus (only Admin SDK Cloud Functions can!)
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("system").doc("reminderStatus").set({
      gymId: GYM_A_ID,
      ownerUid: OWNER_A_UID,
      backendDeployed: true,
      whatsappReady: true,
      twilioReady: true,
      webhookReady: true,
      updatedAt: ts,
    })
  );
});

// ---------------------------------------------------------------------------
// 7. Member Portal Isolation (sees ONLY their own record, payments & workouts)
// ---------------------------------------------------------------------------
test("Member portal: linked member sees ONLY own record, payments & assigned workouts", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(MEMBER_1_UID).set({
      role: "member",
      displayName: "Jordan Blake",
      email: "jordan@example.com",
      gymId: GYM_A_ID,
      memberId: MEMBER_DOC_ID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "approved"));
    await db.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID)
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID, { memberAuthUid: MEMBER_1_UID }));
    await db.collection("gyms").doc(GYM_A_ID).collection("members").doc("mem_other")
      .set(validMemberPayload(GYM_A_ID, OWNER_A_UID, { memberAuthUid: MEMBER_2_UID, name: "Other Member" }));
    await db.collection("gyms").doc(GYM_A_ID).collection("workouts").doc("wrk_1").set({
      gymId: GYM_A_ID,
      ownerUid: OWNER_A_UID,
      title: "Push Pull Legs",
      level: "intermediate",
      goal: "Hypertrophy",
      weeklySchedule: "Mon/Wed/Fri",
      exercises: [{ day: "Monday", name: "Bench Press", sets: 4, reps: "8-10", restSeconds: 90 }],
      assignedMemberIds: [MEMBER_DOC_ID],
      assignedMemberAuthUids: [MEMBER_1_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const m1Db = testEnv.authenticatedContext(MEMBER_1_UID).firestore();
  await assertSucceeds(m1Db.collection("gyms").doc(GYM_A_ID).get());
  await assertSucceeds(
    m1Db.collection("gyms").doc(GYM_A_ID).collection("members").where("memberAuthUid", "==", MEMBER_1_UID).get()
  );
  await assertSucceeds(
    m1Db.collection("gyms").doc(GYM_A_ID).collection("workouts")
      .where("assignedMemberAuthUids", "array-contains", MEMBER_1_UID).get()
  );

  // Member 1 CANNOT read Member 2 or list unfiltered members
  await assertFails(m1Db.collection("gyms").doc(GYM_A_ID).collection("members").doc("mem_other").get());
  await assertFails(m1Db.collection("gyms").doc(GYM_A_ID).collection("members").get());
  // Member 1 CANNOT update own expiry or pending fees
  await assertFails(
    m1Db.collection("gyms").doc(GYM_A_ID).collection("members").doc(MEMBER_DOC_ID).update({
      pendingFees: 0,
      updatedAt: pastDate(100),
    })
  );
});

// ---------------------------------------------------------------------------
// 8. Attendance Backfill on Member Account Linking (Super Admin only)
// ---------------------------------------------------------------------------
test("Attendance update: Super Admin can backfill memberAuthUid only; Owner/Member denied", async () => {
  const ts = pastDate(5000);
  const attId = `${MEMBER_DOC_ID}_2026-12-04`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("gyms").doc(GYM_A_ID).set(validGymPayload(OWNER_A_UID, "approved"));
    await db.collection("gyms").doc(GYM_A_ID).collection("attendance").doc(attId).set({
      gymId: GYM_A_ID,
      ownerUid: OWNER_A_UID,
      memberId: MEMBER_DOC_ID,
      memberName: "Jordan Blake",
      date: "2026-12-04",
      checkInMethod: "qr",
      checkedInAt: ts,
      createdAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_A_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_1_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Owner and Member CANNOT mutate attendance records
  await assertFails(
    ownerDb.collection("gyms").doc(GYM_A_ID).collection("attendance").doc(attId).update({
      memberAuthUid: MEMBER_1_UID,
    })
  );
  await assertFails(
    memberDb.collection("gyms").doc(GYM_A_ID).collection("attendance").doc(attId).update({
      memberAuthUid: MEMBER_1_UID,
    })
  );

  // Super Admin CANNOT tamper with immutable attendance fields (date/checkInMethod)
  await assertFails(
    adminDb.collection("gyms").doc(GYM_A_ID).collection("attendance").doc(attId).update({
      memberAuthUid: MEMBER_1_UID,
      date: "2026-12-01",
    })
  );

  // Super Admin CAN backfill memberAuthUid cleanly
  await assertSucceeds(
    adminDb.collection("gyms").doc(GYM_A_ID).collection("attendance").doc(attId).update({
      memberAuthUid: MEMBER_1_UID,
    })
  );

  // Linked member can now read their historical attendance
  await assertSucceeds(
    memberDb.collection("gyms").doc(GYM_A_ID).collection("attendance")
      .where("memberAuthUid", "==", MEMBER_1_UID).get()
  );
});

