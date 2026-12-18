package com.example.domain

import com.example.model.BattlePowerSummary
import com.example.model.CounterRelation
import com.example.model.EnemyTroopTarget
import com.example.model.MainTroop
import com.example.model.MissionMode
import com.example.model.PlayerStatProfile
import com.example.model.RallyParticipantCalculation
import com.example.model.RallySquadSummary
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Authentic Game of Thrones: Conquest battle calculation engine.
 *
 * Implements the game's core rules:
 * 1. March Size = (Base March Size + Context-Specific Flat Bonus) * (1 + Max March % / 100)
 * 2. Offensive Marching Stats = Base % + vs. Player % + While Marching vs. Player % (+ Counter %)
 * 3. Defensive Keep / SoP Holding Stats = Base % + vs. Player % (+ Counter %), excluding While Marching.
 * 4. Raw Troop March Power = Effective March Size * Tier Base Power (T8=22, T9=26, T10=30, T11=36, T12=44).
 * 5. Effective Combat March Power = Raw Troop March Power * Stat-Adjusted Multiplier (weighting Attack/Def/Health).
 * 6. Rally / Reinforcement Capacity is strictly bottlenecked by the chosen Leader's Great Hall / Rookery cap.
 */
object GotBattleEngine {

    fun tierBasePower(tier: Int): Int = when (tier.coerceIn(1, 15)) {
        1 -> 2
        2 -> 4
        3 -> 7
        4 -> 10
        5 -> 13
        6 -> 16
        7 -> 19
        8 -> 22
        9 -> 26
        10 -> 30
        11 -> 36
        12 -> 44
        13 -> 54
        14 -> 66
        else -> 80
    }

    fun counterRelation(playerTroop: MainTroop, enemyTarget: EnemyTroopTarget): CounterRelation {
        return when (enemyTarget) {
            EnemyTroopTarget.NONE, EnemyTroopTarget.SIEGE -> CounterRelation.NEUTRAL
            EnemyTroopTarget.INFANTRY -> when (playerTroop) {
                MainTroop.RANGED -> CounterRelation.STRONG
                MainTroop.CAVALRY -> CounterRelation.WEAK
                MainTroop.INFANTRY -> CounterRelation.NEUTRAL
            }
            EnemyTroopTarget.RANGED -> when (playerTroop) {
                MainTroop.CAVALRY -> CounterRelation.STRONG
                MainTroop.INFANTRY -> CounterRelation.WEAK
                MainTroop.RANGED -> CounterRelation.NEUTRAL
            }
            EnemyTroopTarget.CAVALRY -> when (playerTroop) {
                MainTroop.INFANTRY -> CounterRelation.STRONG
                MainTroop.RANGED -> CounterRelation.WEAK
                MainTroop.CAVALRY -> CounterRelation.NEUTRAL
            }
        }
    }

    fun calculate(
        profile: PlayerStatProfile,
        enemyTarget: EnemyTroopTarget = EnemyTroopTarget.NONE
    ): BattlePowerSummary {
        val pctMultiplier = 1.0 + (profile.percentMaxMarchSize.coerceAtLeast(0.0) / 100.0)

        val effectivePvpMarchSize =
            ((profile.marchSize + profile.singleMarchSizeVsPlayer) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        val sopAttackBonus = if (profile.marchSizeVsPlayerOwnedSop > 0L) {
            profile.marchSizeVsPlayerOwnedSop
        } else {
            profile.marchSizeVsSop
        }
        val effectivePlayerSopMarchSize =
            ((profile.marchSize + sopAttackBonus) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        val effectiveUnownedSopMarchSize =
            ((profile.marchSize + profile.marchSizeVsSop) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        val reinforceBonus = max(profile.marchSizeReinforcingSop, profile.marchSizeReinforcingOwnSop)
        val effectiveSopReinforceSize =
            ((profile.marchSize + reinforceBonus) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        val effectiveCreatureMarchSize =
            ((profile.marchSize + profile.marchSizeVsCreatures) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        val counterAttackBonus = when (enemyTarget) {
            EnemyTroopTarget.NONE -> 0.0
            EnemyTroopTarget.INFANTRY -> profile.attackVsInfantry
            EnemyTroopTarget.RANGED -> profile.attackVsRanged
            EnemyTroopTarget.CAVALRY -> profile.attackVsCavalry
            EnemyTroopTarget.SIEGE -> profile.attackVsSiege
        }
        val counterDefenseBonus = when (enemyTarget) {
            EnemyTroopTarget.NONE -> 0.0
            EnemyTroopTarget.INFANTRY -> profile.defenseVsInfantry
            EnemyTroopTarget.RANGED -> profile.defenseVsRanged
            EnemyTroopTarget.CAVALRY -> profile.defenseVsCavalry
            EnemyTroopTarget.SIEGE -> profile.defenseVsSiege
        }
        val counterHealthBonus = when (enemyTarget) {
            EnemyTroopTarget.NONE -> 0.0
            EnemyTroopTarget.INFANTRY -> profile.healthVsInfantry
            EnemyTroopTarget.RANGED -> profile.healthVsRanged
            EnemyTroopTarget.CAVALRY -> profile.healthVsCavalry
            EnemyTroopTarget.SIEGE -> profile.healthVsSiege
        }

        // Offensive marching stats stack Base + vs. Player + While Marching vs. Player + Marching/Attack SoP + Rally (+ Counter)
        val sopOffensiveAtk = max(profile.attackVsPlayerAtSop, profile.marchingAttackVsPlayerAtSop)
        val stackedMarchingAttack =
            profile.troopAttack + profile.troopAttackVsPlayer + profile.marchingAttackVsPlayer +
                sopOffensiveAtk + profile.rallyAttack + counterAttackBonus
        val stackedMarchingDefense =
            profile.troopDefense + profile.troopDefenseVsPlayer + profile.marchingDefenseVsPlayer +
                profile.marchingDefenseVsPlayerAtSop + profile.rallyDefense + counterDefenseBonus
        val stackedMarchingHealth =
            profile.troopHealth + profile.troopHealthVsPlayer + profile.marchingHealthVsPlayer +
                profile.marchingHealthVsPlayerAtSop + profile.rallyHealth + counterHealthBonus

        // Defensive / SoP holding stats stack Base + vs. Player + vs. Player at SoP + Keep Defender + SoP Defender (+ Counter)
        // Strictly excludes While Marching stats.
        val stackedDefendingAttack =
            profile.troopAttack + profile.troopAttackVsPlayer + profile.defenderAttack +
                profile.sopDefenderAttack + counterAttackBonus
        val stackedDefendingDefense =
            profile.troopDefense + profile.troopDefenseVsPlayer + profile.defenseVsPlayerAtSop +
                profile.defenderDefense + profile.sopDefenderDefense + counterDefenseBonus
        val stackedDefendingHealth =
            profile.troopHealth + profile.troopHealthVsPlayer + profile.healthVsPlayerAtSop +
                profile.defenderHealth + profile.sopDefenderHealth + counterHealthBonus

        // PvP enemy debuffs / reductions strengthen effective combat exchange on both offense & defense
        val debuffBonusMultiplier =
            (profile.enemyAttackReduction / 100.0) * 0.25 +
                (profile.enemyDefenseReduction / 100.0) * 0.20 +
                (profile.enemyHealthReduction / 100.0) * 0.20

        val basePower = tierBasePower(profile.troopTier)
        val rawTroopMarchPower = effectivePvpMarchSize * basePower.toLong()

        // Weighted offensive multiplier: Attack carries primary lethality weight (45%),
        // Defense & Health sustain the march (27.5% each), plus enemy PvP debuffs
        val offensiveMultiplier = 1.0 +
            (stackedMarchingAttack / 100.0) * 0.45 +
            (stackedMarchingDefense / 100.0) * 0.275 +
            (stackedMarchingHealth / 100.0) * 0.275 +
            debuffBonusMultiplier

        val counterTriangleFactor = when (counterRelation(profile.troopEnum(), enemyTarget)) {
            CounterRelation.STRONG -> 1.15
            CounterRelation.NEUTRAL -> 1.0
            CounterRelation.WEAK -> 0.85
        }

        val effectiveMarchPower =
            (rawTroopMarchPower.toDouble() * offensiveMultiplier * counterTriangleFactor).roundToLong()
                .coerceAtLeast(0L)

        // Defensive multiplier prioritizes Defense (40%) and Health (40%) over Attack (20%), plus enemy PvP debuffs
        val defensiveMultiplier = 1.0 +
            (stackedDefendingAttack / 100.0) * 0.20 +
            (stackedDefendingDefense / 100.0) * 0.40 +
            (stackedDefendingHealth / 100.0) * 0.40 +
            debuffBonusMultiplier

        val defendingRawPower = effectiveSopReinforceSize * basePower.toLong()
        val defendingEffectivePower =
            (defendingRawPower.toDouble() * defensiveMultiplier * counterTriangleFactor).roundToLong()
                .coerceAtLeast(0L)

        return BattlePowerSummary(
            effectivePvpMarchSize = effectivePvpMarchSize,
            effectivePlayerSopMarchSize = effectivePlayerSopMarchSize,
            effectiveUnownedSopMarchSize = effectiveUnownedSopMarchSize,
            effectiveSopReinforceSize = effectiveSopReinforceSize,
            effectiveCreatureMarchSize = effectiveCreatureMarchSize,
            stackedMarchingAttack = stackedMarchingAttack,
            stackedMarchingDefense = stackedMarchingDefense,
            stackedMarchingHealth = stackedMarchingHealth,
            stackedDefendingAttack = stackedDefendingAttack,
            stackedDefendingDefense = stackedDefendingDefense,
            stackedDefendingHealth = stackedDefendingHealth,
            tierBasePower = basePower,
            rawTroopMarchPower = rawTroopMarchPower,
            combatStatMultiplier = offensiveMultiplier * counterTriangleFactor,
            effectiveMarchPower = effectiveMarchPower,
            defendingEffectivePower = defendingEffectivePower
        )
    }

    fun enrichProfile(profile: PlayerStatProfile): PlayerStatProfile {
        val summary = calculate(profile, EnemyTroopTarget.NONE)
        return profile.copy(
            effectivePvpMarchSize = summary.effectivePvpMarchSize,
            effectiveSopMarchSize = summary.effectivePlayerSopMarchSize,
            effectiveMarchPower = summary.effectiveMarchPower,
            stackedMarchingAttack = summary.stackedMarchingAttack,
            stackedMarchingDefense = summary.stackedMarchingDefense,
            stackedMarchingHealth = summary.stackedMarchingHealth
        )
    }

    fun buildRallySquad(
        missionMode: MissionMode,
        enemyTarget: EnemyTroopTarget,
        leader: PlayerStatProfile?,
        joiners: List<PlayerStatProfile>
    ): RallySquadSummary {
        if (leader == null) {
            return RallySquadSummary(
                missionMode = missionMode,
                enemyTarget = enemyTarget,
                leader = null,
                capacityLimit = 0L,
                totalRequestedTroops = 0L,
                totalEffectiveTroops = 0L,
                overflowTroops = 0L,
                fillFraction = 0f,
                totalRawPower = 0L,
                totalEffectivePower = 0L,
                infantryShare = 0f,
                rangedShare = 0f,
                cavalryShare = 0f,
                participants = emptyList(),
                tacticalNote = "Select a Rally or Wall Leader to compute squad capacity and combined march power."
            )
        }

        val capacityLimit = when (missionMode) {
            MissionMode.SOP_DEFENSE -> {
                if (leader.reinforcementCapacity > 0L) leader.reinforcementCapacity
                else calculate(leader, enemyTarget).effectiveSopReinforceSize * 5L
            }
            else -> {
                if (leader.rallyCapacity > 0L) leader.rallyCapacity
                else calculate(leader, enemyTarget).effectivePvpMarchSize * 6L
            }
        }

        val orderedMembers = listOf(leader) + joiners.filter { it.id != leader.id }
        var remainingCap = capacityLimit
        var totalRequested = 0L
        var totalEffective = 0L
        var totalRawPower = 0L
        var totalEffectivePower = 0L

        var infTroops = 0L
        var rngTroops = 0L
        var cavTroops = 0L

        val participantCalcs = orderedMembers.mapIndexed { idx, member ->
            val summary = calculate(member, enemyTarget)
            val sent = when (missionMode) {
                MissionMode.PVP_KEEP -> summary.effectivePvpMarchSize
                MissionMode.PLAYER_SOP -> summary.effectivePlayerSopMarchSize
                MissionMode.UNOWNED_SOP -> summary.effectiveUnownedSopMarchSize
                MissionMode.SOP_DEFENSE -> summary.effectiveSopReinforceSize
            }
            totalRequested += sent

            val capped = min(sent, remainingCap.coerceAtLeast(0L))
            remainingCap = (remainingCap - capped).coerceAtLeast(0L)
            totalEffective += capped

            val ratio = if (sent > 0L) capped.toDouble() / sent.toDouble() else 0.0
            val basePower = summary.tierBasePower.toLong()
            val participantRaw = capped * basePower
            val fullPower = if (missionMode == MissionMode.SOP_DEFENSE) {
                summary.defendingEffectivePower
            } else {
                // Scale by mission march size relative to PvP march size
                val scale = if (summary.effectivePvpMarchSize > 0L) {
                    sent.toDouble() / summary.effectivePvpMarchSize.toDouble()
                } else 1.0
                (summary.effectiveMarchPower.toDouble() * scale).roundToLong()
            }
            val effectivePartPower = (fullPower * ratio).roundToLong()

            totalRawPower += participantRaw
            totalEffectivePower += effectivePartPower

            when (member.troopEnum()) {
                MainTroop.INFANTRY -> infTroops += capped
                MainTroop.RANGED -> rngTroops += capped
                MainTroop.CAVALRY -> cavTroops += capped
            }

            val atk = if (missionMode == MissionMode.SOP_DEFENSE) summary.stackedDefendingAttack else summary.stackedMarchingAttack
            val def = if (missionMode == MissionMode.SOP_DEFENSE) summary.stackedDefendingDefense else summary.stackedMarchingDefense
            val hp = if (missionMode == MissionMode.SOP_DEFENSE) summary.stackedDefendingHealth else summary.stackedMarchingHealth

            RallyParticipantCalculation(
                member = member,
                isLeader = idx == 0,
                sentTroops = sent,
                cappedTroops = capped,
                effectivePower = effectivePartPower,
                stackedAttack = atk,
                stackedDefense = def,
                stackedHealth = hp,
                counterAdvantage = counterRelation(member.troopEnum(), enemyTarget)
            )
        }

        val overflow = (totalRequested - capacityLimit).coerceAtLeast(0L)
        val fillFraction = if (capacityLimit > 0L) {
            (totalEffective.toFloat() / capacityLimit.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val totalTroopFloat = max(totalEffective, 1L).toFloat()
        val infShare = infTroops / totalTroopFloat
        val rngShare = rngTroops / totalTroopFloat
        val cavShare = cavTroops / totalTroopFloat

        val tacticalNote = buildString {
            if (overflow > 0L) {
                append("Overflow alert: ")
                append("%,d".format(overflow))
                append(" troops exceed leader's cap. Consider picking a higher-capacity leader. ")
            } else if (fillFraction < 0.75f) {
                append("Room for ")
                append("%,d".format((capacityLimit - totalEffective).coerceAtLeast(0L)))
                append(" more troops in this ")
                append(if (missionMode == MissionMode.SOP_DEFENSE) "wall. " else "rally. ")
            } else {
                append("Capacity well-filled (${(fillFraction * 100).toInt()}%). ")
            }

            if (missionMode == MissionMode.SOP_DEFENSE) {
                append("Using Base + vs. Player Defense & Health (While Marching stats excluded).")
            } else if (enemyTarget != EnemyTroopTarget.NONE && enemyTarget != EnemyTroopTarget.SIEGE) {
                val strongCount = participantCalcs.count { it.counterAdvantage == CounterRelation.STRONG }
                val weakCount = participantCalcs.count { it.counterAdvantage == CounterRelation.WEAK }
                when {
                    strongCount > weakCount -> append("Strong troop counter advantage against ${enemyTarget.label.removePrefix("vs. ")}.")
                    weakCount > strongCount -> append("Caution: squad is countered by ${enemyTarget.label.removePrefix("vs. ")}. Swap in counter troops.")
                    else -> append("Mixed troop matchup against ${enemyTarget.label.removePrefix("vs. ")}.")
                }
            }
        }

        return RallySquadSummary(
            missionMode = missionMode,
            enemyTarget = enemyTarget,
            leader = leader,
            capacityLimit = capacityLimit,
            totalRequestedTroops = totalRequested,
            totalEffectiveTroops = totalEffective,
            overflowTroops = overflow,
            fillFraction = fillFraction,
            totalRawPower = totalRawPower,
            totalEffectivePower = totalEffectivePower,
            infantryShare = infShare,
            rangedShare = rngShare,
            cavalryShare = cavShare,
            participants = participantCalcs,
            tacticalNote = tacticalNote.trim()
        )
    }
}
