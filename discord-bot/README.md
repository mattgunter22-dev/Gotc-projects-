# WarLedger Companion Discord Bot

A standalone, always-online **Discord.js v14** bot that posts **WarLedger Activity Checks**, automatically adds 1-tap reaction emojis, tracks member check-ins in real time, and syncs directly with your WarLedger app's **Check-In** tab in Firebase Firestore.

## Features
- **`/warledger-link code1:<Code 1>`** — Privately links a Discord channel to your WarLedger team using your team's **Code 1 (T1 / War Leader Code)**. Code 2 (Submitter) codes are rejected, and Admin suspend/revoke cascades automatically.
- **`/activitycheck`** — Posts a branded WarLedger embed with built-in **24h UTC War Windows**, **Quick Rally Drop**, or your own comma-separated custom time slots, and seeds every reaction emoji automatically.
- **Live Real-Time Reaction Sync** — Whenever an alliance member taps or removes a reaction emoji (even after bot restarts), the bot updates your team's Firestore activity check automatically so WarLedger's Android **Check-In** tab stays up to date without manual syncing.
- **`/rollcall`** — Sends a private War-Leader-only online schedule grouped by time window, highlighting the **Peak Online Window** and cross-matching responders with their WarLedger troop tier & Effective March Power.
- **`/closecheck`** — Locks the final online list for an activity check.

---

## 5-Minute Setup Guide

### 1. Create Your Bot in Discord Developer Portal
1. Open [Discord Developer Portal](https://discord.com/developers/applications) and click **New Application** (name it `WarLedger Bot`).
2. Copy the **Application ID** from **General Information** (`DISCORD_CLIENT_ID`).
3. Open **Bot** in the left sidebar → click **Reset Token** → copy the token (`DISCORD_BOT_TOKEN`).
4. Open **OAuth2 → URL Generator**:
   - **Scopes:** check `bot` and `applications.commands`.
   - **Bot Permissions:** check `View Channels`, `Send Messages`, `Embed Links`, `Add Reactions`, and `Read Message History`.
5. Open the generated URL in your browser and invite the bot to your alliance Discord server.

### 2. Create a Firebase Service Account Key
1. Open your Firebase project in [Firebase Console](https://console.firebase.google.com/) → **Project Settings → Service accounts**.
2. Click **Generate new private key** to download the JSON file.
3. Keep that JSON file private (never commit it to GitHub).

### 3. Run Locally or Deploy Free (Railway / Render / Fly.io)
Copy `.env.example` to `.env` and fill in your values:
```bash
cd discord-bot
cp .env.example .env
npm install
npm run register   # Registers slash commands in Discord
npm start          # Starts the 24/7 bot
```

**Deploying on Railway or Render (Background Worker):**
- Set the **Root Directory** to `discord-bot`.
- **Build Command:** `npm install`
- **Start Command:** `npm run register && npm start`
- **Environment Variables:**
  - `DISCORD_BOT_TOKEN` = your bot token
  - `DISCORD_CLIENT_ID` = your application ID
  - `FIREBASE_SERVICE_ACCOUNT_JSON` = paste the entire downloaded Firebase service account JSON on a single line
  - `FIRESTORE_DATABASE_ID` = `ai-studio-android-warledge-e9965599-0a6d-406d-b38b-46cf3e74238f`

### 4. Link Your Team in Discord
In your alliance's Discord channel, run:
```text
/warledger-link code1:YOUR_TEAM_CODE_1
```
Then post your first check-in:
```text
/activitycheck title:Dragonstone SoP Online Check
```
