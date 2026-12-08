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
const WORKER_UID = "worker_789";
const MANAGER_UID = "manager_321";
const OUTSIDER_UID = "outsider_999";
const PUMP_ALICE = "PUMP-7K92X4B8";
const PUMP_ALICE_2 = "PUMP-8M31Q6Z9";
const PUMP_BOB = "PUMP-5T84K2C7";

const OWNER_PERMS = {
  canRecordSales: true,
  canManageStock: true,
  canManageExpenses: true,
  canManageCredit: true,
  canViewReports: true,
  canViewProfit: true,
  canManageEmployees: true,
  canManageSettings: true,
};

const MANAGER_PERMS = {
  canRecordSales: true,
  canManageStock: true,
  canManageExpenses: true,
  canManageCredit: true,
  canViewReports: true,
  canViewProfit: true,
  canManageEmployees: true,
  canManageSettings: false,
};

const WORKER_PERMS = {
  canRecordSales: true,
  canManageStock: false,
  canManageExpenses: false,
  canManageCredit: true,
  canViewReports: false,
  canViewProfit: false,
  canManageEmployees: false,
  canManageSettings: false,
};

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

async function seedUserProfile(uid, name, email) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const ts = new Date(Date.now() - 20000);
    await context.firestore().collection("users").doc(uid).set({
      userId: uid,
      name,
      email,
      createdAt: ts,
      lastLoginAt: ts,
    });
  });
}

async function seedRegisteredPump(ownerUid, ownerName, ownerEmail, pumpId, pumpName) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const ts = new Date(Date.now() - 20000);
    const db = context.firestore();
    await db.collection("petrolPumps").doc(pumpId).set({
      pumpId,
      pumpName,
      address: "NH-48",
      contactNumber: "9876543210",
      ownerUid,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("petrolPumps").doc(pumpId).collection("members").doc(ownerUid).set({
      uid: ownerUid,
      pumpId,
      name: ownerName,
      email: ownerEmail,
      emailLower: ownerEmail.toLowerCase(),
      role: "OWNER",
      status: "ACTIVE",
      permissions: OWNER_PERMS,
      joinedAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ownerUid).set({
      userId: ownerUid,
      name: ownerName,
      email: ownerEmail,
      primaryPumpId: pumpId,
      primaryRole: "OWNER",
      pumpMemberships: {
        [pumpId]: {
          pumpId,
          pumpName,
          role: "OWNER",
          status: "ACTIVE",
        },
      },
      createdAt: ts,
      lastLoginAt: ts,
    });
  });
}

function verifiedAuthContext(uid, email) {
  return testEnv.authenticatedContext(uid, {
    email,
    email_verified: true,
  });
}

test("Unauthenticated user cannot read, list, create, update, or delete users, pumps, members, or invitations", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("petrolPumps").doc(PUMP_ALICE).get());
  await assertFails(unauthDb.collection("petrolPumps").get());
  await assertFails(
    unauthDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(ALICE_UID).get()
  );
  await assertFails(unauthDb.collection("pumpInvitations").get());
  await assertFails(
    unauthDb.collection("petrolPumps").doc(PUMP_BOB).set({
      pumpId: PUMP_BOB,
      pumpName: "Fake Pump",
      ownerUid: ALICE_UID,
      status: "ACTIVE",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile login create, partial update, and anti-tampering bounds work cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Sharma",
      email: "alice@example.com",
      profilePhoto: "https://lh3.googleusercontent.com/a/alice",
      createdAt: created,
      lastLoginAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Alice S.",
      email: "alice@example.com",
      lastLoginAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      primaryPumpId: PUMP_BOB,
      primaryRole: "OWNER",
      pumpMemberships: {
        [PUMP_BOB]: { pumpId: PUMP_BOB, pumpName: "Spoof", role: "OWNER", status: "ACTIVE" },
      },
      lastLoginAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can atomically register a unique petrol pump via transaction", async () => {
  await seedUserProfile(ALICE_UID, "Alice Sharma", "alice@example.com");
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).get());

  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      const ts = new Date(Date.now() - 1000);
      const pumpRef = aliceDb.collection("petrolPumps").doc(PUMP_ALICE);
      const memberRef = pumpRef.collection("members").doc(ALICE_UID);
      const userRef = aliceDb.collection("users").doc(ALICE_UID);

      tx.set(pumpRef, {
        pumpId: PUMP_ALICE,
        pumpName: "Shree Highway Fuel",
        address: "NH-48, Pune",
        contactNumber: "+91 9876543210",
        ownerUid: ALICE_UID,
        status: "ACTIVE",
        createdAt: ts,
        updatedAt: ts,
      });

      tx.set(memberRef, {
        uid: ALICE_UID,
        pumpId: PUMP_ALICE,
        name: "Alice Sharma",
        email: "alice@example.com",
        emailLower: "alice@example.com",
        role: "OWNER",
        status: "ACTIVE",
        permissions: OWNER_PERMS,
        joinedAt: ts,
        updatedAt: ts,
      });

      tx.update(userRef, {
        primaryPumpId: PUMP_ALICE,
        primaryRole: "OWNER",
        pumpMemberships: {
          [PUMP_ALICE]: {
            pumpId: PUMP_ALICE,
            pumpName: "Shree Highway Fuel",
            role: "OWNER",
            status: "ACTIVE",
          },
        },
        lastLoginAt: ts,
      });
    })
  );

  await assertSucceeds(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).get());
  await assertSucceeds(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").get());
});

test("Duplicate pump registration by the same owner is rejected", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(
    aliceDb.runTransaction(async (tx) => {
      const ts = new Date(Date.now() - 1000);
      const pumpRef = aliceDb.collection("petrolPumps").doc(PUMP_ALICE_2);
      const memberRef = pumpRef.collection("members").doc(ALICE_UID);
      const userRef = aliceDb.collection("users").doc(ALICE_UID);

      tx.set(pumpRef, {
        pumpId: PUMP_ALICE_2,
        pumpName: "Second Duplicate Pump",
        ownerUid: ALICE_UID,
        status: "ACTIVE",
        createdAt: ts,
        updatedAt: ts,
      });
      tx.set(memberRef, {
        uid: ALICE_UID,
        pumpId: PUMP_ALICE_2,
        name: "Alice Sharma",
        email: "alice@example.com",
        emailLower: "alice@example.com",
        role: "OWNER",
        status: "ACTIVE",
        permissions: OWNER_PERMS,
        joinedAt: ts,
        updatedAt: ts,
      });
      tx.update(userRef, {
        primaryPumpId: PUMP_ALICE_2,
        primaryRole: "OWNER",
        pumpMemberships: {
          [PUMP_ALICE_2]: {
            pumpId: PUMP_ALICE_2,
            pumpName: "Second Duplicate Pump",
            role: "OWNER",
            status: "ACTIVE",
          },
        },
        lastLoginAt: ts,
      });
    })
  );
});

test("Phase 4: Owner invites Manager/Worker, verified invitee accepts atomically, and shares same pump workspace", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedUserProfile(WORKER_UID, "Raju Worker", "raju@example.com");

  const aliceDb = verifiedAuthContext(ALICE_UID, "alice@example.com").firestore();
  const workerDb = verifiedAuthContext(WORKER_UID, "raju@example.com").firestore();
  const ts = new Date(Date.now() - 2000);
  const futureExpiry = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const invId = "INV_SECURE_TOKEN_001";
  const token = "tok_9f8e7d6c5b4a32109876543210fedcba";

  // Owner creates invitation for WORKER
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc(invId).set({
      invitationId: invId,
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "Raju@Example.com",
      invitedEmailLower: "raju@example.com",
      invitedName: "Raju Worker",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );

  // Owner queries their sent invitations
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").where("invitedByUid", "==", ALICE_UID).get()
  );

  // Verified invited user queries invitations matching their lowercased email
  await assertSucceeds(
    workerDb.collection("pumpInvitations").where("invitedEmailLower", "==", "raju@example.com").get()
  );

  // Outsider or unverified-email spoof CANNOT query or read Raju's invitation
  const spoofDb = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "raju@example.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofDb.collection("pumpInvitations").where("invitedEmailLower", "==", "raju@example.com").get()
  );
  await assertFails(spoofDb.collection("pumpInvitations").doc(invId).get());

  const wrongUserDb = verifiedAuthContext(BOB_UID, "bob@example.com").firestore();
  await assertFails(wrongUserDb.collection("pumpInvitations").doc(invId).get());
  await assertFails(wrongUserDb.collection("pumpInvitations").get());

  // Raju accepts invitation atomically (updates invitation -> ACCEPTED, creates member -> ACTIVE, links users/{uid})
  await assertSucceeds(
    workerDb.runTransaction(async (tx) => {
      const acceptTs = new Date(Date.now() - 500);
      const invRef = workerDb.collection("pumpInvitations").doc(invId);
      const memberRef = workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID);
      const userRef = workerDb.collection("users").doc(WORKER_UID);

      tx.update(invRef, {
        status: "ACCEPTED",
        acceptedByUid: WORKER_UID,
        respondedAt: acceptTs,
        updatedAt: acceptTs,
      });
      tx.set(memberRef, {
        uid: WORKER_UID,
        pumpId: PUMP_ALICE,
        name: "Raju Worker",
        email: "raju@example.com",
        emailLower: "raju@example.com",
        role: "WORKER",
        status: "ACTIVE",
        permissions: WORKER_PERMS,
        acceptedInvitationId: invId,
        joinedAt: acceptTs,
        updatedAt: acceptTs,
      });
      tx.update(userRef, {
        primaryPumpId: PUMP_ALICE,
        primaryRole: "WORKER",
        pumpMemberships: {
          [PUMP_ALICE]: {
            pumpId: PUMP_ALICE,
            pumpName: "Alice Fuel",
            role: "WORKER",
            status: "ACTIVE",
          },
        },
        lastLoginAt: acceptTs,
      });
    })
  );

  // Active worker can now read the shared pump and view pump members directory
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_ALICE).get());
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").get());

  // Active worker CANNOT edit pump details, invite new members, or modify another member's permissions
  await assertFails(
    workerDb.collection("petrolPumps").doc(PUMP_ALICE).update({
      pumpName: "Worker Hijack",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    workerDb.collection("pumpInvitations").doc("INV_UNAUTHORIZED_01").set({
      invitationId: "INV_UNAUTHORIZED_01",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "friend@example.com",
      invitedEmailLower: "friend@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: WORKER_UID,
      invitedByName: "Raju Worker",
      invitedByEmail: "raju@example.com",
      status: "PENDING",
      invitationToken: token,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );
  await assertFails(
    workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID).update({
      role: "OWNER",
      permissions: OWNER_PERMS,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Phase 4: Privilege escalation on accept, expired invites, reuse, and joining by Pump ID alone all fail", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedUserProfile(MANAGER_UID, "Meera Manager", "meera@example.com");
  await seedUserProfile(OUTSIDER_UID, "Outsider", "outsider@example.com");

  const aliceDb = verifiedAuthContext(ALICE_UID, "alice@example.com").firestore();
  const managerDb = verifiedAuthContext(MANAGER_UID, "meera@example.com").firestore();
  const outsiderDb = verifiedAuthContext(OUTSIDER_UID, "outsider@example.com").firestore();

  const ts = new Date(Date.now() - 10000);
  const futureExpiry = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const pastExpiry = new Date(Date.now() - 5000);
  const token = "tok_abcdef1234567890abcdef1234567890";

  // Owner cannot invite someone with role OWNER
  await assertFails(
    aliceDb.collection("pumpInvitations").doc("INV_OWNER_BAD").set({
      invitationId: "INV_OWNER_BAD",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "meera@example.com",
      invitedEmailLower: "meera@example.com",
      role: "OWNER",
      permissions: OWNER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );

  // Valid WORKER invitation for Meera
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_MEERA_1").set({
      invitationId: "INV_MEERA_1",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "meera@example.com",
      invitedEmailLower: "meera@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );

  // Escalation attack: Meera tries to accept as MANAGER with OWNER_PERMS -> MUST FAIL
  await assertFails(
    managerDb.runTransaction(async (tx) => {
      const acceptTs = new Date(Date.now() - 500);
      tx.update(managerDb.collection("pumpInvitations").doc("INV_MEERA_1"), {
        status: "ACCEPTED",
        acceptedByUid: MANAGER_UID,
        respondedAt: acceptTs,
        updatedAt: acceptTs,
      });
      tx.set(
        managerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(MANAGER_UID),
        {
          uid: MANAGER_UID,
          pumpId: PUMP_ALICE,
          name: "Meera Manager",
          email: "meera@example.com",
          emailLower: "meera@example.com",
          role: "MANAGER",
          status: "ACTIVE",
          permissions: OWNER_PERMS,
          acceptedInvitationId: "INV_MEERA_1",
          joinedAt: acceptTs,
          updatedAt: acceptTs,
        }
      );
      tx.update(managerDb.collection("users").doc(MANAGER_UID), {
        primaryPumpId: PUMP_ALICE,
        primaryRole: "MANAGER",
        pumpMemberships: {
          [PUMP_ALICE]: { pumpId: PUMP_ALICE, pumpName: "Alice Fuel", role: "MANAGER", status: "ACTIVE" },
        },
        lastLoginAt: acceptTs,
      });
    })
  );

  // Seed an expired invitation directly and verify invitee CANNOT accept it
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("pumpInvitations").doc("INV_EXPIRED_1").set({
      invitationId: "INV_EXPIRED_1",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "outsider@example.com",
      invitedEmailLower: "outsider@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: pastExpiry,
    });
  });

  await assertFails(
    outsiderDb.runTransaction(async (tx) => {
      const acceptTs = new Date(Date.now() - 500);
      tx.update(outsiderDb.collection("pumpInvitations").doc("INV_EXPIRED_1"), {
        status: "ACCEPTED",
        acceptedByUid: OUTSIDER_UID,
        respondedAt: acceptTs,
        updatedAt: acceptTs,
      });
      tx.set(
        outsiderDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(OUTSIDER_UID),
        {
          uid: OUTSIDER_UID,
          pumpId: PUMP_ALICE,
          name: "Outsider",
          email: "outsider@example.com",
          emailLower: "outsider@example.com",
          role: "WORKER",
          status: "ACTIVE",
          permissions: WORKER_PERMS,
          acceptedInvitationId: "INV_EXPIRED_1",
          joinedAt: acceptTs,
          updatedAt: acceptTs,
        }
      );
      tx.update(outsiderDb.collection("users").doc(OUTSIDER_UID), {
        primaryPumpId: PUMP_ALICE,
        primaryRole: "WORKER",
        pumpMemberships: {
          [PUMP_ALICE]: { pumpId: PUMP_ALICE, pumpName: "Alice Fuel", role: "WORKER", status: "ACTIVE" },
        },
        lastLoginAt: acceptTs,
      });
    })
  );

  // Outsider cannot join pump by Pump ID alone without an invitation
  await assertFails(
    outsiderDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(OUTSIDER_UID).set({
      uid: OUTSIDER_UID,
      pumpId: PUMP_ALICE,
      name: "Outsider",
      email: "outsider@example.com",
      emailLower: "outsider@example.com",
      role: "WORKER",
      status: "ACTIVE",
      permissions: WORKER_PERMS,
      joinedAt: ts,
      updatedAt: ts,
    })
  );
});

test("Phase 4: Owner resends/cancels invitations, updates member role/permissions, deactivates member, and invitee can reject", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedUserProfile(WORKER_UID, "Raju Worker", "raju@example.com");

  const aliceDb = verifiedAuthContext(ALICE_UID, "alice@example.com").firestore();
  const workerDb = verifiedAuthContext(WORKER_UID, "raju@example.com").firestore();
  const ts = new Date(Date.now() - 5000);
  const futureExpiry = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const token1 = "tok_initial_12345678901234567890";
  const token2 = "tok_resent_098765432109876543210";

  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_LIFE_1").set({
      invitationId: "INV_LIFE_1",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "raju@example.com",
      invitedEmailLower: "raju@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token1,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );

  // Owner resends with upgraded role & rotated token
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_LIFE_1").update({
      status: "PENDING",
      role: "MANAGER",
      permissions: MANAGER_PERMS,
      invitationToken: token2,
      expiresAt: new Date(Date.now() + 8 * 24 * 60 * 60 * 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Worker rejects invitation
  await assertSucceeds(
    workerDb.collection("pumpInvitations").doc("INV_LIFE_1").update({
      status: "REJECTED",
      acceptedByUid: WORKER_UID,
      respondedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner sends new invite -> cancels -> resends -> Worker accepts -> Owner promotes/updates permissions & deactivates
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_LIFE_2").set({
      invitationId: "INV_LIFE_2",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "raju@example.com",
      invitedEmailLower: "raju@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: token1,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_LIFE_2").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Cancelled invite cannot be accepted by worker
  await assertFails(
    workerDb.collection("pumpInvitations").doc("INV_LIFE_2").update({
      status: "ACCEPTED",
      acceptedByUid: WORKER_UID,
      respondedAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Owner resends INV_LIFE_2
  await assertSucceeds(
    aliceDb.collection("pumpInvitations").doc("INV_LIFE_2").update({
      status: "PENDING",
      invitationToken: token2,
      expiresAt: new Date(Date.now() + 7 * 24 * 60 * 60 * 1000),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Worker accepts INV_LIFE_2
  await assertSucceeds(
    workerDb.runTransaction(async (tx) => {
      const acceptTs = new Date(Date.now() - 100);
      tx.update(workerDb.collection("pumpInvitations").doc("INV_LIFE_2"), {
        status: "ACCEPTED",
        acceptedByUid: WORKER_UID,
        respondedAt: acceptTs,
        updatedAt: acceptTs,
      });
      tx.set(
        workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID),
        {
          uid: WORKER_UID,
          pumpId: PUMP_ALICE,
          name: "Raju Worker",
          email: "raju@example.com",
          emailLower: "raju@example.com",
          role: "WORKER",
          status: "ACTIVE",
          permissions: WORKER_PERMS,
          acceptedInvitationId: "INV_LIFE_2",
          joinedAt: acceptTs,
          updatedAt: acceptTs,
        }
      );
      tx.update(workerDb.collection("users").doc(WORKER_UID), {
        primaryPumpId: PUMP_ALICE,
        primaryRole: "WORKER",
        pumpMemberships: {
          [PUMP_ALICE]: { pumpId: PUMP_ALICE, pumpName: "Alice Fuel", role: "WORKER", status: "ACTIVE" },
        },
        lastLoginAt: acceptTs,
      });
    })
  );

  // Owner promotes Raju to MANAGER with MANAGER_PERMS
  await assertSucceeds(
    aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID).update({
      role: "MANAGER",
      permissions: MANAGER_PERMS,
      updatedAt: new Date(Date.now() - 50),
    })
  );

  // Owner deactivates Raju
  await assertSucceeds(
    aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID).update({
      status: "INACTIVE",
      updatedAt: new Date(Date.now() - 25),
    })
  );

  // Owner cannot delete or deactivate themselves (the OWNER)
  await assertFails(
    aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(ALICE_UID).update({
      status: "INACTIVE",
      updatedAt: new Date(Date.now() - 10),
    })
  );
  await assertFails(
    aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(ALICE_UID).delete()
  );
});

async function seedPumpMember(pumpId, uid, name, email, role, permissions, status = "ACTIVE") {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const ts = new Date(Date.now() - 15000);
    const db = context.firestore();
    await db.collection("petrolPumps").doc(pumpId).collection("members").doc(uid).set({
      uid,
      pumpId,
      name,
      email,
      emailLower: email.toLowerCase(),
      role,
      status,
      permissions,
      joinedAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(uid).set({
      userId: uid,
      name,
      email,
      primaryPumpId: pumpId,
      primaryRole: role,
      pumpMemberships: {
        [pumpId]: {
          pumpId,
          pumpName: "Alice Fuel",
          role,
          status,
        },
      },
      createdAt: ts,
      lastLoginAt: ts,
    });
  });
}

function syncEnvelope(uid, name, pumpId, syncId, ts, deleted = false) {
  const base = {
    syncId,
    pumpId,
    deleted,
    clientCreatedAt: ts.getTime(),
    clientUpdatedAt: ts.getTime(),
    createdByUid: uid,
    createdByName: name,
    updatedByUid: uid,
    updatedByName: name,
    createdAt: ts,
    updatedAt: ts,
  };
  if (deleted) {
    base.deletedAtMillis = ts.getTime();
    base.deletedByUid = uid;
  }
  return base;
}

test("Phase 5: Owner configures tanks & stockSummary, Worker records sales transaction & soft-deletes, restricted collections blocked", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  const restrictedWorkerPerms = {
    canRecordSales: true,
    canManageStock: false,
    canManageExpenses: false,
    canManageCredit: false,
    canViewReports: false,
    canViewProfit: false,
    canManageEmployees: false,
    canManageSettings: false,
  };
  await seedPumpMember(
    PUMP_ALICE,
    WORKER_UID,
    "Raju Worker",
    "raju@example.com",
    "WORKER",
    restrictedWorkerPerms
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const workerDb = testEnv.authenticatedContext(WORKER_UID, { email: "raju@example.com", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID, { email: "out@example.com", email_verified: true }).firestore();

  const ts = new Date(Date.now() - 5000);
  const pumpRef = aliceDb.collection("petrolPumps").doc(PUMP_ALICE);

  // Owner initializes tankConfig & stockSummary for PETROL
  await assertSucceeds(
    pumpRef.collection("tankConfig").doc("PETROL").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, `${PUMP_ALICE}_PETROL`, ts),
      fuelType: "PETROL",
      capacityLitres: 20000,
      openingStockLitres: 10000,
      lowStockLimitLitres: 2000,
      defaultPricePerLitre: 105.5,
      lastUpdatedMillis: ts.getTime(),
    })
  );
  await assertSucceeds(
    pumpRef.collection("stockSummary").doc("PETROL").set({
      pumpId: PUMP_ALICE,
      fuelType: "PETROL",
      openingStockLitres: 10000,
      totalReceivedLitres: 0,
      totalSoldLitres: 0,
      totalAdjustedLitres: 0,
      currentStockLitres: 10000,
      lastEventSyncId: `${PUMP_ALICE}_PETROL`,
      updatedByUid: ALICE_UID,
      updatedByName: "Alice Sharma",
      updatedAt: ts,
    })
  );

  // Worker can read tankConfig & stockSummary
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("tankConfig").doc("PETROL").get());
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("stockSummary").doc("PETROL").get());

  // Worker CANNOT modify tankConfig
  await assertFails(
    workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("tankConfig").doc("PETROL").update({
      openingStockLitres: 99999,
      updatedByUid: WORKER_UID,
      updatedByName: "Raju Worker",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Worker records a sale in a Firestore transaction updating stockSummary.totalSoldLitres & currentStockLitres
  const workerPumpRef = workerDb.collection("petrolPumps").doc(PUMP_ALICE);
  const saleSyncId = "sale_sync_001";
  const saleTs = new Date(Date.now() - 4000);
  await assertSucceeds(
    workerDb.runTransaction(async (tx) => {
      const sumRef = workerPumpRef.collection("stockSummary").doc("PETROL");
      const snap = await tx.get(sumRef);
      const data = snap.data();
      tx.set(workerPumpRef.collection("sales").doc(saleSyncId), {
        ...syncEnvelope(WORKER_UID, "Raju Worker", PUMP_ALICE, saleSyncId, saleTs),
        fuelType: "PETROL",
        litresSold: 50,
        totalAmount: 5275,
        paymentMethod: "CASH",
        timestampMillis: saleTs.getTime(),
        note: "Shift 1",
      });
      tx.update(sumRef, {
        totalSoldLitres: data.totalSoldLitres + 50,
        currentStockLitres: data.currentStockLitres - 50,
        lastEventSyncId: saleSyncId,
        updatedByUid: WORKER_UID,
        updatedByName: "Raju Worker",
        updatedAt: saleTs,
      });
    })
  );

  // Worker CANNOT tamper with openingStockLitres or totalReceivedLitres in stockSummary
  await assertFails(
    workerPumpRef.collection("stockSummary").doc("PETROL").update({
      openingStockLitres: 50000,
      updatedByUid: WORKER_UID,
      updatedByName: "Raju Worker",
      updatedAt: new Date(Date.now() - 2500),
    })
  );
  await assertFails(
    workerPumpRef.collection("stockSummary").doc("PETROL").update({
      totalReceivedLitres: 1000,
      updatedByUid: WORKER_UID,
      updatedByName: "Raju Worker",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Worker can soft-delete the sale (tombstone), CANNOT hard-delete it
  const delTs = new Date(Date.now() - 2000);
  await assertSucceeds(
    workerPumpRef.collection("sales").doc(saleSyncId).update({
      deleted: true,
      deletedAtMillis: delTs.getTime(),
      deletedByUid: WORKER_UID,
      clientUpdatedAt: delTs.getTime(),
      updatedByUid: WORKER_UID,
      updatedByName: "Raju Worker",
      updatedAt: delTs,
    })
  );
  await assertFails(workerPumpRef.collection("sales").doc(saleSyncId).delete());

  // Worker is blocked from reading/writing deliveries, expenses, creditRecords, employees, dailyClosings
  await assertFails(workerPumpRef.collection("deliveries").get());
  await assertFails(workerPumpRef.collection("expenses").get());
  await assertFails(workerPumpRef.collection("creditRecords").get());
  await assertFails(workerPumpRef.collection("employees").get());
  await assertFails(workerPumpRef.collection("dailyClosings").get());

  // Outsider is blocked from reading sales or stockSummary
  await assertFails(outsiderDb.collection("petrolPumps").doc(PUMP_ALICE).collection("stockSummary").doc("PETROL").get());
  await assertFails(outsiderDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").get());
});

test("Phase 5: Manager full operational sync, employee photoPath exclusion, hard-delete rejection, and inactive revocation", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedPumpMember(
    PUMP_ALICE,
    MANAGER_UID,
    "Meera Manager",
    "meera@example.com",
    "MANAGER",
    MANAGER_PERMS
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: "meera@example.com", email_verified: true }).firestore();
  const pumpRef = managerDb.collection("petrolPumps").doc(PUMP_ALICE);
  const ts = new Date(Date.now() - 5000);

  // Manager records delivery, stock adjustment, expense, credit record + payment, employee, daily closing, margin config, other income
  await assertSucceeds(
    pumpRef.collection("deliveries").doc("del_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "del_001", ts),
      fuelType: "DIESEL",
      litresReceived: 4000,
      purchaseAmount: 360000,
      timestampMillis: ts.getTime(),
      note: "Tanker #12",
    })
  );
  await assertSucceeds(
    pumpRef.collection("stockAdjustments").doc("adj_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "adj_001", ts),
      fuelType: "DIESEL",
      previousStockLitres: 4000,
      newStockLitres: 3980,
      deltaLitres: -20,
      timestampMillis: ts.getTime(),
      reason: "Dip calibration",
    })
  );
  await assertSucceeds(
    pumpRef.collection("expenses").doc("exp_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "exp_001", ts),
      category: "Electricity",
      amount: 1850,
      paymentMethod: "UPI",
      dateMillis: ts.getTime(),
      description: "Monthly bill",
    })
  );
  await assertSucceeds(
    pumpRef.collection("creditRecords").doc("cred_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "cred_001", ts),
      personName: "Ravi Logistics",
      phoneNumber: "9876543210",
      creditAmount: 15000,
      creditDateMillis: ts.getTime(),
      description: "Fleet diesel",
      createdAtMillis: ts.getTime(),
    })
  );
  await assertSucceeds(
    pumpRef.collection("creditPayments").doc("pay_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "pay_001", ts),
      creditSyncId: "cred_001",
      amountPaid: 5000,
      paymentDateMillis: ts.getTime(),
      note: "Partial UPI",
    })
  );
  await assertSucceeds(
    pumpRef.collection("employees").doc("emp_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "emp_001", ts),
      name: "Suresh Kumar",
      phone: "9988776655",
      role: "Attendant",
      salaryAmount: 14000,
      salaryCycle: "Monthly",
      status: "ACTIVE",
      joinedDateMillis: ts.getTime(),
    })
  );
  // Device-local photoPath MUST be rejected by Firestore rules
  await assertFails(
    pumpRef.collection("employees").doc("emp_bad_photo").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "emp_bad_photo", ts),
      name: "Suresh Kumar",
      phone: "9988776655",
      role: "Attendant",
      salaryAmount: 14000,
      salaryCycle: "Monthly",
      status: "ACTIVE",
      joinedDateMillis: ts.getTime(),
      photoPath: "/data/user/0/local.jpg",
    })
  );
  await assertSucceeds(
    pumpRef.collection("dailyClosings").doc("2026-11-26").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, `${PUMP_ALICE}_2026-11-26`, ts),
      dateKey: "2026-11-26",
      dateMillis: ts.getTime(),
      petrolOpening: 10000,
      petrolReceived: 0,
      petrolSold: 100,
      petrolClosing: 9900,
      dieselOpening: 0,
      dieselReceived: 4000,
      dieselSold: 0,
      dieselClosing: 3980,
      totalSalesAmount: 10500,
      cashSales: 10500,
      upiSales: 0,
      cardSales: 0,
      creditSales: 0,
      totalExpenses: 1850,
      closedAtMillis: ts.getTime(),
      note: "Closed clean",
    })
  );
  await assertSucceeds(
    pumpRef.collection("marginConfigs").doc("2026-11-26").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, `${PUMP_ALICE}_2026-11-26`, ts),
      effectiveDateKey: "2026-11-26",
      effectiveFromMillis: ts.getTime(),
      petrolMarginPerLitre: 3.4,
      dieselMarginPerLitre: 2.8,
      updatedAtMillis: ts.getTime(),
      note: "Dealer margin",
    })
  );
  await assertSucceeds(
    pumpRef.collection("otherIncomes").doc("inc_001").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "inc_001", ts),
      source: "Air & Nitrogen",
      amount: 450,
      dateMillis: ts.getTime(),
      note: "Service bay",
    })
  );

  // Hard deletes are blocked even for Owner/Manager
  await assertFails(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("deliveries").doc("del_001").delete());
  await assertFails(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("creditRecords").doc("cred_001").delete());
  await assertFails(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("employees").doc("emp_001").delete());

  // Spoofed createdByUid rejected
  await assertFails(
    pumpRef.collection("expenses").doc("exp_spoof").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, "exp_spoof", ts),
      category: "Spoof",
      amount: 100,
      paymentMethod: "CASH",
      dateMillis: ts.getTime(),
      description: "Spoofed uid",
    })
  );

  // Owner deactivates Manager -> Manager immediately loses read & write access
  await assertSucceeds(
    aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(MANAGER_UID).update({
      status: "INACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(pumpRef.collection("expenses").get());
  await assertFails(
    pumpRef.collection("expenses").doc("exp_002").set({
      ...syncEnvelope(MANAGER_UID, "Meera Manager", PUMP_ALICE, "exp_002", new Date(Date.now() - 500)),
      category: "Tea",
      amount: 50,
      paymentMethod: "CASH",
      dateMillis: ts.getTime(),
      description: "After deactivation",
    })
  );
});

test("Phase 6: Owner-only 180-day tombstone purge and restricted invitation cleanup", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedPumpMember(
    PUMP_ALICE,
    MANAGER_UID,
    "Meera Manager",
    "meera@example.com",
    "MANAGER",
    MANAGER_PERMS
  );
  await seedPumpMember(
    PUMP_ALICE,
    WORKER_UID,
    "Raju Worker",
    "raju@example.com",
    "WORKER",
    WORKER_PERMS
  );

  const now = Date.now();
  const old190d = new Date(now - 190 * 24 * 60 * 60 * 1000);
  const recent30d = new Date(now - 30 * 24 * 60 * 60 * 1000);
  const expiredAt = new Date(now - 2 * 24 * 60 * 60 * 1000);
  const futureAt = new Date(now + 7 * 24 * 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const pump = db.collection("petrolPumps").doc(PUMP_ALICE);

    // 1. >180-day soft-deleted sale & expense tombstones (eligible for Owner delete)
    await pump.collection("sales").doc("sale_old_tomb").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, "sale_old_tomb", old190d, true),
      fuelType: "PETROL",
      litres: 10,
      pricePerLitre: 105,
      totalAmount: 1050,
      paymentMethod: "CASH",
      timestampMillis: old190d.getTime(),
      note: "Old deleted sale",
    });
    await pump.collection("expenses").doc("exp_old_tomb").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, "exp_old_tomb", old190d, true),
      category: "Misc",
      amount: 100,
      paymentMethod: "CASH",
      dateMillis: old190d.getTime(),
      description: "Old deleted expense",
    });

    // 2. <180-day soft-deleted sale tombstone (MUST be blocked even for Owner)
    await pump.collection("sales").doc("sale_recent_tomb").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, "sale_recent_tomb", recent30d, true),
      fuelType: "PETROL",
      litres: 5,
      pricePerLitre: 105,
      totalAmount: 525,
      paymentMethod: "CASH",
      timestampMillis: recent30d.getTime(),
      note: "Recent deleted sale",
    });

    // 3. >180-day ACTIVE business record (deleted == false -> MUST be blocked for Owner)
    await pump.collection("sales").doc("sale_old_active").set({
      ...syncEnvelope(ALICE_UID, "Alice Sharma", PUMP_ALICE, "sale_old_active", old190d, false),
      fuelType: "DIESEL",
      litres: 20,
      pricePerLitre: 92,
      totalAmount: 1840,
      paymentMethod: "CASH",
      timestampMillis: old190d.getTime(),
      note: "Old active sale",
    });

    // 4. Invitations: one CANCELLED, one ACCEPTED (not expired), one PENDING but expired
    await db.collection("pumpInvitations").doc("INV_CANCELLED_OLD").set({
      invitationId: "INV_CANCELLED_OLD",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "c@example.com",
      invitedEmailLower: "c@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "CANCELLED",
      invitationToken: "tok_c",
      createdAt: old190d,
      updatedAt: old190d,
      expiresAt: futureAt,
    });
    await db.collection("pumpInvitations").doc("INV_EXPIRED_OLD").set({
      invitationId: "INV_EXPIRED_OLD",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "e@example.com",
      invitedEmailLower: "e@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "PENDING",
      invitationToken: "tok_e",
      createdAt: old190d,
      updatedAt: old190d,
      expiresAt: expiredAt,
    });
    await db.collection("pumpInvitations").doc("INV_ACCEPTED_KEEP").set({
      invitationId: "INV_ACCEPTED_KEEP",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      invitedEmail: "raju@example.com",
      invitedEmailLower: "raju@example.com",
      role: "WORKER",
      permissions: WORKER_PERMS,
      invitedByUid: ALICE_UID,
      invitedByName: "Alice Sharma",
      invitedByEmail: "alice@example.com",
      status: "ACCEPTED",
      acceptedByUid: WORKER_UID,
      invitationToken: "tok_a",
      createdAt: old190d,
      updatedAt: old190d,
      respondedAt: old190d,
      expiresAt: futureAt,
    });
  });

  const aliceDb = verifiedAuthContext(ALICE_UID, "alice@example.com").firestore();
  const managerDb = verifiedAuthContext(MANAGER_UID, "meera@example.com").firestore();
  const workerDb = verifiedAuthContext(WORKER_UID, "raju@example.com").firestore();
  const outsiderDb = verifiedAuthContext(OUTSIDER_UID, "out@example.com").firestore();

  // Manager, Worker, and Outsider CANNOT delete >180-day tombstones
  await assertFails(managerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_old_tomb").delete());
  await assertFails(workerDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_old_tomb").delete());
  await assertFails(outsiderDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_old_tomb").delete());

  // Owner CANNOT delete active records or <180-day tombstones
  await assertFails(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_old_active").delete());
  await assertFails(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_recent_tomb").delete());

  // Owner CAN delete >180-day tombstones
  await assertSucceeds(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("sales").doc("sale_old_tomb").delete());
  await assertSucceeds(aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("expenses").doc("exp_old_tomb").delete());

  // Invitations: Manager cannot delete; Owner can delete CANCELLED & expired, but NOT ACCEPTED non-expired
  await assertFails(managerDb.collection("pumpInvitations").doc("INV_CANCELLED_OLD").delete());
  await assertFails(aliceDb.collection("pumpInvitations").doc("INV_ACCEPTED_KEEP").delete());
  await assertSucceeds(aliceDb.collection("pumpInvitations").doc("INV_CANCELLED_OLD").delete());
  await assertSucceeds(aliceDb.collection("pumpInvitations").doc("INV_EXPIRED_OLD").delete());
});

test("Phase 7: Pump Directory lookup, QR invitations, Access Requests, Owner Approval, and Multi-Pump Switching", async () => {
  await seedRegisteredPump(ALICE_UID, "Alice Sharma", "alice@example.com", PUMP_ALICE, "Alice Fuel");
  await seedRegisteredPump(BOB_UID, "Bob Patel", "bob@example.com", PUMP_BOB, "Bob Highway");
  await seedUserProfile(WORKER_UID, "Raju Worker", "raju@example.com");
  await seedUserProfile(OUTSIDER_UID, "Outsider", "outsider@example.com");

  const aliceDb = verifiedAuthContext(ALICE_UID, "alice@example.com").firestore();
  const bobDb = verifiedAuthContext(BOB_UID, "bob@example.com").firestore();
  const workerDb = verifiedAuthContext(WORKER_UID, "raju@example.com").firestore();
  const outsiderDb = verifiedAuthContext(OUTSIDER_UID, "outsider@example.com").firestore();

  const ts = new Date(Date.now() - 5000);
  const futureExpiry = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const pastExpiry = new Date(Date.now() - 60000);
  const qrId = "QR_ALICE_001";
  const qrToken = "qrtok_1234567890abcdef1234567890abcd";

  // 1. Owner creates non-sensitive pumpDirectory entry; Worker can direct-get by exact ID, CANNOT list all pumps
  await assertSucceeds(
    aliceDb.collection("pumpDirectory").doc(PUMP_ALICE).set({
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      status: "ACTIVE",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("pumpDirectory").doc(PUMP_BOB).set({
      pumpId: PUMP_BOB,
      pumpName: "Bob Highway",
      status: "ACTIVE",
      updatedAt: ts,
    })
  );
  await assertSucceeds(workerDb.collection("pumpDirectory").doc(PUMP_ALICE).get());
  await assertFails(workerDb.collection("pumpDirectory").get());
  await assertFails(
    outsiderDb.collection("pumpDirectory").doc(PUMP_ALICE).set({
      pumpId: PUMP_ALICE,
      pumpName: "Hijack",
      status: "ACTIVE",
      updatedAt: ts,
    })
  );

  // 2. Owner creates active QR invite; Outsider CANNOT list QR invites or tamper with them
  await assertSucceeds(
    aliceDb.collection("pumpQrInvitations").doc(qrId).set({
      qrId,
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      qrToken,
      defaultRole: "WORKER",
      defaultPermissions: WORKER_PERMS,
      status: "ACTIVE",
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    })
  );
  await assertSucceeds(workerDb.collection("pumpQrInvitations").doc(qrId).get());
  await assertFails(workerDb.collection("pumpQrInvitations").get());
  await assertSucceeds(aliceDb.collection("pumpQrInvitations").where("pumpId", "==", PUMP_ALICE).get());

  // Seed expired and revoked QR codes
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("pumpQrInvitations").doc("QR_EXPIRED").set({
      qrId: "QR_EXPIRED",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      qrToken,
      defaultRole: "WORKER",
      defaultPermissions: WORKER_PERMS,
      status: "ACTIVE",
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: pastExpiry,
    });
    await db.collection("pumpQrInvitations").doc("QR_REVOKED").set({
      qrId: "QR_REVOKED",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      qrToken,
      defaultRole: "WORKER",
      defaultPermissions: WORKER_PERMS,
      status: "REVOKED",
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
      expiresAt: futureExpiry,
    });
  });

  // 3. Expired, revoked, or wrong-token QR join requests MUST FAIL in rules
  await assertFails(
    outsiderDb.collection("pumpAccessRequests").doc("REQ_BAD_EXPIRED").set({
      requestId: "REQ_BAD_EXPIRED",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      requesterUid: OUTSIDER_UID,
      requesterName: "Outsider",
      requesterEmail: "outsider@example.com",
      requesterEmailLower: "outsider@example.com",
      requestedRole: "WORKER",
      source: "QR_CODE",
      qrId: "QR_EXPIRED",
      qrToken,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    outsiderDb.collection("pumpAccessRequests").doc("REQ_BAD_REVOKED").set({
      requestId: "REQ_BAD_REVOKED",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      requesterUid: OUTSIDER_UID,
      requesterName: "Outsider",
      requesterEmail: "outsider@example.com",
      requesterEmailLower: "outsider@example.com",
      requestedRole: "WORKER",
      source: "QR_CODE",
      qrId: "QR_REVOKED",
      qrToken,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    outsiderDb.collection("pumpAccessRequests").doc("REQ_BAD_TOKEN").set({
      requestId: "REQ_BAD_TOKEN",
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      requesterUid: OUTSIDER_UID,
      requesterName: "Outsider",
      requesterEmail: "outsider@example.com",
      requesterEmailLower: "outsider@example.com",
      requestedRole: "WORKER",
      source: "QR_CODE",
      qrId,
      qrToken: "wrong_token_000000000000000000000",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Valid QR join request by Worker succeeds, does NOT yet grant access to petrolPumps/{pumpId}
  const reqAliceId = "REQ_WORKER_ALICE_QR";
  await assertSucceeds(
    workerDb.collection("pumpAccessRequests").doc(reqAliceId).set({
      requestId: reqAliceId,
      pumpId: PUMP_ALICE,
      pumpName: "Alice Fuel",
      requesterUid: WORKER_UID,
      requesterName: "Raju Worker",
      requesterEmail: "raju@example.com",
      requesterEmailLower: "raju@example.com",
      requestedRole: "WORKER",
      source: "QR_CODE",
      qrId,
      qrToken,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(workerDb.collection("petrolPumps").doc(PUMP_ALICE).get());
  await assertFails(outsiderDb.collection("pumpAccessRequests").doc(reqAliceId).get());

  // Worker CANNOT self-approve own request
  await assertFails(
    workerDb.collection("pumpAccessRequests").doc(reqAliceId).update({
      status: "APPROVED",
      assignedRole: "WORKER",
      assignedPermissions: WORKER_PERMS,
      reviewedByUid: WORKER_UID,
      reviewedAt: ts,
      updatedAt: ts,
    })
  );

  // 5. Alice (Owner) approves request atomically, creating ACTIVE member doc
  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      const approveTs = new Date(Date.now() - 1000);
      const reqRef = aliceDb.collection("pumpAccessRequests").doc(reqAliceId);
      const memberRef = aliceDb.collection("petrolPumps").doc(PUMP_ALICE).collection("members").doc(WORKER_UID);
      tx.update(reqRef, {
        status: "APPROVED",
        assignedRole: "WORKER",
        assignedPermissions: WORKER_PERMS,
        reviewedByUid: ALICE_UID,
        reviewedAt: approveTs,
        updatedAt: approveTs,
      });
      tx.set(memberRef, {
        uid: WORKER_UID,
        pumpId: PUMP_ALICE,
        name: "Raju Worker",
        email: "raju@example.com",
        emailLower: "raju@example.com",
        role: "WORKER",
        status: "ACTIVE",
        permissions: WORKER_PERMS,
        acceptedRequestId: reqAliceId,
        joinedAt: approveTs,
        updatedAt: approveTs,
      });
    })
  );

  // Worker links users/{uid} to Alice's pump & reads Alice's pump
  await assertSucceeds(
    workerDb.collection("users").doc(WORKER_UID).update({
      primaryPumpId: PUMP_ALICE,
      primaryRole: "WORKER",
      pumpMemberships: {
        [PUMP_ALICE]: { pumpId: PUMP_ALICE, pumpName: "Alice Fuel", role: "WORKER", status: "ACTIVE" },
      },
      lastLoginAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_ALICE).get());

  // 6. Multi-pump flow: Worker also submits PUMP_ID request to Bob's pump, Bob approves, Worker switches pumps cleanly!
  const reqBobId = "REQ_WORKER_BOB_ID";
  await assertSucceeds(
    workerDb.collection("pumpAccessRequests").doc(reqBobId).set({
      requestId: reqBobId,
      pumpId: PUMP_BOB,
      pumpName: "Bob Highway",
      requesterUid: WORKER_UID,
      requesterName: "Raju Worker",
      requesterEmail: "raju@example.com",
      requesterEmailLower: "raju@example.com",
      requestedRole: "MANAGER",
      source: "PUMP_ID",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.runTransaction(async (tx) => {
      const approveTs = new Date(Date.now() - 400);
      tx.update(bobDb.collection("pumpAccessRequests").doc(reqBobId), {
        status: "APPROVED",
        assignedRole: "MANAGER",
        assignedPermissions: MANAGER_PERMS,
        reviewedByUid: BOB_UID,
        reviewedAt: approveTs,
        updatedAt: approveTs,
      });
      tx.set(
        bobDb.collection("petrolPumps").doc(PUMP_BOB).collection("members").doc(WORKER_UID),
        {
          uid: WORKER_UID,
          pumpId: PUMP_BOB,
          name: "Raju Worker",
          email: "raju@example.com",
          emailLower: "raju@example.com",
          role: "MANAGER",
          status: "ACTIVE",
          permissions: MANAGER_PERMS,
          acceptedRequestId: reqBobId,
          joinedAt: approveTs,
          updatedAt: approveTs,
        }
      );
    })
  );

  // Worker links Bob's pump while preserving Alice's membership in pumpMemberships
  await assertSucceeds(
    workerDb.collection("users").doc(WORKER_UID).update({
      primaryPumpId: PUMP_BOB,
      primaryRole: "MANAGER",
      pumpMemberships: {
        [PUMP_ALICE]: { pumpId: PUMP_ALICE, pumpName: "Alice Fuel", role: "WORKER", status: "ACTIVE" },
        [PUMP_BOB]: { pumpId: PUMP_BOB, pumpName: "Bob Highway", role: "MANAGER", status: "ACTIVE" },
      },
      lastLoginAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(workerDb.collection("petrolPumps").doc(PUMP_BOB).get());

  // Worker switches active pump back to Alice's pump
  await assertSucceeds(
    workerDb.collection("users").doc(WORKER_UID).update({
      primaryPumpId: PUMP_ALICE,
      primaryRole: "WORKER",
      lastLoginAt: new Date(Date.now() - 200),
    })
  );

  // Worker CANNOT switch to a fake/unauthorized pump ID
  await assertFails(
    workerDb.collection("users").doc(WORKER_UID).update({
      primaryPumpId: PUMP_ALICE_2,
      primaryRole: "WORKER",
      lastLoginAt: new Date(Date.now() - 100),
    })
  );

  // 7. Owner revokes QR invitation cleanly
  await assertSucceeds(
    aliceDb.collection("pumpQrInvitations").doc(qrId).update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});



