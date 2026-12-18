import test from "node:test";
import assert from "node:assert/strict";
import {
  buildRollCallSummary,
  formatCompactNumber,
  formatDiscordDisplayName,
  isValidInviteCode,
  isValidSnowflake,
  matchDiscordUserToRoster,
  normalizeInviteCode,
  parseCustomWindows,
  PRESET_QUICK_RALLY,
  PRESET_WAR_WINDOWS,
  resolveSlots,
} from "../src/config.js";

test("validates Discord snowflakes and WarLedger Code 1 formats", () => {
  assert.equal(isValidSnowflake("123456789012345678"), true);
  assert.equal(isValidSnowflake("12345"), false);
  assert.equal(isValidSnowflake("12345678901234567a"), false);

  assert.equal(normalizeInviteCode(" wl-om9x2k "), "WLOM9X2K");
  assert.equal(isValidInviteCode("WLOM9X2K"), true);
  assert.equal(isValidInviteCode("abc"), false);
});

test("parses custom comma-separated time windows and falls back cleanly to presets", () => {
  const custom = parseCustomWindows("6pm EST, 8pm EST, 10pm EST");
  assert.equal(custom.length, 4);
  assert.equal(custom[0].emoji, "1️⃣");
  assert.equal(custom[0].label, "6pm EST");
  assert.equal(custom[3].emoji, "❌");
  assert.equal(custom[3].isUnavailable, true);

  assert.equal(parseCustomWindows("only one slot"), null);
  assert.equal(resolveSlots("quick_rally", "").length, PRESET_QUICK_RALLY.length);
  assert.equal(resolveSlots("war_windows", "").length, PRESET_WAR_WINDOWS.length);
});

test("cross-matches Discord responders to WarLedger roster and builds online roll-call summary", () => {
  const roster = [
    {
      playerName: "DIXIE",
      mainTroop: "RANGED",
      troopTier: 10,
      effectiveMarchPower: 14_200_000,
    },
    {
      playerName: "SerGhost",
      mainTroop: "CAVALRY",
      troopTier: 11,
      effectiveMarchPower: 22_500_000,
    },
  ];

  const matched = matchDiscordUserToRoster("Dixie (@dixie_gotc)", roster);
  assert.equal(matched?.playerName, "DIXIE");
  assert.equal(formatCompactNumber(14_200_000), "14.2M");
  assert.equal(
    formatDiscordDisplayName({ globalName: "Dixie", username: "dixie_gotc" }),
    "Dixie (@dixie_gotc)"
  );

  const summary = buildRollCallSummary(
    "House Omen",
    {
      title: "Dragonstone SoP Roll Call",
      status: "OPEN",
      totalUniqueResponders: 2,
      slotEmojis: ["🟢", "1️⃣", "❌"],
      slotLabels: ["Online Now", "20:00–00:00 UTC", "Unavailable"],
      slotCheckIns: {
        0: ["Dixie (@dixie_gotc)"],
        1: ["Dixie (@dixie_gotc)", "SerGhost"],
        2: [],
      },
    },
    roster
  );

  assert.match(summary, /Peak Online Window:.*20:00–00:00 UTC.*2 online/);
  assert.match(summary, /RNG T10 • 14\.2M/);
  assert.match(summary, /CAV T11 • 22\.5M/);
});
