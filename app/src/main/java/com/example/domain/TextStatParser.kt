package com.example.domain

import com.example.model.MainTroop
import com.example.model.ParsedStatDraft

/**
 * Deterministic fast parser for pasted Game of Thrones: Conquest stat lines
 * (from Discord, LINE, notes, or copied OCR text).
 */
object TextStatParser {

    private val numberRegex = Regex("""[+\-]?\s*(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)\s*%?""")

    fun parse(rawText: String, preferredTroop: MainTroop? = null): ParsedStatDraft {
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

        var troopAttack: Double? = null
        var troopDefense: Double? = null
        var troopHealth: Double? = null
        var troopAttackVsPlayer: Double? = null
        var troopDefenseVsPlayer: Double? = null
        var troopHealthVsPlayer: Double? = null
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
        var defenseVsPlayerAtSop: Double? = null
        var healthVsPlayerAtSop: Double? = null
        var defenderAttack: Double? = null
        var defenderDefense: Double? = null
        var defenderHealth: Double? = null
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
        var sopDefenderAttack: Double? = null
        var sopDefenderDefense: Double? = null
        var sopDefenderHealth: Double? = null
        var enemyAttackReduction: Double? = null
        var enemyDefenseReduction: Double? = null
        var enemyHealthReduction: Double? = null

        var count = 0

        // Detect [TAG] anywhere in text
        Regex("""\[([A-Za-z0-9]{2,8})]""").find(rawText)?.let { match ->
            allegianceTag = match.groupValues[1].uppercase()
            count++
        }

        val lines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            val lower = line.lowercase()

            // Explicit Name / Player line
            if (lower.startsWith("player:") || lower.startsWith("name:") || lower.startsWith("ign:")) {
                val value = line.substringAfter(":").trim()
                if (value.isNotEmpty()) {
                    playerName = value.take(60)
                    count++
                }
                continue
            }

            if (lower.startsWith("tag:") || lower.startsWith("allegiance:")) {
                val value = line.substringAfter(":").trim().removeSurrounding("[", "]")
                if (value.isNotEmpty()) {
                    allegianceTag = value.take(12).uppercase()
                    count++
                }
                continue
            }

            // Detect troop specialization if mentioned on combat stat lines
            if (detectedTroop == null) {
                when {
                    lower.startsWith("infantry ") -> detectedTroop = MainTroop.INFANTRY
                    lower.startsWith("ranged ") -> detectedTroop = MainTroop.RANGED
                    lower.startsWith("cavalry ") -> detectedTroop = MainTroop.CAVALRY
                }
            }

            val numVal = extractLastNumber(line) ?: continue

            // Exclude all Creature Combat stats per GoT:C PvP/SoP focus
            if (lower.contains("creature")) continue

            val hasSop = lower.contains("at seat") || lower.contains("at sop") || lower.contains("seat of power")
            val hasTerrain = lower.contains("strategic terrain")

            when {
                lower.contains("keep") && !lower.contains("march") -> {
                    keepLevel = numVal.toInt().coerceIn(1, 60)
                    count++
                }
                (lower.contains("account power") || lower.startsWith("power")) && !lower.contains("seat") -> {
                    accountPower = numVal.toLong().coerceAtLeast(0L)
                    count++
                }
                lower.contains("rally capacity") || lower.contains("rally cap") -> {
                    rallyCapacity = numVal.toLong().coerceAtLeast(0L)
                    count++
                }
                lower.contains("reinforcement capacity") || lower.contains("reinforce cap") || lower.contains("rookery cap") -> {
                    reinforcementCapacity = numVal.toLong().coerceAtLeast(0L)
                    count++
                }
                lower.contains("march slots") -> {
                    marchSlots = numVal.toInt().coerceIn(0, 20)
                    count++
                }
                lower.contains("percent increase") && lower.contains("march size") -> {
                    percentMaxMarchSize = numVal
                    count++
                }
                lower.contains("single march size vs") && lower.contains("player") -> {
                    singleMarchSizeVsPlayer = numVal.toLong()
                    count++
                }
                lower.contains("march size vs") && lower.contains("creature") -> {
                    marchSizeVsCreatures = numVal.toLong()
                    count++
                }
                lower.contains("march size reinforcing own seat") -> {
                    marchSizeReinforcingOwnSop = numVal.toLong()
                    count++
                }
                lower.contains("march size reinforcing seat") -> {
                    marchSizeReinforcingSop = numVal.toLong()
                    count++
                }
                lower.contains("march size vs player owned seat") || lower.contains("march size vs. player owned seat") -> {
                    marchSizeVsPlayerOwnedSop = numVal.toLong()
                    count++
                }
                lower.contains("march size vs") && lower.contains("seat") -> {
                    marchSizeVsSop = numVal.toLong()
                    count++
                }
                lower.contains("march size vs") && lower.contains("strategic terrain") -> {
                    marchSizeVsStrategicTerrain = numVal.toLong()
                    count++
                }
                lower.startsWith("march size") || lower.startsWith("base march size") -> {
                    marchSize = numVal.toLong()
                    count++
                }

                // Enemy Combat Reductions / Debuffs
                lower.contains("enemy") && lower.contains("attack") -> {
                    enemyAttackReduction = numVal
                    count++
                }
                lower.contains("enemy") && lower.contains("defense") -> {
                    enemyDefenseReduction = numVal
                    count++
                }
                lower.contains("enemy") && lower.contains("health") -> {
                    enemyHealthReduction = numVal
                    count++
                }

                // While Marching vs. Player at Seat of Power (SoP)
                lower.contains("attack while marching") && hasSop -> {
                    marchingAttackVsPlayerAtSop = numVal
                    count++
                }
                lower.contains("defense while marching") && hasSop -> {
                    marchingDefenseVsPlayerAtSop = numVal
                    count++
                }
                lower.contains("health while marching") && hasSop -> {
                    marchingHealthVsPlayerAtSop = numVal
                    count++
                }

                // Attack / Defense / Health While Marching vs. Player
                lower.contains("attack while marching") -> {
                    marchingAttackVsPlayer = numVal
                    count++
                }
                lower.contains("defense while marching") -> {
                    marchingDefenseVsPlayer = numVal
                    count++
                }
                lower.contains("health while marching") -> {
                    marchingHealthVsPlayer = numVal
                    count++
                }

                // Rally Combat Attack / Defense / Health
                lower.contains("rally") && lower.contains("attack") -> {
                    rallyAttack = numVal
                    count++
                }
                lower.contains("rally") && lower.contains("defense") -> {
                    rallyDefense = numVal
                    count++
                }
                lower.contains("rally") && lower.contains("health") -> {
                    rallyHealth = numVal
                    count++
                }

                // Strategic Terrain Combat Attack / Defense / Health
                hasTerrain && lower.contains("attack") -> {
                    attackVsStrategicTerrain = numVal
                    count++
                }
                hasTerrain && lower.contains("defense") -> {
                    defenseVsStrategicTerrain = numVal
                    count++
                }
                hasTerrain && lower.contains("health") -> {
                    healthVsStrategicTerrain = numVal
                    count++
                }

                // Defending / Reinforcing Seat of Power
                (lower.contains("reinforc") || lower.contains("defending")) && hasSop && lower.contains("attack") -> {
                    sopDefenderAttack = numVal
                    count++
                }
                (lower.contains("reinforc") || lower.contains("defending")) && hasSop && lower.contains("defense") -> {
                    sopDefenderDefense = numVal
                    count++
                }
                (lower.contains("reinforc") || lower.contains("defending")) && hasSop && lower.contains("health") -> {
                    sopDefenderHealth = numVal
                    count++
                }

                // Attack / Defense / Health vs. Player at Seat of Power (SoP)
                lower.contains("attack") && hasSop -> {
                    attackVsPlayerAtSop = numVal
                    count++
                }
                lower.contains("defense") && hasSop -> {
                    defenseVsPlayerAtSop = numVal
                    count++
                }
                lower.contains("health") && hasSop -> {
                    healthVsPlayerAtSop = numVal
                    count++
                }

                // Defender Attack / Defense / Health (exact GoT:C labels & shorthand)
                lower.contains("defender") && (lower.contains("attack") || Regex("""\batk\b""").containsMatchIn(lower)) -> {
                    defenderAttack = numVal
                    count++
                }
                lower.contains("defender") && (lower.contains("defense") || Regex("""\bdef\b""").containsMatchIn(lower)) -> {
                    defenderDefense = numVal
                    count++
                }
                lower.contains("defender") && (lower.contains("health") || Regex("""\bhp\b""").containsMatchIn(lower)) -> {
                    defenderHealth = numVal
                    count++
                }

                // Counter-troop Attack / Defense / Health
                lower.contains("attack vs") && lower.contains("infantry") -> {
                    attackVsInfantry = numVal
                    count++
                }
                lower.contains("attack vs") && lower.contains("ranged") -> {
                    attackVsRanged = numVal
                    count++
                }
                lower.contains("attack vs") && lower.contains("cavalry") -> {
                    attackVsCavalry = numVal
                    count++
                }
                lower.contains("attack vs") && lower.contains("siege") -> {
                    attackVsSiege = numVal
                    count++
                }
                lower.contains("defense vs") && lower.contains("infantry") -> {
                    defenseVsInfantry = numVal
                    count++
                }
                lower.contains("defense vs") && lower.contains("ranged") -> {
                    defenseVsRanged = numVal
                    count++
                }
                lower.contains("defense vs") && lower.contains("cavalry") -> {
                    defenseVsCavalry = numVal
                    count++
                }
                lower.contains("defense vs") && lower.contains("siege") -> {
                    defenseVsSiege = numVal
                    count++
                }
                lower.contains("health vs") && lower.contains("infantry") -> {
                    healthVsInfantry = numVal
                    count++
                }
                lower.contains("health vs") && lower.contains("ranged") -> {
                    healthVsRanged = numVal
                    count++
                }
                lower.contains("health vs") && lower.contains("cavalry") -> {
                    healthVsCavalry = numVal
                    count++
                }
                lower.contains("health vs") && lower.contains("siege") -> {
                    healthVsSiege = numVal
                    count++
                }

                // Section 2: General vs. Player
                lower.contains("attack vs") && lower.contains("player") -> {
                    troopAttackVsPlayer = numVal
                    count++
                }
                lower.contains("defense vs") && lower.contains("player") -> {
                    troopDefenseVsPlayer = numVal
                    count++
                }
                lower.contains("health vs") && lower.contains("player") -> {
                    troopHealthVsPlayer = numVal
                    count++
                }

                // Section 2: Base troop Attack / Defense / Health
                lower.contains("attack") && !lower.contains("vs") && !lower.contains("marching") -> {
                    troopAttack = numVal
                    count++
                }
                lower.contains("defense") && !lower.contains("vs") && !lower.contains("marching") -> {
                    troopDefense = numVal
                    count++
                }
                lower.contains("health") && !lower.contains("vs") && !lower.contains("marching") -> {
                    troopHealth = numVal
                    count++
                }
            }
        }

        return ParsedStatDraft(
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
            sopDefenderAttack = sopDefenderAttack,
            sopDefenderDefense = sopDefenderDefense,
            sopDefenderHealth = sopDefenderHealth,
            enemyAttackReduction = enemyAttackReduction,
            enemyDefenseReduction = enemyDefenseReduction,
            enemyHealthReduction = enemyHealthReduction,
            fieldsExtractedCount = count
        )
    }

    private fun extractLastNumber(line: String): Double? {
        val matches = numberRegex.findAll(line).toList()
        val raw = matches.lastOrNull()?.groupValues?.getOrNull(1) ?: return null
        return raw.replace(",", "").toDoubleOrNull()
    }
}
