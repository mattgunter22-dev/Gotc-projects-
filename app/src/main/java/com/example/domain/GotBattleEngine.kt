package com.example.domain

import com.example.model.BattlePowerSummary
import com.example.model.CombatRoundResolution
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
import kotlin.math.sqrt

/**
 * Authentic Game of Thrones: Conquest battle calculation engine.
 *
 * 1. CORE STAT MULTIPLIER (Official Formula):
 *    - Effective Stat per Troop = Base Stat * (1 + (Total Boost % / 100))
 *    - Total Army Stat = Effective Stat per Troop * Troop Count
 *
 * 2. ATTACKING STAT STACKING (Area 2 Attack submissions ONLY):
 *    - Total Attack/Defense/Health Boost % = Base + vs. Player + Marcher + SoP Attack + Rally + Strategic Terrain + Counters
 *
 * 3. DEFENDING STAT STACKING (Area 3 Defense submissions ONLY):
 *    - Total Attack/Defense/Health Boost % = Defense Base + Defense vs. Player + SoP Hold + Defender + SoP Defend (+ Enemy Reductions)
 *
 * 4. COMBAT RESOLUTION & DAMAGE (Community Model):
 *    - Raw Outgoing Damage = Total Attack * Triangle Multiplier * Range Modifier
 *    - Mitigated Damage Taken = Raw Incoming Damage * (100 / (100 + Effective Defense))
 *    - Troops Lost per Round = Mitigated Damage Taken / Effective Health per Troop
 *    - Combat Triangle: Strong (Inf > Cav, Cav > Rng, Rng > Inf) = 1.375x (1.25x–1.50x),
 *      Neutral = 1.00x, Weak (Inf < Rng, Cav < Inf, Rng < Cav) = 0.625x (0.50x–0.75x).
 */
object GotBattleEngine {

    data class TroopBaseStats(
        val attack: Double,
        val defense: Double,
        val health: Double
    )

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

    fun baseStatsFor(troop: MainTroop, tier: Int): TroopBaseStats {
        val base = tierBasePower(tier).toDouble()
        return when (troop) {
            MainTroop.INFANTRY -> TroopBaseStats(
                attack = base * 0.95,
                defense = base * 1.10,
                health = base * 1.05
            )
            MainTroop.RANGED -> TroopBaseStats(
                attack = base * 1.15,
                defense = base * 0.90,
                health = base * 0.95
            )
            MainTroop.CAVALRY -> TroopBaseStats(
                attack = base * 1.05,
                defense = base * 0.95,
                health = base * 1.00
            )
        }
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

    fun triangleMultiplier(playerTroop: MainTroop, enemyTarget: EnemyTroopTarget): Double {
        return when (counterRelation(playerTroop, enemyTarget)) {
            CounterRelation.STRONG -> 1.375  // Midpoint of 1.25x to 1.50x
            CounterRelation.NEUTRAL -> 1.00  // Neutral same troop type
            CounterRelation.WEAK -> 0.625    // Midpoint of 0.50x to 0.75x
        }
    }

    fun attackRangeModifier(troop: MainTroop): Double = when (troop) {
        MainTroop.RANGED -> 1.10
        MainTroop.CAVALRY -> 1.05
        MainTroop.INFANTRY -> 1.00
    }

    fun enemyTargetFromTroop(troop: MainTroop): EnemyTroopTarget = when (troop) {
        MainTroop.INFANTRY -> EnemyTroopTarget.INFANTRY
        MainTroop.RANGED -> EnemyTroopTarget.RANGED
        MainTroop.CAVALRY -> EnemyTroopTarget.CAVALRY
    }

    fun calculate(
        profile: PlayerStatProfile,
        enemyTarget: EnemyTroopTarget = EnemyTroopTarget.NONE
    ): BattlePowerSummary {
        // =========================================================================
        // OFFICIAL GoT:C MARCH SIZE AUTO-CALCULATION FORMULAS
        // Flat march size bonuses stack additively before applying % Max March Size.
        // =========================================================================
        val pctMultiplier = 1.0 + (profile.percentMaxMarchSize.coerceAtLeast(0.0) / 100.0)

        // March Size vs. Player (Solo Keep / PvP):
        // (March Size + Single March Size vs. Player) * (1 + Percent Increase to Max March Size)
        val effectivePvpMarchSize =
            ((profile.marchSize + profile.singleMarchSizeVsPlayer) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        // March Size vs. Player-Owned Seat of Power:
        // (March Size + Single March Size vs. Player + March Size vs. Seats of Power + March Size vs. Player Owned SoP) * (1 + % Max)
        val effectivePlayerSopMarchSize =
            ((profile.marchSize +
                profile.singleMarchSizeVsPlayer +
                profile.marchSizeVsSop +
                profile.marchSizeVsPlayerOwnedSop) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        // March Size vs. Neutral / Unowned Seat of Power:
        // (March Size + March Size vs. Seats of Power) * (1 + % Max)
        val effectiveUnownedSopMarchSize =
            ((profile.marchSize + profile.marchSizeVsSop) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        // March Size Reinforcing Own Seat of Power:
        // (March Size + March Size Reinforcing Seats of Power + March Size Reinforcing Own SoP) * (1 + % Max)
        val effectiveSopReinforceSize =
            ((profile.marchSize +
                profile.marchSizeReinforcingSop +
                profile.marchSizeReinforcingOwnSop) * pctMultiplier).roundToLong()
                .coerceAtLeast(0L)

        // March Size vs. Strategic Terrain:
        // (March Size + Single March Size vs. Player + March Size vs. Strategic Terrain) * (1 + % Max)
        val effectiveStrategicTerrainMarchSize =
            ((profile.marchSize +
                profile.singleMarchSizeVsPlayer +
                profile.marchSizeVsStrategicTerrain) * pctMultiplier).roundToLong()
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

        // =========================================================================
        // DRAGON PvP STAT STACKING (Active in Combat ONLY if Dragon Lv > 41 & Has Dragon Gear)
        // =========================================================================
        val dragonCombatActive = profile.isDragonCombatActive
        val stackedDragonAttack =
            profile.dragonAttack +
                profile.dragonAttackVsPlayer +
                profile.dragonMarchingAttackVsPlayer +
                profile.dragonAttackVsPlayerAtSop
        val stackedDragonDefense =
            profile.dragonDefense +
                profile.dragonDefenseVsPlayer +
                profile.dragonMarchingDefenseVsPlayer +
                profile.dragonDefenseVsPlayerAtSop
        val stackedDragonHealth =
            profile.dragonHealth +
                profile.dragonHealthVsPlayer +
                profile.dragonMarchingHealthVsPlayer +
                profile.dragonHealthVsPlayerAtSop

        val stackedDragonDefendingAttack =
            profile.dragonDefenderAttack + profile.dragonSopDefenderAttack
        val stackedDragonDefendingDefense =
            profile.dragonDefenderDefense + profile.dragonSopDefenderDefense
        val stackedDragonDefendingHealth =
            profile.dragonDefenderHealth + profile.dragonSopDefenderHealth

        val appliedDragonAtk = if (dragonCombatActive) stackedDragonAttack else 0.0
        val appliedDragonDef = if (dragonCombatActive) stackedDragonDefense else 0.0
        val appliedDragonHp = if (dragonCombatActive) stackedDragonHealth else 0.0
        val appliedDragonDefendAtk = if (dragonCombatActive) stackedDragonDefendingAttack else 0.0
        val appliedDragonDefendDef = if (dragonCombatActive) stackedDragonDefendingDefense else 0.0
        val appliedDragonDefendHp = if (dragonCombatActive) stackedDragonDefendingHealth else 0.0

        // =========================================================================
        // 2. ATTACKING STAT STACKING (Area 2 Attack submissions ONLY)
        // =========================================================================
        val stackedMarchingAttack =
            profile.troopAttack +
                profile.troopAttackVsPlayer +
                profile.marchingAttackVsPlayer +
                profile.attackVsPlayerAtSop +
                profile.marchingAttackVsPlayerAtSop +
                profile.rallyAttack +
                profile.attackVsStrategicTerrain +
                counterAttackBonus +
                appliedDragonAtk

        val stackedMarchingDefense =
            profile.troopDefense +
                profile.troopDefenseVsPlayer +
                profile.marchingDefenseVsPlayer +
                profile.marchingDefenseVsPlayerAtSop +
                profile.rallyDefense +
                profile.defenseVsStrategicTerrain +
                counterDefenseBonus +
                appliedDragonDef

        val stackedMarchingHealth =
            profile.troopHealth +
                profile.troopHealthVsPlayer +
                profile.marchingHealthVsPlayer +
                profile.marchingHealthVsPlayerAtSop +
                profile.rallyHealth +
                profile.healthVsStrategicTerrain +
                counterHealthBonus +
                appliedDragonHp

        // =========================================================================
        // 3. DEFENDING STAT STACKING (Area 3 Defense submissions ONLY)
        // =========================================================================
        val stackedDefendingAttack =
            profile.defBaseAttack +
                profile.defAttackVsPlayer +
                profile.defenderAttack +
                profile.sopDefenderAttack +
                appliedDragonDefendAtk

        val stackedDefendingDefense =
            profile.defBaseDefense +
                profile.defDefenseVsPlayer +
                profile.defenseVsPlayerAtSop +
                profile.defenderDefense +
                profile.sopDefenderDefense +
                appliedDragonDefendDef

        val stackedDefendingHealth =
            profile.defBaseHealth +
                profile.defHealthVsPlayer +
                profile.healthVsPlayerAtSop +
                profile.defenderHealth +
                profile.sopDefenderHealth +
                appliedDragonDefendHp

        // =========================================================================
        // 1. CORE STAT MULTIPLIER (Official Formula)
        // Effective Stat per Troop = Base Stat * (1 + (Total Boost % / 100))
        // Total Army Stat = Effective Stat per Troop * Troop Count
        // =========================================================================
        val troop = profile.troopEnum()
        val basePower = tierBasePower(profile.troopTier)
        val baseStats = baseStatsFor(troop, profile.troopTier)
        val rawTroopMarchPower = effectivePvpMarchSize * basePower.toLong()

        val atkEffAtkPerTroop = baseStats.attack * (1.0 + stackedMarchingAttack / 100.0)
        val atkEffDefPerTroop = baseStats.defense * (1.0 + stackedMarchingDefense / 100.0)
        val atkEffHpPerTroop = baseStats.health * (1.0 + stackedMarchingHealth / 100.0)

        val atkTroopCount = effectivePvpMarchSize.toDouble()
        val atkTotalArmyAttack = atkEffAtkPerTroop * atkTroopCount
        val atkTotalArmyDefense = atkEffDefPerTroop * atkTroopCount
        val atkTotalArmyHealth = atkEffHpPerTroop * atkTroopCount

        val defEffAtkPerTroop = baseStats.attack * (1.0 + stackedDefendingAttack / 100.0)
        val defEffDefPerTroop = baseStats.defense * (1.0 + stackedDefendingDefense / 100.0)
        val defEffHpPerTroop = baseStats.health * (1.0 + stackedDefendingHealth / 100.0)

        val defTroopCount = effectiveSopReinforceSize.toDouble()
        val defTotalArmyAttack = defEffAtkPerTroop * defTroopCount
        val defTotalArmyDefense = defEffDefPerTroop * defTroopCount
        val defTotalArmyHealth = defEffHpPerTroop * defTroopCount

        // =========================================================================
        // 4. COMBAT RESOLUTION & DAMAGE (Community Model)
        // Raw Outgoing Damage = Total Attack * Triangle Multiplier * Range Modifier
        // Mitigated Damage Taken = Raw Incoming Damage * (100 / (100 + Effective Defense))
        // Troops Lost per Round = Mitigated Damage Taken / Effective Health per Troop
        // =========================================================================
        val triMult = triangleMultiplier(troop, enemyTarget)
        val rangeMod = attackRangeModifier(troop)

        // Attack (Area 2 ONLY)
        val attackRawOutgoingDamage = atkTotalArmyAttack * triMult * rangeMod
        val attackDamageTakenRatio = 100.0 / (100.0 + atkEffDefPerTroop)
        val attackDamageMitigationPct = (1.0 - attackDamageTakenRatio) * 100.0
        val attackEffectiveSurvivability = atkTotalArmyHealth / attackDamageTakenRatio
        val effectiveMarchPower =
            if (atkTroopCount <= 0.0) 0L
            else sqrt(attackRawOutgoingDamage * attackEffectiveSurvivability).roundToLong().coerceAtLeast(0L)

        // Defense (Area 3 ONLY — includes Area 3 Enemy Combat Reductions in defense mitigation/resolution)
        val defenseRawOutgoingDamage = defTotalArmyAttack * triMult
        val effectiveDefenseForMitigation = defEffDefPerTroop + profile.enemyAttackReduction
        val defenseDamageTakenRatio = 100.0 / (100.0 + effectiveDefenseForMitigation)
        val defenseDamageMitigationPct = (1.0 - defenseDamageTakenRatio) * 100.0
        val defenseEffectiveSurvivability = defTotalArmyHealth / defenseDamageTakenRatio
        val defenderDebuffCounterFactor =
            1.0 + (profile.enemyDefenseReduction + profile.enemyHealthReduction) / 200.0
        val defendingEffectivePower =
            if (defTroopCount <= 0.0) 0L
            else sqrt((defenseRawOutgoingDamage * defenderDebuffCounterFactor) * defenseEffectiveSurvivability)
                .roundToLong()
                .coerceAtLeast(0L)

        val combatStatMultiplier = if (rawTroopMarchPower > 0L) {
            effectiveMarchPower.toDouble() / rawTroopMarchPower.toDouble()
        } else {
            (1.0 + stackedMarchingAttack / 100.0) * triMult * rangeMod
        }

        return BattlePowerSummary(
            effectivePvpMarchSize = effectivePvpMarchSize,
            effectivePlayerSopMarchSize = effectivePlayerSopMarchSize,
            effectiveUnownedSopMarchSize = effectiveUnownedSopMarchSize,
            effectiveSopReinforceSize = effectiveSopReinforceSize,
            effectiveCreatureMarchSize = effectiveCreatureMarchSize,
            effectiveStrategicTerrainMarchSize = effectiveStrategicTerrainMarchSize,
            stackedMarchingAttack = stackedMarchingAttack,
            stackedMarchingDefense = stackedMarchingDefense,
            stackedMarchingHealth = stackedMarchingHealth,
            stackedDefendingAttack = stackedDefendingAttack,
            stackedDefendingDefense = stackedDefendingDefense,
            stackedDefendingHealth = stackedDefendingHealth,
            dragonCombatActive = dragonCombatActive,
            stackedDragonAttack = stackedDragonAttack,
            stackedDragonDefense = stackedDragonDefense,
            stackedDragonHealth = stackedDragonHealth,
            stackedDragonDefendingAttack = stackedDragonDefendingAttack,
            stackedDragonDefendingDefense = stackedDragonDefendingDefense,
            stackedDragonDefendingHealth = stackedDragonDefendingHealth,
            tierBasePower = basePower,
            rawTroopMarchPower = rawTroopMarchPower,
            combatStatMultiplier = combatStatMultiplier,
            effectiveMarchPower = effectiveMarchPower,
            defendingEffectivePower = defendingEffectivePower,
            attackEffectiveAtkPerTroop = atkEffAtkPerTroop,
            attackEffectiveDefPerTroop = atkEffDefPerTroop,
            attackEffectiveHpPerTroop = atkEffHpPerTroop,
            attackTotalArmyAttack = atkTotalArmyAttack,
            attackTotalArmyDefense = atkTotalArmyDefense,
            attackTotalArmyHealth = atkTotalArmyHealth,
            defenseEffectiveAtkPerTroop = defEffAtkPerTroop,
            defenseEffectiveDefPerTroop = defEffDefPerTroop,
            defenseEffectiveHpPerTroop = defEffHpPerTroop,
            defenseTotalArmyAttack = defTotalArmyAttack,
            defenseTotalArmyDefense = defTotalArmyDefense,
            defenseTotalArmyHealth = defTotalArmyHealth,
            triangleMultiplier = triMult,
            attackRangeModifier = rangeMod,
            attackRawOutgoingDamage = attackRawOutgoingDamage,
            attackDamageMitigationPercent = attackDamageMitigationPct,
            defenseRawOutgoingDamage = defenseRawOutgoingDamage,
            defenseDamageMitigationPercent = defenseDamageMitigationPct
        )
    }

    /**
     * Exact Section 4 head-to-head round combat resolution:
     * - Attacker uses ONLY Area 2 Attack stats vs Defender's troop type.
     * - Defender uses ONLY Area 3 Defense stats (+ Enemy Reductions) vs Attacker's troop type.
     */
    fun simulateCombatRound(
        attacker: PlayerStatProfile,
        defender: PlayerStatProfile
    ): CombatRoundResolution {
        val defenderTarget = enemyTargetFromTroop(defender.troopEnum())
        val attackerTarget = enemyTargetFromTroop(attacker.troopEnum())

        val atkSummary = calculate(attacker, defenderTarget)
        val defSummary = calculate(defender, attackerTarget)

        val atkRelation = counterRelation(attacker.troopEnum(), defenderTarget)

        // Attacker -> Defender
        // Enemy Attack Reduction from Area 3 reduces incoming attacker damage proportionally
        val atkReductionFactor = 100.0 / (100.0 + defender.enemyAttackReduction.coerceAtLeast(0.0))
        val rawOutgoing = atkSummary.attackRawOutgoingDamage * atkReductionFactor
        val defMitigationFactor = 100.0 / (100.0 + defSummary.defenseEffectiveDefPerTroop)
        val mitigatedTakenByDefender = rawOutgoing * defMitigationFactor
        val defenderLosses = if (defSummary.defenseEffectiveHpPerTroop > 0.0) {
            (mitigatedTakenByDefender / defSummary.defenseEffectiveHpPerTroop).roundToLong().coerceAtLeast(0L)
        } else 0L

        // Defender Counter -> Attacker
        val counterRaw = defSummary.defenseRawOutgoingDamage
        val atkEffectiveDefReduced =
            (atkSummary.attackEffectiveDefPerTroop * (100.0 / (100.0 + defender.enemyDefenseReduction.coerceAtLeast(0.0))))
        val atkEffectiveHpReduced =
            (atkSummary.attackEffectiveHpPerTroop * (100.0 / (100.0 + defender.enemyHealthReduction.coerceAtLeast(0.0))))
        val atkMitigationFactor = 100.0 / (100.0 + atkEffectiveDefReduced)
        val mitigatedTakenByAttacker = counterRaw * atkMitigationFactor
        val attackerLosses = if (atkEffectiveHpReduced > 0.0) {
            (mitigatedTakenByAttacker / atkEffectiveHpReduced).roundToLong().coerceAtLeast(0L)
        } else 0L

        return CombatRoundResolution(
            attackerName = attacker.playerName,
            defenderName = defender.playerName,
            attackerRelation = atkRelation,
            triangleMultiplier = atkSummary.triangleMultiplier,
            rangeModifier = atkSummary.attackRangeModifier,
            rawOutgoingDamage = rawOutgoing,
            mitigatedDamageTaken = mitigatedTakenByDefender,
            defenseMitigationPercent = (1.0 - defMitigationFactor) * 100.0,
            defenderTroopsLostPerRound = defenderLosses,
            counterRawDamage = counterRaw,
            attackerMitigatedDamageTaken = mitigatedTakenByAttacker,
            attackerTroopsLostPerRound = attackerLosses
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
                append("Using Area 3 Defense submissions exclusively (Base Defense, vs. Player, SoP, Defender & Debuffs).")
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
