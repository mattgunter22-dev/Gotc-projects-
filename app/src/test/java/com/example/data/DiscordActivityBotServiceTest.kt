package com.example.data

import com.example.model.ActivityTimeSlot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordActivityBotServiceTest {

    // Deterministic synthetic format-valid token for local JVM unit tests (not a real secret)
    private val fakeValidToken =
        "MTIzNDU2Nzg5MDEyMzQ1Njc4OQ.AbCdEf.0123456789abcdef0123456789abcdef012345"

    private val configuredService = DiscordActivityBotService { fakeValidToken }

    @Test
    fun cleanSnowflakeExtractsChannelIdFromRawUrlsAndMentions() {
        assertEquals(
            "1573597544649330778",
            DiscordActivityBotService.cleanSnowflake("1573597544649330778")
        )
        assertEquals(
            "987654321098765432",
            DiscordActivityBotService.cleanSnowflake(
                "https://discord.com/channels/1573597544649330778/987654321098765432"
            )
        )
        assertEquals(
            "987654321098765432",
            DiscordActivityBotService.cleanSnowflake(
                "https://canary.discord.com/channels/1573597544649330778/987654321098765432/"
            )
        )
        assertEquals(
            "123456789012345678",
            DiscordActivityBotService.cleanSnowflake("<#123456789012345678>")
        )
        assertEquals(
            "123456",
            DiscordActivityBotService.cleanSnowflake("  123-456  ")
        )
    }

    @Test
    fun snowflakeValidationEnforces17To20Digits() {
        assertFalse(DiscordActivityBotService.isValidSnowflake("1234567890123456")) // 16 digits
        assertTrue(DiscordActivityBotService.isValidSnowflake("12345678901234567")) // 17 digits
        assertTrue(DiscordActivityBotService.isValidSnowflake("1573597544649330778")) // 19 digits
        assertTrue(DiscordActivityBotService.isValidSnowflake("12345678901234567890")) // 20 digits
        assertFalse(DiscordActivityBotService.isValidSnowflake("123456789012345678901")) // 21 digits
        assertFalse(DiscordActivityBotService.isValidSnowflake("1234567890123456a"))
    }

    @Test
    fun tokenValidationDetectsMissingMalformedAndValidTokens() {
        val missingService = DiscordActivityBotService { "" }
        assertFalse(missingService.isBotTokenConfigured())
        assertTrue(missingService.tokenConfigIssue().orEmpty().contains("not set", ignoreCase = true))

        val placeholderService = DiscordActivityBotService { "DISCORD_BOT_TOKEN_DEFAULT_VALUE" }
        assertFalse(placeholderService.isBotTokenConfigured())

        val shortService = DiscordActivityBotService { "abc" }
        assertFalse(shortService.isBotTokenConfigured())
        assertNotNull(shortService.tokenConfigIssue())
        assertTrue(shortService.tokenConfigIssue().orEmpty().contains("3 chars"))

        val prefixedValidService = DiscordActivityBotService { "  \"Bot $fakeValidToken\"  " }
        assertTrue(prefixedValidService.isBotTokenConfigured())
        assertNull(prefixedValidService.tokenConfigIssue())
    }

    @Test
    fun verifyChannelRejectsInvalidChannelIdBeforeNetworkCall() = runBlocking {
        val result = configuredService.verifyChannel("12345")
        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(msg.contains("17–20 digit", ignoreCase = true))
    }

    @Test
    fun postActivityCheckRejectsDuplicateSlotEmojisAndBlankTitle() = runBlocking {
        val duplicateSlots = listOf(
            ActivityTimeSlot("🟢", "Slot 1"),
            ActivityTimeSlot("🟢", "Slot 2")
        )
        val dupResult = configuredService.postActivityCheck(
            rawChannelId = "1573597544649330778",
            teamName = "OMEN",
            allegianceTag = "OMEN",
            title = "SoP Check",
            notes = "React below",
            slots = duplicateSlots,
            postedByName = "Leader"
        )
        assertTrue(dupResult.isFailure)
        assertTrue(dupResult.exceptionOrNull()?.message.orEmpty().contains("unique emoji", ignoreCase = true))

        val blankTitleResult = configuredService.postActivityCheck(
            rawChannelId = "1573597544649330778",
            teamName = "OMEN",
            allegianceTag = "OMEN",
            title = "   ",
            notes = "",
            slots = listOf(ActivityTimeSlot("🟢", "Now")),
            postedByName = "Leader"
        )
        assertTrue(blankTitleResult.isFailure)
        assertTrue(blankTitleResult.exceptionOrNull()?.message.orEmpty().contains("title", ignoreCase = true))
    }

    @Test
    fun presetsAndNextUnusedEmojiRemainValidAndUnique() {
        val presets = listOf(
            DiscordActivityBotService.PRESET_WAR_WINDOWS,
            DiscordActivityBotService.PRESET_QUICK_RALLY,
            DiscordActivityBotService.PRESET_SOP_SHIFTS
        )
        presets.forEach { preset ->
            assertTrue(preset.size in DiscordActivityBotService.MIN_SLOTS..DiscordActivityBotService.MAX_SLOTS)
            assertEquals(preset.size, preset.map { it.emoji }.distinct().size)
            val next = DiscordActivityBotService.nextUnusedEmoji(preset)
            assertFalse(next in preset.map { it.emoji })
        }
    }

    @Test
    fun buildDiscordPostContentIncludesUserMessageAndSlots() {
        val slots = listOf(
            ActivityTimeSlot("🟢", "Ready Now"),
            ActivityTimeSlot("⚔️", "Rally Lead 20:00 UTC")
        )
        val content = configuredService.buildDiscordPostContent(
            teamName = "OMEN",
            allegianceTag = "OMEN",
            cleanTitle = "Dragonstone SoP",
            postMessage = "@everyone Drop shields at 19:50 UTC and port to Dragonstone!",
            slots = slots,
            postedByName = "Matt"
        )
        assertTrue(content.contains("Dragonstone SoP"))
        assertTrue(content.contains("@everyone Drop shields at 19:50 UTC and port to Dragonstone!"))
        assertTrue(content.contains("🟢  **Ready Now**"))
        assertTrue(content.contains("⚔️  **Rally Lead 20:00 UTC**"))
        assertTrue(content.length <= 2000)

        // Very long post body still fits safely under Discord's 2000-character content limit
        val hugeContent = configuredService.buildDiscordPostContent(
            teamName = "OMEN",
            allegianceTag = "OMEN",
            cleanTitle = "Long Announcement",
            postMessage = "A".repeat(2500),
            slots = DiscordActivityBotService.PRESET_WAR_WINDOWS,
            postedByName = "Matt"
        )
        assertTrue(hugeContent.length <= 2000)
    }
}
