package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.MainTroop
import com.example.model.ParsedStatDraft
import com.example.model.StatScreenshotArea
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "ScreenshotScanner"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_EDGE_PX = 1440

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ScreenshotScannerService {

    private val statExtractionSchema = Schema.obj(
        properties = mapOf(
            "playerName" to Schema.string(description = "Exact in-game player name from header banner", nullable = true),
            "allegianceTag" to Schema.string(description = "Allegiance tag inside brackets like OMEN without brackets", nullable = true),
            "keepLevel" to Schema.integer(description = "Keep level shown in shield next to player name", nullable = true),
            "accountPower" to Schema.integer(description = "Total power number shown next to crossed swords under player name", nullable = true),
            "detectedTroop" to Schema.enumeration(
                values = listOf("INFANTRY", "RANGED", "CAVALRY", "UNKNOWN"),
                description = "Primary troop type whose combat stats are shown in the screenshots"
            ),
            "marchSlots" to Schema.integer(description = "March Slots numeric value", nullable = true),
            "marchSize" to Schema.integer(description = "March Size numeric value", nullable = true),
            "singleMarchSizeVsPlayer" to Schema.integer(description = "Single March Size vs. Player", nullable = true),
            "marchSizeVsCreatures" to Schema.integer(description = "March Size vs. Creatures", nullable = true),
            "marchSizeVsSop" to Schema.integer(description = "March Size vs. Seats of Power", nullable = true),
            "marchSizeReinforcingSop" to Schema.integer(description = "March Size Reinforcing Seats Of Power", nullable = true),
            "marchSizeReinforcingOwnSop" to Schema.integer(description = "March Size Reinforcing Own Seat Of Power", nullable = true),
            "marchSizeVsPlayerOwnedSop" to Schema.integer(description = "March Size vs Player Owned Seat of Power", nullable = true),
            "marchSizeVsStrategicTerrain" to Schema.integer(description = "March Size vs. Strategic Terrain", nullable = true),
            "percentMaxMarchSize" to Schema.double(description = "Percent Increase to Maximum March Size without % sign", nullable = true),
            "rallyCapacity" to Schema.integer(description = "Rally Capacity if visible", nullable = true),
            "reinforcementCapacity" to Schema.integer(description = "Reinforcement Capacity if visible", nullable = true),
            "troopAttack" to Schema.double(description = "Main troop Attack % (numeric without %)", nullable = true),
            "troopDefense" to Schema.double(description = "Main troop Defense %", nullable = true),
            "troopHealth" to Schema.double(description = "Main troop Health %", nullable = true),
            "troopAttackVsPlayer" to Schema.double(description = "Main troop Attack vs. Player %", nullable = true),
            "troopDefenseVsPlayer" to Schema.double(description = "Main troop Defense vs. Player %", nullable = true),
            "troopHealthVsPlayer" to Schema.double(description = "Main troop Health vs. Player %", nullable = true),
            "attackVsInfantry" to Schema.double(description = "Main troop Attack vs. Player's Infantry %", nullable = true),
            "attackVsRanged" to Schema.double(description = "Main troop Attack vs. Player's Ranged %", nullable = true),
            "attackVsCavalry" to Schema.double(description = "Main troop Attack vs. Player's Cavalry %", nullable = true),
            "attackVsSiege" to Schema.double(description = "Main troop Attack vs. Player's Siege %", nullable = true),
            "defenseVsInfantry" to Schema.double(description = "Main troop Defense vs. Player's Infantry %", nullable = true),
            "defenseVsRanged" to Schema.double(description = "Main troop Defense vs. Player's Ranged %", nullable = true),
            "defenseVsCavalry" to Schema.double(description = "Main troop Defense vs. Player's Cavalry %", nullable = true),
            "defenseVsSiege" to Schema.double(description = "Main troop Defense vs. Player's Siege %", nullable = true),
            "marchingAttackVsPlayer" to Schema.double(description = "Main troop Attack While Marching vs. Player at Seat of Power (or While Marching vs. Player) %", nullable = true),
            "marchingDefenseVsPlayer" to Schema.double(description = "Main troop Defense While Marching vs. Player %", nullable = true),
            "marchingHealthVsPlayer" to Schema.double(description = "Main troop Health While Marching vs. Player %", nullable = true),
            "defenseVsPlayerAtSop" to Schema.double(description = "Main troop Defense vs. Player at Seat of Power (SoP) %", nullable = true),
            "healthVsPlayerAtSop" to Schema.double(description = "Main troop Health vs. Player at Seat of Power (SoP) %", nullable = true),
            "defenderAttack" to Schema.double(description = "Exact GoT:C row 'Defender Attack' % (gold shield+sword icon, e.g. '+23.78%' -> 23.78). Do NOT put in troopAttack or sopDefenderAttack.", nullable = true),
            "defenderDefense" to Schema.double(description = "Exact GoT:C row 'Defender Defense' % (gold shield+blue shield icon, e.g. '+88.584%' -> 88.584). Do NOT put in troopDefense or sopDefenderDefense.", nullable = true),
            "defenderHealth" to Schema.double(description = "Exact GoT:C row 'Defender Health' % (gold shield+red heart icon, e.g. '+117.208%' -> 117.208). Do NOT put in troopHealth or sopDefenderHealth.", nullable = true),
            "attackVsPlayerAtSop" to Schema.double(description = "Main troop Attack vs. Player at Seat of Power (SoP) %", nullable = true),
            "marchingAttackVsPlayerAtSop" to Schema.double(description = "Main troop Attack While Marching vs. Player at Seat of Power (SoP) %", nullable = true),
            "marchingDefenseVsPlayerAtSop" to Schema.double(description = "Main troop Defense While Marching vs. Player at Seat of Power (SoP) %", nullable = true),
            "marchingHealthVsPlayerAtSop" to Schema.double(description = "Main troop Health While Marching vs. Player at Seat of Power (SoP) %", nullable = true),
            "rallyAttack" to Schema.double(description = "Rally Attack % (or Main troop Rally Attack %)", nullable = true),
            "rallyDefense" to Schema.double(description = "Rally Defense % (or Main troop Rally Defense %)", nullable = true),
            "rallyHealth" to Schema.double(description = "Rally Health % (or Main troop Rally Health %)", nullable = true),
            "attackVsStrategicTerrain" to Schema.double(description = "Attack vs. Strategic Terrain %", nullable = true),
            "defenseVsStrategicTerrain" to Schema.double(description = "Defense vs. Strategic Terrain %", nullable = true),
            "healthVsStrategicTerrain" to Schema.double(description = "Health vs. Strategic Terrain %", nullable = true),
            "healthVsInfantry" to Schema.double(description = "Health vs. Player's Infantry %", nullable = true),
            "healthVsRanged" to Schema.double(description = "Health vs. Player's Ranged %", nullable = true),
            "healthVsCavalry" to Schema.double(description = "Health vs. Player's Cavalry %", nullable = true),
            "healthVsSiege" to Schema.double(description = "Health vs. Player's Siege %", nullable = true),
            "defBaseAttack" to Schema.double(description = "Area 3 Defense-set Base Attack % (only from Defense screenshots)", nullable = true),
            "defBaseDefense" to Schema.double(description = "Area 3 Defense-set Base Defense % (only from Defense screenshots)", nullable = true),
            "defBaseHealth" to Schema.double(description = "Area 3 Defense-set Base Health % (only from Defense screenshots)", nullable = true),
            "defAttackVsPlayer" to Schema.double(description = "Area 3 Defense-set Attack vs. Player % (only from Defense screenshots)", nullable = true),
            "defDefenseVsPlayer" to Schema.double(description = "Area 3 Defense-set Defense vs. Player % (only from Defense screenshots)", nullable = true),
            "defHealthVsPlayer" to Schema.double(description = "Area 3 Defense-set Health vs. Player % (only from Defense screenshots)", nullable = true),
            "sopDefenderAttack" to Schema.double(description = "Attack Defending / Reinforcing Seat of Power %", nullable = true),
            "sopDefenderDefense" to Schema.double(description = "Defense Defending / Reinforcing Seat of Power %", nullable = true),
            "sopDefenderHealth" to Schema.double(description = "Health Defending / Reinforcing Seat of Power %", nullable = true),
            "enemyAttackReduction" to Schema.double(description = "Enemy Attack Reduction / Debuff vs. Player %", nullable = true),
            "enemyDefenseReduction" to Schema.double(description = "Enemy Defense Reduction / Debuff vs. Player %", nullable = true),
            "enemyHealthReduction" to Schema.double(description = "Enemy Health Reduction / Debuff vs. Player %", nullable = true)
        ),
        optionalProperties = listOf(
            "playerName", "allegianceTag", "keepLevel", "accountPower",
            "marchSlots", "marchSize", "singleMarchSizeVsPlayer", "marchSizeVsCreatures",
            "marchSizeVsSop", "marchSizeReinforcingSop", "marchSizeReinforcingOwnSop",
            "marchSizeVsPlayerOwnedSop", "marchSizeVsStrategicTerrain", "percentMaxMarchSize",
            "rallyCapacity", "reinforcementCapacity",
            "troopAttack", "troopDefense", "troopHealth",
            "troopAttackVsPlayer", "troopDefenseVsPlayer", "troopHealthVsPlayer",
            "attackVsInfantry", "attackVsRanged", "attackVsCavalry", "attackVsSiege",
            "defenseVsInfantry", "defenseVsRanged", "defenseVsCavalry", "defenseVsSiege",
            "marchingAttackVsPlayer", "marchingDefenseVsPlayer", "marchingHealthVsPlayer",
            "defenseVsPlayerAtSop", "healthVsPlayerAtSop",
            "defenderAttack", "defenderDefense", "defenderHealth",
            "attackVsPlayerAtSop", "marchingAttackVsPlayerAtSop",
            "marchingDefenseVsPlayerAtSop", "marchingHealthVsPlayerAtSop",
            "rallyAttack", "rallyDefense", "rallyHealth",
            "attackVsStrategicTerrain", "defenseVsStrategicTerrain", "healthVsStrategicTerrain",
            "healthVsInfantry", "healthVsRanged", "healthVsCavalry", "healthVsSiege",
            "defBaseAttack", "defBaseDefense", "defBaseHealth",
            "defAttackVsPlayer", "defDefenseVsPlayer", "defHealthVsPlayer",
            "sopDefenderAttack", "sopDefenderDefense", "sopDefenderHealth",
            "enemyAttackReduction", "enemyDefenseReduction", "enemyHealthReduction"
        )
    )

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = statExtractionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun scanAreaScreenshots(
        context: Context,
        area: StatScreenshotArea,
        uris: List<Uri>,
        preferredTroop: MainTroop
    ): ParsedStatDraft {
        val bitmaps = withContext(Dispatchers.IO) {
            uris.take(3).mapNotNull { uri -> loadScaledBitmap(context, uri) }
        }
        if (bitmaps.isEmpty()) {
            throw IllegalArgumentException("Could not read the selected screenshots. Please try again.")
        }

        val areaInstruction = when (area) {
            StatScreenshotArea.CAPACITIES -> """
                FOCUS AREA: MARCH SIZE, RALLY CAPACITY & REINFORCEMENT CAPACITY (3 screenshots).
                Extract playerName, allegianceTag, keepLevel, accountPower (if visible in banner), plus ONLY PvP/SoP capacity & march size stats:
                - marchSize, singleMarchSizeVsPlayer, marchSizeVsSop, marchSizeVsPlayerOwnedSop,
                  marchSizeReinforcingSop, marchSizeReinforcingOwnSop, marchSizeVsStrategicTerrain,
                  percentMaxMarchSize, marchSlots, rallyCapacity, reinforcementCapacity.
                STRICTLY IGNORE any "vs. Creatures" stats — leave marchSizeVsCreatures and all Attack/Defense % fields null.
            """.trimIndent()

            StatScreenshotArea.ATTACK -> """
                FOCUS AREA: AREA 2 — ATTACK SUBMISSIONS ONLY (3 screenshots for ${preferredTroop.displayName}).
                Extract ONLY Attacking / Offensive combat stats (and player banner if visible):
                1. Base Combat (Attack Set): troopAttack (Base Attack %), troopDefense (Base Defense %), troopHealth (Base Health %)
                2. vs. Player (Attack Set): troopAttackVsPlayer, troopDefenseVsPlayer, troopHealthVsPlayer
                3. While Marching vs. Player: marchingAttackVsPlayer, marchingDefenseVsPlayer, marchingHealthVsPlayer
                4. Attacking / Marching vs. Player at Seat of Power (SoP): attackVsPlayerAtSop, marchingAttackVsPlayerAtSop, marchingDefenseVsPlayerAtSop, marchingHealthVsPlayerAtSop
                5. Rally Combat: rallyAttack, rallyDefense, rallyHealth
                6. Strategic Terrain Combat: attackVsStrategicTerrain, defenseVsStrategicTerrain, healthVsStrategicTerrain
                7. Troop-vs-Troop Counters (vs. Player's Infantry / Ranged / Cavalry / Siege):
                   - attackVsInfantry, attackVsRanged, attackVsCavalry, attackVsSiege
                   - defenseVsInfantry, defenseVsRanged, defenseVsCavalry, defenseVsSiege
                   - healthVsInfantry, healthVsRanged, healthVsCavalry, healthVsSiege
                STRICTLY IGNORE ALL Creature Combat stats ("vs. Creatures"). Leave ALL Capacity fields and ALL Area 3 Defense fields (defBase*, def*VsPlayer, defenseVsPlayerAtSop, healthVsPlayerAtSop, defender*, sopDefender*, enemy*Reduction) null.
            """.trimIndent()

            StatScreenshotArea.DEFENSE -> """
                FOCUS AREA: AREA 3 — DEFENSE SUBMISSIONS ONLY (3 screenshots for ${preferredTroop.displayName}).
                Extract ONLY Defending / Holding / Defender / Enemy Reduction stats (and player banner if visible):
                1. Defense Set Base Combat (if shown in Defense screenshots):
                   - Base Attack % -> defBaseAttack
                   - Base Defense % -> defBaseDefense
                   - Base Health % -> defBaseHealth
                2. Defense Set vs. Player (if shown in Defense screenshots):
                   - Attack vs. Player % -> defAttackVsPlayer
                   - Defense vs. Player % -> defDefenseVsPlayer
                   - Health vs. Player % -> defHealthVsPlayer
                3. Defender Stats (exact GoT:C row labels — gold shield icons, often shown as a cropped 3-row strip):
                   - 'Defender Attack' -> defenderAttack (e.g., '+23.78%' -> 23.78)
                   - 'Defender Defense' -> defenderDefense (e.g., '+88.584%' -> 88.584)
                   - 'Defender Health' -> defenderHealth (e.g., '+117.208%' -> 117.208)
                   CRITICAL: NEVER put 'Defender Attack/Defense/Health' into defBase* or sopDefender*. Only use sopDefender* when the label explicitly mentions Seat of Power / SoP.
                4. vs. Player at Seat of Power (SoP): defenseVsPlayerAtSop, healthVsPlayerAtSop
                5. Defending / Reinforcing Seat of Power: sopDefenderAttack, sopDefenderDefense, sopDefenderHealth
                6. Enemy Combat Debuffs / Reductions vs. Player: enemyAttackReduction, enemyDefenseReduction, enemyHealthReduction
                STRICTLY IGNORE ALL Creature Combat stats ("vs. Creatures"). Leave ALL Capacity fields and ALL Area 2 Attack fields (troop*, marching*, attackVsPlayerAtSop, rally*, *StrategicTerrain, *VsInfantry/Ranged/Cavalry/Siege) null.
            """.trimIndent()
        }

        val prompt: Content = content {
            text(
                """
                You are extracting player battle statistics from Game of Thrones: Conquest screenshots.
                $areaInstruction
                Rules:
                - Screenshots may be full screens OR tightly cropped 1–5 row stat strips with no player header or troop banner (for example, just 'Defender Attack', 'Defender Defense', 'Defender Health'). Read every visible stat row cleanly even when cropped.
                - Screenshots may be in ANY game language worldwide (English, Spanish, Portuguese, French, German, Italian, Russian, Turkish, Arabic, Japanese, Korean, Chinese, etc.). Recognize localized stat labels accurately and map them to the corresponding English JSON schema fields.
                - Strip '+' signs, commas, spaces, and '%' signs while preserving all decimal digits (e.g., '+23.78%' -> 23.78, '+88.584%' -> 88.584, '+117.208%' -> 117.208, '+132,358' -> 132358, '+4070,48%' -> 4070.48).
                - Keep exact Unicode characters in playerName if visible in the banner.
                - Omit or set null for any field not clearly visible in the screenshots; NEVER guess or invent numbers.
                - Set detectedTroop if combat stats clearly indicate Infantry, Ranged, or Cavalry in any language; if only generic/Defender rows appear, set detectedTroop to UNKNOWN.
                """.trimIndent()
            )
            bitmaps.forEach { bitmap ->
                image(bitmap)
            }
        }

        try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                throw IllegalStateException("Scanner returned an empty response.")
            }
            return filterDraftForArea(area, parseStructuredJson(rawJson))
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Enforces strict area-level isolation so screenshots submitted in Area 1 (Capacities),
     * Area 2 (Attack), or Area 3 (Defense) can ONLY populate their own area's fields.
     */
    private fun filterDraftForArea(area: StatScreenshotArea, raw: ParsedStatDraft): ParsedStatDraft {
        val filtered = when (area) {
            StatScreenshotArea.CAPACITIES -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                accountPower = raw.accountPower,
                marchSlots = raw.marchSlots,
                marchSize = raw.marchSize,
                singleMarchSizeVsPlayer = raw.singleMarchSizeVsPlayer,
                marchSizeVsSop = raw.marchSizeVsSop,
                marchSizeReinforcingSop = raw.marchSizeReinforcingSop,
                marchSizeReinforcingOwnSop = raw.marchSizeReinforcingOwnSop,
                marchSizeVsPlayerOwnedSop = raw.marchSizeVsPlayerOwnedSop,
                marchSizeVsStrategicTerrain = raw.marchSizeVsStrategicTerrain,
                percentMaxMarchSize = raw.percentMaxMarchSize,
                rallyCapacity = raw.rallyCapacity,
                reinforcementCapacity = raw.reinforcementCapacity
            )

            StatScreenshotArea.ATTACK -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                accountPower = raw.accountPower,
                detectedTroop = raw.detectedTroop,
                troopAttack = raw.troopAttack,
                troopDefense = raw.troopDefense,
                troopHealth = raw.troopHealth,
                troopAttackVsPlayer = raw.troopAttackVsPlayer,
                troopDefenseVsPlayer = raw.troopDefenseVsPlayer,
                troopHealthVsPlayer = raw.troopHealthVsPlayer,
                marchingAttackVsPlayer = raw.marchingAttackVsPlayer,
                marchingDefenseVsPlayer = raw.marchingDefenseVsPlayer,
                marchingHealthVsPlayer = raw.marchingHealthVsPlayer,
                attackVsPlayerAtSop = raw.attackVsPlayerAtSop,
                marchingAttackVsPlayerAtSop = raw.marchingAttackVsPlayerAtSop,
                marchingDefenseVsPlayerAtSop = raw.marchingDefenseVsPlayerAtSop,
                marchingHealthVsPlayerAtSop = raw.marchingHealthVsPlayerAtSop,
                rallyAttack = raw.rallyAttack,
                rallyDefense = raw.rallyDefense,
                rallyHealth = raw.rallyHealth,
                attackVsStrategicTerrain = raw.attackVsStrategicTerrain,
                defenseVsStrategicTerrain = raw.defenseVsStrategicTerrain,
                healthVsStrategicTerrain = raw.healthVsStrategicTerrain,
                attackVsInfantry = raw.attackVsInfantry,
                attackVsRanged = raw.attackVsRanged,
                attackVsCavalry = raw.attackVsCavalry,
                attackVsSiege = raw.attackVsSiege,
                defenseVsInfantry = raw.defenseVsInfantry,
                defenseVsRanged = raw.defenseVsRanged,
                defenseVsCavalry = raw.defenseVsCavalry,
                defenseVsSiege = raw.defenseVsSiege,
                healthVsInfantry = raw.healthVsInfantry,
                healthVsRanged = raw.healthVsRanged,
                healthVsCavalry = raw.healthVsCavalry,
                healthVsSiege = raw.healthVsSiege
            )

            StatScreenshotArea.DEFENSE -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                accountPower = raw.accountPower,
                // If model put Defense-set base/vs-player rows in troop*, reroute safely to Defense fields
                defBaseAttack = raw.defBaseAttack ?: raw.troopAttack,
                defBaseDefense = raw.defBaseDefense ?: raw.troopDefense,
                defBaseHealth = raw.defBaseHealth ?: raw.troopHealth,
                defAttackVsPlayer = raw.defAttackVsPlayer ?: raw.troopAttackVsPlayer,
                defDefenseVsPlayer = raw.defDefenseVsPlayer ?: raw.troopDefenseVsPlayer,
                defHealthVsPlayer = raw.defHealthVsPlayer ?: raw.troopHealthVsPlayer,
                defenseVsPlayerAtSop = raw.defenseVsPlayerAtSop,
                healthVsPlayerAtSop = raw.healthVsPlayerAtSop,
                defenderAttack = raw.defenderAttack,
                defenderDefense = raw.defenderDefense,
                defenderHealth = raw.defenderHealth,
                sopDefenderAttack = raw.sopDefenderAttack,
                sopDefenderDefense = raw.sopDefenderDefense,
                sopDefenderHealth = raw.sopDefenderHealth,
                enemyAttackReduction = raw.enemyAttackReduction,
                enemyDefenseReduction = raw.enemyDefenseReduction,
                enemyHealthReduction = raw.enemyHealthReduction
            )
        }
        return filtered.copy(fieldsExtractedCount = countNonNullFields(filtered))
    }

    private fun countNonNullFields(d: ParsedStatDraft): Int = listOf<Any?>(
        d.playerName, d.allegianceTag, d.keepLevel, d.accountPower,
        d.marchSlots, d.marchSize, d.singleMarchSizeVsPlayer, d.marchSizeVsSop,
        d.marchSizeReinforcingSop, d.marchSizeReinforcingOwnSop, d.marchSizeVsPlayerOwnedSop,
        d.marchSizeVsStrategicTerrain, d.percentMaxMarchSize, d.rallyCapacity, d.reinforcementCapacity,
        d.troopAttack, d.troopDefense, d.troopHealth,
        d.troopAttackVsPlayer, d.troopDefenseVsPlayer, d.troopHealthVsPlayer,
        d.attackVsInfantry, d.attackVsRanged, d.attackVsCavalry, d.attackVsSiege,
        d.defenseVsInfantry, d.defenseVsRanged, d.defenseVsCavalry, d.defenseVsSiege,
        d.marchingAttackVsPlayer, d.marchingDefenseVsPlayer, d.marchingHealthVsPlayer,
        d.defenseVsPlayerAtSop, d.healthVsPlayerAtSop,
        d.defenderAttack, d.defenderDefense, d.defenderHealth,
        d.attackVsPlayerAtSop, d.marchingAttackVsPlayerAtSop,
        d.marchingDefenseVsPlayerAtSop, d.marchingHealthVsPlayerAtSop,
        d.rallyAttack, d.rallyDefense, d.rallyHealth,
        d.attackVsStrategicTerrain, d.defenseVsStrategicTerrain, d.healthVsStrategicTerrain,
        d.healthVsInfantry, d.healthVsRanged, d.healthVsCavalry, d.healthVsSiege,
        d.defBaseAttack, d.defBaseDefense, d.defBaseHealth,
        d.defAttackVsPlayer, d.defDefenseVsPlayer, d.defHealthVsPlayer,
        d.sopDefenderAttack, d.sopDefenderDefense, d.sopDefenderHealth,
        d.enemyAttackReduction, d.enemyDefenseReduction, d.enemyHealthReduction
    ).count { it != null }

    suspend fun scanScreenshots(
        context: Context,
        uris: List<Uri>,
        preferredTroop: MainTroop
    ): ParsedStatDraft = scanAreaScreenshots(
        context = context,
        area = StatScreenshotArea.CAPACITIES,
        uris = uris,
        preferredTroop = preferredTroop
    )

    suspend fun parseUnstructuredTextWithAi(
        rawText: String,
        preferredTroop: MainTroop
    ): ParsedStatDraft {
        val prompt = """
            Extract Game of Thrones: Conquest player stats from the pasted text below into the JSON schema.
            Selected main troop hint: ${preferredTroop.displayName}.
            Strip '+', commas, and '%' signs. Only populate fields present in the text; leave missing fields null.

            Pasted text:
            $rawText
        """.trimIndent()

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI parser returned an empty response.")
        }
        return parseStructuredJson(rawJson)
    }

    private fun parseStructuredJson(jsonString: String): ParsedStatDraft {
        val json = JSONObject(jsonString)
        var count = 0

        fun optStr(key: String): String? {
            if (!json.has(key) || json.isNull(key)) return null
            val v = json.optString(key, "").trim()
            return if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) {
                count++
                v
            } else null
        }

        fun optIntVal(key: String): Int? {
            if (!json.has(key) || json.isNull(key)) return null
            val v = json.optDouble(key, Double.NaN)
            return if (!v.isNaN()) {
                count++
                v.toInt()
            } else null
        }

        fun optLongVal(key: String): Long? {
            if (!json.has(key) || json.isNull(key)) return null
            val v = json.optDouble(key, Double.NaN)
            return if (!v.isNaN()) {
                count++
                v.toLong()
            } else null
        }

        fun optDoubleVal(key: String): Double? {
            if (!json.has(key) || json.isNull(key)) return null
            val v = json.optDouble(key, Double.NaN)
            return if (!v.isNaN()) {
                count++
                v
            } else null
        }

        val rawTroop = json.optString("detectedTroop", "UNKNOWN").uppercase()
        val detectedTroop = when (rawTroop) {
            "INFANTRY" -> MainTroop.INFANTRY
            "RANGED" -> MainTroop.RANGED
            "CAVALRY" -> MainTroop.CAVALRY
            else -> null
        }

        return ParsedStatDraft(
            playerName = optStr("playerName")?.take(60),
            allegianceTag = optStr("allegianceTag")?.removeSurrounding("[", "]")?.uppercase()?.take(12),
            keepLevel = optIntVal("keepLevel")?.coerceIn(1, 60),
            accountPower = optLongVal("accountPower")?.coerceAtLeast(0L),
            detectedTroop = detectedTroop,
            marchSlots = optIntVal("marchSlots")?.coerceIn(0, 20),
            marchSize = optLongVal("marchSize")?.coerceAtLeast(0L),
            singleMarchSizeVsPlayer = optLongVal("singleMarchSizeVsPlayer")?.coerceAtLeast(0L),
            marchSizeVsCreatures = optLongVal("marchSizeVsCreatures")?.coerceAtLeast(0L),
            marchSizeVsSop = optLongVal("marchSizeVsSop")?.coerceAtLeast(0L),
            marchSizeReinforcingSop = optLongVal("marchSizeReinforcingSop")?.coerceAtLeast(0L),
            marchSizeReinforcingOwnSop = optLongVal("marchSizeReinforcingOwnSop")?.coerceAtLeast(0L),
            marchSizeVsPlayerOwnedSop = optLongVal("marchSizeVsPlayerOwnedSop")?.coerceAtLeast(0L),
            marchSizeVsStrategicTerrain = optLongVal("marchSizeVsStrategicTerrain")?.coerceAtLeast(0L),
            percentMaxMarchSize = optDoubleVal("percentMaxMarchSize")?.coerceAtLeast(0.0),
            rallyCapacity = optLongVal("rallyCapacity")?.coerceAtLeast(0L),
            reinforcementCapacity = optLongVal("reinforcementCapacity")?.coerceAtLeast(0L),
            troopAttack = optDoubleVal("troopAttack")?.coerceAtLeast(0.0),
            troopDefense = optDoubleVal("troopDefense")?.coerceAtLeast(0.0),
            troopHealth = optDoubleVal("troopHealth")?.coerceAtLeast(0.0),
            troopAttackVsPlayer = optDoubleVal("troopAttackVsPlayer")?.coerceAtLeast(0.0),
            troopDefenseVsPlayer = optDoubleVal("troopDefenseVsPlayer")?.coerceAtLeast(0.0),
            troopHealthVsPlayer = optDoubleVal("troopHealthVsPlayer")?.coerceAtLeast(0.0),
            attackVsInfantry = optDoubleVal("attackVsInfantry")?.coerceAtLeast(0.0),
            attackVsRanged = optDoubleVal("attackVsRanged")?.coerceAtLeast(0.0),
            attackVsCavalry = optDoubleVal("attackVsCavalry")?.coerceAtLeast(0.0),
            attackVsSiege = optDoubleVal("attackVsSiege")?.coerceAtLeast(0.0),
            defenseVsInfantry = optDoubleVal("defenseVsInfantry")?.coerceAtLeast(0.0),
            defenseVsRanged = optDoubleVal("defenseVsRanged")?.coerceAtLeast(0.0),
            defenseVsCavalry = optDoubleVal("defenseVsCavalry")?.coerceAtLeast(0.0),
            defenseVsSiege = optDoubleVal("defenseVsSiege")?.coerceAtLeast(0.0),
            marchingAttackVsPlayer = optDoubleVal("marchingAttackVsPlayer")?.coerceAtLeast(0.0),
            marchingDefenseVsPlayer = optDoubleVal("marchingDefenseVsPlayer")?.coerceAtLeast(0.0),
            marchingHealthVsPlayer = optDoubleVal("marchingHealthVsPlayer")?.coerceAtLeast(0.0),
            defenseVsPlayerAtSop = optDoubleVal("defenseVsPlayerAtSop")?.coerceAtLeast(0.0),
            healthVsPlayerAtSop = optDoubleVal("healthVsPlayerAtSop")?.coerceAtLeast(0.0),
            defenderAttack = optDoubleVal("defenderAttack")?.coerceAtLeast(0.0),
            defenderDefense = optDoubleVal("defenderDefense")?.coerceAtLeast(0.0),
            defenderHealth = optDoubleVal("defenderHealth")?.coerceAtLeast(0.0),
            attackVsPlayerAtSop = optDoubleVal("attackVsPlayerAtSop")?.coerceAtLeast(0.0),
            marchingAttackVsPlayerAtSop = optDoubleVal("marchingAttackVsPlayerAtSop")?.coerceAtLeast(0.0),
            marchingDefenseVsPlayerAtSop = optDoubleVal("marchingDefenseVsPlayerAtSop")?.coerceAtLeast(0.0),
            marchingHealthVsPlayerAtSop = optDoubleVal("marchingHealthVsPlayerAtSop")?.coerceAtLeast(0.0),
            rallyAttack = optDoubleVal("rallyAttack")?.coerceAtLeast(0.0),
            rallyDefense = optDoubleVal("rallyDefense")?.coerceAtLeast(0.0),
            rallyHealth = optDoubleVal("rallyHealth")?.coerceAtLeast(0.0),
            attackVsStrategicTerrain = optDoubleVal("attackVsStrategicTerrain")?.coerceAtLeast(0.0),
            defenseVsStrategicTerrain = optDoubleVal("defenseVsStrategicTerrain")?.coerceAtLeast(0.0),
            healthVsStrategicTerrain = optDoubleVal("healthVsStrategicTerrain")?.coerceAtLeast(0.0),
            healthVsInfantry = optDoubleVal("healthVsInfantry")?.coerceAtLeast(0.0),
            healthVsRanged = optDoubleVal("healthVsRanged")?.coerceAtLeast(0.0),
            healthVsCavalry = optDoubleVal("healthVsCavalry")?.coerceAtLeast(0.0),
            healthVsSiege = optDoubleVal("healthVsSiege")?.coerceAtLeast(0.0),
            defBaseAttack = optDoubleVal("defBaseAttack")?.coerceAtLeast(0.0),
            defBaseDefense = optDoubleVal("defBaseDefense")?.coerceAtLeast(0.0),
            defBaseHealth = optDoubleVal("defBaseHealth")?.coerceAtLeast(0.0),
            defAttackVsPlayer = optDoubleVal("defAttackVsPlayer")?.coerceAtLeast(0.0),
            defDefenseVsPlayer = optDoubleVal("defDefenseVsPlayer")?.coerceAtLeast(0.0),
            defHealthVsPlayer = optDoubleVal("defHealthVsPlayer")?.coerceAtLeast(0.0),
            sopDefenderAttack = optDoubleVal("sopDefenderAttack")?.coerceAtLeast(0.0),
            sopDefenderDefense = optDoubleVal("sopDefenderDefense")?.coerceAtLeast(0.0),
            sopDefenderHealth = optDoubleVal("sopDefenderHealth")?.coerceAtLeast(0.0),
            enemyAttackReduction = optDoubleVal("enemyAttackReduction")?.coerceAtLeast(0.0),
            enemyDefenseReduction = optDoubleVal("enemyDefenseReduction")?.coerceAtLeast(0.0),
            enemyHealthReduction = optDoubleVal("enemyHealthReduction")?.coerceAtLeast(0.0),
            fieldsExtractedCount = count
        )
    }

    private fun loadScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > MAX_IMAGE_EDGE_PX) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val longest = max(decoded.width, decoded.height)
            if (longest > MAX_IMAGE_EDGE_PX) {
                val scale = MAX_IMAGE_EDGE_PX.toFloat() / longest.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode screenshot URI $uri", e)
            null
        }
    }
}
