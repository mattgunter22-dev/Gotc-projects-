import { initializeApp, cert, applicationDefault, getApps } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import {
  DEFAULT_FIRESTORE_DATABASE_ID,
  isValidInviteCode,
  isValidSnowflake,
  normalizeInviteCode,
  sanitizeText,
} from "./config.js";

let cachedDb = null;

/**
 * Initializes Firebase Admin SDK using either:
 * 1) FIREBASE_SERVICE_ACCOUNT_JSON env var (ideal for Railway, Render, Fly.io), or
 * 2) GOOGLE_APPLICATION_CREDENTIALS / Application Default Credentials.
 */
export function getWarLedgerDb() {
  if (cachedDb) return cachedDb;

  if (getApps().length === 0) {
    const rawJson = process.env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
    if (rawJson) {
      let parsed;
      try {
        parsed = JSON.parse(rawJson);
      } catch {
        throw new Error(
          "FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON. Paste the full service account JSON on one line."
        );
      }
      initializeApp({ credential: cert(parsed) });
    } else {
      initializeApp({ credential: applicationDefault() });
    }
  }

  const databaseId =
    process.env.FIRESTORE_DATABASE_ID?.trim() || DEFAULT_FIRESTORE_DATABASE_ID;
  cachedDb = getFirestore(getApps()[0], databaseId);
  return cachedDb;
}

/**
 * Verifies whether a team's parent Main Account is still active (respects Admin cascading suspend/revoke).
 */
export async function isParentMainActive(parentMainUsername) {
  const cleanMain = sanitizeText(parentMainUsername, 40).toLowerCase();
  if (!cleanMain || cleanMain === "__admin_root__") return true;

  const db = getWarLedgerDb();
  const statusSnap = await db.collection("accountStatus").doc(cleanMain).get();
  if (!statusSnap.exists) return true;
  const status = String(statusSnap.data()?.status || "ACTIVE").toUpperCase();
  return status === "ACTIVE";
}

/**
 * Links a Discord channel to a private WarLedger team by verifying its Code 1 (WAR_LEADER) invite code.
 * Code 2 (SUBMITTER) codes are explicitly rejected to protect War Leader privacy.
 */
export async function linkChannelWithLeaderCode({
  guildId,
  channelId,
  rawCode1,
  linkedByDiscordId,
  linkedByTag,
}) {
  if (!isValidSnowflake(guildId) || !isValidSnowflake(channelId)) {
    throw new Error("Invalid Discord server or channel ID.");
  }
  const code = normalizeInviteCode(rawCode1);
  if (!isValidInviteCode(code)) {
    throw new Error("Enter a valid 6–12 character Code 1 (T1 / War Leader Code).");
  }

  const db = getWarLedgerDb();
  const inviteSnap = await db.collection("teamInvites").doc(code).get();
  if (!inviteSnap.exists) {
    throw new Error("Code not found. Check your team's current Code 1 in WarLedger.");
  }

  const invite = inviteSnap.data();
  if (invite.inviteType !== "WAR_LEADER") {
    throw new Error(
      "That is a Code 2 (Stat Submitter) code. Only Code 1 (T1 / War Leader Code) can link the Discord bot."
    );
  }

  const parentMain = String(invite.parentMainUsername || "");
  if (!(await isParentMainActive(parentMain))) {
    throw new Error(
      "This team's Main Account is currently suspended or revoked by the WarLedger Admin."
    );
  }

  const teamSnap = await db.collection("teams").doc(invite.teamId).get();
  if (!teamSnap.exists) {
    throw new Error("Team record no longer exists in WarLedger.");
  }

  const team = teamSnap.data();
  const linkDoc = {
    guildId,
    channelId,
    teamId: invite.teamId,
    teamName: sanitizeText(team.name || invite.teamName || "War Room", 60),
    allegianceTag: sanitizeText(team.allegianceTag || invite.allegianceTag || "", 12),
    parentMainUsername: parentMain,
    leaderUid: String(team.leaderUid || invite.leaderUid || "discord_bot"),
    linkedByDiscordId: String(linkedByDiscordId || ""),
    linkedByTag: sanitizeText(linkedByTag || "War Leader", 60),
    linkedAt: FieldValue.serverTimestamp(),
  };

  await db.collection("botChannelLinks").doc(channelId).set(linkDoc);
  return linkDoc;
}

export async function unlinkChannel(channelId) {
  if (!isValidSnowflake(channelId)) return false;
  const db = getWarLedgerDb();
  const ref = db.collection("botChannelLinks").doc(channelId);
  const snap = await ref.get();
  if (!snap.exists) return false;
  await ref.delete();
  return true;
}

export async function getActiveChannelLink(channelId) {
  if (!isValidSnowflake(channelId)) return null;
  const db = getWarLedgerDb();
  const snap = await db.collection("botChannelLinks").doc(channelId).get();
  if (!snap.exists) return null;

  const link = snap.data();
  const active = await isParentMainActive(link.parentMainUsername);
  if (!active) {
    return { ...link, suspendedOrRevoked: true };
  }
  return { ...link, suspendedOrRevoked: false };
}

/**
 * Creates a WarLedger-compatible 14-field ActivityCheck document under /teams/{teamId}/activityChecks/{checkId}
 * and records an O(1) index doc at /botMessageIndex/{messageId} for live reaction events.
 */
export async function saveActivityCheckFromBot({
  teamId,
  leaderUid,
  title,
  notes,
  channelId,
  messageId,
  slots,
  createdByName,
}) {
  if (!isValidSnowflake(channelId) || !isValidSnowflake(messageId)) {
    throw new Error("Invalid Discord channel or message snowflake.");
  }

  const db = getWarLedgerDb();
  const checkRef = db
    .collection("teams")
    .doc(teamId)
    .collection("activityChecks")
    .doc();

  const slotCheckIns = {};
  slots.forEach((_, idx) => {
    slotCheckIns[String(idx)] = [];
  });

  const payload = {
    teamId,
    title: sanitizeText(title, 80) || "War Activity Check",
    notes: sanitizeText(notes, 300),
    channelId,
    messageId,
    slotEmojis: slots.map((s) => String(s.emoji).trim().slice(0, 16)),
    slotLabels: slots.map((s) => sanitizeText(s.label, 60)),
    slotCheckIns,
    totalUniqueResponders: 0,
    status: "OPEN",
    createdByUid: leaderUid || "discord_bot",
    createdByName: sanitizeText(createdByName || "Discord Bot", 60),
    createdAt: FieldValue.serverTimestamp(),
    lastSyncedAt: FieldValue.serverTimestamp(),
  };

  const indexRef = db.collection("botMessageIndex").doc(messageId);
  const batch = db.batch();
  batch.set(checkRef, payload);
  batch.set(indexRef, {
    teamId,
    checkId: checkRef.id,
    channelId,
    messageId,
    createdAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();

  return { id: checkRef.id, ...payload };
}

/**
 * Looks up an ActivityCheck by Discord messageId (supports checks posted by EITHER the standalone bot
 * OR directly from the WarLedger Android app!).
 */
export async function findCheckByMessageId(messageId, channelId) {
  if (!isValidSnowflake(messageId)) return null;
  const db = getWarLedgerDb();

  // Fast O(1) path for checks created by the standalone bot
  const indexSnap = await db.collection("botMessageIndex").doc(messageId).get();
  if (indexSnap.exists) {
    const { teamId, checkId } = indexSnap.data();
    const checkSnap = await db
      .collection("teams")
      .doc(teamId)
      .collection("activityChecks")
      .doc(checkId)
      .get();
    if (checkSnap.exists) {
      return { id: checkSnap.id, teamId, ...checkSnap.data() };
    }
  }

  // Fallback: if the check was posted from the WarLedger Android app into a linked channel
  if (isValidSnowflake(channelId)) {
    const link = await getActiveChannelLink(channelId);
    if (link && !link.suspendedOrRevoked) {
      const q = await db
        .collection("teams")
        .doc(link.teamId)
        .collection("activityChecks")
        .where("messageId", "==", messageId)
        .limit(1)
        .get();
      if (!q.empty) {
        const doc = q.docs[0];
        // Cache in botMessageIndex for instant future reaction events
        await db
          .collection("botMessageIndex")
          .doc(messageId)
          .set({
            teamId: link.teamId,
            checkId: doc.id,
            channelId,
            messageId,
            createdAt: FieldValue.serverTimestamp(),
          });
        return { id: doc.id, teamId: link.teamId, ...doc.data() };
      }
    }
  }

  return null;
}

export async function updateCheckReactions({
  teamId,
  checkId,
  slotCheckIns,
  totalUniqueResponders,
}) {
  const db = getWarLedgerDb();
  const clampedTotal = Math.max(0, Math.min(500, Number(totalUniqueResponders) || 0));
  const sanitizedSlots = {};
  for (const [key, list] of Object.entries(slotCheckIns || {})) {
    sanitizedSlots[String(key)] = Array.isArray(list)
      ? list.map((n) => sanitizeText(n, 60)).filter(Boolean).slice(0, 100)
      : [];
  }

  await db
    .collection("teams")
    .doc(teamId)
    .collection("activityChecks")
    .doc(checkId)
    .update({
      slotCheckIns: sanitizedSlots,
      totalUniqueResponders: clampedTotal,
      lastSyncedAt: FieldValue.serverTimestamp(),
    });
}

export async function setCheckStatus(teamId, checkId, status) {
  const normalized = status === "CLOSED" ? "CLOSED" : "OPEN";
  const db = getWarLedgerDb();
  await db
    .collection("teams")
    .doc(teamId)
    .collection("activityChecks")
    .doc(checkId)
    .update({
      status: normalized,
      lastSyncedAt: FieldValue.serverTimestamp(),
    });
}

export async function getLatestOrSpecificCheck(teamId, optionalCheckId) {
  const db = getWarLedgerDb();
  const col = db.collection("teams").doc(teamId).collection("activityChecks");
  if (optionalCheckId && optionalCheckId.trim()) {
    const snap = await col.doc(optionalCheckId.trim()).get();
    return snap.exists ? { id: snap.id, ...snap.data() } : null;
  }

  const allSnap = await col.where("teamId", "==", teamId).get();
  if (allSnap.empty) return null;

  const sorted = allSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => {
      const aSec = a.createdAt?._seconds || 0;
      const bSec = b.createdAt?._seconds || 0;
      return bSec - aSec;
    });
  return sorted[0] || null;
}

export async function getTeamRoster(teamId) {
  const db = getWarLedgerDb();
  const snap = await db
    .collection("teams")
    .doc(teamId)
    .collection("members")
    .where("teamId", "==", teamId)
    .get();
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}
