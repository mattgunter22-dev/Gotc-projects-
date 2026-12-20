const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_0";
const ADMIN_EMAIL = "mattgunter22@gmail.com";
const MAIN_UID = "main_leader_uid_1";
const SUB_LEADER_UID = "war_leader_uid_2";
const SUBMITTER_A_UID = "submitter_a_uid_3";
const SUBMITTER_B_UID = "submitter_b_uid_4";
const RIVAL_UID = "rival_uid_5";

const MAIN_USERNAME = "omen_main";
const SUB_LEADER_USERNAME = "ser_dixie";
const TEAM_ID = "team_omen_01";
const CODE_1_LEADER = "WLOM99";
const CODE_2_SUBMIT = "SBOM44";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function makeClaimToken(username, password) {
  return crypto
    .pbkdf2Sync(password, `WarLedger::v1::${username}`, 1000, 32, "sha256")
    .toString("hex");
}

function makeAccessAccount(
  username,
  parentMainUsername,
  role,
  claimTokenId,
  status = "ACTIVE",
  boundUid = "",
  note = "Admin issued"
) {
  const ts = pastDate(5000);
  return {
    username,
    parentMainUsername,
    displayLabel: `Display ${username}`,
    role,
    status,
    claimTokenId,
    boundUid,
    boundEmail: "",
    note,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeAccessClaim(username, parentMainUsername, role, active = true) {
  return {
    username,
    parentMainUsername,
    role,
    active,
    createdAt: pastDate(5000),
  };
}

function makeUserAccess(uid, username, parentMainUsername, role, claimTokenId, status = "ACTIVE") {
  return {
    uid,
    username,
    parentMainUsername,
    displayLabel: `Display ${username}`,
    role,
    status,
    claimTokenId,
    updatedAt: pastDate(2000),
  };
}

function makeTeamPayload(
  leaderUid = MAIN_UID,
  parentMainUsername = MAIN_USERNAME,
  leaderCode = CODE_1_LEADER,
  submitCode = CODE_2_SUBMIT
) {
  const ts = pastDate(5000);
  return {
    name: "House Omen War Room",
    allegianceTag: "OMEN",
    leaderInviteCode: leaderCode,
    submitInviteCode: submitCode,
    parentMainUsername,
    leaderUid,
    leaderName: "Omen Main",
    leaderUids: [leaderUid],
    memberUids: [leaderUid],
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeTeamInvite(
  teamId,
  inviteType,
  parentMainUsername = MAIN_USERNAME,
  leaderUid = MAIN_UID
) {
  return {
    teamId,
    teamName: "House Omen War Room",
    allegianceTag: "OMEN",
    inviteType,
    parentMainUsername,
    leaderUid,
    createdAt: pastDate(5000),
  };
}

function makeMemberPayload(ownerUid, teamId = TEAM_ID) {
  const ts = pastDate(3000);
  return {
    teamId,
    ownerUid,
    playerName: "DIXIE NƠŘMÚS",
    allegianceTag: "OMEN",
    keepLevel: 44,
    accountPower: 265533951,
    mainTroop: "RANGED",
    troopTier: 11,
    loadoutNote: "Ranged PvP March Set",
    marchSlots: 4,
    marchSize: 132358,
    singleMarchSizeVsPlayer: 13475,
    marchSizeVsCreatures: 8000,
    marchSizeVsSop: 8923,
    marchSizeReinforcingSop: 221,
    marchSizeReinforcingOwnSop: 221,
    marchSizeVsPlayerOwnedSop: 22398,
    marchSizeVsStrategicTerrain: 13475,
    percentMaxMarchSize: 22.441,
    rallyCapacity: 1850000,
    reinforcementCapacity: 950000,
    troopAttack: 1317.481,
    troopDefense: 458.141,
    troopHealth: 589.684,
    troopAttackVsPlayer: 1607.296,
    troopDefenseVsPlayer: 822.773,
    troopHealthVsPlayer: 797.428,
    attackVsInfantry: 1379.121,
    attackVsRanged: 863.737,
    attackVsCavalry: 184.72,
    attackVsSiege: 2.0,
    defenseVsInfantry: 283.82,
    defenseVsRanged: 76.38,
    defenseVsCavalry: 161.74,
    defenseVsSiege: 3.0,
    marchingAttackVsPlayer: 4070.48,
    marchingDefenseVsPlayer: 1127.253,
    marchingHealthVsPlayer: 1581.292,
    defenseVsPlayerAtSop: 920.5,
    healthVsPlayerAtSop: 875.25,
    defenderAttack: 640.0,
    defenderDefense: 710.5,
    defenderHealth: 690.25,
    extendedCombat: {
      marchingAttackVsPlayerAtSop: 510.25,
      marchingDefenseVsPlayerAtSop: 315.0,
      marchingHealthVsPlayerAtSop: 340.75,
      rallyAttack: 310.0,
      rallyDefense: 220.0,
      rallyHealth: 260.0,
      attackVsStrategicTerrain: 190.0,
      defenseVsStrategicTerrain: 150.0,
      healthVsStrategicTerrain: 175.0,
      healthVsInfantry: 210.0,
      healthVsRanged: 145.0,
      healthVsCavalry: 130.0,
      healthVsSiege: 15.0,
      defBaseAttack: 810.5,
      defBaseDefense: 1120.75,
      defBaseHealth: 980.25,
      defAttackVsPlayer: 740.0,
      defDefenseVsPlayer: 1295.4,
      defHealthVsPlayer: 1140.8,
      defAttackVsPlayerAtSop: 615.25,
      dragonLevel: 48,
      hasDragonGear: 1,
      trackDragonGrowth: 0,
      dragonAttack: 650.5,
      dragonDefense: 410.25,
      dragonHealth: 520.0,
      dragonAttackVsPlayer: 810.0,
      dragonDefenseVsPlayer: 390.5,
      dragonHealthVsPlayer: 440.0,
      dragonMarchingAttackVsPlayer: 920.25,
      dragonMarchingDefenseVsPlayer: 310.0,
      dragonMarchingHealthVsPlayer: 375.5,
      dragonAttackVsPlayerAtSop: 410.0,
      dragonDefenseVsPlayerAtSop: 225.0,
      dragonHealthVsPlayerAtSop: 260.0,
      dragonDefenderAttack: 540.0,
      dragonDefenderDefense: 615.5,
      dragonDefenderHealth: 590.25,
    },
    effectivePvpMarchSize: 178559,
    effectiveSopMarchSize: 189485,
    effectiveMarchPower: 289012345,
    stackedMarchingAttack: 6995.257,
    stackedMarchingDefense: 2408.167,
    stackedMarchingHealth: 2968.404,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeHistoryPayload(ownerUid, memberId, teamId = TEAM_ID) {
  return {
    teamId,
    memberId,
    ownerUid,
    playerName: "DIXIE NƠŘMÚS",
    keepLevel: 44,
    accountPower: 265533951,
    mainTroop: "RANGED",
    troopTier: 11,
    effectivePvpMarchSize: 178559,
    rallyCapacity: 1850000,
    reinforcementCapacity: 950000,
    effectiveMarchPower: 289012345,
    stackedMarchingAttack: 6995.257,
    stackedMarchingDefense: 2408.167,
    stackedMarchingHealth: 2968.404,
    recordedAt: pastDate(2000),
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("End-to-end 2-Code Hierarchy & Cascading Main Account Suspend/Revoke", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const mainDb = testEnv.authenticatedContext(MAIN_UID).firestore();
  const subLeaderDb = testEnv.authenticatedContext(SUB_LEADER_UID).firestore();
  const submitterADb = testEnv.authenticatedContext(SUBMITTER_A_UID).firestore();
  const submitterBDb = testEnv.authenticatedContext(SUBMITTER_B_UID).firestore();

  // 1. Admin creates Main Account (username + hashed password ticket + public status mirror)
  const mainToken = makeClaimToken(MAIN_USERNAME, "MainSecret99!");
  const adminBatch = adminDb.batch();
  adminBatch.set(
    adminDb.collection("accessAccounts").doc(MAIN_USERNAME),
    makeAccessAccount(MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", mainToken, "ACTIVE", "")
  );
  adminBatch.set(
    adminDb.collection("accessClaims").doc(mainToken),
    makeAccessClaim(MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", true)
  );
  adminBatch.set(adminDb.collection("accountStatus").doc(MAIN_USERNAME), {
    mainUsername: MAIN_USERNAME,
    status: "ACTIVE",
    updatedAt: pastDate(4000),
  });
  await assertSucceeds(adminBatch.commit());

  // 2. Main Owner unlocks with Admin-issued credentials
  const unlockMain = mainDb.batch();
  unlockMain.set(
    mainDb.collection("userAccess").doc(MAIN_UID),
    makeUserAccess(MAIN_UID, MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", mainToken, "ACTIVE")
  );
  unlockMain.update(mainDb.collection("accessAccounts").doc(MAIN_USERNAME), {
    boundUid: MAIN_UID,
    boundEmail: "main@example.com",
    updatedAt: pastDate(1500),
  });
  await assertSucceeds(unlockMain.commit());

  // 3. Main Owner creates a War Room with 2 codes: Code 1 (WAR_LEADER) & Code 2 (SUBMITTER)
  const teamBatch = mainDb.batch();
  teamBatch.set(mainDb.collection("teams").doc(TEAM_ID), makeTeamPayload());
  teamBatch.set(
    mainDb.collection("teamInvites").doc(CODE_1_LEADER),
    makeTeamInvite(TEAM_ID, "WAR_LEADER")
  );
  teamBatch.set(
    mainDb.collection("teamInvites").doc(CODE_2_SUBMIT),
    makeTeamInvite(TEAM_ID, "SUBMITTER")
  );
  await assertSucceeds(teamBatch.commit());

  // 4. War Leader joins via Code 1, creating their OWN username & password attached to MAIN_USERNAME
  await assertSucceeds(subLeaderDb.collection("teamInvites").doc(CODE_1_LEADER).get());
  const subToken = makeClaimToken(SUB_LEADER_USERNAME, "LeaderOwnPass88!");
  const joinLeaderBatch = subLeaderDb.batch();
  joinLeaderBatch.set(
    subLeaderDb.collection("accessAccounts").doc(SUB_LEADER_USERNAME),
    makeAccessAccount(
      SUB_LEADER_USERNAME,
      MAIN_USERNAME,
      "WAR_LEADER",
      subToken,
      "ACTIVE",
      SUB_LEADER_UID,
      CODE_1_LEADER
    )
  );
  joinLeaderBatch.set(
    subLeaderDb.collection("accessClaims").doc(subToken),
    makeAccessClaim(SUB_LEADER_USERNAME, MAIN_USERNAME, "WAR_LEADER", true)
  );
  joinLeaderBatch.set(
    subLeaderDb.collection("userAccess").doc(SUB_LEADER_UID),
    makeUserAccess(
      SUB_LEADER_UID,
      SUB_LEADER_USERNAME,
      MAIN_USERNAME,
      "WAR_LEADER",
      subToken,
      "ACTIVE"
    )
  );
  joinLeaderBatch.update(subLeaderDb.collection("teams").doc(TEAM_ID), {
    leaderUids: [MAIN_UID, SUB_LEADER_UID],
    memberUids: [MAIN_UID, SUB_LEADER_UID],
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(joinLeaderBatch.commit());

  // 5. Submitter A & Submitter B join via Code 2 (memberUids ONLY, attached to MAIN_USERNAME)
  const joinSubA = submitterADb.batch();
  joinSubA.set(
    submitterADb.collection("userAccess").doc(SUBMITTER_A_UID),
    makeUserAccess(SUBMITTER_A_UID, "submitter_a", MAIN_USERNAME, "SUBMITTER", CODE_2_SUBMIT, "ACTIVE")
  );
  joinSubA.update(submitterADb.collection("teams").doc(TEAM_ID), {
    memberUids: [MAIN_UID, SUB_LEADER_UID, SUBMITTER_A_UID],
    updatedAt: pastDate(900),
  });
  await assertSucceeds(joinSubA.commit());

  const joinSubB = submitterBDb.batch();
  joinSubB.set(
    submitterBDb.collection("userAccess").doc(SUBMITTER_B_UID),
    makeUserAccess(SUBMITTER_B_UID, "submitter_b", MAIN_USERNAME, "SUBMITTER", CODE_2_SUBMIT, "ACTIVE")
  );
  joinSubB.update(submitterBDb.collection("teams").doc(TEAM_ID), {
    memberUids: [MAIN_UID, SUB_LEADER_UID, SUBMITTER_A_UID, SUBMITTER_B_UID],
    updatedAt: pastDate(800),
  });
  await assertSucceeds(joinSubB.commit());

  // 6. Submitter A submits stats + history
  const submitStats = submitterADb.batch();
  const memberRef = submitterADb.collection("teams").doc(TEAM_ID).collection("members").doc(SUBMITTER_A_UID);
  submitStats.set(memberRef, makeMemberPayload(SUBMITTER_A_UID));
  submitStats.set(
    memberRef.collection("history").doc("snap_1"),
    makeHistoryPayload(SUBMITTER_A_UID, SUBMITTER_A_UID)
  );
  await assertSucceeds(submitStats.commit());

  // 7. Code-1 War Leader CAN see and update Submitter A's full stats (26-key extendedCombat) & history!
  await assertSucceeds(
    subLeaderDb.collection("teams").doc(TEAM_ID).collection("members").where("teamId", "==", TEAM_ID).get()
  );
  await assertSucceeds(
    subLeaderDb.collection("teams").doc(TEAM_ID).collection("members").doc(SUBMITTER_A_UID).update({
      extendedCombat: {
        ...makeMemberPayload(SUBMITTER_A_UID).extendedCombat,
        defBaseDefense: 1410.5,
        defDefenseVsPlayer: 1525.25,
      },
      updatedAt: pastDate(700),
    })
  );
  await assertSucceeds(
    subLeaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc(SUBMITTER_A_UID)
      .collection("history")
      .where("memberId", "==", SUBMITTER_A_UID)
      .get()
  );

  // 8. Code-2 Submitter B CANNOT see Submitter A's stats! (Info goes ONLY to War Leaders)
  await assertFails(
    submitterBDb.collection("teams").doc(TEAM_ID).collection("members").doc(SUBMITTER_A_UID).get()
  );
  await assertFails(
    submitterBDb.collection("teams").doc(TEAM_ID).collection("members").where("teamId", "==", TEAM_ID).get()
  );

  // 9. CASCADING SUSPEND: Admin suspends ONLY the Main Account -> Main, Code-1 War Leader, AND Code-2 Submitter ALL immediately blocked!
  const cascadeSuspend = adminDb.batch();
  cascadeSuspend.update(adminDb.collection("accessAccounts").doc(MAIN_USERNAME), {
    status: "SUSPENDED",
    updatedAt: pastDate(500),
  });
  cascadeSuspend.update(adminDb.collection("accountStatus").doc(MAIN_USERNAME), {
    status: "SUSPENDED",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(cascadeSuspend.commit());

  // Every single attached user is IMMEDIATELY blocked by Firestore!
  await assertFails(mainDb.collection("teams").doc(TEAM_ID).get());
  await assertFails(subLeaderDb.collection("teams").doc(TEAM_ID).get());
  await assertFails(
    subLeaderDb.collection("teams").doc(TEAM_ID).collection("members").where("teamId", "==", TEAM_ID).get()
  );
  await assertFails(submitterADb.collection("teams").doc(TEAM_ID).get());
  await assertFails(
    submitterADb.collection("teams").doc(TEAM_ID).collection("members").where("ownerUid", "==", SUBMITTER_A_UID).get()
  );

  // 10. CASCADING REINSTATE: Admin reinstates ONLY the Main Account -> ALL regain access immediately!
  const cascadeReinstate = adminDb.batch();
  cascadeReinstate.update(adminDb.collection("accessAccounts").doc(MAIN_USERNAME), {
    status: "ACTIVE",
    updatedAt: pastDate(200),
  });
  cascadeReinstate.update(adminDb.collection("accountStatus").doc(MAIN_USERNAME), {
    status: "ACTIVE",
    updatedAt: pastDate(200),
  });
  await assertSucceeds(cascadeReinstate.commit());

  await assertSucceeds(mainDb.collection("teams").doc(TEAM_ID).get());
  await assertSucceeds(subLeaderDb.collection("teams").doc(TEAM_ID).get());
  await assertSucceeds(
    submitterADb.collection("teams").doc(TEAM_ID).collection("members").where("ownerUid", "==", SUBMITTER_A_UID).get()
  );
});

test("Security bounds: Code-2 submitter cannot escalate to War Leader or read rival teams", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const token = makeClaimToken(MAIN_USERNAME, "MainSecret99!");
    await adminDb.collection("accessAccounts").doc(MAIN_USERNAME).set(
      makeAccessAccount(MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", token, "ACTIVE", MAIN_UID)
    );
    await adminDb.collection("teams").doc(TEAM_ID).set(makeTeamPayload());
    await adminDb.collection("teamInvites").doc(CODE_1_LEADER).set(makeTeamInvite(TEAM_ID, "WAR_LEADER"));
    await adminDb.collection("teamInvites").doc(CODE_2_SUBMIT).set(makeTeamInvite(TEAM_ID, "SUBMITTER"));
  });

  const submitterDb = testEnv.authenticatedContext(SUBMITTER_A_UID).firestore();
  const rivalDb = testEnv.authenticatedContext(RIVAL_UID).firestore();

  // Submitter using Code 2 CANNOT forge a WAR_LEADER account or escalate into leaderUids
  const fakeToken = makeClaimToken("sneaky_user", "Pass1234!");
  await assertFails(
    submitterDb
      .collection("accessAccounts")
      .doc("sneaky_user")
      .set(
        makeAccessAccount(
          "sneaky_user",
          MAIN_USERNAME,
          "WAR_LEADER",
          fakeToken,
          "ACTIVE",
          SUBMITTER_A_UID,
          CODE_2_SUBMIT // Wrong invite type! Must be WAR_LEADER code!
        )
      )
  );

  // Unapproved rival cannot list accounts, claims, or teams
  await assertFails(rivalDb.collection("accessAccounts").get());
  await assertFails(rivalDb.collection("accessClaims").get());
  await assertFails(rivalDb.collection("teams").doc(TEAM_ID).get());
});

test("Multi-team isolation & atomic code rotation: Team A and Team B stay strictly private", async () => {
  const TEAM_B_ID = "team_stark_02";
  const TEAM_B_MAIN = "stark_main";
  const TEAM_B_CODE1 = "WLST88";
  const TEAM_B_CODE2 = "SBST33";
  const NEW_CODE_1 = "WLOMNEW1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const tokenA = makeClaimToken(MAIN_USERNAME, "MainA99!");
    const tokenB = makeClaimToken(TEAM_B_MAIN, "MainB99!");

    await adminDb.collection("accessAccounts").doc(MAIN_USERNAME).set(
      makeAccessAccount(MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", tokenA, "ACTIVE", MAIN_UID)
    );
    await adminDb.collection("userAccess").doc(MAIN_UID).set(
      makeUserAccess(MAIN_UID, MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", tokenA, "ACTIVE")
    );

    await adminDb.collection("accessAccounts").doc(TEAM_B_MAIN).set(
      makeAccessAccount(TEAM_B_MAIN, TEAM_B_MAIN, "MAIN_LEADER", tokenB, "ACTIVE", RIVAL_UID)
    );
    await adminDb.collection("userAccess").doc(RIVAL_UID).set(
      makeUserAccess(RIVAL_UID, TEAM_B_MAIN, TEAM_B_MAIN, "MAIN_LEADER", tokenB, "ACTIVE")
    );

    // Seed Team A and Team B independently
    await adminDb.collection("teams").doc(TEAM_ID).set(makeTeamPayload(MAIN_UID, MAIN_USERNAME, CODE_1_LEADER, CODE_2_SUBMIT));
    await adminDb.collection("teamInvites").doc(CODE_1_LEADER).set(makeTeamInvite(TEAM_ID, "WAR_LEADER", MAIN_USERNAME, MAIN_UID));
    await adminDb.collection("teamInvites").doc(CODE_2_SUBMIT).set(makeTeamInvite(TEAM_ID, "SUBMITTER", MAIN_USERNAME, MAIN_UID));
    await adminDb.collection("teams").doc(TEAM_ID).collection("members").doc(MAIN_UID).set(makeMemberPayload(MAIN_UID, TEAM_ID));

    await adminDb.collection("teams").doc(TEAM_B_ID).set(makeTeamPayload(RIVAL_UID, TEAM_B_MAIN, TEAM_B_CODE1, TEAM_B_CODE2));
    await adminDb.collection("teamInvites").doc(TEAM_B_CODE1).set(makeTeamInvite(TEAM_B_ID, "WAR_LEADER", TEAM_B_MAIN, RIVAL_UID));
    await adminDb.collection("teamInvites").doc(TEAM_B_CODE2).set(makeTeamInvite(TEAM_B_ID, "SUBMITTER", TEAM_B_MAIN, RIVAL_UID));
    await adminDb.collection("teams").doc(TEAM_B_ID).collection("members").doc(RIVAL_UID).set(makeMemberPayload(RIVAL_UID, TEAM_B_ID));
  });

  const teamALeaderDb = testEnv.authenticatedContext(MAIN_UID).firestore();
  const teamBLeaderDb = testEnv.authenticatedContext(RIVAL_UID).firestore();

  // Team A sees Team A; blocked from Team B
  await assertSucceeds(teamALeaderDb.collection("teams").doc(TEAM_ID).collection("members").where("teamId", "==", TEAM_ID).get());
  await assertFails(teamALeaderDb.collection("teams").doc(TEAM_B_ID).get());
  await assertFails(teamALeaderDb.collection("teams").doc(TEAM_B_ID).collection("members").where("teamId", "==", TEAM_B_ID).get());

  // Team B sees Team B; blocked from Team A
  await assertSucceeds(teamBLeaderDb.collection("teams").doc(TEAM_B_ID).collection("members").where("teamId", "==", TEAM_B_ID).get());
  await assertFails(teamBLeaderDb.collection("teams").doc(TEAM_ID).get());
  await assertFails(teamBLeaderDb.collection("teams").doc(TEAM_ID).collection("members").where("teamId", "==", TEAM_ID).get());

  // Team A Creator atomically rotates Code 1 (old invite deleted, new invite created)
  const rotateBatch = teamALeaderDb.batch();
  rotateBatch.delete(teamALeaderDb.collection("teamInvites").doc(CODE_1_LEADER));
  rotateBatch.set(
    teamALeaderDb.collection("teamInvites").doc(NEW_CODE_1),
    makeTeamInvite(TEAM_ID, "WAR_LEADER", MAIN_USERNAME, MAIN_UID)
  );
  rotateBatch.update(teamALeaderDb.collection("teams").doc(TEAM_ID), {
    leaderInviteCode: NEW_CODE_1,
    updatedAt: pastDate(500),
  });
  await assertSucceeds(rotateBatch.commit());
});

test("Discord Activity Checks: War Leaders can post/sync roll calls while Submitters and Rival Teams are blocked", async () => {
  const CHECK_ID = "check_sop_01";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const tokenMain = makeClaimToken(MAIN_USERNAME, "MainPass99!");
    await adminDb.collection("accessAccounts").doc(MAIN_USERNAME).set(
      makeAccessAccount(MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", tokenMain, "ACTIVE", MAIN_UID)
    );
    await adminDb.collection("userAccess").doc(MAIN_UID).set(
      makeUserAccess(MAIN_UID, MAIN_USERNAME, MAIN_USERNAME, "MAIN_LEADER", tokenMain, "ACTIVE")
    );
    await adminDb.collection("userAccess").doc(SUBMITTER_A_UID).set(
      makeUserAccess(SUBMITTER_A_UID, "p_sub_01", MAIN_USERNAME, "SUBMITTER", CODE_2_SUBMIT, "ACTIVE")
    );
    await adminDb.collection("userAccess").doc(RIVAL_UID).set(
      makeUserAccess(RIVAL_UID, "rival_lead", "rival_main", "MAIN_LEADER", makeClaimToken("rival_main", "Rival999!"), "ACTIVE")
    );
    await adminDb.collection("teams").doc(TEAM_ID).set({
      ...makeTeamPayload(MAIN_UID, MAIN_USERNAME, CODE_1_LEADER, CODE_2_SUBMIT),
      memberUids: [MAIN_UID, SUBMITTER_A_UID],
    });
  });

  const leaderDb = testEnv.authenticatedContext(MAIN_UID).firestore();
  const submitterDb = testEnv.authenticatedContext(SUBMITTER_A_UID).firestore();
  const rivalDb = testEnv.authenticatedContext(RIVAL_UID).firestore();

  const checkPayload = {
    teamId: TEAM_ID,
    title: "Dragonstone SoP Roll Call",
    notes: "React with your online UTC windows",
    channelId: "123456789012345678",
    messageId: "987654321098765432",
    slotEmojis: ["🟢", "1️⃣", "❌"],
    slotLabels: ["Online Now", "16:00–20:00 UTC", "Unavailable"],
    slotCheckIns: { "0": [], "1": [], "2": [] },
    totalUniqueResponders: 0,
    status: "OPEN",
    createdByUid: MAIN_UID,
    createdByName: "Lord Commander",
    createdAt: pastDate(1000),
    lastSyncedAt: pastDate(1000),
  };

  // War Leader creates, edits post & slots (up to 10), and syncs reaction check-ins
  await assertSucceeds(leaderDb.collection("teams").doc(TEAM_ID).collection("activityChecks").doc(CHECK_ID).set(checkPayload));
  await assertSucceeds(
    leaderDb.collection("teams").doc(TEAM_ID).collection("activityChecks").where("teamId", "==", TEAM_ID).get()
  );
  await assertSucceeds(
    leaderDb.collection("teams").doc(TEAM_ID).collection("activityChecks").doc(CHECK_ID).update({
      title: "Dragonstone SoP — Updated Shifts",
      notes: "Custom long post for the team: bring full PvP gear and dragon buffs!",
      slotEmojis: ["🟢", "1️⃣", "2️⃣", "❌"],
      slotLabels: ["Online Now", "16:00–20:00 UTC", "20:00–00:00 UTC", "Unavailable"],
      slotCheckIns: { "0": ["DIXIE (@dixie)"], "1": ["DIXIE (@dixie)", "Ghost (@ghost)"], "2": [], "3": [] },
      totalUniqueResponders: 2,
      status: "OPEN",
      lastSyncedAt: pastDate(500),
    })
  );

  // War Leader saves & reads private per-team Discord Bot specs (custom post + slots)
  const botConfigPayload = {
    teamId: TEAM_ID,
    channelId: "123456789012345678",
    defaultTitle: "House Omen Weekly SoP Roll Call",
    postMessage: "React below with every window you can join rallies or reinforce our SoP!",
    slotEmojis: ["🏰", "⚔️", "🛡️", "🔥", "❌"],
    slotLabels: ["Shift 1 Flip", "Rally Lead", "Mid Hold", "Reinforce", "Unavailable"],
    updatedByUid: MAIN_UID,
    updatedAt: pastDate(500),
  };
  await assertSucceeds(
    leaderDb.collection("teams").doc(TEAM_ID).collection("botConfig").doc("default").set(botConfigPayload)
  );
  await assertSucceeds(
    leaderDb.collection("teams").doc(TEAM_ID).collection("botConfig").doc("default").get()
  );

  // Reject negative defender stats on members
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_def_member")
      .set({ ...makeMemberPayload(MAIN_UID, TEAM_ID), defenderDefense: -10 })
  );

  // Reject unknown/creature keys inside extendedCombat
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_ext_key_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { creatureAttack: 500 },
      })
  );

  // Reject negative values inside extendedCombat
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_ext_neg_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { rallyAttack: -10 },
      })
  );

  // Reject non-numeric values inside extendedCombat
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_ext_type_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { rallyAttack: "999" },
      })
  );

  // Reject invalid dragonLevel (> 100) and negative Dragon PvP stats
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_dragon_level_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { dragonLevel: 150 },
      })
  );
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("bad_dragon_neg_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { dragonAttackVsPlayer: -5 },
      })
  );

  // Reject removed/obsolete extendedCombat keys (e.g. enemyAttackReduction)
  await assertFails(
    leaderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("members")
      .doc("obsolete_key_member")
      .set({
        ...makeMemberPayload(MAIN_UID, TEAM_ID),
        extendedCombat: { enemyAttackReduction: 210.0 },
      })
  );

  // Allow valid create & update with full 38-key extendedCombat (including defAttackVsPlayerAtSop & Dragon PvP)
  const validMemberRef = leaderDb.collection("teams").doc(TEAM_ID).collection("members").doc(MAIN_UID);
  await assertSucceeds(validMemberRef.set(makeMemberPayload(MAIN_UID, TEAM_ID)));
  await assertSucceeds(
    validMemberRef.update({
      extendedCombat: {
        ...makeMemberPayload(MAIN_UID, TEAM_ID).extendedCombat,
        rallyAttack: 555.5,
        defBaseDefense: 1350.25,
        defDefenseVsPlayer: 1420.5,
        defAttackVsPlayerAtSop: 2304.8,
        dragonLevel: 50,
        dragonAttackVsPlayer: 980.5,
        dragonDefenderDefense: 720.0,
      },
      updatedAt: pastDate(200),
    })
  );

  // Code-2 Submitter and Rival Leader are strictly denied from activityChecks & botConfig
  await assertFails(
    submitterDb.collection("teams").doc(TEAM_ID).collection("activityChecks").where("teamId", "==", TEAM_ID).get()
  );
  await assertFails(
    submitterDb.collection("teams").doc(TEAM_ID).collection("activityChecks").doc(CHECK_ID).get()
  );
  await assertFails(
    submitterDb.collection("teams").doc(TEAM_ID).collection("botConfig").doc("default").get()
  );
  await assertFails(
    submitterDb.collection("teams").doc(TEAM_ID).collection("botConfig").doc("default").set(botConfigPayload)
  );
  await assertFails(
    rivalDb.collection("teams").doc(TEAM_ID).collection("activityChecks").doc(CHECK_ID).get()
  );
  await assertFails(
    rivalDb.collection("teams").doc(TEAM_ID).collection("activityChecks").doc(CHECK_ID).set(checkPayload)
  );
  await assertFails(
    rivalDb.collection("teams").doc(TEAM_ID).collection("botConfig").doc("default").get()
  );
});

