package com.example.data

import com.example.BuildConfig
import com.example.model.ActivityTimeSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

data class DiscordReactionSyncResult(
    val slotCheckIns: Map<String, List<String>>,
    val totalUniqueResponders: Int
)

data class DiscordChannelInfo(
    val channelId: String,
    val channelName: String
)

class DiscordActivityBotService(
    private val tokenProvider: () -> String = { BuildConfig.DISCORD_BOT_TOKEN }
) {

    companion object {
        private const val DISCORD_API_BASE = "https://discord.com/api/v10"
        private const val PLACEHOLDER_TOKEN = "DISCORD_BOT_TOKEN_DEFAULT_VALUE"
        private val SNOWFLAKE_REGEX = Regex("^\\d{17,20}$")

        const val MIN_SLOTS = 1
        const val MAX_SLOTS = 10
        const val MAX_POST_LENGTH = 1500

        val SLOT_EMOJI_POOL: List<String> = listOf(
            "🟢", "1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣",
            "⚔️", "🛡️", "🔥", "🏰", "🐉", "⏰", "🌙", "☀️", "✅", "❓", "❌"
        )

        val PRESET_WAR_WINDOWS: List<ActivityTimeSlot> = listOf(
            ActivityTimeSlot("🟢", "Online Now / Next 2h"),
            ActivityTimeSlot("1️⃣", "08:00–12:00 UTC"),
            ActivityTimeSlot("2️⃣", "12:00–16:00 UTC"),
            ActivityTimeSlot("3️⃣", "16:00–20:00 UTC"),
            ActivityTimeSlot("4️⃣", "20:00–00:00 UTC"),
            ActivityTimeSlot("❌", "Unavailable / Shielded", isUnavailableSlot = true)
        )

        val PRESET_QUICK_RALLY: List<ActivityTimeSlot> = listOf(
            ActivityTimeSlot("🟢", "Online & Ready Now"),
            ActivityTimeSlot("⚔️", "Ready in 15–30 min"),
            ActivityTimeSlot("🛡️", "Ready in 1–2 hours"),
            ActivityTimeSlot("🌙", "Later Tonight"),
            ActivityTimeSlot("❌", "Cannot Join", isUnavailableSlot = true)
        )

        val PRESET_SOP_SHIFTS: List<ActivityTimeSlot> = listOf(
            ActivityTimeSlot("🏰", "Shift 1 — Opening Flip"),
            ActivityTimeSlot("🛡️", "Shift 2 — Mid Hold"),
            ActivityTimeSlot("⚔️", "Shift 3 — Rally Lead"),
            ActivityTimeSlot("🔥", "Shift 4 — Reinforce / Fill"),
            ActivityTimeSlot("❌", "Unavailable", isUnavailableSlot = true)
        )

        fun nextUnusedEmoji(currentSlots: List<ActivityTimeSlot>): String {
            val used = currentSlots.map { it.emoji }.toSet()
            return SLOT_EMOJI_POOL.firstOrNull { it !in used && it != "❌" }
                ?: SLOT_EMOJI_POOL.firstOrNull { it !in used }
                ?: "⭐"
        }

        private val EMBEDDED_SNOWFLAKE_REGEX = Regex("\\d{17,20}")

        fun isValidSnowflake(raw: String): Boolean = SNOWFLAKE_REGEX.matches(raw.trim())

        /**
         * Accepts either a raw 17-20 digit Channel ID, a Discord mention (<#channelId>),
         * or a full Discord channel URL (https://discord.com/channels/<serverId>/<channelId>),
         * always selecting the last 17-20 digit snowflake (the channel ID).
         */
        fun cleanSnowflake(raw: String): String {
            val trimmed = raw.trim()
            val lastSnowflake = EMBEDDED_SNOWFLAKE_REGEX.findAll(trimmed).lastOrNull()?.value
            if (lastSnowflake != null) return lastSnowflake
            return trimmed.filter { it.isDigit() }.take(20)
        }
    }

    /**
     * Returns null when DISCORD_BOT_TOKEN looks like a real Discord Bot Token (xxx.yyy.zzz),
     * or a clear, actionable message explaining why it is missing or invalid.
     */
    fun tokenConfigIssue(): String? {
        val token = readBotToken()
        if (token.isBlank() || token == PLACEHOLDER_TOKEN) {
            return "DISCORD_BOT_TOKEN is not set. Paste your Bot Token in the Secrets panel in AI Studio and rebuild."
        }
        val dotCount = token.count { it == '.' }
        if (token.length < 30 || dotCount < 2 || token.any { it.isWhitespace() }) {
            return "DISCORD_BOT_TOKEN in AI Studio Secrets is incomplete (${token.length} chars). Paste the full ~70-character Bot Token (xxx.yyy.zzz) from Discord Developer Portal → Bot → Reset Token."
        }
        return null
    }

    fun isBotTokenConfigured(): Boolean = tokenConfigIssue() == null

    private fun readBotToken(): String {
        val raw = tokenProvider().trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()
        return raw.removePrefix("Bot ").removePrefix("bot ").trim()
    }

    private fun requireConfiguredToken(): String {
        tokenConfigIssue()?.let { issue ->
            throw IllegalStateException(issue)
        }
        return readBotToken()
    }

    suspend fun verifyChannel(rawChannelId: String): Result<DiscordChannelInfo> = withContext(Dispatchers.IO) {
        try {
            val token = requireConfiguredToken()
            val channelId = cleanSnowflake(rawChannelId)
            if (!isValidSnowflake(channelId)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid 17–20 digit Discord Channel ID or paste a Discord channel link.")
                )
            }
            val response = withTimeout(12_000L) {
                executeRequest(
                    method = "GET",
                    path = "/channels/$channelId",
                    token = token
                )
            }
            if (response.code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(friendlyDiscordError(response.code, response.body)))
            }
            val json = JSONObject(response.body)
            val name = json.optString("name").ifBlank { "channel-$channelId" }
            Result.success(DiscordChannelInfo(channelId = channelId, channelName = name))
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out connecting to Discord. Check internet connectivity and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(friendlyNetworkError(e)))
        }
    }

    internal fun buildDiscordPostContent(
        teamName: String,
        allegianceTag: String,
        cleanTitle: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        postedByName: String
    ): String {
        val tagPrefix = if (allegianceTag.isNotBlank()) "[$allegianceTag] " else ""
        val cleanPost = postMessage.trim().take(MAX_POST_LENGTH)

        val headerLine = "⚔️ **$tagPrefix$teamName — $cleanTitle**"
        val slotSection = buildString {
            appendLine("**React below to check in:**")
            slots.forEach { slot ->
                appendLine("${slot.emoji}  **${slot.label.trim().take(60)}**")
            }
        }.trimEnd()
        val footerLine = "_Posted by ${postedByName.ifBlank { "War Leader" }} • React to any slots you can make._"

        val overhead = headerLine.length + slotSection.length + footerLine.length + 10
        val maxBodyChars = (2000 - overhead).coerceAtLeast(0)
        val fittedPost = if (cleanPost.length > maxBodyChars) {
            cleanPost.take((maxBodyChars - 1).coerceAtLeast(0)).trimEnd() + "…"
        } else {
            cleanPost
        }

        return buildString {
            appendLine(headerLine)
            if (fittedPost.isNotBlank()) {
                appendLine()
                appendLine(fittedPost)
            }
            appendLine()
            appendLine(slotSection)
            appendLine()
            append(footerLine)
        }.take(2000)
    }

    private fun buildDiscordPostPayload(
        teamName: String,
        allegianceTag: String,
        cleanTitle: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        postedByName: String
    ): JSONObject {
        val fullContent = buildDiscordPostContent(
            teamName = teamName,
            allegianceTag = allegianceTag,
            cleanTitle = cleanTitle,
            postMessage = postMessage,
            slots = slots,
            postedByName = postedByName
        )
        return JSONObject().apply {
            put("content", fullContent)
            put("embeds", JSONArray())
        }
    }

    suspend fun postActivityCheck(
        rawChannelId: String,
        teamName: String,
        allegianceTag: String,
        title: String,
        notes: String,
        slots: List<ActivityTimeSlot>,
        postedByName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = requireConfiguredToken()
            val channelId = cleanSnowflake(rawChannelId)
            if (!isValidSnowflake(channelId)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid 17–20 digit Discord Channel ID.")
                )
            }
            val cleanTitle = title.trim().take(80)
            if (cleanTitle.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter an Activity Check title."))
            }
            if (slots.size !in MIN_SLOTS..MAX_SLOTS) {
                return@withContext Result.failure(
                    IllegalArgumentException("Provide between $MIN_SLOTS and $MAX_SLOTS reaction slots.")
                )
            }
            if (slots.map { it.emoji.trim() }.distinct().size != slots.size) {
                return@withContext Result.failure(
                    IllegalArgumentException("Each reaction slot must use a unique emoji.")
                )
            }

            val bodyJson = buildDiscordPostPayload(
                teamName = teamName,
                allegianceTag = allegianceTag,
                cleanTitle = cleanTitle,
                postMessage = notes,
                slots = slots,
                postedByName = postedByName
            )

            val postResp = withTimeout(15_000L) {
                executeRequest(
                    method = "POST",
                    path = "/channels/$channelId/messages",
                    token = token,
                    jsonBody = bodyJson.toString()
                )
            }
            if (postResp.code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(friendlyDiscordError(postResp.code, postResp.body)))
            }
            val created = JSONObject(postResp.body)
            val messageId = created.optString("id").trim()
            if (!isValidSnowflake(messageId)) {
                return@withContext Result.failure(IllegalStateException("Discord did not return a valid message ID."))
            }

            // Seed each reaction emoji on the Discord message so members only need 1 tap to check in
            slots.forEachIndexed { idx, slot ->
                if (idx > 0) delay(350L)
                val encodedEmoji = encodeEmoji(slot.emoji)
                val reactPath = "/channels/$channelId/messages/$messageId/reactions/$encodedEmoji/@me"
                val reactResp = withTimeout(10_000L) {
                    executeRequestWithRateLimitRetry(method = "PUT", path = reactPath, token = token)
                }
                if (reactResp.code !in 200..299 && reactResp.code != 204) {
                    if (reactResp.code == 403) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "Message posted, but the Discord Bot is missing the 'Add Reactions' permission in this channel."
                            )
                        )
                    }
                }
            }

            Result.success(messageId)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out posting to Discord. Check internet connectivity and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(friendlyNetworkError(e)))
        }
    }

    suspend fun editActivityCheckMessage(
        rawChannelId: String,
        rawMessageId: String,
        teamName: String,
        allegianceTag: String,
        title: String,
        notes: String,
        previousEmojis: List<String>,
        updatedSlots: List<ActivityTimeSlot>,
        editedByName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = requireConfiguredToken()
            val channelId = cleanSnowflake(rawChannelId)
            val messageId = cleanSnowflake(rawMessageId)
            if (!isValidSnowflake(channelId) || !isValidSnowflake(messageId)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid Discord Channel ID or Message ID."))
            }
            val cleanTitle = title.trim().take(80)
            if (cleanTitle.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter an Activity Check title."))
            }
            if (updatedSlots.size !in MIN_SLOTS..MAX_SLOTS) {
                return@withContext Result.failure(
                    IllegalArgumentException("Provide between $MIN_SLOTS and $MAX_SLOTS reaction slots.")
                )
            }
            if (updatedSlots.map { it.emoji.trim() }.distinct().size != updatedSlots.size) {
                return@withContext Result.failure(
                    IllegalArgumentException("Each reaction slot must use a unique emoji.")
                )
            }

            val bodyJson = buildDiscordPostPayload(
                teamName = teamName,
                allegianceTag = allegianceTag,
                cleanTitle = cleanTitle,
                postMessage = notes,
                slots = updatedSlots,
                postedByName = editedByName
            )
            val patchResp = withTimeout(15_000L) {
                executeRequestWithRateLimitRetry(
                    method = "PATCH",
                    path = "/channels/$channelId/messages/$messageId",
                    token = token,
                    jsonBody = bodyJson.toString()
                )
            }
            if (patchResp.code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(friendlyDiscordError(patchResp.code, patchResp.body)))
            }

            // Add reactions for any newly added emojis
            val prevSet = previousEmojis.toSet()
            val newSlots = updatedSlots.filter { it.emoji !in prevSet }
            newSlots.forEachIndexed { idx, slot ->
                if (idx > 0) delay(350L)
                val encodedEmoji = encodeEmoji(slot.emoji)
                withTimeout(10_000L) {
                    executeRequestWithRateLimitRetry(
                        method = "PUT",
                        path = "/channels/$channelId/messages/$messageId/reactions/$encodedEmoji/@me",
                        token = token
                    )
                }
            }

            // Remove bot's own reaction for removed emojis (best-effort)
            val updatedEmojiSet = updatedSlots.map { it.emoji }.toSet()
            val removedEmojis = previousEmojis.filter { it !in updatedEmojiSet }
            removedEmojis.forEachIndexed { idx, emoji ->
                if (idx > 0) delay(250L)
                val encodedEmoji = encodeEmoji(emoji)
                withTimeout(10_000L) {
                    executeRequestWithRateLimitRetry(
                        method = "DELETE",
                        path = "/channels/$channelId/messages/$messageId/reactions/$encodedEmoji/@me",
                        token = token
                    )
                }
            }

            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out updating Discord message. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(friendlyNetworkError(e)))
        }
    }

    suspend fun syncReactions(
        rawChannelId: String,
        rawMessageId: String,
        slotEmojis: List<String>
    ): Result<DiscordReactionSyncResult> = withContext(Dispatchers.IO) {
        try {
            val token = requireConfiguredToken()
            val channelId = cleanSnowflake(rawChannelId)
            val messageId = cleanSnowflake(rawMessageId)
            if (!isValidSnowflake(channelId) || !isValidSnowflake(messageId)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid Discord Channel ID or Message ID."))
            }

            val bySlot = linkedMapOf<String, List<String>>()
            val uniqueHumanIds = linkedSetOf<String>()

            slotEmojis.forEachIndexed { idx, emoji ->
                if (idx > 0) delay(180L)
                val encodedEmoji = encodeEmoji(emoji)
                val resp = withTimeout(10_000L) {
                    executeRequestWithRateLimitRetry(
                        method = "GET",
                        path = "/channels/$channelId/messages/$messageId/reactions/$encodedEmoji?limit=100",
                        token = token
                    )
                }
                if (resp.code == 404) {
                    bySlot[idx.toString()] = emptyList()
                    return@forEachIndexed
                }
                if (resp.code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException(friendlyDiscordError(resp.code, resp.body))
                    )
                }

                val usersJson = JSONArray(resp.body)
                val names = mutableListOf<String>()
                for (i in 0 until usersJson.length()) {
                    val user = usersJson.optJSONObject(i) ?: continue
                    if (user.optBoolean("bot", false)) continue
                    val id = user.optString("id").trim()
                    val globalName = user.optString("global_name").trim()
                    val username = user.optString("username").trim()
                    val display = when {
                        globalName.isNotBlank() && username.isNotBlank() && !globalName.equals(username, ignoreCase = true) ->
                            "$globalName (@$username)"
                        globalName.isNotBlank() -> globalName
                        username.isNotBlank() -> "@$username"
                        else -> "User $id"
                    }.take(60)
                    if (id.isNotBlank()) uniqueHumanIds.add(id)
                    names.add(display)
                }
                bySlot[idx.toString()] = names.distinct().sortedBy { it.lowercase() }.take(100)
            }

            Result.success(
                DiscordReactionSyncResult(
                    slotCheckIns = bySlot,
                    totalUniqueResponders = uniqueHumanIds.size
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out reading Discord reactions. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(friendlyNetworkError(e)))
        }
    }

    private suspend fun executeRequestWithRateLimitRetry(
        method: String,
        path: String,
        token: String,
        jsonBody: String? = null
    ): HttpResult {
        val first = executeRequest(method, path, token, jsonBody)
        if (first.code == 429) {
            val retryMs = try {
                val secs = JSONObject(first.body).optDouble("retry_after", 1.0)
                (secs * 1000.0).toLong().coerceIn(300L, 4_000L)
            } catch (_: Exception) {
                1_000L
            }
            delay(retryMs)
            return executeRequest(method, path, token, jsonBody)
        }
        return first
    }

    private fun executeRequest(
        method: String,
        path: String,
        token: String,
        jsonBody: String? = null
    ): HttpResult {
        // Hardcoded Discord API v10 host — prevents SSRF
        val url = URL("$DISCORD_API_BASE$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            useCaches = false
            setRequestProperty("Authorization", "Bot $token")
            setRequestProperty("User-Agent", "DiscordBot (WarLedger, 1.0)")
            setRequestProperty("Accept", "application/json")
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            } else if (method == "PUT") {
                setRequestProperty("Content-Length", "0")
            }
        }
        return try {
            if (jsonBody != null) {
                conn.outputStream.use { os ->
                    os.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            HttpResult(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private fun encodeEmoji(emoji: String): String =
        URLEncoder.encode(emoji.trim(), "UTF-8").replace("+", "%20")

    private fun friendlyDiscordError(code: Int, rawBody: String): String {
        val discordMsg = try {
            JSONObject(rawBody).optString("message").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return when (code) {
            401 -> "Discord rejected the Bot Token (401 Unauthorized). Double-check DISCORD_BOT_TOKEN in AI Studio Secrets."
            403 -> "Discord Bot lacks permissions in this channel (needs View Channel, Send Messages, Embed Links, Add Reactions, and Read Message History)."
            404 -> "Discord channel or message was not found (404). Make sure the Bot is invited to your server and the Channel ID is right."
            429 -> "Discord rate-limited the request. Wait a few seconds and tap Sync again."
            else -> discordMsg ?: "Discord API returned HTTP $code."
        }
    }

    private fun friendlyNetworkError(e: Exception): String = when (e) {
        is IllegalStateException, is IllegalArgumentException -> e.localizedMessage ?: "Discord request failed."
        is UnknownHostException -> "Cannot reach discord.com (no internet or DNS blocked on this device/preview)."
        is SocketTimeoutException -> "Connection to Discord timed out. Check your internet connection and try again."
        is IOException -> "Network error talking to Discord: ${e.localizedMessage ?: "connection failed"}."
        else -> e.localizedMessage ?: "Unexpected error talking to Discord."
    }

    private data class HttpResult(val code: Int, val body: String)
}
