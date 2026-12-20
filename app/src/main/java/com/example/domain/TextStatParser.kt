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
        var rallyCapacity: Long? = null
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

        var defAttackVsPlayerAtSop: Double? = null
        var defenseVsPlayerAtSop: Double? = null
        var healthVsPlayerAtSop: Double? = null
        var defenderAttack: Double? = null
        var defenderDefense: Double? = null
        var defenderHealth: Double? = null

        // Dragon Level & Dragon PvP Stats (Area 2 Attack & Area 3 Defense)
        var dragonLevel: Int? = null
        var dragonAttack: Double? = null
        var dragonDefense: Double? = null
        var dragonHealth: Double? = null
        var dragonAttackVsPlayer: Double? = null
        var dragonDefenseVsPlayer: Double? = null
        var dragonHealthVsPlayer: Double? = null
        var dragonMarchingAttackVsPlayer: Double? = null
        var dragonMarchingDefenseVsPlayer: Double? = null
        var dragonMarchingHealthVsPlayer: Double? = null
        var dragonAttackVsPlayerAtSop: Double? = null
        var dragonDefenseVsPlayerAtSop: Double? = null
        var dragonHealthVsPlayerAtSop: Double? = null
        var dragonDefenderAttack: Double? = null
        var dragonDefenderDefense: Double? = null
        var dragonDefenderHealth: Double? = null

        val normalizedLines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { normalizeOcrLine(it) }
            .filter { it.isNotEmpty() }
        val lines = stitchWrappedTextLines(normalizedLines)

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

            // Exclude all Creature Combat stats (including Dragon vs. Creature)
            if (lower.contains("creature")) {
                if (lower.contains("march size") && lower.contains("creature")) {
                    marchSizeVsCreatures = numVal.toLong().coerceAtLeast(0L)
                }
                continue
            }

            // Exclude Enemy Reduction / Debuff rows (not applied in GoT:C; prevents polluting troop stats)
            if (lower.contains("enemy") || lower.contains("reduction")) {
                continue
            }

            val hasSop = lower.contains("at seat") ||
                lower.contains("at sop") ||
                lower.contains("seat of power") ||
                lower.contains("seats of power") ||
                lower.contains("seat of") ||
                lower.contains("seats of") ||
                lower.contains("of power") ||
                lower.contains("s.o.p") ||
                Regex("""\bsop\b""").containsMatchIn(lower)

            val labelBeforeNum = stripTrailingNumber(lower)
            val hasDanglingAt = endsWithDanglingSopConnector(labelBeforeNum)

            // Parse Dragon Level & Dragon PvP stats explicitly (before troop filtering!)
            if (lower.contains("dragon") || Regex("""\bdrag\b""").containsMatchIn(lower)) {
                val isNonCombatDragon = lower.contains("feeding") ||
                    lower.contains("lore") ||
                    lower.contains("pit") ||
                    lower.contains("xp") ||
                    lower.contains("experience") ||
                    lower.contains("training") ||
                    lower.contains("cost") ||
                    lower.contains("speed")
                if (!isNonCombatDragon) {
                    when {
                        (lower.contains("level") || lower.contains("lv.") || Regex("""\blv\b""").containsMatchIn(lower)) &&
                            !hasAttackWord(lower) && !hasDefenseWord(lower) && !hasHealthWord(lower) -> {
                            val lvl = numVal.toInt()
                            if (lvl in 1..100) dragonLevel = lvl
                        }
                        // Ignore redundant "While Defending Seat of Power" dragon lines
                        (lower.contains("while defending") || lower.contains("sop defend")) && hasSop -> Unit
                        // Area 3: Dragon Defender Attack / Defense / Health
                        lower.contains("defender") && hasAttackWord(lower) -> {
                            dragonDefenderAttack = numVal.coerceAtLeast(0.0)
                        }
                        lower.contains("defender") && hasDefenseWord(lower) -> {
                            dragonDefenderDefense = numVal.coerceAtLeast(0.0)
                        }
                        lower.contains("defender") && hasHealthWord(lower) -> {
                            dragonDefenderHealth = numVal.coerceAtLeast(0.0)
                        }
                        // Area 2: Dragon Attack/Defense/Health vs. Player at Seat of Power
                        hasSop && hasAttackWord(lower) -> {
                            dragonAttackVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                        }
                        hasSop && hasDefenseWord(lower) -> {
                            dragonDefenseVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                        }
                        hasSop && hasHealthWord(lower) -> {
                            dragonHealthVsPlayerAtSop = numVal.coerceAtLeast(0.0)
                        }
                        // Area 2: Dragon Attack/Defense/Health While Marching vs. Player
                        hasMarchingWord(lower) && !hasSop && !hasDanglingAt && hasAttackWord(lower) -> {
                            dragonMarchingAttackVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        hasMarchingWord(lower) && !hasSop && !hasDanglingAt && hasDefenseWord(lower) -> {
                            dragonMarchingDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        hasMarchingWord(lower) && !hasSop && !hasDanglingAt && hasHealthWord(lower) -> {
                            dragonMarchingHealthVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        // Area 2: Dragon Attack/Defense/Health vs. Player
                        lower.contains("vs") && lower.contains("player") && !hasSop && !hasDanglingAt && hasAttackWord(lower) -> {
                            dragonAttackVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        lower.contains("vs") && lower.contains("player") && !hasSop && !hasDanglingAt && hasDefenseWord(lower) -> {
                            dragonDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        lower.contains("vs") && lower.contains("player") && !hasSop && !hasDanglingAt && hasHealthWord(lower) -> {
                            dragonHealthVsPlayer = numVal.coerceAtLeast(0.0)
                        }
                        // Area 2: Base Dragon Attack / Defense / Health
                        !lower.contains("vs") && hasAttackWord(lower) -> {
                            dragonAttack = numVal.coerceAtLeast(0.0)
                        }
                        !lower.contains("vs") && hasDefenseWord(lower) -> {
                            dragonDefense = numVal.coerceAtLeast(0.0)
                        }
                        !lower.contains("vs") && hasHealthWord(lower) -> {
                            dragonHealth = numVal.coerceAtLeast(0.0)
                        }
                    }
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
                lower.contains("rally capacity") || lower.contains("rally cap") || lower.contains("march size of rally") -> {
                    rallyCapacity = numVal.toLong().coerceAtLeast(0L)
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
                // AREA 2: WHILE MARCHING / MARCHER COMBAT STATS (NON-SoP ONLY)
                // Guarded against hasSop and truncated "vs. Player at" lines!
                // =============================================================
                hasMarchingWord(lower) && !hasSop && !hasTerrain && !hasDanglingAt && hasAttackWord(lower) -> {
                    marchingAttackVsPlayer = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && !hasSop && !hasTerrain && !hasDanglingAt && hasDefenseWord(lower) -> {
                    marchingDefenseVsPlayer = numVal.coerceAtLeast(0.0)
                }
                hasMarchingWord(lower) && !hasSop && !hasTerrain && !hasDanglingAt && hasHealthWord(lower) -> {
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

                // Ignore redundant "While Defending Seat of Power" lines so they never pollute SoP/Defender
                (lower.contains("while defending") || lower.contains("sop defend")) && hasSop -> Unit

                // =============================================================
                // AREA 3: ATTACK / DEFENSE / HEALTH VS. PLAYER AT SEAT OF POWER (SoP)
                // =============================================================
                hasAttackWord(lower) && hasSop -> {
                    defAttackVsPlayerAtSop = numVal.coerceAtLeast(0.0)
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
                // GENERAL VS. PLAYER (NON-SoP, NON-TERRAIN ONLY)
                // Routes to Area 3 Defense if area == DEFENSE, else Area 2 Attack.
                // Guarded against hasSop / hasTerrain / truncated "vs. Player at".
                // =============================================================
                hasAttackWord(lower) && lower.contains("vs") && lower.contains("player") &&
                    !hasSop && !hasTerrain && !hasDanglingAt -> {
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
                hasDefenseWord(lower) && lower.contains("vs") && lower.contains("player") &&
                    !hasSop && !hasTerrain && !hasDanglingAt -> {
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
                hasHealthWord(lower) && lower.contains("vs") && lower.contains("player") &&
                    !hasSop && !hasTerrain && !hasDanglingAt -> {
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
            rallyCapacity = rallyCapacity,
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
            defAttackVsPlayerAtSop = defAttackVsPlayerAtSop,
            dragonLevel = dragonLevel,
            dragonAttack = dragonAttack,
            dragonDefense = dragonDefense,
            dragonHealth = dragonHealth,
            dragonAttackVsPlayer = dragonAttackVsPlayer,
            dragonDefenseVsPlayer = dragonDefenseVsPlayer,
            dragonHealthVsPlayer = dragonHealthVsPlayer,
            dragonMarchingAttackVsPlayer = dragonMarchingAttackVsPlayer,
            dragonMarchingDefenseVsPlayer = dragonMarchingDefenseVsPlayer,
            dragonMarchingHealthVsPlayer = dragonMarchingHealthVsPlayer,
            dragonAttackVsPlayerAtSop = dragonAttackVsPlayerAtSop,
            dragonDefenseVsPlayerAtSop = dragonDefenseVsPlayerAtSop,
            dragonHealthVsPlayerAtSop = dragonHealthVsPlayerAtSop,
            dragonDefenderAttack = dragonDefenderAttack,
            dragonDefenderDefense = dragonDefenderDefense,
            dragonDefenderHealth = dragonDefenderHealth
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
                dragonLevel = raw.dragonLevel,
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
                rallyCapacity = raw.rallyCapacity,
                reinforcementCapacity = raw.reinforcementCapacity
            )

            StatScreenshotArea.ATTACK -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                dragonLevel = raw.dragonLevel,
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
                marchingAttackVsPlayerAtSop = raw.marchingAttackVsPlayerAtSop,
                marchingDefenseVsPlayerAtSop = raw.marchingDefenseVsPlayerAtSop,
                marchingHealthVsPlayerAtSop = raw.marchingHealthVsPlayerAtSop,
                rallyAttack = raw.rallyAttack,
                rallyDefense = raw.rallyDefense,
                rallyHealth = raw.rallyHealth,
                attackVsStrategicTerrain = raw.attackVsStrategicTerrain,
                defenseVsStrategicTerrain = raw.defenseVsStrategicTerrain,
                healthVsStrategicTerrain = raw.healthVsStrategicTerrain,
                dragonAttack = raw.dragonAttack,
                dragonDefense = raw.dragonDefense,
                dragonHealth = raw.dragonHealth,
                dragonAttackVsPlayer = raw.dragonAttackVsPlayer,
                dragonDefenseVsPlayer = raw.dragonDefenseVsPlayer,
                dragonHealthVsPlayer = raw.dragonHealthVsPlayer,
                dragonMarchingAttackVsPlayer = raw.dragonMarchingAttackVsPlayer,
                dragonMarchingDefenseVsPlayer = raw.dragonMarchingDefenseVsPlayer,
                dragonMarchingHealthVsPlayer = raw.dragonMarchingHealthVsPlayer,
                dragonAttackVsPlayerAtSop = raw.dragonAttackVsPlayerAtSop,
                dragonDefenseVsPlayerAtSop = raw.dragonDefenseVsPlayerAtSop,
                dragonHealthVsPlayerAtSop = raw.dragonHealthVsPlayerAtSop
            )

            StatScreenshotArea.DEFENSE -> ParsedStatDraft(
                playerName = raw.playerName,
                allegianceTag = raw.allegianceTag,
                keepLevel = raw.keepLevel,
                dragonLevel = raw.dragonLevel,
                accountPower = raw.accountPower,
                detectedTroop = raw.detectedTroop,
                defBaseAttack = raw.defBaseAttack ?: raw.troopAttack,
                defBaseDefense = raw.defBaseDefense ?: raw.troopDefense,
                defBaseHealth = raw.defBaseHealth ?: raw.troopHealth,
                defAttackVsPlayer = raw.defAttackVsPlayer ?: raw.troopAttackVsPlayer,
                defDefenseVsPlayer = raw.defDefenseVsPlayer ?: raw.troopDefenseVsPlayer,
                defHealthVsPlayer = raw.defHealthVsPlayer ?: raw.troopHealthVsPlayer,
                defAttackVsPlayerAtSop = raw.defAttackVsPlayerAtSop,
                defenseVsPlayerAtSop = raw.defenseVsPlayerAtSop,
                healthVsPlayerAtSop = raw.healthVsPlayerAtSop,
                defenderAttack = raw.defenderAttack,
                defenderDefense = raw.defenderDefense,
                defenderHealth = raw.defenderHealth,
                dragonDefenderAttack = raw.dragonDefenderAttack,
                dragonDefenderDefense = raw.dragonDefenderDefense,
                dragonDefenderHealth = raw.dragonDefenderHealth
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
            rallyCapacity = incoming.rallyCapacity ?: base.rallyCapacity,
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
            defAttackVsPlayerAtSop = incoming.defAttackVsPlayerAtSop ?: base.defAttackVsPlayerAtSop,
            dragonLevel = incoming.dragonLevel ?: base.dragonLevel,
            dragonAttack = incoming.dragonAttack ?: base.dragonAttack,
            dragonDefense = incoming.dragonDefense ?: base.dragonDefense,
            dragonHealth = incoming.dragonHealth ?: base.dragonHealth,
            dragonAttackVsPlayer = incoming.dragonAttackVsPlayer ?: base.dragonAttackVsPlayer,
            dragonDefenseVsPlayer = incoming.dragonDefenseVsPlayer ?: base.dragonDefenseVsPlayer,
            dragonHealthVsPlayer = incoming.dragonHealthVsPlayer ?: base.dragonHealthVsPlayer,
            dragonMarchingAttackVsPlayer = incoming.dragonMarchingAttackVsPlayer ?: base.dragonMarchingAttackVsPlayer,
            dragonMarchingDefenseVsPlayer = incoming.dragonMarchingDefenseVsPlayer ?: base.dragonMarchingDefenseVsPlayer,
            dragonMarchingHealthVsPlayer = incoming.dragonMarchingHealthVsPlayer ?: base.dragonMarchingHealthVsPlayer,
            dragonAttackVsPlayerAtSop = incoming.dragonAttackVsPlayerAtSop ?: base.dragonAttackVsPlayerAtSop,
            dragonDefenseVsPlayerAtSop = incoming.dragonDefenseVsPlayerAtSop ?: base.dragonDefenseVsPlayerAtSop,
            dragonHealthVsPlayerAtSop = incoming.dragonHealthVsPlayerAtSop ?: base.dragonHealthVsPlayerAtSop,
            dragonDefenderAttack = incoming.dragonDefenderAttack ?: base.dragonDefenderAttack,
            dragonDefenderDefense = incoming.dragonDefenderDefense ?: base.dragonDefenderDefense,
            dragonDefenderHealth = incoming.dragonDefenderHealth ?: base.dragonDefenderHealth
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
            d.defAttackVsPlayerAtSop, d.defenseVsPlayerAtSop, d.healthVsPlayerAtSop,
            d.defenderAttack, d.defenderDefense, d.defenderHealth,
            d.marchingAttackVsPlayerAtSop, d.marchingDefenseVsPlayerAtSop,
            d.marchingHealthVsPlayerAtSop, d.rallyAttack, d.rallyDefense, d.rallyHealth,
            d.attackVsStrategicTerrain, d.defenseVsStrategicTerrain, d.healthVsStrategicTerrain,
            d.healthVsInfantry, d.healthVsRanged, d.healthVsCavalry, d.healthVsSiege,
            d.defBaseAttack, d.defBaseDefense, d.defBaseHealth,
            d.defAttackVsPlayer, d.defDefenseVsPlayer, d.defHealthVsPlayer,
            d.dragonLevel, d.dragonAttack, d.dragonDefense, d.dragonHealth,
            d.dragonAttackVsPlayer, d.dragonDefenseVsPlayer, d.dragonHealthVsPlayer,
            d.dragonMarchingAttackVsPlayer, d.dragonMarchingDefenseVsPlayer, d.dragonMarchingHealthVsPlayer,
            d.dragonAttackVsPlayerAtSop, d.dragonDefenseVsPlayerAtSop, d.dragonHealthVsPlayerAtSop,
            d.dragonDefenderAttack, d.dragonDefenderDefense, d.dragonDefenderHealth
        ).count { it != null }
    }

    /**
     * Pre-pass for pasted multi-line text or OCR output: stitches wrapped 2-line and 3-line
     * GoT:C stat labels (both when the value sits on line 1 and when it sits on line 2/3).
     */
    internal fun stitchWrappedTextLines(lines: List<String>): List<String> {
        if (lines.size <= 1) return lines
        val result = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            var current = lines[i]
            val currentHasNum = extractLastNumber(current) != null
            var nextIdx = i + 1

            // Leading numberless label fragment(s) followed by the numeric line
            if (!currentHasNum && current.any { it.isLetter() } && !current.contains("[") && current.length in 2..60) {
                val next1 = lines.getOrNull(i + 1)
                if (next1 != null) {
                    val next1HasNum = extractLastNumber(next1) != null
                    if (next1HasNum && !isNewStatRowStart(next1, current)) {
                        current = "$current $next1"
                        nextIdx = i + 2
                    } else if (!next1HasNum && !isNewStatRowStart(next1, current)) {
                        val next2 = lines.getOrNull(i + 2)
                        if (next2 != null && extractLastNumber(next2) != null && !isNewStatRowStart(next2, "$current $next1")) {
                            current = "$current $next1 $next2"
                            nextIdx = i + 3
                        }
                    }
                }
            }

            // Trailing numberless continuation line(s) (e.g., "Seat of Power", "at Seat of Power")
            if (extractLastNumber(current) != null) {
                var absorbed = 0
                while (nextIdx < lines.size && absorbed < 2) {
                    val candidate = lines[nextIdx]
                    if (isTrailingLabelContinuation(current, candidate)) {
                        current = insertContinuationBeforeTrailingNumber(current, candidate)
                        nextIdx++
                        absorbed++
                    } else {
                        break
                    }
                }
            }

            result += normalizeOcrLine(current)
            i = nextIdx
        }
        return result
    }

    private val newStatRowStartRegex = Regex(
        """(?i)^(?:infantry|ranged|cavalry|siege|dragon|drag\b|defender|rally|march\s+size|march\s+slot|single\s+march|percent\s+increase|reinforcement|troop\s+|enemy|keep\b|account\s+power|power\b)"""
    )
    private val sectionHeaderWords = setOf(
        "combat", "offense", "defense", "defence", "stats", "general",
        "marches", "capacities", "dragon", "troops", "boosts", "details", "summary"
    )
    private val danglingConnectorRegex = Regex(
        """(?i)\b(?:at|of|vs\.?|while|seat|seats|strategic|player's|owned|own|reinforcing|defending|marching|to|increase)\s*$"""
    )
    private val danglingSopConnectorRegex = Regex(
        """(?i)\b(?:at|seat|seats)\s*$"""
    )

    internal fun isNewStatRowStart(candidate: String, previousLabel: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("[")) return true
        val lower = trimmed.lowercase()
        if (newStatRowStartRegex.containsMatchIn(lower)) return true
        val prevLower = previousLabel.lowercase()
        val prevHasMetric = hasAttackWord(prevLower) || hasDefenseWord(prevLower) || hasHealthWord(prevLower)
        val candHasMetric = hasAttackWord(lower) || hasDefenseWord(lower) || hasHealthWord(lower)
        return prevHasMetric && candHasMetric
    }

    internal fun isTrailingLabelContinuation(currentWithNum: String, candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.length !in 2..55) return false
        if (!trimmed.any { it.isLetter() }) return false
        if (extractLastNumber(trimmed) != null) return false
        val lower = trimmed.lowercase()
        if (lower in sectionHeaderWords) return false

        val labelBeforeNum = stripTrailingNumber(currentWithNum)
        if (!labelBeforeNum.any { it.isLetter() }) return false
        if (isNewStatRowStart(trimmed, labelBeforeNum)) return false

        val hasKnownTailPhrase =
            lower.contains("seat of power") ||
                lower.contains("seats of power") ||
                lower.contains("seat of") ||
                lower.contains("seats of") ||
                lower.contains("of power") ||
                lower.contains("at seat") ||
                lower.contains("at sop") ||
                lower.contains("s.o.p") ||
                lower.contains("strategic terrain") ||
                lower.contains("at strategic") ||
                lower.contains("terrain") ||
                lower.contains("player at seat") ||
                lower.contains("player at strategic") ||
                lower.contains("player owned") ||
                lower.contains("own seat") ||
                lower.contains("owned seat") ||
                lower.contains("vs. player") ||
                lower.contains("vs player") ||
                lower.contains("player's infantry") ||
                lower.contains("player's ranged") ||
                lower.contains("player's cavalry") ||
                lower.contains("player's siege") ||
                lower.contains("maximum march size") ||
                lower.contains("max march size") ||
                lower.contains("of rally") ||
                lower.contains("while marching") ||
                lower.contains("while defending") ||
                lower.contains("while reinforcing")

        if (hasKnownTailPhrase) return true
        if (trimmed.first().isLowerCase()) return true
        if (danglingConnectorRegex.containsMatchIn(labelBeforeNum.trim())) return true
        return false
    }

    internal fun insertContinuationBeforeTrailingNumber(lineWithNum: String, continuation: String): String {
        val lastMatch = numberRegex.findAll(lineWithNum).lastOrNull()
            ?: return normalizeOcrLine("$lineWithNum $continuation")
        val before = lineWithNum.substring(0, lastMatch.range.first).trimEnd()
        val numPart = lineWithNum.substring(lastMatch.range.first).trim()
        return normalizeOcrLine("$before ${continuation.trim()} $numPart")
    }

    private fun stripTrailingNumber(line: String): String {
        val lastMatch = numberRegex.findAll(line).lastOrNull() ?: return line
        return line.substring(0, lastMatch.range.first).trim()
    }

    private fun endsWithDanglingSopConnector(labelBeforeNum: String): Boolean =
        danglingSopConnectorRegex.containsMatchIn(labelBeforeNum.trim())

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
