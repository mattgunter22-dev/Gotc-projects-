import { PermissionFlagsBits, SlashCommandBuilder } from "discord.js";

export const slashCommands = [
  new SlashCommandBuilder()
    .setName("warledger-link")
    .setDescription(
      "Link this channel privately to your WarLedger team using your Code 1 (T1 / War Leader Code)."
    )
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels)
    .setDMPermission(false)
    .addStringOption((opt) =>
      opt
        .setName("code1")
        .setDescription("Your team's private Code 1 (T1 / War Leader Code) from WarLedger")
        .setRequired(true)
        .setMinLength(6)
        .setMaxLength(12)
    ),

  new SlashCommandBuilder()
    .setName("warledger-unlink")
    .setDescription("Disconnect this Discord channel from its linked WarLedger team.")
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels)
    .setDMPermission(false),

  new SlashCommandBuilder()
    .setName("activitycheck")
    .setDescription(
      "Post a WarLedger activity check with 1-tap reaction buttons to track when members will be online."
    )
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageMessages)
    .setDMPermission(false)
    .addStringOption((opt) =>
      opt
        .setName("title")
        .setDescription("Event title (e.g. Dragonstone SoP — Online Check)")
        .setRequired(true)
        .setMaxLength(80)
    )
    .addStringOption((opt) =>
      opt
        .setName("preset")
        .setDescription("Choose built-in time windows")
        .setRequired(false)
        .addChoices(
          { name: "24h UTC War Windows (6 options)", value: "war_windows" },
          { name: "Quick Rally Drop (5 options)", value: "quick_rally" }
        )
    )
    .addStringOption((opt) =>
      opt
        .setName("custom_windows")
        .setDescription(
          "Optional comma-separated custom times (2–5 slots), e.g. 6pm EST, 8pm EST, 10pm EST"
        )
        .setRequired(false)
        .setMaxLength(250)
    )
    .addStringOption((opt) =>
      opt
        .setName("notes")
        .setDescription("Optional instructions for your alliance members")
        .setRequired(false)
        .setMaxLength(300)
    ),

  new SlashCommandBuilder()
    .setName("rollcall")
    .setDescription(
      "View the compiled War Leader online schedule (with matched troop & march power stats)."
    )
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageMessages)
    .setDMPermission(false)
    .addBooleanOption((opt) =>
      opt
        .setName("post_publicly")
        .setDescription("Post in channel instead of private leader-only reply (default: private)")
        .setRequired(false)
    )
    .addStringOption((opt) =>
      opt
        .setName("check_id")
        .setDescription("Optional specific Activity Check ID (defaults to latest)")
        .setRequired(false)
        .setMaxLength(64)
    ),

  new SlashCommandBuilder()
    .setName("closecheck")
    .setDescription("Close the latest (or chosen) activity check so final check-ins stay locked.")
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageMessages)
    .setDMPermission(false)
    .addStringOption((opt) =>
      opt
        .setName("check_id")
        .setDescription("Optional specific Activity Check ID (defaults to latest)")
        .setRequired(false)
        .setMaxLength(64)
    ),
];
