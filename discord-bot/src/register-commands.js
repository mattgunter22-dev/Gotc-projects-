import "dotenv/config";
import { REST, Routes } from "discord.js";
import { slashCommands } from "./commands.js";
import { isValidSnowflake } from "./config.js";

const token = process.env.DISCORD_BOT_TOKEN?.trim();
const clientId = process.env.DISCORD_CLIENT_ID?.trim();
const guildId = process.env.DISCORD_GUILD_ID?.trim();

if (!token || token === "DISCORD_BOT_TOKEN_DEFAULT_VALUE") {
  console.error("Missing DISCORD_BOT_TOKEN in .env or environment variables.");
  process.exit(1);
}
if (!clientId || !isValidSnowflake(clientId)) {
  console.error("Missing or invalid DISCORD_CLIENT_ID (must be a 17–20 digit Application ID).");
  process.exit(1);
}

const rest = new REST({ version: "10" }).setToken(token);
const payload = slashCommands.map((cmd) => cmd.toJSON());

async function main() {
  if (guildId) {
    if (!isValidSnowflake(guildId)) {
      console.error("DISCORD_GUILD_ID is not a valid 17–20 digit Server ID.");
      process.exit(1);
    }
    console.log(`Registering ${payload.length} slash commands to guild ${guildId}...`);
    await rest.put(Routes.applicationGuildCommands(clientId, guildId), { body: payload });
    console.log("Guild slash commands registered immediately!");
  } else {
    console.log(`Registering ${payload.length} global slash commands...`);
    await rest.put(Routes.applicationCommands(clientId), { body: payload });
    console.log("Global slash commands registered!");
  }
}

main().catch((err) => {
  console.error("Failed to register slash commands:", err.message || err);
  process.exit(1);
});
