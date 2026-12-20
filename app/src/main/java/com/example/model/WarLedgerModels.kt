package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccessStatus(val displayName: String) {
    ACTIVE("Active"),
    SUSPENDED("Suspended"),
    REVOKED("Revoked");

    companion object {
        fun fromRaw(raw: String?): AccessStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SUSPENDED
    }
}

enum class AccessRole(val displayName: String) {
    MAIN_LEADER("Main Account"),
    WAR_LEADER("War Leader (Code 1)"),
    SUBMITTER("Stat Submitter (Code 2)");

    companion object {
        fun fromRaw(raw: String?): AccessRole =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SUBMITTER
    }
}

enum class InviteType(val displayName: String) {
    WAR_LEADER("Code 1 • War Leader"),
    SUBMITTER("Code 2 • Stat Submitter");

    companion object {
        fun fromRaw(raw: String?): InviteType =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SUBMITTER
    }
}

@Keep
@IgnoreExtraProperties
data class AccessAccount(
    @DocumentId val id: String = "",
    val username: String = "",
    val parentMainUsername: String = "",
    val displayLabel: String = "",
    val role: String = AccessRole.MAIN_LEADER.name,
    val status: String = AccessStatus.ACTIVE.name,
    val claimTokenId: String = "",
    val boundUid: String = "",
    val boundEmail: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AccessStatus = AccessStatus.fromRaw(status)
    fun roleEnum(): AccessRole = AccessRole.fromRaw(role)
    fun isMainAccount(): Boolean = roleEnum() == AccessRole.MAIN_LEADER
}

@Keep
@IgnoreExtraProperties
data class AccountStatusMirror(
    @DocumentId val id: String = "",
    val mainUsername: String = "",
    val status: String = AccessStatus.ACTIVE.name,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AccessStatus = AccessStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class UserAccessRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val parentMainUsername: String = "",
    val displayLabel: String = "",
    val role: String = AccessRole.SUBMITTER.name,
    val status: String = AccessStatus.ACTIVE.name,
    val claimTokenId: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AccessStatus = AccessStatus.fromRaw(status)
    fun roleEnum(): AccessRole = AccessRole.fromRaw(role)
    fun canCreateWarRoom(): Boolean = roleEnum() == AccessRole.MAIN_LEADER || roleEnum() == AccessRole.WAR_LEADER
}

enum class MainTroop(
    val displayName: String,
    val shortLabel: String,
    val countersName: String,
    val counteredByName: String
) {
    INFANTRY("Infantry", "INF", "Cavalry", "Ranged"),
    RANGED("Ranged", "RNG", "Infantry", "Cavalry"),
    CAVALRY("Cavalry", "CAV", "Ranged", "Infantry");

    companion object {
        fun fromRaw(raw: String?): MainTroop =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: RANGED
    }
}

enum class StatScreenshotArea(
    val title: String,
    val shortLabel: String,
    val slotLabels: List<String>
) {
    CAPACITIES(
        title = "March, Rally & Reinforcement Capacities",
        shortLabel = "Capacities",
        slotLabels = listOf("March Size", "Rally Cap", "Reinforce Cap")
    ),
    ATTACK(
        title = "Attack Combat Stats (Atk / Def / HP)",
        shortLabel = "Attack",
        slotLabels = listOf("Base & vs. Player", "Marching & SoP", "Rally & Counters")
    ),
    DEFENSE(
        title = "Defense, SoP Hold & Defender Stats",
        shortLabel = "Defense",
        slotLabels = listOf("Base Defense", "vs. Player", "SoP & Defender")
    )
}

object ExtendedCombatKeys {
    const val ATTACK_VS_PLAYER_AT_SOP = "attackVsPlayerAtSop"
    const val MARCHING_ATTACK_VS_PLAYER_AT_SOP = "marchingAttackVsPlayerAtSop"
    const val MARCHING_DEFENSE_VS_PLAYER_AT_SOP = "marchingDefenseVsPlayerAtSop"
    const val MARCHING_HEALTH_VS_PLAYER_AT_SOP = "marchingHealthVsPlayerAtSop"
    const val RALLY_ATTACK = "rallyAttack"
    const val RALLY_DEFENSE = "rallyDefense"
    const val RALLY_HEALTH = "rallyHealth"
    const val ATTACK_VS_STRATEGIC_TERRAIN = "attackVsStrategicTerrain"
    const val DEFENSE_VS_STRATEGIC_TERRAIN = "defenseVsStrategicTerrain"
    const val HEALTH_VS_STRATEGIC_TERRAIN = "healthVsStrategicTerrain"
    const val HEALTH_VS_INFANTRY = "healthVsInfantry"
    const val HEALTH_VS_RANGED = "healthVsRanged"
    const val HEALTH_VS_CAVALRY = "healthVsCavalry"
    const val HEALTH_VS_SIEGE = "healthVsSiege"
    const val DEF_BASE_ATTACK = "defBaseAttack"
    const val DEF_BASE_DEFENSE = "defBaseDefense"
    const val DEF_BASE_HEALTH = "defBaseHealth"
    const val DEF_ATTACK_VS_PLAYER = "defAttackVsPlayer"
    const val DEF_DEFENSE_VS_PLAYER = "defDefenseVsPlayer"
    const val DEF_HEALTH_VS_PLAYER = "defHealthVsPlayer"
    const val SOP_DEFENDER_ATTACK = "sopDefenderAttack"
    const val SOP_DEFENDER_DEFENSE = "sopDefenderDefense"
    const val SOP_DEFENDER_HEALTH = "sopDefenderHealth"
    const val ENEMY_ATTACK_REDUCTION = "enemyAttackReduction"
    const val ENEMY_DEFENSE_REDUCTION = "enemyDefenseReduction"
    const val ENEMY_HEALTH_REDUCTION = "enemyHealthReduction"

    // Dragon Profile & Conditional Visibility Flags (PvP active at Lv 42+ & Dragon Gear, or Growth Tracking)
    const val DRAGON_LEVEL = "dragonLevel"
    const val HAS_DRAGON_GEAR = "hasDragonGear"
    const val TRACK_DRAGON_GROWTH = "trackDragonGrowth"

    // Area 2: Dragon PvP Attack Stats (%) — Excludes all Dragon vs. Creature stats
    const val DRAGON_ATTACK = "dragonAttack"
    const val DRAGON_DEFENSE = "dragonDefense"
    const val DRAGON_HEALTH = "dragonHealth"
    const val DRAGON_ATTACK_VS_PLAYER = "dragonAttackVsPlayer"
    const val DRAGON_DEFENSE_VS_PLAYER = "dragonDefenseVsPlayer"
    const val DRAGON_HEALTH_VS_PLAYER = "dragonHealthVsPlayer"
    const val DRAGON_MARCHING_ATTACK_VS_PLAYER = "dragonMarchingAttackVsPlayer"
    const val DRAGON_MARCHING_DEFENSE_VS_PLAYER = "dragonMarchingDefenseVsPlayer"
    const val DRAGON_MARCHING_HEALTH_VS_PLAYER = "dragonMarchingHealthVsPlayer"
    const val DRAGON_ATTACK_VS_PLAYER_AT_SOP = "dragonAttackVsPlayerAtSop"
    const val DRAGON_DEFENSE_VS_PLAYER_AT_SOP = "dragonDefenseVsPlayerAtSop"
    const val DRAGON_HEALTH_VS_PLAYER_AT_SOP = "dragonHealthVsPlayerAtSop"

    // Area 3: Dragon PvP Defense Stats (%)
    const val DRAGON_DEFENDER_ATTACK = "dragonDefenderAttack"
    const val DRAGON_DEFENDER_DEFENSE = "dragonDefenderDefense"
    const val DRAGON_DEFENDER_HEALTH = "dragonDefenderHealth"
    const val DRAGON_SOP_DEFENDER_ATTACK = "dragonSopDefenderAttack"
    const val DRAGON_SOP_DEFENDER_DEFENSE = "dragonSopDefenderDefense"
    const val DRAGON_SOP_DEFENDER_HEALTH = "dragonSopDefenderHealth"

    val ALL: Set<String> = setOf(
        ATTACK_VS_PLAYER_AT_SOP,
        MARCHING_ATTACK_VS_PLAYER_AT_SOP,
        MARCHING_DEFENSE_VS_PLAYER_AT_SOP,
        MARCHING_HEALTH_VS_PLAYER_AT_SOP,
        RALLY_ATTACK,
        RALLY_DEFENSE,
        RALLY_HEALTH,
        ATTACK_VS_STRATEGIC_TERRAIN,
        DEFENSE_VS_STRATEGIC_TERRAIN,
        HEALTH_VS_STRATEGIC_TERRAIN,
        HEALTH_VS_INFANTRY,
        HEALTH_VS_RANGED,
        HEALTH_VS_CAVALRY,
        HEALTH_VS_SIEGE,
        DEF_BASE_ATTACK,
        DEF_BASE_DEFENSE,
        DEF_BASE_HEALTH,
        DEF_ATTACK_VS_PLAYER,
        DEF_DEFENSE_VS_PLAYER,
        DEF_HEALTH_VS_PLAYER,
        SOP_DEFENDER_ATTACK,
        SOP_DEFENDER_DEFENSE,
        SOP_DEFENDER_HEALTH,
        ENEMY_ATTACK_REDUCTION,
        ENEMY_DEFENSE_REDUCTION,
        ENEMY_HEALTH_REDUCTION,
        DRAGON_LEVEL,
        HAS_DRAGON_GEAR,
        TRACK_DRAGON_GROWTH,
        DRAGON_ATTACK,
        DRAGON_DEFENSE,
        DRAGON_HEALTH,
        DRAGON_ATTACK_VS_PLAYER,
        DRAGON_DEFENSE_VS_PLAYER,
        DRAGON_HEALTH_VS_PLAYER,
        DRAGON_MARCHING_ATTACK_VS_PLAYER,
        DRAGON_MARCHING_DEFENSE_VS_PLAYER,
        DRAGON_MARCHING_HEALTH_VS_PLAYER,
        DRAGON_ATTACK_VS_PLAYER_AT_SOP,
        DRAGON_DEFENSE_VS_PLAYER_AT_SOP,
        DRAGON_HEALTH_VS_PLAYER_AT_SOP,
        DRAGON_DEFENDER_ATTACK,
        DRAGON_DEFENDER_DEFENSE,
        DRAGON_DEFENDER_HEALTH,
        DRAGON_SOP_DEFENDER_ATTACK,
        DRAGON_SOP_DEFENDER_DEFENSE,
        DRAGON_SOP_DEFENDER_HEALTH
    )
}

enum class MissionMode(val label: String, val subtitle: String) {
    PVP_KEEP("PvP Keep Rally", "Base + vs. Player March Size & Marching Stats"),
    PLAYER_SOP("Player-Owned SoP", "Base + vs. Player-Owned SoP Size & Marching Stats"),
    UNOWNED_SOP("Unowned SoP", "Base + vs. Seats of Power Size & Marching Stats"),
    SOP_DEFENSE("SoP / Keep Defense", "Reinforcement Cap & Base + vs. Player Defense/Health")
}

enum class EnemyTroopTarget(val label: String) {
    NONE("General"),
    INFANTRY("vs. Infantry"),
    RANGED("vs. Ranged"),
    CAVALRY("vs. Cavalry"),
    SIEGE("vs. Siege")
}

enum class RosterSortOption(val label: String) {
    EFFECTIVE_MARCH_POWER("Effective March Power"),
    PVP_MARCH_SIZE("PvP March Size"),
    RALLY_CAPACITY("Rally Capacity"),
    REINFORCEMENT_CAPACITY("Reinforce Capacity"),
    STACKED_MARCHING_ATTACK("Marching Attack %"),
    KEEP_LEVEL("Keep Level"),
    ACCOUNT_POWER("Account Power")
}

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val name: String = "",
    val allegianceTag: String = "",
    val leaderInviteCode: String = "",
    val submitInviteCode: String = "",
    val parentMainUsername: String = "",
    val leaderUid: String = "",
    val leaderName: String = "",
    val leaderUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isUserWarLeader(uid: String): Boolean = uid in leaderUids || uid == leaderUid
}

@Keep
@IgnoreExtraProperties
data class TeamInvite(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val allegianceTag: String = "",
    val inviteType: String = InviteType.SUBMITTER.name,
    val parentMainUsername: String = "",
    val leaderUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun inviteTypeEnum(): InviteType = InviteType.fromRaw(inviteType)
}

@Keep
@IgnoreExtraProperties
data class PlayerStatProfile(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val ownerUid: String = "",
    val playerName: String = "",
    val allegianceTag: String = "",
    val keepLevel: Int = 30,
    val accountPower: Long = 0L,
    val mainTroop: String = MainTroop.RANGED.name,
    val troopTier: Int = 10,
    val loadoutNote: String = "",

    // Section 1: March Size, Rally Capacity & Reinforcement Capacity
    val marchSlots: Int = 0,
    val marchSize: Long = 0L,
    val singleMarchSizeVsPlayer: Long = 0L,
    val marchSizeVsCreatures: Long = 0L,
    val marchSizeVsSop: Long = 0L,
    val marchSizeReinforcingSop: Long = 0L,
    val marchSizeReinforcingOwnSop: Long = 0L,
    val marchSizeVsPlayerOwnedSop: Long = 0L,
    val marchSizeVsStrategicTerrain: Long = 0L,
    val percentMaxMarchSize: Double = 0.0,
    val rallyCapacity: Long = 0L,
    val reinforcementCapacity: Long = 0L,

    // Section 2: Main Troop Core & vs. Player Combat Stats (%)
    val troopAttack: Double = 0.0,
    val troopDefense: Double = 0.0,
    val troopHealth: Double = 0.0,
    val troopAttackVsPlayer: Double = 0.0,
    val troopDefenseVsPlayer: Double = 0.0,
    val troopHealthVsPlayer: Double = 0.0,
    val attackVsInfantry: Double = 0.0,
    val attackVsRanged: Double = 0.0,
    val attackVsCavalry: Double = 0.0,
    val attackVsSiege: Double = 0.0,
    val defenseVsInfantry: Double = 0.0,
    val defenseVsRanged: Double = 0.0,
    val defenseVsCavalry: Double = 0.0,
    val defenseVsSiege: Double = 0.0,

    // Section 3: Main Troop Attack While Marching vs. Player at SoP & Legacy Marching (%)
    val marchingAttackVsPlayer: Double = 0.0,
    val marchingDefenseVsPlayer: Double = 0.0,
    val marchingHealthVsPlayer: Double = 0.0,

    // Section 4: Defense vs. Player at SoP & Defender Stats (%)
    val defenseVsPlayerAtSop: Double = 0.0,
    val healthVsPlayerAtSop: Double = 0.0,
    val defenderAttack: Double = 0.0,
    val defenderDefense: Double = 0.0,
    val defenderHealth: Double = 0.0,

    // Section 5: Extended GoT:C Combat Stats Map (SoP Marching, Rally, Strategic Terrain, Counter Health, SoP Reinforce, Debuffs — NO Creature Combat)
    val extendedCombat: Map<String, Double> = emptyMap(),

    // Computed Summary Snapshots
    val effectivePvpMarchSize: Long = 0L,
    val effectiveSopMarchSize: Long = 0L,
    val effectiveMarchPower: Long = 0L,
    val stackedMarchingAttack: Double = 0.0,
    val stackedMarchingDefense: Double = 0.0,
    val stackedMarchingHealth: Double = 0.0,

    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun troopEnum(): MainTroop = MainTroop.fromRaw(mainTroop)

    private fun ext(key: String): Double = (extendedCombat[key] ?: 0.0).coerceAtLeast(0.0)

    @get:Exclude val attackVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.ATTACK_VS_PLAYER_AT_SOP)
    @get:Exclude val marchingAttackVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.MARCHING_ATTACK_VS_PLAYER_AT_SOP)
    @get:Exclude val marchingDefenseVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.MARCHING_DEFENSE_VS_PLAYER_AT_SOP)
    @get:Exclude val marchingHealthVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.MARCHING_HEALTH_VS_PLAYER_AT_SOP)
    @get:Exclude val rallyAttack: Double get() = ext(ExtendedCombatKeys.RALLY_ATTACK)
    @get:Exclude val rallyDefense: Double get() = ext(ExtendedCombatKeys.RALLY_DEFENSE)
    @get:Exclude val rallyHealth: Double get() = ext(ExtendedCombatKeys.RALLY_HEALTH)
    @get:Exclude val attackVsStrategicTerrain: Double get() = ext(ExtendedCombatKeys.ATTACK_VS_STRATEGIC_TERRAIN)
    @get:Exclude val defenseVsStrategicTerrain: Double get() = ext(ExtendedCombatKeys.DEFENSE_VS_STRATEGIC_TERRAIN)
    @get:Exclude val healthVsStrategicTerrain: Double get() = ext(ExtendedCombatKeys.HEALTH_VS_STRATEGIC_TERRAIN)
    @get:Exclude val healthVsInfantry: Double get() = ext(ExtendedCombatKeys.HEALTH_VS_INFANTRY)
    @get:Exclude val healthVsRanged: Double get() = ext(ExtendedCombatKeys.HEALTH_VS_RANGED)
    @get:Exclude val healthVsCavalry: Double get() = ext(ExtendedCombatKeys.HEALTH_VS_CAVALRY)
    @get:Exclude val healthVsSiege: Double get() = ext(ExtendedCombatKeys.HEALTH_VS_SIEGE)
    @get:Exclude val defBaseAttack: Double get() = ext(ExtendedCombatKeys.DEF_BASE_ATTACK)
    @get:Exclude val defBaseDefense: Double get() = ext(ExtendedCombatKeys.DEF_BASE_DEFENSE)
    @get:Exclude val defBaseHealth: Double get() = ext(ExtendedCombatKeys.DEF_BASE_HEALTH)
    @get:Exclude val defAttackVsPlayer: Double get() = ext(ExtendedCombatKeys.DEF_ATTACK_VS_PLAYER)
    @get:Exclude val defDefenseVsPlayer: Double get() = ext(ExtendedCombatKeys.DEF_DEFENSE_VS_PLAYER)
    @get:Exclude val defHealthVsPlayer: Double get() = ext(ExtendedCombatKeys.DEF_HEALTH_VS_PLAYER)
    @get:Exclude val sopDefenderAttack: Double get() = ext(ExtendedCombatKeys.SOP_DEFENDER_ATTACK)
    @get:Exclude val sopDefenderDefense: Double get() = ext(ExtendedCombatKeys.SOP_DEFENDER_DEFENSE)
    @get:Exclude val sopDefenderHealth: Double get() = ext(ExtendedCombatKeys.SOP_DEFENDER_HEALTH)
    @get:Exclude val enemyAttackReduction: Double get() = ext(ExtendedCombatKeys.ENEMY_ATTACK_REDUCTION)
    @get:Exclude val enemyDefenseReduction: Double get() = ext(ExtendedCombatKeys.ENEMY_DEFENSE_REDUCTION)
    @get:Exclude val enemyHealthReduction: Double get() = ext(ExtendedCombatKeys.ENEMY_HEALTH_REDUCTION)

    // Dragon Profile & Conditional PvP Rules
    @get:Exclude val dragonLevel: Int get() = ext(ExtendedCombatKeys.DRAGON_LEVEL).toInt().coerceIn(0, 100)
    @get:Exclude val hasDragonGear: Boolean get() = ext(ExtendedCombatKeys.HAS_DRAGON_GEAR) >= 0.5
    @get:Exclude val trackDragonGrowth: Boolean get() = ext(ExtendedCombatKeys.TRACK_DRAGON_GROWTH) >= 0.5
    /** Rule 1: Over Lv 41 Dragon (Lv 42+) AND has Dragon Gear -> Dragon PvP stats count in battle calculations. */
    @get:Exclude val isDragonCombatActive: Boolean get() = dragonLevel > 41 && hasDragonGear
    /** Rule 1 OR Rule 2: Show full Dragon PvP stat sheet if combat-active OR tracking growth; otherwise show 1-line N/A. */
    @get:Exclude val shouldShowDragonStats: Boolean get() = isDragonCombatActive || trackDragonGrowth

    // Area 2: Dragon PvP Attack Stats (%)
    @get:Exclude val dragonAttack: Double get() = ext(ExtendedCombatKeys.DRAGON_ATTACK)
    @get:Exclude val dragonDefense: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENSE)
    @get:Exclude val dragonHealth: Double get() = ext(ExtendedCombatKeys.DRAGON_HEALTH)
    @get:Exclude val dragonAttackVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_ATTACK_VS_PLAYER)
    @get:Exclude val dragonDefenseVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENSE_VS_PLAYER)
    @get:Exclude val dragonHealthVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_HEALTH_VS_PLAYER)
    @get:Exclude val dragonMarchingAttackVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_MARCHING_ATTACK_VS_PLAYER)
    @get:Exclude val dragonMarchingDefenseVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_MARCHING_DEFENSE_VS_PLAYER)
    @get:Exclude val dragonMarchingHealthVsPlayer: Double get() = ext(ExtendedCombatKeys.DRAGON_MARCHING_HEALTH_VS_PLAYER)
    @get:Exclude val dragonAttackVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.DRAGON_ATTACK_VS_PLAYER_AT_SOP)
    @get:Exclude val dragonDefenseVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENSE_VS_PLAYER_AT_SOP)
    @get:Exclude val dragonHealthVsPlayerAtSop: Double get() = ext(ExtendedCombatKeys.DRAGON_HEALTH_VS_PLAYER_AT_SOP)

    // Area 3: Dragon PvP Defense Stats (%)
    @get:Exclude val dragonDefenderAttack: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENDER_ATTACK)
    @get:Exclude val dragonDefenderDefense: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENDER_DEFENSE)
    @get:Exclude val dragonDefenderHealth: Double get() = ext(ExtendedCombatKeys.DRAGON_DEFENDER_HEALTH)
    @get:Exclude val dragonSopDefenderAttack: Double get() = ext(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_ATTACK)
    @get:Exclude val dragonSopDefenderDefense: Double get() = ext(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_DEFENSE)
    @get:Exclude val dragonSopDefenderHealth: Double get() = ext(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_HEALTH)
}

@Keep
@IgnoreExtraProperties
data class StatHistoryEntry(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val memberId: String = "",
    val ownerUid: String = "",
    val playerName: String = "",
    val keepLevel: Int = 30,
    val accountPower: Long = 0L,
    val mainTroop: String = MainTroop.RANGED.name,
    val troopTier: Int = 10,
    val effectivePvpMarchSize: Long = 0L,
    val rallyCapacity: Long = 0L,
    val reinforcementCapacity: Long = 0L,
    val effectiveMarchPower: Long = 0L,
    val stackedMarchingAttack: Double = 0.0,
    val stackedMarchingDefense: Double = 0.0,
    val stackedMarchingHealth: Double = 0.0,
    @ServerTimestamp val recordedAt: Timestamp? = null
)

data class BattlePowerSummary(
    val effectivePvpMarchSize: Long,
    val effectivePlayerSopMarchSize: Long,
    val effectiveUnownedSopMarchSize: Long,
    val effectiveSopReinforceSize: Long,
    val effectiveCreatureMarchSize: Long,
    val effectiveStrategicTerrainMarchSize: Long = 0L,
    val stackedMarchingAttack: Double,
    val stackedMarchingDefense: Double,
    val stackedMarchingHealth: Double,
    val stackedDefendingAttack: Double,
    val stackedDefendingDefense: Double,
    val stackedDefendingHealth: Double,
    val dragonCombatActive: Boolean = false,
    val stackedDragonAttack: Double = 0.0,
    val stackedDragonDefense: Double = 0.0,
    val stackedDragonHealth: Double = 0.0,
    val stackedDragonDefendingAttack: Double = 0.0,
    val stackedDragonDefendingDefense: Double = 0.0,
    val stackedDragonDefendingHealth: Double = 0.0,
    val tierBasePower: Int,
    val rawTroopMarchPower: Long,
    val combatStatMultiplier: Double,
    val effectiveMarchPower: Long,
    val defendingEffectivePower: Long,
    // Section 1: Core Stat Multiplier (Per-Troop Effective & Total Army Stats)
    val attackEffectiveAtkPerTroop: Double = 0.0,
    val attackEffectiveDefPerTroop: Double = 0.0,
    val attackEffectiveHpPerTroop: Double = 0.0,
    val attackTotalArmyAttack: Double = 0.0,
    val attackTotalArmyDefense: Double = 0.0,
    val attackTotalArmyHealth: Double = 0.0,
    val defenseEffectiveAtkPerTroop: Double = 0.0,
    val defenseEffectiveDefPerTroop: Double = 0.0,
    val defenseEffectiveHpPerTroop: Double = 0.0,
    val defenseTotalArmyAttack: Double = 0.0,
    val defenseTotalArmyDefense: Double = 0.0,
    val defenseTotalArmyHealth: Double = 0.0,
    // Section 4: Combat Resolution & Damage
    val triangleMultiplier: Double = 1.0,
    val attackRangeModifier: Double = 1.0,
    val attackRawOutgoingDamage: Double = 0.0,
    val attackDamageMitigationPercent: Double = 0.0,
    val defenseRawOutgoingDamage: Double = 0.0,
    val defenseDamageMitigationPercent: Double = 0.0
)

data class CombatRoundResolution(
    val attackerName: String,
    val defenderName: String,
    val attackerRelation: CounterRelation,
    val triangleMultiplier: Double,
    val rangeModifier: Double,
    val rawOutgoingDamage: Double,
    val mitigatedDamageTaken: Double,
    val defenseMitigationPercent: Double,
    val defenderTroopsLostPerRound: Long,
    val counterRawDamage: Double,
    val attackerMitigatedDamageTaken: Double,
    val attackerTroopsLostPerRound: Long
)

data class RallyParticipantCalculation(
    val member: PlayerStatProfile,
    val isLeader: Boolean,
    val sentTroops: Long,
    val cappedTroops: Long,
    val effectivePower: Long,
    val stackedAttack: Double,
    val stackedDefense: Double,
    val stackedHealth: Double,
    val counterAdvantage: CounterRelation
)

enum class CounterRelation(val label: String) {
    STRONG("Counter Advantage"),
    NEUTRAL("Neutral Matchup"),
    WEAK("Countered by Enemy")
}

data class RallySquadSummary(
    val missionMode: MissionMode,
    val enemyTarget: EnemyTroopTarget,
    val leader: PlayerStatProfile?,
    val capacityLimit: Long,
    val totalRequestedTroops: Long,
    val totalEffectiveTroops: Long,
    val overflowTroops: Long,
    val fillFraction: Float,
    val totalRawPower: Long,
    val totalEffectivePower: Long,
    val infantryShare: Float,
    val rangedShare: Float,
    val cavalryShare: Float,
    val participants: List<RallyParticipantCalculation>,
    val tacticalNote: String
)

data class ParsedStatDraft(
    val playerName: String? = null,
    val allegianceTag: String? = null,
    val keepLevel: Int? = null,
    val accountPower: Long? = null,
    val detectedTroop: MainTroop? = null,
    val marchSlots: Int? = null,
    val marchSize: Long? = null,
    val singleMarchSizeVsPlayer: Long? = null,
    val marchSizeVsCreatures: Long? = null,
    val marchSizeVsSop: Long? = null,
    val marchSizeReinforcingSop: Long? = null,
    val marchSizeReinforcingOwnSop: Long? = null,
    val marchSizeVsPlayerOwnedSop: Long? = null,
    val marchSizeVsStrategicTerrain: Long? = null,
    val percentMaxMarchSize: Double? = null,
    val rallyCapacity: Long? = null,
    val reinforcementCapacity: Long? = null,
    val troopAttack: Double? = null,
    val troopDefense: Double? = null,
    val troopHealth: Double? = null,
    val troopAttackVsPlayer: Double? = null,
    val troopDefenseVsPlayer: Double? = null,
    val troopHealthVsPlayer: Double? = null,
    val attackVsInfantry: Double? = null,
    val attackVsRanged: Double? = null,
    val attackVsCavalry: Double? = null,
    val attackVsSiege: Double? = null,
    val defenseVsInfantry: Double? = null,
    val defenseVsRanged: Double? = null,
    val defenseVsCavalry: Double? = null,
    val defenseVsSiege: Double? = null,
    val marchingAttackVsPlayer: Double? = null,
    val marchingDefenseVsPlayer: Double? = null,
    val marchingHealthVsPlayer: Double? = null,
    val defenseVsPlayerAtSop: Double? = null,
    val healthVsPlayerAtSop: Double? = null,
    val defenderAttack: Double? = null,
    val defenderDefense: Double? = null,
    val defenderHealth: Double? = null,
    val attackVsPlayerAtSop: Double? = null,
    val marchingAttackVsPlayerAtSop: Double? = null,
    val marchingDefenseVsPlayerAtSop: Double? = null,
    val marchingHealthVsPlayerAtSop: Double? = null,
    val rallyAttack: Double? = null,
    val rallyDefense: Double? = null,
    val rallyHealth: Double? = null,
    val attackVsStrategicTerrain: Double? = null,
    val defenseVsStrategicTerrain: Double? = null,
    val healthVsStrategicTerrain: Double? = null,
    val healthVsInfantry: Double? = null,
    val healthVsRanged: Double? = null,
    val healthVsCavalry: Double? = null,
    val healthVsSiege: Double? = null,
    val defBaseAttack: Double? = null,
    val defBaseDefense: Double? = null,
    val defBaseHealth: Double? = null,
    val defAttackVsPlayer: Double? = null,
    val defDefenseVsPlayer: Double? = null,
    val defHealthVsPlayer: Double? = null,
    val sopDefenderAttack: Double? = null,
    val sopDefenderDefense: Double? = null,
    val sopDefenderHealth: Double? = null,
    val enemyAttackReduction: Double? = null,
    val enemyDefenseReduction: Double? = null,
    val enemyHealthReduction: Double? = null,
    val dragonLevel: Int? = null,
    val dragonAttack: Double? = null,
    val dragonDefense: Double? = null,
    val dragonHealth: Double? = null,
    val dragonAttackVsPlayer: Double? = null,
    val dragonDefenseVsPlayer: Double? = null,
    val dragonHealthVsPlayer: Double? = null,
    val dragonMarchingAttackVsPlayer: Double? = null,
    val dragonMarchingDefenseVsPlayer: Double? = null,
    val dragonMarchingHealthVsPlayer: Double? = null,
    val dragonAttackVsPlayerAtSop: Double? = null,
    val dragonDefenseVsPlayerAtSop: Double? = null,
    val dragonHealthVsPlayerAtSop: Double? = null,
    val dragonDefenderAttack: Double? = null,
    val dragonDefenderDefense: Double? = null,
    val dragonDefenderHealth: Double? = null,
    val dragonSopDefenderAttack: Double? = null,
    val dragonSopDefenderDefense: Double? = null,
    val dragonSopDefenderHealth: Double? = null,
    val fieldsExtractedCount: Int = 0
)

enum class ActivityCheckStatus(val displayName: String) {
    OPEN("Open"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String?): ActivityCheckStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

data class ActivityTimeSlot(
    val emoji: String,
    val label: String,
    val isUnavailableSlot: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class ActivityCheck(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val title: String = "",
    val notes: String = "",
    val channelId: String = "",
    val messageId: String = "",
    val slotEmojis: List<String> = emptyList(),
    val slotLabels: List<String> = emptyList(),
    val slotCheckIns: Map<String, List<String>> = emptyMap(),
    val totalUniqueResponders: Int = 0,
    val status: String = ActivityCheckStatus.OPEN.name,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastSyncedAt: Timestamp? = null
) {
    fun statusEnum(): ActivityCheckStatus = ActivityCheckStatus.fromRaw(status)

    fun checkInsForSlot(index: Int): List<String> =
        slotCheckIns[index.toString()].orEmpty()
}

@Keep
@IgnoreExtraProperties
data class TeamDiscordBotConfig(
    @DocumentId val id: String = "default",
    val teamId: String = "",
    val channelId: String = "",
    val defaultTitle: String = "",
    val postMessage: String = "",
    val slotEmojis: List<String> = emptyList(),
    val slotLabels: List<String> = emptyList(),
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSlots(): List<ActivityTimeSlot> =
        slotEmojis.indices.map { idx ->
            val emoji = slotEmojis[idx]
            ActivityTimeSlot(
                emoji = emoji,
                label = slotLabels.getOrElse(idx) { "Slot ${idx + 1}" },
                isUnavailableSlot = emoji == "❌"
            )
        }
}


