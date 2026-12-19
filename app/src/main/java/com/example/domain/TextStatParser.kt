package com.example.domain

import com.example.model.MainTroop
import com.example.model.ParsedStatDraft
import com.example.model.StatScreenshotArea

/**
 * Deterministic, fast, 100% on-device parser for Game of Thrones: Conquest stat lines
 * (from ML Kit OCR spatial rows or pasted Discord / LINE / notes text).
 *
 * Strictly enforces:
 * - Preferred troop filtering (so Infantry/Cavalry rows never overwrite a Ranged profile)
 * - Strict Area 1 (CAPACITIES) / Area 2 (ATTACK) / Area 3 (DEFENSE) routing
 * - Complete exclusion of Creature Combat stats
 */
object TextStatParser {

    // Matches numbers like +23.78%, +1,607.296%, 132,358, + 88.584 %, 265,533,951
    private val numberRegex = Regex("""[+\-]?\s*(\d{1,3}(?:\s*,\s*\d{3})+(?:\s*\.\s*\d+)?|\d+(?:\s*\.\s*\d+)?)\s*%?""")
    private val tagRegex = Regex("""\[([A-Za-z0-9]{2,10})]""")

    fun parse(
        rawText: String,
        preferredTroop: MainTroop? = null,
        area: StatScreenshotArea? = null
    ): ParsedStatDraft {
        if (rawText.isBlank()) return ParsedStatDraft()

        var playerName: String? = null
        var allegianceTag: String? = null
        var keepLevel: Int? = null
        var accountPower: Long? = null
        var detectedTroop: MainTroop? = preferredTroop

        var marchSlots: Int? = null
        var marchSize: Long? = null
        var singleMarchSizeVsPlayer: Long? = null
        var marchSizeVsCreatures: Long? = null
        var marchSizeVsSop: Long? = null
        var marchSizeReinforcingSop: Long? = null
        var marchSizeReinforcingOwnSop: Long? = null
        var marchSizeVsPlayerOwnedSop: Long? = null
        var marchSizeVsStrategicTerrain: Long? = null
        var percentMaxMarchSize: Double? = null
        var rallyCapacityBase: Long? = null
        var rallyCapacityVsSop: Long? = null
        var reinforcementCapacity: Long? = null

        // Area 2 Attack fields (track troop-specific vs generic so preferredTroop always wins)
        var troopAttack: Double? = null
        var troopDefense: Double? = null
        var troopHealth: Double? = null
        var troopAttackSpecific = false
        var troopDefenseSpecific = false
        var troopHealthSpecific = false

        var troopAttackVsPlayer: Double? = null
        var troopDefenseVsPlayer: Double? = null
        var troopHealthVsPlayer: Double? = null
        var troopAttackVsPlayerSpecific = false
        var troopDefenseVsPlayerSpecific = false
        var troopHealthVsPlayerSpecific = false

        var attackVsInfantry: Double? = null
        var attackVsRanged: Double? = null
        var attackVsCavalry: Double? = null
        var attackVsSiege: Double? = null
        var defenseVsInfantry: Double? = null
        var defenseVsRanged: Double? = null
        var defenseVsCavalry: Double? = null
        var defenseVsSiege: Double? = null

        var marchingAttackVsPlayer: Double? = null
        var marchingDefenseVsPlayer: Double? = null
        var marchingHealthVsPlayer: Double? = null
        var attackVsPlayerAtSop: Double? = null
        var marchingAttackVsPlayerAtSop: Double? = null
        var marchingDefenseVsPlayerAtSop: Double? = null
        var marchingHealthVsPlayerAtSop: Double? = null
        var rallyAttack: Double? = null
        var rallyDefense: Double? = null
        var rallyHealth: Double? = null
        var attackVsStrategicTerrain: Double? = null
        var defenseVsStrategicTerrain: Double? = null
        var healthVsStrategicTerrain: Double? = null
        var healthVsInfantry: Double? = null
        var healthVsRanged: Double? = null
        var healthVsCavalry: Double? = null
        var healthVsSiege: Double? = null

        // Area 3 Defense fields
        var defBaseAttack: Double? = null
        var defBaseDefense: Double? = null
        var defBaseHealth: Double? = null
        var defBaseAttackSpecific = false
        var defBaseDefenseSpecific = false
        var defBaseHealthSpecific = false

        var defAttackVsPlayer: Double? = null
        var defDefenseVsPlayer: Double? = null
        var defHealthVsPlayer: Double? = null
        var defAttackVsPlayerSpecific = false
        var defDefenseVsPlayerSpecific = false
        var defHealthVsPlayerSpecific = false

        var defenseVsPlayerAtSop: Double? = null
        var healthVsPlayerAtSop: Double? = null
        var defenderAttack: Double? = null
        var defenderDefense: Double? = null
        var defenderHealth: Double? = null
        var sopDefenderAttack: Double? = null
        var sopDefenderDefense: Double? = null
        var sopDefenderHealth: Double? = null
        var enemyAttackReduction: Double? = null
        var enemyDefenseReduction: Double? = null
        var enemyHealthReduction: Double? = null

        val lines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { normalizeOcrLine(it) }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            val lower = line.lowercase()

            // Header banner: [TAG] Player Name
            tagRegex.find(line)?.let { match ->
                if (allegianceTag == null) {
                    allegianceTag = match.groupValues[1].uppercase().take(12)
                }
                val afterTag = line.substring(match.range.last + 1).trim()
                if (playerName == null && afterTag.length >= 2 && !afterTag.all { it.isDigit() || it == ',' || it == '%' || it == '+' }) {
                    val cleanedName = afterTag
                        .replace(Regex("""\s+\d{1,3}(?:,\d{3})+$"""), "")
                        .trim()
                    if (cleanedName.length >= 2) {
                        playerName = cleanedName.take(60)
                    }
                }
            }

            // Explicit Name / Player / Tag lines
            if (lower.startsWith("player:") || lower.startsWith("name:") || lower.startsWith("ign:")) {
                val value = line.substringAfter(":").trim()
                if (value.isNotEmpty()) playerName = value.take(60)
                continue
            }
            if (lower.startsWith("tag:") || lower.startsWith("allegiance:")) {
                val value = line.substringAfter(":").trim().removeSurrounding("[", "]")
                if (value.isNotEmpty()) allegianceTag = value.take(12).uppercase()
                continue
            }

            // Auto-detect troop specialization when none was specified
            val subjectTroop = detectSubjectTroop(lower)
            if (detectedTroop == null && subjectTroop != null) {
                detectedTroop = subjectTroop
            }

            val numVal = extractLastNumber(line) ?: continue

            // Exclude all Creature Combat stats (and creature march size except explicit capacity check)
            if (lower.contains("creature") || lower.contains("dragon")) {
                if (lower.contains("march size") && lower.contains("creature")) {
                    marchSizeVsCreatures = numVal.toLong().coerceAtLeast(0L)
                }
                continue
            }

            // Skip lines explicitly belonging to a DIFFERENT troop type than preferredTroop
            val targetTroop = preferredTroop ?: detectedTroop
            if (subjectTroop != null && targetTroop != null && subjectTroop != targetTroop) {
                continue
            }
            if (isSiegeSubject(lower)) {
                continue
            }
            val isSpecificToPreferred = subjectTroop != null && subjectTroop == targetTroop

            val hasSop = lower.contains("at seat") ||
                lower.contains("at sop") ||
                lower.contains("seat of power") ||
                lower.contains("seats of power") ||
                Regex("""\bsop\b""").containsMatchIn(lower)
            val hasTerrain = lower.contains("strategic terrain")
            val isDefenseArea = area == StatScreenshotArea.DEFENSE

            when {
                // Header keep level / account power
                lower.contains("keep") && !lower.contains("march") && !lower.contains("attack") &&
                    !lower.contains("defense") && !lower.contains("health") -> {
                    val lvl = numVal.toInt()
                    if (lvl in 1..60) keepLevel = lvl
                }
                (lower.contains("account power") || lower.startsWith("power")) && !hasSop -> {
                    accountPower = numVal.toLong().coerceAtLeast(0L)
                }

                // =============================================================
                // AREA 1: CAPACITIES & MARCH SIZES
                // =============================================================
                lower.contains("rallied troop capacity") ||
                    lower.contains("rallied troops capacity") ||
                    lower.contains("rally capacity") ||
                    lower.contains("rally cap") ||
                    lower.contains("march size of rally") -> {
                    rallyCapacityBase = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("rallied troops") && hasSop -> {
                    rallyCapacityVsSop = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("reinforcement capacity") || lower.contains("reinforce cap") || lower.contains("rookery cap") -> {
                    reinforcementCapacity = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march slot") -> {
                    marchSlots = numVal.toInt().coerceIn(0, 20)
                }
                (lower.contains("percent increase") || lower.contains("max march size") || lower.contains("maximum march size")) &&
                    lower.contains("march") -> {
                    percentMaxMarchSize = numVal.coerceAtLeast(0.0)
                }
                (lower.contains("single march size") || (lower.contains("march size") && lower.contains("vs") && lower.contains("player") && !hasSop)) -> {
                    singleMarchSizeVsPlayer = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march size") && lower.contains("reinforc") && lower.contains("own") -> {
                    marchSizeReinforcingOwnSop = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march size") && lower.contains("reinforc") -> {
                    marchSizeReinforcingSop = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march size") && lower.contains("player owned") -> {
                    marchSizeVsPlayerOwnedSop = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march size") && hasSop -> {
                    marchSizeVsSop = numVal.toLong().coerceAtLeast(0L)
                }
                lower.contains("march size") && hasTerrain -> {
                    marchSizeVsStrategicTerrain = numVal.toLong().coerceAtLeast(0L)
                }
                (lower.startsWith("march size") || lower.startsWith("base march size")) &&
                    !lower.contains("vs") && !lower.contains("reinforc") -> {
                    marchSize = numVal.toLong().coerceAtLeast(0L)
                }

                // =============================================================
                // AREA 3: ENEMY COMBAT REDUCTIONS / DEBUFFS
                // =============================================================
                lower.contains("enemy") && hasAttackWord(lower) -> {
                    enemyAttackReduction = numVal.coerceAtLeast(0.0)
                }
                lower.contains("enemy") && hasDefenseWord(lower) -> {
                    enemyDefenseReduction = numVal.coerceAtLeast(0.0)
                }
                lower.contains("enemy") && hasHealthWord(lower) -> {
                    enemyHealthReduction = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 2: WHILE MARCHING VS. PLAYER AT SEAT OF POWER (SoP)
                // =============================================================
                hasMarchingWord(lower) && hasSop && hasAttackWord(lower) -> {
                    marchingAttackVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && hasSop && hasDefenseWord(lower) -> {
                    marchingDefenseVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && hasSop && hasHealthWord(lower) -> {
                    marchingHealthVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 2: WHILE MARCHING / MARCHER COMBAT STATS
                // =============================================================
                hasMarchingWord(lower) && hasAttackWord(lower) -> {
                    marchingAttackVsPlayer = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && hasDefenseWord(lower) -> {
                    marchingDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && hasHealthWord(lower) -> {
                    marchingHealthVsPlayer = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 2: RALLY COMBAT ATTACK / DEFENSE / HEALTH
                // =============================================================
                lower.contains("rally") && hasAttackWord(lower) -> {
                    rallyAttack = numVal.coerceAtLeast(0.0)
                }
                lower.contains("rally") && hasDefenseWord(lower) -> {
                    rallyDefense = numVal.coerceAtLeast(0.0)
                }
                lower.contains("rally") && hasHealthWord(lower) -> {
                    rallyHealth = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 2: STRATEGIC TERRAIN COMBAT ATTACK / DEFENSE / HEALTH
                // =============================================================
                hasTerrain && hasAttackWord(lower) -> {
                    attackVsStrategicTerrain = numVal.coerceAtLeast(0.0)
                }
                hasTerrain && hasDefenseWord(lower) -> {
                    defenseVsStrategicTerrain = numVal.coerceAtLeast(0.0)
                }
                hasTerrain && hasHealthWord(lower) -> {
                    healthVsStrategicTerrain = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 3: DEFENDING / REINFORCING SEAT OF POWER (SoP)
                // =============================================================
                (lower.contains("reinforc") || lower.contains("defending") || lower.contains("sop defend")) &&
                    hasSop && hasAttackWord(lower) -> {
                    sopDefenderAttack = numVal.coerceAtLeast(0.0)
                }
                (lower.contains("reinforc") || lower.contains("defending") || lower.contains("sop defend")) &&
                    hasSop && hasDefenseWord(lower) -> {
                    sopDefenderDefense = numVal.coerceAtLeast(0.0)
                }
                (lower.contains("reinforc") || lower.contains("defending") || lower.contains("sop defend")) &&
                    hasSop && hasHealthWord(lower) -> {
                    sopDefenderHealth = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // ATTACK / DEFENSE / HEALTH VS. PLAYER AT SEAT OF POWER (SoP)
                // =============================================================
                hasAttackWord(lower) && hasSop -> {
                    attackVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }
                hasDefenseWord(lower) && hasSop -> {
                    defenseVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }
                hasHealthWord(lower) && hasSop -> {
                    healthVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 3: DEFENDER ATTACK / DEFENSE / HEALTH (Exact GoT:C Rows)
                // =============================================================
                lower.contains("defender") && hasAttackWord(lower) -> {
                    defenderAttack = numVal.coerceAtLeast(0.0)
                }
                lower.contains("defender") && hasDefenseWord(lower) -> {
                    defenderDefense = numVal.coerceAtLeast(0.0)
                }
                lower.contains("defender") && hasHealthWord(lower) -> {
                    defenderHealth = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // AREA 2: COUNTER-TROOP ATTACK / DEFENSE / HEALTH
                // Check ONLY the target after "vs" so "Ranged Attack vs. Player"
                // is never misclassified as "Attack vs. Ranged"!
                // =============================================================
                hasAttackWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("infantry") -> {
                    attackVsInfantry = numVal.coerceAtLeast(0.0)
                }
                hasAttackWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("ranged") -> {
                    attackVsRanged = numVal.coerceAtLeast(0.0)
                }
                hasAttackWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("cavalry") -> {
                    attackVsCavalry = numVal.coerceAtLeast(0.0)
                }
                hasAttackWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("siege") -> {
                    attackVsSiege = numVal.coerceAtLeast(0.0)
                }
                hasDefenseWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("infantry") -> {
                    defenseVsInfantry = numVal.coerceAtLeast(0.0)
                }
                hasDefenseWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("ranged") -> {
                    defenseVsRanged = numVal.coerceAtLeast(0.0)
                }
                hasDefenseWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("cavalry") -> {
                    defenseVsCavalry = numVal.coerceAtLeast(0.0)
                }
                hasDefenseWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("siege") -> {
                    defenseVsSiege = numVal.coerceAtLeast(0.0)
                }
                hasHealthWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("infantry") -> {
                    healthVsInfantry = numVal.coerceAtLeast(0.0)
                }
                hasHealthWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("ranged") -> {
                    healthVsRanged = numVal.coerceAtLeast(0.0)
                }
                hasHealthWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("cavalry") -> {
                    healthVsCavalry = numVal.coerceAtLeast(0.0)
                }
                hasHealthWord(lower) && lower.contains("vs") && lower.substringAfter("vs").contains("siege") -> {
                    healthVsSiege = numVal.coerceAtLeast(0.0)
                }

                // =============================================================
                // GENERAL VS. PLAYER (Routes to Area 3 Defense if area == DEFENSE, else Area 2 Attack)
                // =============================================================
                hasAttackWord(lower) && lower.contains("vs") && lower.contains("player") -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defAttackVsPlayerSpecific) {
                            defAttackVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defAttackVsPlayerSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopAttackVsPlayerSpecific) {
                            troopAttackVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopAttackVsPlayerSpecific = true
                        }
                    }
                }
                hasDefenseWord(lower) && lower.contains("vs") && lower.contains("player") -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defDefenseVsPlayerSpecific) {
                            defDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defDefenseVsPlayerSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopDefenseVsPlayerSpecific) {
                            troopDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopDefenseVsPlayerSpecific = true
                        }
                    }
                }
                hasHealthWord(lower) && lower.contains("vs") && lower.contains("player") -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defHealthVsPlayerSpecific) {
                            defHealthVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defHealthVsPlayerSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopHealthVsPlayerSpecific) {
                            troopHealthVsPlayer = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopHealthVsPlayerSpecific = true
                        }
                    }
                }

                // =============================================================
                // BASE TROOP ATTACK / DEFENSE / HEALTH
                // (Routes to Area 3 Defense Base if area == DEFENSE, else Area 2 Attack Base)
                // =============================================================
                hasAttackWord(lower) && !lower.contains("vs") && !hasMarchingWord(lower) -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defBaseAttackSpecific) {
                            defBaseAttack = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defBaseAttackSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopAttackSpecific) {
                            troopAttack = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopAttackSpecific = true
                        }
                    }
                }
                hasDefenseWord(lower) && !lower.contains("vs") && !hasMarchingWord(lower) -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defBaseDefenseSpecific) {
                            defBaseDefense = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defBaseDefenseSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopDefenseSpecific) {
                            troopDefense = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopDefenseSpecific = true
                        }
                    }
                }
                hasHealthWord(lower) && !lower.contains("vs") && !hasMarchingWord(lower) -> {
                    if (isDefenseArea) {
                        if (isSpecificToPreferred || !defBaseHealthSpecific) {
                            defBaseHealth = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) defBaseHealthSpecific = true
                        }
                    } else {
                        if (isSpecificToPreferred || !troopHealthSpecific) {
                            troopHealth = numVal.coerceAtLeast(0.0)
                            if (isSpecificToPreferred) troopHealthSpecific = true
                        }
                    }
                }
            }
        }

        val rawDraft = ParsedStatDraft(
            playerName = playerName,
            allegianceTag = allegianceTag,
            keepLevel = keepLevel,
            accountPower = accountPower,
            detectedTroop = detectedTroop,
            marchSlots = marchSlots,
            marchSize = marchSize,
            singleMarchSizeVsPlayer = singleMarchSizeVsPlayer,
            marchSizeVsCreatures = marchSizeVsCreatures,
            marchSizeVsSop = marchSizeVsSop,
            marchSizeReinforcingSop = marchSizeReinforcingSop,
            marchSizeReinforcingOwnSop = marchSizeReinforcingOwnSop,
            marchSizeVsPlayerOwnedSop = marchSizeVsPlayerOwnedSop,
            marchSizeVsStrategicTerrain = marchSizeVsStrategicTerrain,
            percentMaxMarchSize = percentMaxMarchSize,
            rallyCapacityBase = rallyCapacityBase,
            rallyCapacityVsSop = rallyCapacityVsSop,
            reinforcementCapacity = reinforcementCapacity,
            troopAttack = troopAttack,
            troopDefense = troopDefense,
            troopHealth = troopHealth,
            troopAttackVsPlayer = troopAttackVsPlayer,
            troopDefenseVsPlayer = troopDefenseVsPlayer,
            troopHealthVsPlayer = troopHealthVsPlayer,
            attackVsInfantry = attackVsInfantry,
            attackVsRanged = attackVsRanged,
            attackVsCavalry = attackVsCavalry,
            attackVsSiege = attackVsSiege,
            defenseVsInfantry = defenseVsInfantry,
            defenseVsRanged = defenseVsRanged,
            defenseVsCavalry = defenseVsCavalry,
            defenseVsSiege = defenseVsSiege,
            marchingAttackVsPlayer = marchingAttackVsPlayer,
            marchingDefenseVsPlayer = marchingDefenseVsPlayer,
            marchingHealthVsPlayer = marchingHealthVsPlayer,
            defenseVsPlayerAtSop = defenseVsPlayerAtSop,
            healthVsPlayerAtSop = healthVsPlayerAtSop,
            defenderAttack = defenderAttack,
            defenderDefense = defenderDefense,
            defenderHealth = defenderHealth,
            attackVsPlayerAtSop = attackVsPlayerAtSop,
            marchingAttackVsPlayerAtSop = marchingAttackVsPlayerAtSop,
            marchingDefenseVsPlayerAtSop = marchingDefenseVsPlayerAtSop,
            marchingHealthVsPlayerAtSop = marchingHealthVsPlayerAtSop,
            rallyAttack = rallyAttack,
            rallyDefense = rallyDefense,
            rallyHealth = rallyHealth,
            attackVsStrategicTerrain = attackVsStrategicTerrain,
            defenseVsStrategicTerrain = defenseVsStrategicTerrain,
            healthVsStrategicTerrain = healthVsStrategicTerrain,
            healthVsInfantry = healthVsInfantry,
            healthVsRanged = healthVsRanged,
            healthVsCavalry = healthVsCavalry,
            healthVsSiege = healthVsSiege,
            defBaseAttack = defBaseAttack,
            defBaseDefense = defBaseDefense,
            defBaseHealth = defBaseHealth,
            defAttackVsPlayer = defAttackVsPlayer,
            defDefenseVsPlayer = defDefenseVsPlayer,
            defHealthVsPlayer = defHealthVsPlayer,
            sopDefenderAttack = sopDefenderAttack,
            sopDefenderDefense = sopDefenderDefense,
            sopDefenderHealth = sopDefenderHealth,
            enemyAttackReduction = enemyAttackReduction,
            enemyDefenseReduction = enemyDefenseReduction,
            enemyHealthReduction = enemyHealthReduction
        )

        val scoped = if (area != null) filterForArea(area, rawDraft) else rawDraft
        return scoped.copy(fieldsExtractedCount = countPopulatedFields(scoped))
    }

    /**
     * Strictly restricts extracted fields to the target screenshot area so
     * Area 2 Attack never alters Defense, and Area 3 Defense never alters Attack.
     */
    fun filterForArea(area: StatScreenshotArea, raw: ParsedStatDraft): ParsedStatDraft {
        return when (area) {
            StatScreenshotArea.CAPACITIES -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                accountPower = raw.accountPower,
                marchSlots = raw.marchSlots,
                marchSize = raw.marchSize,
                singleMarchSizeVsPlayer = raw.singleMarchSizeVsPlayer,
                marchSizeVsCreatures = raw.marchSizeVsCreatures,
                marchSizeVsSop = raw.marchSizeVsSop,
                marchSizeReinforcingSop = raw.marchSizeReinforcingSop,
                marchSizeReinforcingOwnSop = raw.marchSizeReinforcingOwnSop,
                marchSizeVsPlayerOwnedSop = raw.marchSizeVsPlayerOwnedSop,
                marchSizeVsStrategicTerrain = raw.marchSizeVsStrategicTerrain,
                percentMaxMarchSize = raw.percentMaxMarchSize,
                rallyCapacityBase = raw.rallyCapacityBase,
                rallyCapacityVsSop = raw.rallyCapacityVsSop,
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
                healthVsSiege = raw.healthVsSiege,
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
                healthVsStrategicTerrain = raw.healthVsStrategicTerrain
            )

            StatScreenshotArea.DEFENSE -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                accountPower = raw.accountPower,
                detectedTroop = raw.detectedTroop,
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
    }

    fun mergeDrafts(base: ParsedStatDraft, incoming: ParsedStatDraft): ParsedStatDraft {
        val merged = ParsedStatDraft(
            playerName = incoming.playerName ?: base.playerName,
            allegianceTag = incoming.allegianceTag ?: base.allegianceTag,
            keepLevel = incoming.keepLevel ?: base.keepLevel,
            accountPower = incoming.accountPower ?: base.accountPower,
            detectedTroop = incoming.detectedTroop ?: base.detectedTroop,
            marchSlots = incoming.marchSlots ?: base.marchSlots,
            marchSize = incoming.marchSize ?: base.marchSize,
            singleMarchSizeVsPlayer = incoming.singleMarchSizeVsPlayer ?: base.singleMarchSizeVsPlayer,
            marchSizeVsCreatures = incoming.marchSizeVsCreatures ?: base.marchSizeVsCreatures,
            marchSizeVsSop = incoming.marchSizeVsSop ?: base.marchSizeVsSop,
            marchSizeReinforcingSop = incoming.marchSizeReinforcingSop ?: base.marchSizeReinforcingSop,
            marchSizeReinforcingOwnSop = incoming.marchSizeReinforcingOwnSop ?: base.marchSizeReinforcingOwnSop,
            marchSizeVsPlayerOwnedSop = incoming.marchSizeVsPlayerOwnedSop ?: base.marchSizeVsPlayerOwnedSop,
            marchSizeVsStrategicTerrain = incoming.marchSizeVsStrategicTerrain ?: base.marchSizeVsStrategicTerrain,
            percentMaxMarchSize = incoming.percentMaxMarchSize ?: base.percentMaxMarchSize,
            rallyCapacityBase = incoming.rallyCapacityBase ?: base.rallyCapacityBase,
            rallyCapacityVsSop = incoming.rallyCapacityVsSop ?: base.rallyCapacityVsSop,
            reinforcementCapacity = incoming.reinforcementCapacity ?: base.reinforcementCapacity,
            troopAttack = incoming.troopAttack ?: base.troopAttack,
            troopDefense = incoming.troopDefense ?: base.troopDefense,
            troopHealth = incoming.troopHealth ?: base.troopHealth,
            troopAttackVsPlayer = incoming.troopAttackVsPlayer ?: base.troopAttackVsPlayer,
            troopDefenseVsPlayer = incoming.troopDefenseVsPlayer ?: base.troopDefenseVsPlayer,
            troopHealthVsPlayer = incoming.troopHealthVsPlayer ?: base.troopHealthVsPlayer,
            attackVsInfantry = incoming.attackVsInfantry ?: base.attackVsInfantry,
            attackVsRanged = incoming.attackVsRanged ?: base.attackVsRanged,
            attackVsCavalry = incoming.attackVsCavalry ?: base.attackVsCavalry,
            attackVsSiege = incoming.attackVsSiege ?: base.attackVsSiege,
            defenseVsInfantry = incoming.defenseVsInfantry ?: base.defenseVsInfantry,
            defenseVsRanged = incoming.defenseVsRanged ?: base.defenseVsRanged,
            defenseVsCavalry = incoming.defenseVsCavalry ?: base.defenseVsCavalry,
            defenseVsSiege = incoming.defenseVsSiege ?: base.defenseVsSiege,
            marchingAttackVsPlayer = incoming.marchingAttackVsPlayer ?: base.marchingAttackVsPlayer,
            marchingDefenseVsPlayer = incoming.marchingDefenseVsPlayer ?: base.marchingDefenseVsPlayer,
            marchingHealthVsPlayer = incoming.marchingHealthVsPlayer ?: base.marchingHealthVsPlayer,
            defenseVsPlayerAtSop = incoming.defenseVsPlayerAtSop ?: base.defenseVsPlayerAtSop,
            healthVsPlayerAtSop = incoming.healthVsPlayerAtSop ?: base.healthVsPlayerAtSop,
            defenderAttack = incoming.defenderAttack ?: base.defenderAttack,
            defenderDefense = incoming.defenderDefense ?: base.defenderDefense,
            defenderHealth = incoming.defenderHealth ?: base.defenderHealth,
            attackVsPlayerAtSop = incoming.attackVsPlayerAtSop ?: base.attackVsPlayerAtSop,
            marchingAttackVsPlayerAtSop = incoming.marchingAttackVsPlayerAtSop ?: base.marchingAttackVsPlayerAtSop,
            marchingDefenseVsPlayerAtSop = incoming.marchingDefenseVsPlayerAtSop ?: base.marchingDefenseVsPlayerAtSop,
            marchingHealthVsPlayerAtSop = incoming.marchingHealthVsPlayerAtSop ?: base.marchingHealthVsPlayerAtSop,
            rallyAttack = incoming.rallyAttack ?: base.rallyAttack,
            rallyDefense = incoming.rallyDefense ?: base.rallyDefense,
            rallyHealth = incoming.rallyHealth ?: base.rallyHealth,
            attackVsStrategicTerrain = incoming.attackVsStrategicTerrain ?: base.attackVsStrategicTerrain,
            defenseVsStrategicTerrain = incoming.defenseVsStrategicTerrain ?: base.defenseVsStrategicTerrain,
            healthVsStrategicTerrain = incoming.healthVsStrategicTerrain ?: base.healthVsStrategicTerrain,
            healthVsInfantry = incoming.healthVsInfantry ?: base.healthVsInfantry,
            healthVsRanged = incoming.healthVsRanged ?: base.healthVsRanged,
            healthVsCavalry = incoming.healthVsCavalry ?: base.healthVsCavalry,
            healthVsSiege = incoming.healthVsSiege ?: base.healthVsSiege,
            defBaseAttack = incoming.defBaseAttack ?: base.defBaseAttack,
            defBaseDefense = incoming.defBaseDefense ?: base.defBaseDefense,
            defBaseHealth = incoming.defBaseHealth ?: base.defBaseHealth,
            defAttackVsPlayer = incoming.defAttackVsPlayer ?: base.defAttackVsPlayer,
            defDefenseVsPlayer = incoming.defDefenseVsPlayer ?: base.defDefenseVsPlayer,
            defHealthVsPlayer = incoming.defHealthVsPlayer ?: base.defHealthVsPlayer,
            sopDefenderAttack = incoming.sopDefenderAttack ?: base.sopDefenderAttack,
            sopDefenderDefense = incoming.sopDefenderDefense ?: base.sopDefenderDefense,
            sopDefenderHealth = incoming.sopDefenderHealth ?: base.sopDefenderHealth,
            enemyAttackReduction = incoming.enemyAttackReduction ?: base.enemyAttackReduction,
            enemyDefenseReduction = incoming.enemyDefenseReduction ?: base.enemyDefenseReduction,
            enemyHealthReduction = incoming.enemyHealthReduction ?: base.enemyHealthReduction
        )
        return merged.copy(fieldsExtractedCount = countPopulatedFields(merged))
    }

    fun countPopulatedFields(d: ParsedStatDraft): Int {
        return listOf<Any?>(
            d.playerName, d.allegianceTag, d.keepLevel, d.accountPower,
            d.marchSlots, d.marchSize, d.singleMarchSizeVsPlayer, d.marchSizeVsCreatures,
            d.marchSizeVsSop, d.marchSizeReinforcingSop, d.marchSizeReinforcingOwnSop,
            d.marchSizeVsPlayerOwnedSop, d.marchSizeVsStrategicTerrain, d.percentMaxMarchSize,
            d.rallyCapacity, d.reinforcementCapacity,
            d.troopAttack, d.troopDefense, d.troopHealth,
            d.troopAttackVsPlayer, d.troopDefenseVsPlayer, d.troopHealthVsPlayer,
            d.attackVsInfantry, d.attackVsRanged, d.attackVsCavalry, d.attackVsSiege,
            d.defenseVsInfantry, d.defenseVsRanged, d.defenseVsCavalry, d.defenseVsSiege,
            d.marchingAttackVsPlayer, d.marchingDefenseVsPlayer, d.marchingHealthVsPlayer,
            d.defenseVsPlayerAtSop, d.healthVsPlayerAtSop,
            d.defenderAttack, d.defenderDefense, d.defenderHealth,
            d.attackVsPlayerAtSop, d.marchingAttackVsPlayerAtSop, d.marchingDefenseVsPlayerAtSop,
            d.marchingHealthVsPlayerAtSop, d.rallyAttack, d.rallyDefense, d.rallyHealth,
            d.attackVsStrategicTerrain, d.defenseVsStrategicTerrain, d.healthVsStrategicTerrain,
            d.healthVsInfantry, d.healthVsRanged, d.healthVsCavalry, d.healthVsSiege,
            d.defBaseAttack, d.defBaseDefense, d.defBaseHealth,
            d.defAttackVsPlayer, d.defDefenseVsPlayer, d.defHealthVsPlayer,
            d.sopDefenderAttack, d.sopDefenderDefense, d.sopDefenderHealth,
            d.enemyAttackReduction, d.enemyDefenseReduction, d.enemyHealthReduction
        ).count { it != null }
    }

    private fun normalizeOcrLine(line: String): String {
        return line
            .replace('\u00A0', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun detectSubjectTroop(lower: String): MainTroop? {
        val beforeVs = lower.substringBefore("vs")
        return when {
            Regex("""\binfantry\b""").containsMatchIn(beforeVs) -> MainTroop.INFANTRY
            Regex("""\branged\b""").containsMatchIn(beforeVs) -> MainTroop.RANGED
            Regex("""\bcavalry\b""").containsMatchIn(beforeVs) -> MainTroop.CAVALRY
            else -> null
        }
    }

    private fun isSiegeSubject(lower: String): Boolean {
        val beforeVs = lower.substringBefore("vs")
        return Regex("""\bsiege\b""").containsMatchIn(beforeVs)
    }

    private fun hasAttackWord(lower: String): Boolean =
        lower.contains("attack") || Regex("""\batk\b""").containsMatchIn(lower)

    private fun hasDefenseWord(lower: String): Boolean =
        lower.contains("defense") || lower.contains("defence") || Regex("""\bdef\b""").containsMatchIn(lower)

    private fun hasHealthWord(lower: String): Boolean =
        lower.contains("health") || Regex("""\bhp\b""").containsMatchIn(lower)

    private fun hasMarchingWord(lower: String): Boolean =
        lower.contains("while marching") || lower.contains("marcher") || lower.contains("marching ")

    internal fun extractLastNumber(line: String): Double? {
        val matches = numberRegex.findAll(line).toList()
        val raw = matches.lastOrNull()?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw.replace(" ", "").replace(",", "")
        return cleaned.toDoubleOrNull()
    }
}
