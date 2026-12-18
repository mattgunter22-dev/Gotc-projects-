import "dotenv/config";
import {
  Client,
  EmbedBuilder,
  Events,
  GatewayIntentBits,
  MessageFlags,
  Partials,
  PermissionFlagsBits,
} from "discord.js";
import {
  buildRollCallSummary,
  formatDiscordDisplayName,
  resolveSlots,
  sanitizeText,
} from "./config.js";
import {
  findCheckByMessageId,
  getActiveChannelLink,
  getLatestOrSpecificCheck,
  getTeamRoster,
  linkChannelWithLeaderCode,
  saveActivityCheckFromBot,
  setCheckStatus,
  unlinkChannel,
  updateCheckReactions,
} from "./firestoreStore.js";

const token = process.env.DISCORD_BOT_TOKEN?.trim();
if (!token || token === "DISCORD_BOT_TOKEN_DEFAULT_VALUE") {
  console.error(
    "Missing DISCORD_BOT_TOKEN. Set it in discord-bot/.env or your host's environment variables."
  );
  process.exit(1);
}

const client = new Client({
  intents: [
    GatewayIntentBits.Guilds,
    GatewayIntentBits.GuildMessages,
    GatewayIntentBits.GuildMessageReactions,
  ],
  partials: [
    Partials.Message,
    Partials.Channel,
    Partials.Reaction,
    Partials.User,
  ],
});

// Serializes Firestore syncs per messageId so bursts of simultaneous reactions never race.
const syncQueues = new Map();

function enqueueMessageSync(messageId, task) {
  const prev = syncQueues.get(messageId) || Promise.resolve();
  const next = prev
    .catch(() => {})
    .then(task)
    .finally(() => {
      if (syncQueues.get(messageId) === next) {
        syncQueues.delete(messageId);
      }
    });
  syncQueues.set(messageId, next);
  return next;
}

function hasLeaderChannelPermission(interaction, requiredBit) {
  const perms = interaction.memberPermissions;
  if (!perms) return false;
  return (
    perms.has(PermissionFlagsBits.Administrator) || perms.has(requiredBit)
  );
}

function buildActivityCheckEmbed({
  teamName,
  allegianceTag,
  title,
  notes,
  slots,
  postedByName,
  uniqueCount = 0,
}) {
  const tagPrefix = allegianceTag ? `[${allegianceTag}] ` : "";
  const lines = [];
  if (notes) {
    lines.push(notes);
    lines.push("");
  }
  lines.push("**React below to check in when you will be online:**");
  for (const slot of slots) {
    lines.push(`${slot.emoji}  **${slot.label}**`);
  }
  lines.push("");
  lines.push(
    "_You can select multiple time windows. Your check-in syncs live to WarLedger for your War Leaders._"
  );

  return new EmbedBuilder()
    .setColor(0x9f6e22) // Antique Amber matching WarLedger
    .setTitle(`⚔️ WarLedger Activity Check — ${title}`)
    .setDescription(lines.join("\n"))
    .setFooter({
      text: `${tagPrefix}${teamName} • Posted by ${postedByName} • ${uniqueCount} checked in`,
    })
    .setTimestamp();
}

async function syncDiscordMessageReactions(message, checkDoc) {
  if (!message || !checkDoc) return;
  if (checkDoc.status === "CLOSED") return;

  const freshMessage = message.partial ? await message.fetch() : message;
  const slotEmojis = Array.isArray(checkDoc.slotEmojis)
    ? checkDoc.slotEmojis
    : [];

  const slotCheckIns = {};
  const uniqueHumanIds = new Set();

  for (let idx = 0; idx < slotEmojis.length; idx++) {
    const emoji = slotEmojis[idx];
    const reaction = freshMessage.reactions.cache.find(
      (r) => r.emoji.name === emoji || r.emoji.toString() === emoji
    );

    if (!reaction) {
      slotCheckIns[String(idx)] = [];
      continue;
    }

    const users = await reaction.users.fetch({ limit: 100 });
    const names = [];
    for (const [, user] of users) {
      if (user.bot) continue;
      uniqueHumanIds.add(user.id);
      names.push(formatDiscordDisplayName(user));
    }

    slotCheckIns[String(idx)] = [...new Set(names)]
      .sort((a, b) => a.toLowerCase().localeCompare(b.toLowerCase()))
      .slice(0, 100);
  }

  await updateCheckReactions({
    teamId: checkDoc.teamId,
    checkId: checkDoc.id,
    slotCheckIns,
    totalUniqueResponders: uniqueHumanIds.size,
  });

  // Update embed footer count live if this bot authored the message
  if (
    freshMessage.author?.id === client.user?.id &&
    freshMessage.embeds.length > 0
  ) {
    try {
      const existing = EmbedBuilder.from(freshMessage.embeds[0]);
      const baseFooter = (existing.data.footer?.text || "WarLedger").replace(
        /\s•\s\d+\schecked in$/,
        ""
      );
      existing.setFooter({
        text: `${baseFooter} • ${uniqueHumanIds.size} checked in`,
      });
      await freshMessage.edit({ embeds: [existing] });
    } catch {
      // Ignore edit errors if message was deleted or lacks edit permission
    }
  }
}

async function handleReactionEvent(reaction, user) {
  try {
    if (user?.bot) return;
    if (reaction.partial) {
      try {
        await reaction.fetch();
      } catch {
        return;
      }
    }
    const message = reaction.message;
    if (!message?.id || !message?.channelId) return;

    await enqueueMessageSync(message.id, async () => {
      const checkDoc = await findCheckByMessageId(message.id, message.channelId);
      if (!checkDoc) return;
      if (checkDoc.status === "CLOSED") return;

      const emojiKey = reaction.emoji.name || reaction.emoji.toString();
      if (!checkDoc.slotEmojis?.includes(emojiKey)) return;

      await syncDiscordMessageReactions(message, checkDoc);
    });
  } catch (err) {
    console.error("Reaction sync error:", err.message || err);
  }
}

client.once(Events.ClientReady, (readyClient) => {
  console.log(`WarLedger Companion Bot online as ${readyClient.user.tag}`);
});

client.on(Events.MessageReactionAdd, (reaction, user) => {
  void handleReactionEvent(reaction, user);
});

client.on(Events.MessageReactionRemove, (reaction, user) => {
  void handleReactionEvent(reaction, user);
});

client.on(Events.InteractionCreate, async (interaction) => {
  if (!interaction.isChatInputCommand()) return;

  try {
    if (interaction.commandName === "warledger-link") {
      if (
        !hasLeaderChannelPermission(
          interaction,
          PermissionFlagsBits.ManageChannels
        )
      ) {
        await interaction.reply({
          content:
            "Only War Leaders with **Manage Channels** permission can link a WarLedger team.",
          flags: MessageFlags.Ephemeral,
        });
        return;
      }

      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const code1 = interaction.options.getString("code1", true);

      const link = await linkChannelWithLeaderCode({
        guildId: interaction.guildId,
        channelId: interaction.channelId,
        rawCode1: code1,
        linkedByDiscordId: interaction.user.id,
        linkedByTag: formatDiscordDisplayName(interaction.user),
      });

      const tagPrefix = link.allegianceTag ? `[${link.allegianceTag}] ` : "";
      await interaction.editReply(
        `✅ Linked this channel privately to **${tagPrefix}${link.teamName}**.\n` +
          `Use \`/activitycheck\` to post a reaction check-in, and \`/rollcall\` to view your War Leader online list. Every check-in also syncs live to your WarLedger app's **Check-In** tab.`
      );
      return;
    }

    if (interaction.commandName === "warledger-unlink") {
      if (
        !hasLeaderChannelPermission(
          interaction,
          PermissionFlagsBits.ManageChannels
        )
      ) {
        await interaction.reply({
          content:
            "Only War Leaders with **Manage Channels** permission can unlink this channel.",
          flags: MessageFlags.Ephemeral,
        });
        return;
      }

      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const removed = await unlinkChannel(interaction.channelId);
      await interaction.editReply(
        removed
          ? "🔓 Disconnected this channel from WarLedger."
          : "This channel is not currently linked to any WarLedger team."
      );
      return;
    }

    if (interaction.commandName === "activitycheck") {
      if (
        !hasLeaderChannelPermission(
          interaction,
          PermissionFlagsBits.ManageMessages
        )
      ) {
        await interaction.reply({
          content:
            "Only War Leaders with **Manage Messages** permission can post activity checks.",
          flags: MessageFlags.Ephemeral,
        });
        return;
      }

      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const link = await getActiveChannelLink(interaction.channelId);
      if (!link) {
        await interaction.editReply(
          "This channel is not linked to a WarLedger team yet. Run `/warledger-link code1:<Your Code 1>` first."
        );
        return;
      }
      if (link.suspendedOrRevoked) {
        await interaction.editReply(
          "⛔ This team's Main Account is currently suspended or revoked by the WarLedger Admin."
        );
        return;
      }

      const title = sanitizeText(
        interaction.options.getString("title", true),
        80
      );
      const preset = interaction.options.getString("preset") || "war_windows";
      const customWindows = interaction.options.getString("custom_windows");
      const notes = sanitizeText(
        interaction.options.getString("notes") || "",
        300
      );
      const slots = resolveSlots(preset, customWindows);
      const postedByName = formatDiscordDisplayName(interaction.user);

      const embed = buildActivityCheckEmbed({
        teamName: link.teamName,
        allegianceTag: link.allegianceTag,
        title,
        notes,
        slots,
        postedByName,
        uniqueCount: 0,
      });

      const tagPrefix = link.allegianceTag ? `[${link.allegianceTag}] ` : "";
      const sentMessage = await interaction.channel.send({
        content: `**${tagPrefix}${link.teamName} — Activity Check:** ${title}`,
        embeds: [embed],
      });

      for (const slot of slots) {
        await sentMessage.react(slot.emoji);
      }

      const saved = await saveActivityCheckFromBot({
        teamId: link.teamId,
        leaderUid: link.leaderUid,
        title,
        notes,
        channelId: interaction.channelId,
        messageId: sentMessage.id,
        slots,
        createdByName: postedByName,
      });

      await interaction.editReply(
        `✅ Activity Check posted and linked to WarLedger!\n` +
          `• Check ID: \`${saved.id}\`\n` +
          `• Reactions will sync automatically in real time as members tap emojis.\n` +
          `• Run \`/rollcall\` anytime (or open WarLedger's **Check-In** tab) to see who will be online.`
      );
      return;
    }

    if (interaction.commandName === "rollcall") {
      if (
        !hasLeaderChannelPermission(
          interaction,
          PermissionFlagsBits.ManageMessages
        )
      ) {
        await interaction.reply({
          content:
            "Only War Leaders with **Manage Messages** permission can view the online roll call.",
          flags: MessageFlags.Ephemeral,
        });
        return;
      }

      const postPublicly =
        interaction.options.getBoolean("post_publicly") === true;
      await interaction.deferReply(
        postPublicly ? {} : { flags: MessageFlags.Ephemeral }
      );

      const link = await getActiveChannelLink(interaction.channelId);
      if (!link) {
        await interaction.editReply(
          "This channel is not linked to a WarLedger team yet. Run `/warledger-link code1:<Your Code 1>` first."
        );
        return;
      }
      if (link.suspendedOrRevoked) {
        await interaction.editReply(
          "⛔ This team's Main Account is currently suspended or revoked by the WarLedger Admin."
        );
        return;
      }

      const checkId = interaction.options.getString("check_id") || "";
      const check = await getLatestOrSpecificCheck(link.teamId, checkId);
      if (!check) {
        await interaction.editReply(
          "No activity checks found for this team yet. Post one with `/activitycheck`!"
        );
        return;
      }

      // Refresh live from Discord message if it lives in this channel and is still OPEN
      if (check.status !== "CLOSED" && check.channelId === interaction.channelId) {
        try {
          const msg = await interaction.channel.messages.fetch(check.messageId);
          await syncDiscordMessageReactions(msg, check);
        } catch {
          // Use latest synced Firestore snapshot if message was deleted/moved
        }
      }

      const refreshed =
        (await getLatestOrSpecificCheck(link.teamId, check.id)) || check;
      const roster = postPublicly ? [] : await getTeamRoster(link.teamId);
      const summary = buildRollCallSummary(link.teamName, refreshed, roster);

      // Keep within Discord's 2000-character message limit safely
      const safeOutput =
        summary.length > 1950
          ? `${summary.slice(0, 1920)}\n\n_...truncated — open WarLedger's Check-In tab for the full list._`
          : summary;

      await interaction.editReply(safeOutput);
      return;
    }

    if (interaction.commandName === "closecheck") {
      if (
        !hasLeaderChannelPermission(
          interaction,
          PermissionFlagsBits.ManageMessages
        )
      ) {
        await interaction.reply({
          content:
            "Only War Leaders with **Manage Messages** permission can close an activity check.",
          flags: MessageFlags.Ephemeral,
        });
        return;
      }

      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const link = await getActiveChannelLink(interaction.channelId);
      if (!link || link.suspendedOrRevoked) {
        await interaction.editReply(
          "This channel is not linked to an active WarLedger team."
        );
        return;
      }

      const checkId = interaction.options.getString("check_id") || "";
      const check = await getLatestOrSpecificCheck(link.teamId, checkId);
      if (!check) {
        await interaction.editReply("No activity check found to close.");
        return;
      }

      await setCheckStatus(link.teamId, check.id, "CLOSED");
      await interaction.editReply(
        `🔒 Closed **${check.title}** (\`${check.id}\`). Final check-in counts are now locked in WarLedger.`
      );
    }
  } catch (err) {
    console.error("Command error:", err.message || err);
    const msg =
      err?.message && err.message.length < 220
        ? `⚠️ ${err.message}`
        : "⚠️ Something went wrong handling that command. Check bot permissions and try again.";
    if (interaction.deferred || interaction.replied) {
      await interaction.editReply(msg).catch(() => {});
    } else {
      await interaction
        .reply({ content: msg, flags: MessageFlags.Ephemeral })
        .catch(() => {});
    }
  }
});

function shutdown(signal) {
  console.log(`Received ${signal}, shutting down WarLedger Companion Bot...`);
  client.destroy();
  process.exit(0);
}

process.on("SIGINT", () => shutdown("SIGINT"));
process.on("SIGTERM", () => shutdown("SIGTERM"));

client.login(token).catch((err) => {
  console.error("Discord login failed:", err.message || err);
  process.exit(1);
});
