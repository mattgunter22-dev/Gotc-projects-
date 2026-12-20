package com.example.domain

import com.example.model.EnemyTroopTarget
import com.example.model.ExtendedCombatKeys
import com.example.model.MainTroop
import com.example.model.PlayerStatProfile
import com.example.model.StatScreenshotArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextStatParserAndBattleEngineTest {

    @Test
    fun parsesExactDefenderScreenshotRowsInDefenseArea() {
        val ocrText = """
            Defender Attack +23.78%
            Defender Defense +88.584%
            Defender Health +117.208%
        """.trimIndent()

        val draft = TextStatParser.parse(
            rawText = ocrText,
            preferredTroop = MainTroop.RANGED,
            area = StatScreenshotArea.DEFENSE
        )

        assertEquals(23.78, draft.defenderAttack ?: -1.0, 0.001)
        assertEquals(88.584, draft.defenderDefense ?: -1.0, 0.001)
        assertEquals(117.208, draft.defenderHealth ?: -1.0, 0.001)
        assertNull(draft.troopAttack)
        assertNull(draft.troopDefense)
        assertNull(draft.troopHealth)
        assertEquals(3, draft.fieldsExtractedCount)
    }

    @Test
    fun isolatesCapacitiesAttackAndDefenseAreasStrictly() {
        val capText = """
            [OMEN] DIXIE NORMUS
            Keep 44
            Power 265,533,951
            March Slots +4
            March Size +132,358
            Single March Size vs. Player +13,475
            March Size vs. Player Owned Seat of Power +22,398
            March Size Reinforcing Seats Of Power +221
            Percent Increase to Maximum March Size +22.441%
            Rally Capacity 1,850,000
            Reinforcement Capacity 950,000
        """.trimIndent()

        val capDraft = TextStatParser.parse(capText, MainTroop.RANGED, StatScreenshotArea.CAPACITIES)
        assertEquals("OMEN", capDraft.allegianceTag)
        assertEquals("DIXIE NORMUS", capDraft.playerName)
        assertEquals(44, capDraft.keepLevel)
        assertEquals(265_533_951L, capDraft.accountPower)
        assertEquals(4, capDraft.marchSlots)
        assertEquals(132_358L, capDraft.marchSize)
        assertEquals(13_475L, capDraft.singleMarchSizeVsPlayer)
        assertEquals(22_398L, capDraft.marchSizeVsPlayerOwnedSop)
        assertEquals(22.441, capDraft.percentMaxMarchSize ?: -1.0, 0.001)
        assertEquals(1_850_000L, capDraft.rallyCapacity)
        assertEquals(950_000L, capDraft.reinforcementCapacity)
        assertNull(capDraft.troopAttack)

        val atkText = """
            Infantry Attack +300.0%
            Ranged Attack +1,317.481%
            Cavalry Attack +250.0%
            Ranged Defense +458.141%
            Ranged Health +589.684%
            Ranged Attack vs. Player +1,607.296%
            Ranged Attack While Marching vs. Player +4,070.48%
            Ranged Rally Attack +310.5%
            Ranged Attack vs. Player's Infantry +1,379.121%
            Defender Defense +999.0%
        """.trimIndent()

        val atkDraft = TextStatParser.parse(atkText, MainTroop.RANGED, StatScreenshotArea.ATTACK)
        assertEquals(1317.481, atkDraft.troopAttack ?: -1.0, 0.001)
        assertEquals(458.141, atkDraft.troopDefense ?: -1.0, 0.001)
        assertEquals(589.684, atkDraft.troopHealth ?: -1.0, 0.001)
        assertEquals(1607.296, atkDraft.troopAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(4070.48, atkDraft.marchingAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(310.5, atkDraft.rallyAttack ?: -1.0, 0.001)
        assertEquals(1379.121, atkDraft.attackVsInfantry ?: -1.0, 0.001)
        // Defender Defense in Area 2 MUST be filtered out
        assertNull(atkDraft.defenderDefense)

        val defText = """
            Ranged Attack +810.5%
            Ranged Defense +1,120.75%
            Ranged Health +980.25%
            Ranged Attack vs. Player +740.0%
            Ranged Defense vs. Player +1,295.4%
            Ranged Health vs. Player +1,140.8%
            Ranged Attack vs. Player at Seat of Power +615.25%
            Defense vs. Player at Seat of Power +920.5%
            Health vs. Player at Seat of Power +875.25%
            Defender Attack +23.78%
            Defender Defense +88.584%
            Defender Health +117.208%
            Enemy Attack Reduction +180.0%
            Ranged Attack While Defending Seat of Power +290.0%
            Ranged Rally Attack +999.0%
        """.trimIndent()

        val defDraft = TextStatParser.parse(defText, MainTroop.RANGED, StatScreenshotArea.DEFENSE)
        assertEquals(810.5, defDraft.defBaseAttack ?: -1.0, 0.001)
        assertEquals(1120.75, defDraft.defBaseDefense ?: -1.0, 0.001)
        assertEquals(980.25, defDraft.defBaseHealth ?: -1.0, 0.001)
        assertEquals(740.0, defDraft.defAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(1295.4, defDraft.defDefenseVsPlayer ?: -1.0, 0.001)
        assertEquals(1140.8, defDraft.defHealthVsPlayer ?: -1.0, 0.001)
        assertEquals(615.25, defDraft.defAttackVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(920.5, defDraft.defenseVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(875.25, defDraft.healthVsPlayerAtSop ?: -1.0, 0.001)
        // Attack-only fields MUST stay null in Area 3
        assertNull(defDraft.troopAttack)
        assertNull(defDraft.rallyAttack)
    }

    @Test
    fun battleEngineEnforcesExactOfficialFormulaAndAreaSeparation() {
        val profile = PlayerStatProfile(
            playerName = "Tester",
            mainTroop = MainTroop.RANGED.name,
            troopTier = 11,
            marchSize = 100_000L,
            troopAttack = 1000.0,
            troopDefense = 500.0,
            troopHealth = 500.0,
            defenderDefense = 2000.0,
            extendedCombat = mapOf(
                ExtendedCombatKeys.DEF_BASE_DEFENSE to 1000.0,
                ExtendedCombatKeys.DEF_BASE_HEALTH to 1000.0
            )
        )

        val neutral = GotBattleEngine.calculate(profile, EnemyTroopTarget.NONE)
        val strongVsInf = GotBattleEngine.calculate(profile, EnemyTroopTarget.INFANTRY)
        val weakVsCav = GotBattleEngine.calculate(profile, EnemyTroopTarget.CAVALRY)

        // Attack uses ONLY Area 2 (1000% atk, 500% def, 500% hp) — never touches Area 3 defenderDefense
        assertEquals(1000.0, neutral.stackedMarchingAttack, 0.001)
        assertEquals(500.0, neutral.stackedMarchingDefense, 0.001)
        assertEquals(500.0, neutral.stackedMarchingHealth, 0.001)

        // Defense uses ONLY Area 3 (0% atk, 3000% def, 1000% hp) — never touches Area 2 troopAttack
        assertEquals(0.0, neutral.stackedDefendingAttack, 0.001)
        assertEquals(3000.0, neutral.stackedDefendingDefense, 0.001)
        assertEquals(1000.0, neutral.stackedDefendingHealth, 0.001)

        // Triangle multipliers: Strong = 1.375x, Neutral = 1.00x, Weak = 0.625x
        assertEquals(1.375, strongVsInf.triangleMultiplier, 0.0001)
        assertEquals(1.00, neutral.triangleMultiplier, 0.0001)
        assertEquals(0.625, weakVsCav.triangleMultiplier, 0.0001)
        assertTrue(strongVsInf.attackRawOutgoingDamage > neutral.attackRawOutgoingDamage)
        assertTrue(weakVsCav.attackRawOutgoingDamage < neutral.attackRawOutgoingDamage)
    }

    @Test
    fun simulateCombatRoundFollowsExactSection4DamageMitigationAndLosses() {
        val attacker = PlayerStatProfile(
            playerName = "RangedAttacker",
            mainTroop = MainTroop.RANGED.name,
            troopTier = 11,
            marchSize = 150_000L,
            troopAttack = 1200.0,
            troopAttackVsPlayer = 800.0,
            troopDefense = 400.0,
            troopHealth = 500.0
        )
        val defender = PlayerStatProfile(
            playerName = "InfantryDefender",
            mainTroop = MainTroop.INFANTRY.name,
            troopTier = 11,
            marchSize = 150_000L,
            // Area 2 stats on defender must NOT leak into defense mitigation!
            troopDefense = 9999.0,
            troopHealth = 9999.0,
            defenderAttack = 23.78,
            defenderDefense = 88.584,
            defenderHealth = 117.208,
            extendedCombat = mapOf(
                ExtendedCombatKeys.DEF_BASE_ATTACK to 600.0,
                ExtendedCombatKeys.DEF_BASE_DEFENSE to 1000.0,
                ExtendedCombatKeys.DEF_BASE_HEALTH to 1000.0
            )
        )

        val round = GotBattleEngine.simulateCombatRound(attacker, defender)
        val atkCalc = GotBattleEngine.calculate(attacker, EnemyTroopTarget.INFANTRY)
        val defCalc = GotBattleEngine.calculate(defender, EnemyTroopTarget.RANGED)

        // Ranged > Infantry => 1.375x triangle, Ranged range modifier = 1.10x
        assertEquals(1.375, round.triangleMultiplier, 0.0001)
        assertEquals(1.10, round.rangeModifier, 0.0001)

        // Core Stat Multiplier check: Effective Stat = Base * (1 + Boost%/100)
        val expectedBaseAtk = GotBattleEngine.baseStatsFor(MainTroop.RANGED, 11).attack
        val expectedEffAtk = expectedBaseAtk * (1.0 + 2000.0 / 100.0)
        assertEquals(expectedEffAtk, atkCalc.attackEffectiveAtkPerTroop, 0.001)
        assertEquals(expectedEffAtk * 150_000.0, atkCalc.attackTotalArmyAttack, 1.0)

        // Verify exact Section 4 Mitigation = Raw * (100 / (100 + EffDef))
        val expectedMitigated = round.rawOutgoingDamage * (100.0 / (100.0 + defCalc.defenseEffectiveDefPerTroop))
        assertEquals(expectedMitigated, round.mitigatedDamageTaken, 0.1)
        assertTrue(round.defenderTroopsLostPerRound > 0L)
        // Defender's Area 2 9999% defense did NOT leak into Area 3 defending defense
        assertEquals(1088.584, defCalc.stackedDefendingDefense, 0.001)
    }

    @Test
    fun combatTriangleIsSymmetricAcrossInfantryCavalryAndRanged() {
        // Inf > Cav, Cav > Rng, Rng > Inf
        assertEquals(1.375, GotBattleEngine.triangleMultiplier(MainTroop.INFANTRY, EnemyTroopTarget.CAVALRY), 0.0001)
        assertEquals(1.375, GotBattleEngine.triangleMultiplier(MainTroop.CAVALRY, EnemyTroopTarget.RANGED), 0.0001)
        assertEquals(1.375, GotBattleEngine.triangleMultiplier(MainTroop.RANGED, EnemyTroopTarget.INFANTRY), 0.0001)

        // Neutral same troop
        assertEquals(1.00, GotBattleEngine.triangleMultiplier(MainTroop.INFANTRY, EnemyTroopTarget.INFANTRY), 0.0001)
        assertEquals(1.00, GotBattleEngine.triangleMultiplier(MainTroop.CAVALRY, EnemyTroopTarget.CAVALRY), 0.0001)
        assertEquals(1.00, GotBattleEngine.triangleMultiplier(MainTroop.RANGED, EnemyTroopTarget.RANGED), 0.0001)

        // Weak against counter
        assertEquals(0.625, GotBattleEngine.triangleMultiplier(MainTroop.INFANTRY, EnemyTroopTarget.RANGED), 0.0001)
        assertEquals(0.625, GotBattleEngine.triangleMultiplier(MainTroop.CAVALRY, EnemyTroopTarget.INFANTRY), 0.0001)
        assertEquals(0.625, GotBattleEngine.triangleMultiplier(MainTroop.RANGED, EnemyTroopTarget.CAVALRY), 0.0001)
    }

    @Test
    fun autoCalculatesGotcMarchSizesVsPlayerAndVsSopAdditively() {
        val profile = PlayerStatProfile(
            playerName = "MarchTester",
            mainTroop = MainTroop.RANGED.name,
            troopTier = 11,
            marchSize = 132_358L,
            singleMarchSizeVsPlayer = 13_475L,
            marchSizeVsSop = 8_923L,
            marchSizeVsPlayerOwnedSop = 22_398L,
            marchSizeReinforcingSop = 221L,
            marchSizeReinforcingOwnSop = 500L,
            marchSizeVsStrategicTerrain = 10_000L,
            percentMaxMarchSize = 22.441
        )

        val summary = GotBattleEngine.calculate(profile)
        val pct = 1.0 + 22.441 / 100.0

        // March Size vs. Player = (Base + Single vs. Player) * pct
        assertEquals(
            kotlin.math.round((132_358L + 13_475L) * pct).toLong(),
            summary.effectivePvpMarchSize
        )
        // March Size vs. Player-Owned SoP = (Base + Single vs. Player + vs. SoP + vs. Player-Owned SoP) * pct
        assertEquals(
            kotlin.math.round((132_358L + 13_475L + 8_923L + 22_398L) * pct).toLong(),
            summary.effectivePlayerSopMarchSize
        )
        // March Size vs. Neutral / Unowned SoP = (Base + vs. SoP) * pct
        assertEquals(
            kotlin.math.round((132_358L + 8_923L) * pct).toLong(),
            summary.effectiveUnownedSopMarchSize
        )
        // March Size Reinforcing Own SoP = (Base + Reinforcing SoP + Reinforcing Own SoP) * pct
        assertEquals(
            kotlin.math.round((132_358L + 221L + 500L) * pct).toLong(),
            summary.effectiveSopReinforceSize
        )
        // March Size vs. Strategic Terrain = (Base + Single vs. Player + vs. Strategic Terrain) * pct
        assertEquals(
            kotlin.math.round((132_358L + 13_475L + 10_000L) * pct).toLong(),
            summary.effectiveStrategicTerrainMarchSize
        )
    }

    @Test
    fun parsesDragonLevelAndDragonPvpStatsWhileIgnoringCreatureAndPveDragonLines() {
        val atkText = """
            Dragon Level 48
            Dragon Attack +650.5%
            Dragon Defense +410.25%
            Dragon Health +520.0%
            Dragon Attack vs. Player +810.0%
            Dragon Defense vs. Player +390.5%
            Dragon Health vs. Player +440.0%
            Dragon Attack While Marching vs. Player +920.25%
            Dragon Attack vs. Player at Seat of Power +410.0%
            Dragon Attack vs. Creature +9999.0%
            Dragon Feeding Cost Efficiency +50.0%
            Dragon Defender Defense +777.0%
        """.trimIndent()

        val atkDraft = TextStatParser.parse(atkText, MainTroop.RANGED, StatScreenshotArea.ATTACK)
        assertEquals(48, atkDraft.dragonLevel)
        assertEquals(650.5, atkDraft.dragonAttack ?: -1.0, 0.001)
        assertEquals(410.25, atkDraft.dragonDefense ?: -1.0, 0.001)
        assertEquals(520.0, atkDraft.dragonHealth ?: -1.0, 0.001)
        assertEquals(810.0, atkDraft.dragonAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(390.5, atkDraft.dragonDefenseVsPlayer ?: -1.0, 0.001)
        assertEquals(440.0, atkDraft.dragonHealthVsPlayer ?: -1.0, 0.001)
        assertEquals(920.25, atkDraft.dragonMarchingAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(410.0, atkDraft.dragonAttackVsPlayerAtSop ?: -1.0, 0.001)
        // Dragon Defense stat in Area 2 MUST be filtered out
        assertNull(atkDraft.dragonDefenderDefense)

        val defText = """
            Dragon Lv 48
            Dragon Defender Attack +540.0%
            Dragon Defender Defense +615.5%
            Dragon Defender Health +590.25%
            Dragon Attack While Defending Seat of Power +330.0%
            Dragon Attack vs. Player +810.0%
        """.trimIndent()

        val defDraft = TextStatParser.parse(defText, MainTroop.RANGED, StatScreenshotArea.DEFENSE)
        assertEquals(48, defDraft.dragonLevel)
        assertEquals(540.0, defDraft.dragonDefenderAttack ?: -1.0, 0.001)
        assertEquals(615.5, defDraft.dragonDefenderDefense ?: -1.0, 0.001)
        assertEquals(590.25, defDraft.dragonDefenderHealth ?: -1.0, 0.001)
        // Dragon Attack stat in Area 3 MUST be filtered out
        assertNull(defDraft.dragonAttackVsPlayer)
    }

    @Test
    fun dragonPvpActivationAndGrowthVisibilityFollowExactLevel42AndGearRule() {
        val baseStats = mapOf(
            ExtendedCombatKeys.DRAGON_ATTACK to 300.0,
            ExtendedCombatKeys.DRAGON_ATTACK_VS_PLAYER to 500.0,
            ExtendedCombatKeys.DRAGON_DEFENDER_DEFENSE to 400.0
        )

        // Rule 1: Dragon Lv 42 (> 41) + Has Dragon Gear -> Active & Shown & Added to PvP combat
        val activeDragon = PlayerStatProfile(
            playerName = "ActiveDrag",
            mainTroop = MainTroop.INFANTRY.name,
            troopTier = 11,
            marchSize = 100_000L,
            troopAttack = 1000.0,
            defenderDefense = 1000.0,
            extendedCombat = baseStats + mapOf(
                ExtendedCombatKeys.DRAGON_LEVEL to 42.0,
                ExtendedCombatKeys.HAS_DRAGON_GEAR to 1.0,
                ExtendedCombatKeys.TRACK_DRAGON_GROWTH to 0.0
            )
        )
        assertTrue(activeDragon.isDragonCombatActive)
        assertTrue(activeDragon.shouldShowDragonStats)
        val activeCalc = GotBattleEngine.calculate(activeDragon)
        assertTrue(activeCalc.dragonCombatActive)
        assertEquals(1800.0, activeCalc.stackedMarchingAttack, 0.001)
        assertEquals(1400.0, activeCalc.stackedDefendingDefense, 0.001)

        // Neither Rule 1 nor Rule 2: Dragon Lv 41 (not > 41) + Gear, no Growth Tracking -> 1-line N/A, NOT added
        val lv41NotActive = activeDragon.copy(
            extendedCombat = baseStats + mapOf(
                ExtendedCombatKeys.DRAGON_LEVEL to 41.0,
                ExtendedCombatKeys.HAS_DRAGON_GEAR to 1.0,
                ExtendedCombatKeys.TRACK_DRAGON_GROWTH to 0.0
            )
        )
        assertTrue(!lv41NotActive.isDragonCombatActive)
        assertTrue(!lv41NotActive.shouldShowDragonStats)
        val lv41Calc = GotBattleEngine.calculate(lv41NotActive)
        assertTrue(!lv41Calc.dragonCombatActive)
        assertEquals(1000.0, lv41Calc.stackedMarchingAttack, 0.001)
        assertEquals(1000.0, lv41Calc.stackedDefendingDefense, 0.001)

        // Rule 2: Dragon Lv 35 + no Gear + Track Dragon Growth enabled -> Shown for tracking, NOT inflating PvP power
        val growthTracked = activeDragon.copy(
            extendedCombat = baseStats + mapOf(
                ExtendedCombatKeys.DRAGON_LEVEL to 35.0,
                ExtendedCombatKeys.HAS_DRAGON_GEAR to 0.0,
                ExtendedCombatKeys.TRACK_DRAGON_GROWTH to 1.0
            )
        )
        assertTrue(!growthTracked.isDragonCombatActive)
        assertTrue(growthTracked.shouldShowDragonStats)
        val growthCalc = GotBattleEngine.calculate(growthTracked)
        assertTrue(!growthCalc.dragonCombatActive)
        assertEquals(1000.0, growthCalc.stackedMarchingAttack, 0.001)
        assertEquals(1000.0, growthCalc.stackedDefendingDefense, 0.001)
    }

    @Test
    fun separatesWrappedVsPlayerAndVsPlayerAtSeatOfPowerInDefenseArea() {
        val defOcr = """
            Ranged Attack +860.023%
            Ranged Defense +645.152%
            Ranged Health +520.634%
            Ranged Attack vs. Player +1,210.5%
            Ranged Defense vs. Player +910.25%
            Ranged Health vs. Player +640.1%
            Ranged Attack vs. Player at +2,304.8%
            Seat of Power
            Ranged Defense vs. Player +1,455.718%
            at Seat of Power
            Ranged Health vs. Player at
            Seat of Power +805.339%
            Defender Attack +23.78%
            Defender Defense +88.584%
            Defender Health +117.209%
            Enemy Troop Attack Reduction vs. Player +150.0%
        """.trimIndent()

        val draft = TextStatParser.parse(defOcr, MainTroop.RANGED, StatScreenshotArea.DEFENSE)

        // Base Defense Loadout
        assertEquals(860.023, draft.defBaseAttack ?: -1.0, 0.001)
        assertEquals(645.152, draft.defBaseDefense ?: -1.0, 0.001)
        assertEquals(520.634, draft.defBaseHealth ?: -1.0, 0.001)

        // vs. Player MUST NOT be overwritten by wrapped "vs. Player at Seat of Power"
        assertEquals(1210.5, draft.defAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(910.25, draft.defDefenseVsPlayer ?: -1.0, 0.001)
        assertEquals(640.1, draft.defHealthVsPlayer ?: -1.0, 0.001)

        // vs. Player at Seat of Power MUST route cleanly to all 3 SoP fields
        assertEquals(2304.8, draft.defAttackVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(1455.718, draft.defenseVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(805.339, draft.healthVsPlayerAtSop ?: -1.0, 0.001)

        // Defender stats
        assertEquals(23.78, draft.defenderAttack ?: -1.0, 0.001)
        assertEquals(88.584, draft.defenderDefense ?: -1.0, 0.001)
        assertEquals(117.209, draft.defenderHealth ?: -1.0, 0.001)
    }

    @Test
    fun separatesWrappedWhileMarchingVsPlayerAndSeatOfPowerInAttackArea() {
        val atkOcr = """
            Ranged Attack vs. Player +1,607.296%
            Ranged Defense vs. Player +822.773%
            Ranged Health vs. Player +797.428%
            Ranged Attack While Marching vs. Player +4,070.48%
            Ranged Defense While Marching vs. Player +1,127.253%
            Ranged Health While Marching vs. Player +1,581.292%
            Ranged Attack While Marching vs. Player +6,069.733%
            at Seat of Power
            Ranged Defense While Marching vs.
            Player at Seat of Power +1,874.774%
            Ranged Health While Marching +1,752.742%
            vs. Player
            at Seat of Power
            Ranged Attack vs. Player at +2,304.8%
            Seat of Power
        """.trimIndent()

        val draft = TextStatParser.parse(atkOcr, MainTroop.RANGED, StatScreenshotArea.ATTACK)

        // vs. Player MUST NOT be overwritten by non-marching "vs. Player at Seat of Power"
        assertEquals(1607.296, draft.troopAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(822.773, draft.troopDefenseVsPlayer ?: -1.0, 0.001)
        assertEquals(797.428, draft.troopHealthVsPlayer ?: -1.0, 0.001)

        // While Marching vs. Player MUST NOT be overwritten by wrapped SoP marching lines
        assertEquals(4070.48, draft.marchingAttackVsPlayer ?: -1.0, 0.001)
        assertEquals(1127.253, draft.marchingDefenseVsPlayer ?: -1.0, 0.001)
        assertEquals(1581.292, draft.marchingHealthVsPlayer ?: -1.0, 0.001)

        // While Marching vs. Player at Seat of Power MUST capture 2-line and 3-line wrapped rows
        assertEquals(6069.733, draft.marchingAttackVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(1874.774, draft.marchingDefenseVsPlayerAtSop ?: -1.0, 0.001)
        assertEquals(1752.742, draft.marchingHealthVsPlayerAtSop ?: -1.0, 0.001)

        // Non-marching Defense SoP attack MUST stay null in Area 2 Attack
        assertNull(draft.defAttackVsPlayerAtSop)
    }

    @Test
    fun battleEngineIncludesDefAttackVsPlayerAtSopInStackedDefendingAttack() {
        val profile = PlayerStatProfile(
            playerName = "SopHolder",
            mainTroop = MainTroop.RANGED.name,
            troopTier = 11,
            marchSize = 100_000L,
            defenderAttack = 23.78,
            extendedCombat = mapOf(
                ExtendedCombatKeys.DEF_BASE_ATTACK to 860.023,
                ExtendedCombatKeys.DEF_ATTACK_VS_PLAYER to 1210.5,
                ExtendedCombatKeys.DEF_ATTACK_VS_PLAYER_AT_SOP to 2304.8
            )
        )

        val summary = GotBattleEngine.calculate(profile)
        assertEquals(860.023 + 1210.5 + 2304.8 + 23.78, summary.stackedDefendingAttack, 0.001)
    }
}

