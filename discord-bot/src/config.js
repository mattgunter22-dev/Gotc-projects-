export const DEFAULT_FIRESTORE_DATABASE_ID =
  "ai-studio-android-warledge-e9965599-0a6d-406d-b38b-46cf3e74238f";

export const SNOWFLAKE_REGEX = /^\d{17,20}$/;
export const INVITE_CODE_REGEX = /^[A-Z0-9]{6,12}$/;

export const PRESET_WAR_WINDOWS = [
  { emoji: "🟢", label: "Online Now / Next 2h", isUnavailable: false },
  { emoji: "1️⃣", label: "08:00–12:00 UTC", isUnavailable: false },
  { emoji: "2️⃣", label: "12:00–16:00 UTC", isUnavailable: false },
  { emoji: "3️⃣", label: "16:00–20:00 UTC", isUnavailable: false },
  { emoji: "4️⃣", label: "20:00–00:00 UTC", isUnavailable: false },
  { emoji: "❌", label: "Unavailable / Shielded", isUnavailable: true },
];

export const PRESET_QUICK_RALLY = [
  { emoji: "🟢", label: "Online & Ready Now", isUnavailable: false },
  { emoji: "⚔️", label: "Ready in 15–30 min", isUnavailable: false },
  { emoji: "🛡️", label: "Ready in 1–2 hours", isUnavailable: false },
  { emoji: "🌙", label: "Later Tonight", isUnavailable: false },
  { emoji: "❌", label: "Cannot Join", isUnavailable: true },
];

const CUSTOM_SLOT_EMOJIS = ["1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "❌"];

export function isValidSnowflake(value) {
  return typeof value === "string" && SNOWFLAKE_REGEX.test(value.trim());
}

export function normalizeInviteCode(raw) {
  if (typeof raw !== "string") return "";
  return raw
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "")
    .slice(0, 12);
}

export function isValidInviteCode(raw) {
  return INVITE_CODE_REGEX.test(normalizeInviteCode(raw));
}

export function sanitizeText(raw, maxLength = 80) {
  if (typeof raw !== "string") return "";
  return raw
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLength);
}

/**
 * Parses comma-separated custom time windows (e.g. "6pm EST, 8pm EST, 10pm EST")
 * into 2..6 emoji-mapped slots, automatically appending an Unavailable option if space allows.
 */
export function parseCustomWindows(raw) {
  if (typeof raw !== "string" || !raw.trim()) return null;
  const labels = raw
    .split(",")
    .map((part) => sanitizeText(part, 50))
    .filter(Boolean)
    .slice(0, 5);

  if (labels.length < 2) return null;

  const slots = labels.map((label, idx) => ({
    emoji: CUSTOM_SLOT_EMOJIS[idx] || "🟢",
    label,
    isUnavailable: false,
  }));

  slots.push({
    emoji: "❌",
    label: "Unavailable / Shielded",
    isUnavailable: true,
  });

  return slots.slice(0, 6);
}

export function resolveSlots(presetKey, customWindowsRaw) {
  const custom = parseCustomWindows(customWindowsRaw);
  if (custom) return custom;
  if (presetKey === "quick_rally") {
    return PRESET_QUICK_RALLY.map((s) => ({ ...s }));
  }
  return PRESET_WAR_WINDOWS.map((s) => ({ ...s }));
}

export function formatDiscordDisplayName(user) {
  const globalName = sanitizeText(user?.globalName || user?.displayName || "", 36);
  const username = sanitizeText(user?.username || "", 32);
  if (
    globalName &&
    username &&
    globalName.toLowerCase() !== username.toLowerCase()
  ) {
    return `${globalName} (@${username})`.slice(0, 60);
  }
  if (globalName) return globalName.slice(0, 60);
  if (username) return `@${username}`.slice(0, 60);
  return `User ${user?.id || "unknown"}`.slice(0, 60);
}

export function formatCompactNumber(value) {
  const n = Number(value) || 0;
  if (n >= 1_000_000_000) return `${(n / 1_000_000_000).toFixed(1)}B`;
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K`;
  return String(Math.round(n));
}

export function shortTroopLabel(mainTroop) {
  const normalized = String(mainTroop || "").trim().toUpperCase();
  if (normalized === "INFANTRY") return "INF";
  if (normalized === "CAVALRY") return "CAV";
  return "RNG";
}

export function matchDiscordUserToRoster(discordDisplay, members) {
  if (!Array.isArray(members) || members.length === 0) return null;
  const normalized = String(discordDisplay || "")
    .toLowerCase()
    .replace(/@/g, "")
    .trim();
  if (normalized.length < 2) return null;

  const primaryToken = normalized.split("(")[0].trim();
  const handlePart = normalized.includes("(")
    ? normalized.split("(")[1].split(")")[0].trim()
    : "";

  return (
    members.find((m) => {
      const pName = String(m?.playerName || "").toLowerCase().trim();
      if (pName.length < 2) return false;
      if (pName === primaryToken || (handlePart && pName === handlePart)) {
        return true;
      }
      if (
        pName.length >= 3 &&
        (primaryToken.includes(pName) || pName.includes(primaryToken))
      ) {
        return true;
      }
      if (
        handlePart.length >= 3 &&
        (handlePart.includes(pName) || pName.includes(handlePart))
      ) {
        return true;
      }
      return false;
    }) || null
  );
}

export function buildRollCallSummary(teamName, check, members = []) {
  const slotEmojis = Array.isArray(check.slotEmojis) ? check.slotEmojis : [];
  const slotLabels = Array.isArray(check.slotLabels) ? check.slotLabels : [];
  const slotCheckIns = check.slotCheckIns || {};

  let peakIndex = -1;
  let peakCount = 0;
  slotEmojis.forEach((emoji, idx) => {
    if (emoji === "❌") return;
    const count = (slotCheckIns[String(idx)] || []).length;
    if (count > peakCount) {
      peakCount = count;
      peakIndex = idx;
    }
  });

  const lines = [
    `⚔️ **${teamName} — ${check.title}**`,
    `Status: **${check.status || "OPEN"}** • Unique Check-Ins: **${check.totalUniqueResponders || 0}**`,
  ];

  if (peakIndex >= 0) {
    lines.push(
      `🔥 **Peak Online Window:** ${slotEmojis[peakIndex]} ${slotLabels[peakIndex]} (**${peakCount} online**)`
    );
  }

  lines.push("");

  slotEmojis.forEach((emoji, idx) => {
    const label = slotLabels[idx] || `Window ${idx + 1}`;
    const responders = Array.isArray(slotCheckIns[String(idx)])
      ? slotCheckIns[String(idx)]
      : [];
    const suffix = emoji === "❌" ? "" : " online";
    lines.push(`**${emoji} ${label}** (${responders.length}${suffix})`);
    if (responders.length === 0) {
      lines.push("  _No check-ins yet_");
    } else {
      responders.forEach((name) => {
        const matched = matchDiscordUserToRoster(name, members);
        if (matched) {
          const troop = shortTroopLabel(matched.mainTroop);
          const tier = matched.troopTier || 10;
          const power = formatCompactNumber(matched.effectiveMarchPower || 0);
          lines.push(`  • ${name} — \`${troop} T${tier} • ${power}\``);
        } else {
          lines.push(`  • ${name}`);
        }
      });
    }
    lines.push("");
  });

  return lines.join("\n").trim();
}
