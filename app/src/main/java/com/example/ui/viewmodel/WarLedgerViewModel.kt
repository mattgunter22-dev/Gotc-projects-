package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DiscordActivityBotService
import com.example.data.ScreenshotScannerService
import com.example.data.TranslatedDiscordPost
import com.example.data.TranslationService
import com.example.data.UserPreferencesStore
import com.example.data.WarLedgerRepository
import com.example.ui.i18n.AppLanguage
import com.example.domain.GotBattleEngine
import com.example.domain.TextStatParser
import com.example.model.AccessAccount
import com.example.model.AccessStatus
import com.example.model.ActivityCheck
import com.example.model.ActivityCheckStatus
import com.example.model.ActivityTimeSlot
import com.example.model.EnemyTroopTarget
import com.example.model.ExtendedCombatKeys
import com.example.model.InviteType
import com.example.model.MainTroop
import com.example.model.MissionMode
import com.example.model.ParsedStatDraft
import com.example.model.PlayerStatProfile
import com.example.model.RosterSortOption
import com.example.model.StatHistoryEntry
import com.example.model.StatScreenshotArea
import com.example.model.Team
import com.example.model.TeamDiscordBotConfig
import com.example.model.UserAccessRecord
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "WarLedgerVM"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val message: String) : ScanUiState
    data class Success(val summary: String) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface AccessGateState {
    data object Loading : AccessGateState
    data object NeedsUnlock : AccessGateState
    data class Active(val access: UserAccessRecord?, val isAdmin: Boolean) : AccessGateState
    data class Suspended(val reason: String, val isMainCascade: Boolean) : AccessGateState
    data class Revoked(val reason: String, val isMainCascade: Boolean) : AccessGateState
}

data class StatFormState(
    val editingMemberId: String? = null,
    val existingOwnerUid: String = "",
    val playerName: String = "",
    val allegianceTag: String = "",
    val keepLevel: String = "35",
    val accountPower: String = "",
    val mainTroop: MainTroop = MainTroop.RANGED,
    val troopTier: Int = 10,
    val loadoutNote: String = "",

    // Section 1: March, Rally & Reinforcement Capacities
    val marchSlots: String = "4",
    val marchSize: String = "",
    val singleMarchSizeVsPlayer: String = "",
    val marchSizeVsCreatures: String = "",
    val marchSizeVsSop: String = "",
    val marchSizeReinforcingSop: String = "",
    val marchSizeReinforcingOwnSop: String = "",
    val marchSizeVsPlayerOwnedSop: String = "",
    val marchSizeVsStrategicTerrain: String = "",
    val percentMaxMarchSize: String = "",
    val rallyCapacity: String = "",
    val reinforcementCapacity: String = "",

    // Section 2: Main Troop Base & vs. Player Combat (%)
    val troopAttack: String = "",
    val troopDefense: String = "",
    val troopHealth: String = "",
    val troopAttackVsPlayer: String = "",
    val troopDefenseVsPlayer: String = "",
    val troopHealthVsPlayer: String = "",
    val attackVsInfantry: String = "",
    val attackVsRanged: String = "",
    val attackVsCavalry: String = "",
    val attackVsSiege: String = "",
    val defenseVsInfantry: String = "",
    val defenseVsRanged: String = "",
    val defenseVsCavalry: String = "",
    val defenseVsSiege: String = "",

    // Section 3: Attack While Marching vs. Player at SoP & Legacy Marching (%)
    val marchingAttackVsPlayer: String = "",
    val marchingDefenseVsPlayer: String = "",
    val marchingHealthVsPlayer: String = "",

    // Section 4: Defense vs. Player at SoP & Defender Stats (%)
    val defenseVsPlayerAtSop: String = "",
    val healthVsPlayerAtSop: String = "",
    val defenderAttack: String = "",
    val defenderDefense: String = "",
    val defenderHealth: String = "",

    // Section 5: Extended GoT:C Combat Stats (Attack, Defense, Health — NO Creature Combat)
    val attackVsPlayerAtSop: String = "",
    val marchingAttackVsPlayerAtSop: String = "",
    val marchingDefenseVsPlayerAtSop: String = "",
    val marchingHealthVsPlayerAtSop: String = "",
    val rallyAttack: String = "",
    val rallyDefense: String = "",
    val rallyHealth: String = "",
    val attackVsStrategicTerrain: String = "",
    val defenseVsStrategicTerrain: String = "",
    val healthVsStrategicTerrain: String = "",
    val healthVsInfantry: String = "",
    val healthVsRanged: String = "",
    val healthVsCavalry: String = "",
    val healthVsSiege: String = "",
    val defBaseAttack: String = "",
    val defBaseDefense: String = "",
    val defBaseHealth: String = "",
    val defAttackVsPlayer: String = "",
    val defDefenseVsPlayer: String = "",
    val defHealthVsPlayer: String = "",
    val sopDefenderAttack: String = "",
    val sopDefenderDefense: String = "",
    val sopDefenderHealth: String = "",
    val enemyAttackReduction: String = "",
    val enemyDefenseReduction: String = "",
    val enemyHealthReduction: String = "",

    // Dragon Level & Conditional PvP Flags (Rule 1: Lv 42+ & Dragon Gear, Rule 2: Track Growth; else 1-line N/A)
    val dragonLevel: String = "",
    val hasDragonGear: Boolean = false,
    val trackDragonGrowth: Boolean = false,

    // Area 2: Dragon PvP Attack Stats (%)
    val dragonAttack: String = "",
    val dragonDefense: String = "",
    val dragonHealth: String = "",
    val dragonAttackVsPlayer: String = "",
    val dragonDefenseVsPlayer: String = "",
    val dragonHealthVsPlayer: String = "",
    val dragonMarchingAttackVsPlayer: String = "",
    val dragonMarchingDefenseVsPlayer: String = "",
    val dragonMarchingHealthVsPlayer: String = "",
    val dragonAttackVsPlayerAtSop: String = "",
    val dragonDefenseVsPlayerAtSop: String = "",
    val dragonHealthVsPlayerAtSop: String = "",

    // Area 3: Dragon PvP Defense Stats (%)
    val dragonDefenderAttack: String = "",
    val dragonDefenderDefense: String = "",
    val dragonDefenderHealth: String = "",
    val dragonSopDefenderAttack: String = "",
    val dragonSopDefenderDefense: String = "",
    val dragonSopDefenderHealth: String = "",

    // Required 3 screenshots per area (Capacities, Attack, Defense = 9 total)
    val capacityScreenshots: List<Uri?> = listOf(null, null, null),
    val attackScreenshots: List<Uri?> = listOf(null, null, null),
    val defenseScreenshots: List<Uri?> = listOf(null, null, null)
) {
    val parsedDragonLevel: Int get() = parseInt(dragonLevel, 0).coerceIn(0, 100)
    val isDragonCombatActive: Boolean get() = parsedDragonLevel > 41 && hasDragonGear
    val shouldShowDragonStats: Boolean get() = isDragonCombatActive || trackDragonGrowth

    val capacitySsCount: Int get() = capacityScreenshots.count { it != null }
    val attackSsCount: Int get() = attackScreenshots.count { it != null }
    val defenseSsCount: Int get() = defenseScreenshots.count { it != null }
    val totalScreenshotsAttached: Int get() = capacitySsCount + attackSsCount + defenseSsCount
    val hasAllRequiredScreenshots: Boolean get() = capacitySsCount == 3 && attackSsCount == 3 && defenseSsCount == 3

    fun screenshotsFor(area: StatScreenshotArea): List<Uri?> = when (area) {
        StatScreenshotArea.CAPACITIES -> capacityScreenshots
        StatScreenshotArea.ATTACK -> attackScreenshots
        StatScreenshotArea.DEFENSE -> defenseScreenshots
    }

    fun withScreenshotsFor(area: StatScreenshotArea, slots: List<Uri?>): StatFormState {
        val normalized = List(3) { idx -> slots.getOrNull(idx) }
        return when (area) {
            StatScreenshotArea.CAPACITIES -> copy(capacityScreenshots = normalized)
            StatScreenshotArea.ATTACK -> copy(attackScreenshots = normalized)
            StatScreenshotArea.DEFENSE -> copy(defenseScreenshots = normalized)
        }
    }

    fun toProfile(teamId: String): PlayerStatProfile {
        val raw = PlayerStatProfile(
            id = editingMemberId.orEmpty(),
            teamId = teamId,
            ownerUid = existingOwnerUid,
            playerName = playerName.trim(),
            allegianceTag = allegianceTag.trim().removeSurrounding("[", "]").uppercase(),
            keepLevel = parseInt(keepLevel, 30).coerceIn(1, 60),
            accountPower = parseLong(accountPower, 0L),
            mainTroop = mainTroop.name,
            troopTier = troopTier.coerceIn(1, 15),
            loadoutNote = loadoutNote.trim(),
            marchSlots = parseInt(marchSlots, 0).coerceIn(0, 20),
            marchSize = parseLong(marchSize, 0L),
            singleMarchSizeVsPlayer = parseLong(singleMarchSizeVsPlayer, 0L),
            marchSizeVsCreatures = parseLong(marchSizeVsCreatures, 0L),
            marchSizeVsSop = parseLong(marchSizeVsSop, 0L),
            marchSizeReinforcingSop = parseLong(marchSizeReinforcingSop, 0L),
            marchSizeReinforcingOwnSop = parseLong(marchSizeReinforcingOwnSop, 0L),
            marchSizeVsPlayerOwnedSop = parseLong(marchSizeVsPlayerOwnedSop, 0L),
            marchSizeVsStrategicTerrain = parseLong(marchSizeVsStrategicTerrain, 0L),
            percentMaxMarchSize = parseDouble(percentMaxMarchSize, 0.0),
            rallyCapacity = parseLong(rallyCapacity, 0L),
            reinforcementCapacity = parseLong(reinforcementCapacity, 0L),
            troopAttack = parseDouble(troopAttack, 0.0),
            troopDefense = parseDouble(troopDefense, 0.0),
            troopHealth = parseDouble(troopHealth, 0.0),
            troopAttackVsPlayer = parseDouble(troopAttackVsPlayer, 0.0),
            troopDefenseVsPlayer = parseDouble(troopDefenseVsPlayer, 0.0),
            troopHealthVsPlayer = parseDouble(troopHealthVsPlayer, 0.0),
            attackVsInfantry = parseDouble(attackVsInfantry, 0.0),
            attackVsRanged = parseDouble(attackVsRanged, 0.0),
            attackVsCavalry = parseDouble(attackVsCavalry, 0.0),
            attackVsSiege = parseDouble(attackVsSiege, 0.0),
            defenseVsInfantry = parseDouble(defenseVsInfantry, 0.0),
            defenseVsRanged = parseDouble(defenseVsRanged, 0.0),
            defenseVsCavalry = parseDouble(defenseVsCavalry, 0.0),
            defenseVsSiege = parseDouble(defenseVsSiege, 0.0),
            marchingAttackVsPlayer = parseDouble(marchingAttackVsPlayer, 0.0),
            marchingDefenseVsPlayer = parseDouble(marchingDefenseVsPlayer, 0.0),
            marchingHealthVsPlayer = parseDouble(marchingHealthVsPlayer, 0.0),
            defenseVsPlayerAtSop = parseDouble(defenseVsPlayerAtSop, 0.0),
            healthVsPlayerAtSop = parseDouble(healthVsPlayerAtSop, 0.0),
            defenderAttack = parseDouble(defenderAttack, 0.0),
            defenderDefense = parseDouble(defenderDefense, 0.0),
            defenderHealth = parseDouble(defenderHealth, 0.0),
            extendedCombat = buildMap {
                fun putIfPos(key: String, rawStr: String) {
                    val v = parseDouble(rawStr, 0.0)
                    if (v > 0.0) put(key, v)
                }
                putIfPos(ExtendedCombatKeys.ATTACK_VS_PLAYER_AT_SOP, attackVsPlayerAtSop)
                putIfPos(ExtendedCombatKeys.MARCHING_ATTACK_VS_PLAYER_AT_SOP, marchingAttackVsPlayerAtSop)
                putIfPos(ExtendedCombatKeys.MARCHING_DEFENSE_VS_PLAYER_AT_SOP, marchingDefenseVsPlayerAtSop)
                putIfPos(ExtendedCombatKeys.MARCHING_HEALTH_VS_PLAYER_AT_SOP, marchingHealthVsPlayerAtSop)
                putIfPos(ExtendedCombatKeys.RALLY_ATTACK, rallyAttack)
                putIfPos(ExtendedCombatKeys.RALLY_DEFENSE, rallyDefense)
                putIfPos(ExtendedCombatKeys.RALLY_HEALTH, rallyHealth)
                putIfPos(ExtendedCombatKeys.ATTACK_VS_STRATEGIC_TERRAIN, attackVsStrategicTerrain)
                putIfPos(ExtendedCombatKeys.DEFENSE_VS_STRATEGIC_TERRAIN, defenseVsStrategicTerrain)
                putIfPos(ExtendedCombatKeys.HEALTH_VS_STRATEGIC_TERRAIN, healthVsStrategicTerrain)
                putIfPos(ExtendedCombatKeys.HEALTH_VS_INFANTRY, healthVsInfantry)
                putIfPos(ExtendedCombatKeys.HEALTH_VS_RANGED, healthVsRanged)
                putIfPos(ExtendedCombatKeys.HEALTH_VS_CAVALRY, healthVsCavalry)
                putIfPos(ExtendedCombatKeys.HEALTH_VS_SIEGE, healthVsSiege)
                putIfPos(ExtendedCombatKeys.DEF_BASE_ATTACK, defBaseAttack)
                putIfPos(ExtendedCombatKeys.DEF_BASE_DEFENSE, defBaseDefense)
                putIfPos(ExtendedCombatKeys.DEF_BASE_HEALTH, defBaseHealth)
                putIfPos(ExtendedCombatKeys.DEF_ATTACK_VS_PLAYER, defAttackVsPlayer)
                putIfPos(ExtendedCombatKeys.DEF_DEFENSE_VS_PLAYER, defDefenseVsPlayer)
                putIfPos(ExtendedCombatKeys.DEF_HEALTH_VS_PLAYER, defHealthVsPlayer)
                putIfPos(ExtendedCombatKeys.SOP_DEFENDER_ATTACK, sopDefenderAttack)
                putIfPos(ExtendedCombatKeys.SOP_DEFENDER_DEFENSE, sopDefenderDefense)
                putIfPos(ExtendedCombatKeys.SOP_DEFENDER_HEALTH, sopDefenderHealth)
                putIfPos(ExtendedCombatKeys.ENEMY_ATTACK_REDUCTION, enemyAttackReduction)
                putIfPos(ExtendedCombatKeys.ENEMY_DEFENSE_REDUCTION, enemyDefenseReduction)
                putIfPos(ExtendedCombatKeys.ENEMY_HEALTH_REDUCTION, enemyHealthReduction)

                val dLvl = parsedDragonLevel
                if (dLvl > 0) put(ExtendedCombatKeys.DRAGON_LEVEL, dLvl.toDouble())
                if (hasDragonGear) put(ExtendedCombatKeys.HAS_DRAGON_GEAR, 1.0)
                if (trackDragonGrowth) put(ExtendedCombatKeys.TRACK_DRAGON_GROWTH, 1.0)
                if (shouldShowDragonStats) {
                    putIfPos(ExtendedCombatKeys.DRAGON_ATTACK, dragonAttack)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENSE, dragonDefense)
                    putIfPos(ExtendedCombatKeys.DRAGON_HEALTH, dragonHealth)
                    putIfPos(ExtendedCombatKeys.DRAGON_ATTACK_VS_PLAYER, dragonAttackVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENSE_VS_PLAYER, dragonDefenseVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_HEALTH_VS_PLAYER, dragonHealthVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_MARCHING_ATTACK_VS_PLAYER, dragonMarchingAttackVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_MARCHING_DEFENSE_VS_PLAYER, dragonMarchingDefenseVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_MARCHING_HEALTH_VS_PLAYER, dragonMarchingHealthVsPlayer)
                    putIfPos(ExtendedCombatKeys.DRAGON_ATTACK_VS_PLAYER_AT_SOP, dragonAttackVsPlayerAtSop)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENSE_VS_PLAYER_AT_SOP, dragonDefenseVsPlayerAtSop)
                    putIfPos(ExtendedCombatKeys.DRAGON_HEALTH_VS_PLAYER_AT_SOP, dragonHealthVsPlayerAtSop)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENDER_ATTACK, dragonDefenderAttack)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENDER_DEFENSE, dragonDefenderDefense)
                    putIfPos(ExtendedCombatKeys.DRAGON_DEFENDER_HEALTH, dragonDefenderHealth)
                    putIfPos(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_ATTACK, dragonSopDefenderAttack)
                    putIfPos(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_DEFENSE, dragonSopDefenderDefense)
                    putIfPos(ExtendedCombatKeys.DRAGON_SOP_DEFENDER_HEALTH, dragonSopDefenderHealth)
                }
            }
        )
        return GotBattleEngine.enrichProfile(raw)
    }

    fun applyParsedDraft(draft: ParsedStatDraft): StatFormState = copy(
        playerName = draft.playerName ?: playerName,
        allegianceTag = draft.allegianceTag ?: allegianceTag,
        keepLevel = draft.keepLevel?.toString() ?: keepLevel,
        accountPower = draft.accountPower?.toString() ?: accountPower,
        mainTroop = draft.detectedTroop ?: mainTroop,
        marchSlots = draft.marchSlots?.toString() ?: marchSlots,
        marchSize = draft.marchSize?.toString() ?: marchSize,
        singleMarchSizeVsPlayer = draft.singleMarchSizeVsPlayer?.toString() ?: singleMarchSizeVsPlayer,
        marchSizeVsCreatures = draft.marchSizeVsCreatures?.toString() ?: marchSizeVsCreatures,
        marchSizeVsSop = draft.marchSizeVsSop?.toString() ?: marchSizeVsSop,
        marchSizeReinforcingSop = draft.marchSizeReinforcingSop?.toString() ?: marchSizeReinforcingSop,
        marchSizeReinforcingOwnSop = draft.marchSizeReinforcingOwnSop?.toString() ?: marchSizeReinforcingOwnSop,
        marchSizeVsPlayerOwnedSop = draft.marchSizeVsPlayerOwnedSop?.toString() ?: marchSizeVsPlayerOwnedSop,
        marchSizeVsStrategicTerrain = draft.marchSizeVsStrategicTerrain?.toString() ?: marchSizeVsStrategicTerrain,
        percentMaxMarchSize = draft.percentMaxMarchSize?.let(::fmtDecimal) ?: percentMaxMarchSize,
        rallyCapacity = draft.rallyCapacity?.toString() ?: rallyCapacity,
        reinforcementCapacity = draft.reinforcementCapacity?.toString() ?: reinforcementCapacity,
        troopAttack = draft.troopAttack?.let(::fmtDecimal) ?: troopAttack,
        troopDefense = draft.troopDefense?.let(::fmtDecimal) ?: troopDefense,
        troopHealth = draft.troopHealth?.let(::fmtDecimal) ?: troopHealth,
        troopAttackVsPlayer = draft.troopAttackVsPlayer?.let(::fmtDecimal) ?: troopAttackVsPlayer,
        troopDefenseVsPlayer = draft.troopDefenseVsPlayer?.let(::fmtDecimal) ?: troopDefenseVsPlayer,
        troopHealthVsPlayer = draft.troopHealthVsPlayer?.let(::fmtDecimal) ?: troopHealthVsPlayer,
        attackVsInfantry = draft.attackVsInfantry?.let(::fmtDecimal) ?: attackVsInfantry,
        attackVsRanged = draft.attackVsRanged?.let(::fmtDecimal) ?: attackVsRanged,
        attackVsCavalry = draft.attackVsCavalry?.let(::fmtDecimal) ?: attackVsCavalry,
        attackVsSiege = draft.attackVsSiege?.let(::fmtDecimal) ?: attackVsSiege,
        defenseVsInfantry = draft.defenseVsInfantry?.let(::fmtDecimal) ?: defenseVsInfantry,
        defenseVsRanged = draft.defenseVsRanged?.let(::fmtDecimal) ?: defenseVsRanged,
        defenseVsCavalry = draft.defenseVsCavalry?.let(::fmtDecimal) ?: defenseVsCavalry,
        defenseVsSiege = draft.defenseVsSiege?.let(::fmtDecimal) ?: defenseVsSiege,
        marchingAttackVsPlayer = draft.marchingAttackVsPlayer?.let(::fmtDecimal) ?: marchingAttackVsPlayer,
        marchingDefenseVsPlayer = draft.marchingDefenseVsPlayer?.let(::fmtDecimal) ?: marchingDefenseVsPlayer,
        marchingHealthVsPlayer = draft.marchingHealthVsPlayer?.let(::fmtDecimal) ?: marchingHealthVsPlayer,
        defenseVsPlayerAtSop = draft.defenseVsPlayerAtSop?.let(::fmtDecimal) ?: defenseVsPlayerAtSop,
        healthVsPlayerAtSop = draft.healthVsPlayerAtSop?.let(::fmtDecimal) ?: healthVsPlayerAtSop,
        defenderAttack = draft.defenderAttack?.let(::fmtDecimal) ?: defenderAttack,
        defenderDefense = draft.defenderDefense?.let(::fmtDecimal) ?: defenderDefense,
        defenderHealth = draft.defenderHealth?.let(::fmtDecimal) ?: defenderHealth,
        attackVsPlayerAtSop = draft.attackVsPlayerAtSop?.let(::fmtDecimal) ?: attackVsPlayerAtSop,
        marchingAttackVsPlayerAtSop = draft.marchingAttackVsPlayerAtSop?.let(::fmtDecimal) ?: marchingAttackVsPlayerAtSop,
        marchingDefenseVsPlayerAtSop = draft.marchingDefenseVsPlayerAtSop?.let(::fmtDecimal) ?: marchingDefenseVsPlayerAtSop,
        marchingHealthVsPlayerAtSop = draft.marchingHealthVsPlayerAtSop?.let(::fmtDecimal) ?: marchingHealthVsPlayerAtSop,
        rallyAttack = draft.rallyAttack?.let(::fmtDecimal) ?: rallyAttack,
        rallyDefense = draft.rallyDefense?.let(::fmtDecimal) ?: rallyDefense,
        rallyHealth = draft.rallyHealth?.let(::fmtDecimal) ?: rallyHealth,
        attackVsStrategicTerrain = draft.attackVsStrategicTerrain?.let(::fmtDecimal) ?: attackVsStrategicTerrain,
        defenseVsStrategicTerrain = draft.defenseVsStrategicTerrain?.let(::fmtDecimal) ?: defenseVsStrategicTerrain,
        healthVsStrategicTerrain = draft.healthVsStrategicTerrain?.let(::fmtDecimal) ?: healthVsStrategicTerrain,
        healthVsInfantry = draft.healthVsInfantry?.let(::fmtDecimal) ?: healthVsInfantry,
        healthVsRanged = draft.healthVsRanged?.let(::fmtDecimal) ?: healthVsRanged,
        healthVsCavalry = draft.healthVsCavalry?.let(::fmtDecimal) ?: healthVsCavalry,
        healthVsSiege = draft.healthVsSiege?.let(::fmtDecimal) ?: healthVsSiege,
        defBaseAttack = draft.defBaseAttack?.let(::fmtDecimal) ?: defBaseAttack,
        defBaseDefense = draft.defBaseDefense?.let(::fmtDecimal) ?: defBaseDefense,
        defBaseHealth = draft.defBaseHealth?.let(::fmtDecimal) ?: defBaseHealth,
        defAttackVsPlayer = draft.defAttackVsPlayer?.let(::fmtDecimal) ?: defAttackVsPlayer,
        defDefenseVsPlayer = draft.defDefenseVsPlayer?.let(::fmtDecimal) ?: defDefenseVsPlayer,
        defHealthVsPlayer = draft.defHealthVsPlayer?.let(::fmtDecimal) ?: defHealthVsPlayer,
        sopDefenderAttack = draft.sopDefenderAttack?.let(::fmtDecimal) ?: sopDefenderAttack,
        sopDefenderDefense = draft.sopDefenderDefense?.let(::fmtDecimal) ?: sopDefenderDefense,
        sopDefenderHealth = draft.sopDefenderHealth?.let(::fmtDecimal) ?: sopDefenderHealth,
        enemyAttackReduction = draft.enemyAttackReduction?.let(::fmtDecimal) ?: enemyAttackReduction,
        enemyDefenseReduction = draft.enemyDefenseReduction?.let(::fmtDecimal) ?: enemyDefenseReduction,
        enemyHealthReduction = draft.enemyHealthReduction?.let(::fmtDecimal) ?: enemyHealthReduction,
        dragonLevel = draft.dragonLevel?.toString() ?: dragonLevel,
        dragonAttack = draft.dragonAttack?.let(::fmtDecimal) ?: dragonAttack,
        dragonDefense = draft.dragonDefense?.let(::fmtDecimal) ?: dragonDefense,
        dragonHealth = draft.dragonHealth?.let(::fmtDecimal) ?: dragonHealth,
        dragonAttackVsPlayer = draft.dragonAttackVsPlayer?.let(::fmtDecimal) ?: dragonAttackVsPlayer,
        dragonDefenseVsPlayer = draft.dragonDefenseVsPlayer?.let(::fmtDecimal) ?: dragonDefenseVsPlayer,
        dragonHealthVsPlayer = draft.dragonHealthVsPlayer?.let(::fmtDecimal) ?: dragonHealthVsPlayer,
        dragonMarchingAttackVsPlayer = draft.dragonMarchingAttackVsPlayer?.let(::fmtDecimal) ?: dragonMarchingAttackVsPlayer,
        dragonMarchingDefenseVsPlayer = draft.dragonMarchingDefenseVsPlayer?.let(::fmtDecimal) ?: dragonMarchingDefenseVsPlayer,
        dragonMarchingHealthVsPlayer = draft.dragonMarchingHealthVsPlayer?.let(::fmtDecimal) ?: dragonMarchingHealthVsPlayer,
        dragonAttackVsPlayerAtSop = draft.dragonAttackVsPlayerAtSop?.let(::fmtDecimal) ?: dragonAttackVsPlayerAtSop,
        dragonDefenseVsPlayerAtSop = draft.dragonDefenseVsPlayerAtSop?.let(::fmtDecimal) ?: dragonDefenseVsPlayerAtSop,
        dragonHealthVsPlayerAtSop = draft.dragonHealthVsPlayerAtSop?.let(::fmtDecimal) ?: dragonHealthVsPlayerAtSop,
        dragonDefenderAttack = draft.dragonDefenderAttack?.let(::fmtDecimal) ?: dragonDefenderAttack,
        dragonDefenderDefense = draft.dragonDefenderDefense?.let(::fmtDecimal) ?: dragonDefenderDefense,
        dragonDefenderHealth = draft.dragonDefenderHealth?.let(::fmtDecimal) ?: dragonDefenderHealth,
        dragonSopDefenderAttack = draft.dragonSopDefenderAttack?.let(::fmtDecimal) ?: dragonSopDefenderAttack,
        dragonSopDefenderDefense = draft.dragonSopDefenderDefense?.let(::fmtDecimal) ?: dragonSopDefenderDefense,
        dragonSopDefenderHealth = draft.dragonSopDefenderHealth?.let(::fmtDecimal) ?: dragonSopDefenderHealth
    )

    companion object {
        fun fromProfile(p: PlayerStatProfile): StatFormState = StatFormState(
            editingMemberId = p.id.takeIf { it.isNotBlank() },
            existingOwnerUid = p.ownerUid,
            playerName = p.playerName,
            allegianceTag = p.allegianceTag,
            keepLevel = p.keepLevel.toString(),
            accountPower = if (p.accountPower > 0L) p.accountPower.toString() else "",
            mainTroop = p.troopEnum(),
            troopTier = p.troopTier,
            loadoutNote = p.loadoutNote,
            marchSlots = p.marchSlots.toString(),
            marchSize = nonZeroLong(p.marchSize),
            singleMarchSizeVsPlayer = nonZeroLong(p.singleMarchSizeVsPlayer),
            marchSizeVsCreatures = nonZeroLong(p.marchSizeVsCreatures),
            marchSizeVsSop = nonZeroLong(p.marchSizeVsSop),
            marchSizeReinforcingSop = nonZeroLong(p.marchSizeReinforcingSop),
            marchSizeReinforcingOwnSop = nonZeroLong(p.marchSizeReinforcingOwnSop),
            marchSizeVsPlayerOwnedSop = nonZeroLong(p.marchSizeVsPlayerOwnedSop),
            marchSizeVsStrategicTerrain = nonZeroLong(p.marchSizeVsStrategicTerrain),
            percentMaxMarchSize = nonZeroDouble(p.percentMaxMarchSize),
            rallyCapacity = nonZeroLong(p.rallyCapacity),
            reinforcementCapacity = nonZeroLong(p.reinforcementCapacity),
            troopAttack = nonZeroDouble(p.troopAttack),
            troopDefense = nonZeroDouble(p.troopDefense),
            troopHealth = nonZeroDouble(p.troopHealth),
            troopAttackVsPlayer = nonZeroDouble(p.troopAttackVsPlayer),
            troopDefenseVsPlayer = nonZeroDouble(p.troopDefenseVsPlayer),
            troopHealthVsPlayer = nonZeroDouble(p.troopHealthVsPlayer),
            attackVsInfantry = nonZeroDouble(p.attackVsInfantry),
            attackVsRanged = nonZeroDouble(p.attackVsRanged),
            attackVsCavalry = nonZeroDouble(p.attackVsCavalry),
            attackVsSiege = nonZeroDouble(p.attackVsSiege),
            defenseVsInfantry = nonZeroDouble(p.defenseVsInfantry),
            defenseVsRanged = nonZeroDouble(p.defenseVsRanged),
            defenseVsCavalry = nonZeroDouble(p.defenseVsCavalry),
            defenseVsSiege = nonZeroDouble(p.defenseVsSiege),
            marchingAttackVsPlayer = nonZeroDouble(p.marchingAttackVsPlayer),
            marchingDefenseVsPlayer = nonZeroDouble(p.marchingDefenseVsPlayer),
            marchingHealthVsPlayer = nonZeroDouble(p.marchingHealthVsPlayer),
            defenseVsPlayerAtSop = nonZeroDouble(p.defenseVsPlayerAtSop),
            healthVsPlayerAtSop = nonZeroDouble(p.healthVsPlayerAtSop),
            defenderAttack = nonZeroDouble(p.defenderAttack),
            defenderDefense = nonZeroDouble(p.defenderDefense),
            defenderHealth = nonZeroDouble(p.defenderHealth),
            attackVsPlayerAtSop = nonZeroDouble(p.attackVsPlayerAtSop),
            marchingAttackVsPlayerAtSop = nonZeroDouble(p.marchingAttackVsPlayerAtSop),
            marchingDefenseVsPlayerAtSop = nonZeroDouble(p.marchingDefenseVsPlayerAtSop),
            marchingHealthVsPlayerAtSop = nonZeroDouble(p.marchingHealthVsPlayerAtSop),
            rallyAttack = nonZeroDouble(p.rallyAttack),
            rallyDefense = nonZeroDouble(p.rallyDefense),
            rallyHealth = nonZeroDouble(p.rallyHealth),
            attackVsStrategicTerrain = nonZeroDouble(p.attackVsStrategicTerrain),
            defenseVsStrategicTerrain = nonZeroDouble(p.defenseVsStrategicTerrain),
            healthVsStrategicTerrain = nonZeroDouble(p.healthVsStrategicTerrain),
            healthVsInfantry = nonZeroDouble(p.healthVsInfantry),
            healthVsRanged = nonZeroDouble(p.healthVsRanged),
            healthVsCavalry = nonZeroDouble(p.healthVsCavalry),
            healthVsSiege = nonZeroDouble(p.healthVsSiege),
            defBaseAttack = nonZeroDouble(p.defBaseAttack),
            defBaseDefense = nonZeroDouble(p.defBaseDefense),
            defBaseHealth = nonZeroDouble(p.defBaseHealth),
            defAttackVsPlayer = nonZeroDouble(p.defAttackVsPlayer),
            defDefenseVsPlayer = nonZeroDouble(p.defDefenseVsPlayer),
            defHealthVsPlayer = nonZeroDouble(p.defHealthVsPlayer),
            sopDefenderAttack = nonZeroDouble(p.sopDefenderAttack),
            sopDefenderDefense = nonZeroDouble(p.sopDefenderDefense),
            sopDefenderHealth = nonZeroDouble(p.sopDefenderHealth),
            enemyAttackReduction = nonZeroDouble(p.enemyAttackReduction),
            enemyDefenseReduction = nonZeroDouble(p.enemyDefenseReduction),
            enemyHealthReduction = nonZeroDouble(p.enemyHealthReduction),
            dragonLevel = if (p.dragonLevel > 0) p.dragonLevel.toString() else "",
            hasDragonGear = p.hasDragonGear,
            trackDragonGrowth = p.trackDragonGrowth,
            dragonAttack = nonZeroDouble(p.dragonAttack),
            dragonDefense = nonZeroDouble(p.dragonDefense),
            dragonHealth = nonZeroDouble(p.dragonHealth),
            dragonAttackVsPlayer = nonZeroDouble(p.dragonAttackVsPlayer),
            dragonDefenseVsPlayer = nonZeroDouble(p.dragonDefenseVsPlayer),
            dragonHealthVsPlayer = nonZeroDouble(p.dragonHealthVsPlayer),
            dragonMarchingAttackVsPlayer = nonZeroDouble(p.dragonMarchingAttackVsPlayer),
            dragonMarchingDefenseVsPlayer = nonZeroDouble(p.dragonMarchingDefenseVsPlayer),
            dragonMarchingHealthVsPlayer = nonZeroDouble(p.dragonMarchingHealthVsPlayer),
            dragonAttackVsPlayerAtSop = nonZeroDouble(p.dragonAttackVsPlayerAtSop),
            dragonDefenseVsPlayerAtSop = nonZeroDouble(p.dragonDefenseVsPlayerAtSop),
            dragonHealthVsPlayerAtSop = nonZeroDouble(p.dragonHealthVsPlayerAtSop),
            dragonDefenderAttack = nonZeroDouble(p.dragonDefenderAttack),
            dragonDefenderDefense = nonZeroDouble(p.dragonDefenderDefense),
            dragonDefenderHealth = nonZeroDouble(p.dragonDefenderHealth),
            dragonSopDefenderAttack = nonZeroDouble(p.dragonSopDefenderAttack),
            dragonSopDefenderDefense = nonZeroDouble(p.dragonSopDefenderDefense),
            dragonSopDefenderHealth = nonZeroDouble(p.dragonSopDefenderHealth)
        )

        private fun nonZeroLong(v: Long): String = if (v > 0L) v.toString() else ""
        private fun nonZeroDouble(v: Double): String = if (v > 0.0) fmtDecimal(v) else ""
        private fun fmtDecimal(v: Double): String =
            if (v == v.toLong().toDouble()) v.toLong().toString()
            else String.format(java.util.Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')

        private fun parseInt(s: String, fallback: Int): Int =
            s.replace(",", "").replace("+", "").trim().toIntOrNull() ?: fallback

        private fun parseLong(s: String, fallback: Long): Long =
            s.replace(",", "").replace("+", "").trim().toLongOrNull() ?: fallback

        private fun parseDouble(s: String, fallback: Double): Double =
            s.replace(",", "").replace("+", "").replace("%", "").trim().toDoubleOrNull() ?: fallback
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WarLedgerViewModel(
    private val repository: WarLedgerRepository,
    private val scanner: ScreenshotScannerService,
    private val prefs: UserPreferencesStore,
    private val discordBot: DiscordActivityBotService = DiscordActivityBotService(),
    private val translationService: TranslationService = TranslationService(),
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String
) : ViewModel() {

    val isAdmin: Boolean = WarLedgerRepository.isAdminUser(currentUserEmail)
    val discordBotTokenIssue: String? = discordBot.tokenConfigIssue()
    val isDiscordBotConfigured: Boolean = discordBotTokenIssue == null

    // Live access gate (enforces Admin-issued credentials & cascading Main Account suspend/revoke)
    val accessGateState: StateFlow<AccessGateState> = if (isAdmin) {
        flowOf<AccessGateState>(AccessGateState.Active(access = null, isAdmin = true))
    } else {
        repository.observeUserAccess(currentUserId)
            .flatMapLatest { record ->
                if (record == null) {
                    flowOf(AccessGateState.NeedsUnlock)
                } else {
                    repository.observeMainAccountStatus(record.parentMainUsername)
                        .map { parentStatus ->
                            val ownStatus = record.statusEnum()
                            val parentEnum = parentStatus?.statusEnum() ?: AccessStatus.ACTIVE
                            when {
                                parentEnum == AccessStatus.REVOKED -> AccessGateState.Revoked(
                                    reason = "Main account '${record.parentMainUsername}' was revoked by the Admin. All attached War Leaders and Submitters are locked.",
                                    isMainCascade = true
                                )
                                parentEnum == AccessStatus.SUSPENDED -> AccessGateState.Suspended(
                                    reason = "Main account '${record.parentMainUsername}' is currently suspended by the Admin. All attached War Leaders and Submitters are temporarily paused.",
                                    isMainCascade = true
                                )
                                ownStatus == AccessStatus.REVOKED -> AccessGateState.Revoked(
                                    reason = "Your Stat War Planning access account '${record.username}' has been revoked by the Admin.",
                                    isMainCascade = false
                                )
                                ownStatus == AccessStatus.SUSPENDED -> AccessGateState.Suspended(
                                    reason = "Your Stat War Planning access account '${record.username}' is temporarily suspended by the Admin.",
                                    isMainCascade = false
                                )
                                else -> AccessGateState.Active(access = record, isAdmin = false)
                            }
                        }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing access gate", firestoreError ?: error)
                emit(AccessGateState.NeedsUnlock)
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = if (isAdmin) AccessGateState.Active(null, true) else AccessGateState.Loading
    )

    // Admin Console live accounts list (only active when user is Admin)
    val adminAccountsState: StateFlow<UiState<List<AccessAccount>>> = if (isAdmin) {
        repository.observeAllAccessAccounts()
            .map<List<AccessAccount>, UiState<List<AccessAccount>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Unable to load access accounts."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow(UiState.Success(emptyList()))
    }

    // Only subscribe to Firestore /teams once the user has active access!
    val teamsState: StateFlow<UiState<List<Team>>> = accessGateState
        .flatMapLatest { gate ->
            if (gate is AccessGateState.Active) {
                repository.observeUserTeams(currentUserId)
                    .map<List<Team>, UiState<List<Team>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing teams", root)
                        emit(UiState.Error(root.message ?: "Unable to load war rooms."))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _selectedTeamId = MutableStateFlow<String?>(null)
    val selectedTeamId: StateFlow<String?> = _selectedTeamId.asStateFlow()

    val activeTeam: StateFlow<Team?> = combine(teamsState, _selectedTeamId) { state, selectedId ->
        val list = (state as? UiState.Success)?.data ?: return@combine null
        list.firstOrNull { it.id == selectedId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    val isActiveTeamLeader: StateFlow<Boolean> = activeTeam
        .map { team -> team?.isUserWarLeader(currentUserId) == true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

    // Private Leader Vault query: War Leaders observe full team roster; Code-2 Submitters observe ONLY their own submitted stats!
    val membersState: StateFlow<UiState<List<PlayerStatProfile>>> = activeTeam
        .flatMapLatest { team ->
            if (team == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                val isLeader = team.isUserWarLeader(currentUserId)
                repository.observeTeamMembers(team.id, isLeader)
                    .map<List<PlayerStatProfile>, UiState<List<PlayerStatProfile>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing roster", root)
                        emit(UiState.Error(root.message ?: "Unable to load team roster."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _inspectedMemberId = MutableStateFlow<String?>(null)
    val inspectedMemberId: StateFlow<String?> = _inspectedMemberId.asStateFlow()

    val inspectedMemberHistory: StateFlow<UiState<List<StatHistoryEntry>>> =
        combine(activeTeam, _inspectedMemberId) { team, mId -> team to mId }
            .flatMapLatest { (team, memberId) ->
                if (team == null || memberId.isNullOrBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    val isLeader = team.isUserWarLeader(currentUserId)
                    repository.observeMemberHistory(team.id, memberId, isLeader)
                        .map<List<StatHistoryEntry>, UiState<List<StatHistoryEntry>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val root = firestoreError ?: error
                            Log.w(TAG, "Error observing history", root)
                            emit(UiState.Error(root.message ?: "Unable to load stat history."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    // Roster filtering & sorting
    private val _rosterFilterTroop = MutableStateFlow<MainTroop?>(null)
    val rosterFilterTroop: StateFlow<MainTroop?> = _rosterFilterTroop.asStateFlow()

    private val _rosterFilterTag = MutableStateFlow<String?>(null)
    val rosterFilterTag: StateFlow<String?> = _rosterFilterTag.asStateFlow()

    private val _rosterSort = MutableStateFlow(RosterSortOption.EFFECTIVE_MARCH_POWER)
    val rosterSort: StateFlow<RosterSortOption> = _rosterSort.asStateFlow()

    private val _rosterSearch = MutableStateFlow("")
    val rosterSearch: StateFlow<String> = _rosterSearch.asStateFlow()

    // Submit form state
    private val _formState = MutableStateFlow(StatFormState(playerName = currentUserName))
    val formState: StateFlow<StatFormState> = _formState.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    // Rally & SoP builder state
    private val _missionMode = MutableStateFlow(MissionMode.PLAYER_SOP)
    val missionMode: StateFlow<MissionMode> = _missionMode.asStateFlow()

    private val _enemyTarget = MutableStateFlow(EnemyTroopTarget.NONE)
    val enemyTarget: StateFlow<EnemyTroopTarget> = _enemyTarget.asStateFlow()

    private val _rallyLeaderId = MutableStateFlow<String?>(null)
    val rallyLeaderId: StateFlow<String?> = _rallyLeaderId.asStateFlow()

    private val _rallyJoinerIds = MutableStateFlow<Set<String>>(emptySet())
    val rallyJoinerIds: StateFlow<Set<String>> = _rallyJoinerIds.asStateFlow()

    // Compare screen state
    private val _compareLeftId = MutableStateFlow<String?>(null)
    val compareLeftId: StateFlow<String?> = _compareLeftId.asStateFlow()

    private val _compareRightId = MutableStateFlow<String?>(null)
    val compareRightId: StateFlow<String?> = _compareRightId.asStateFlow()

    // Discord Activity Checks (War Leaders only)
    val activityChecksState: StateFlow<UiState<List<ActivityCheck>>> = activeTeam
        .flatMapLatest { team ->
            if (team == null || !team.isUserWarLeader(currentUserId)) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeActivityChecks(team.id)
                    .map<List<ActivityCheck>, UiState<List<ActivityCheck>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing activity checks", root)
                        emit(UiState.Error(root.message ?: "Unable to load Discord activity checks."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val teamBotConfig: StateFlow<TeamDiscordBotConfig?> = activeTeam
        .flatMapLatest { team ->
            if (team == null || !team.isUserWarLeader(currentUserId)) {
                flowOf(null)
            } else {
                repository.observeTeamDiscordBotConfig(team.id)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing team bot config", firestoreError ?: error)
                        emit(null)
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null
        )

    val savedDiscordChannelId: StateFlow<String> = activeTeam
        .flatMapLatest { team ->
            if (team == null) flowOf("") else prefs.discordChannelIdForTeam(team.id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ""
        )

    private val _verifiedDiscordChannelName = MutableStateFlow<String?>(null)
    val verifiedDiscordChannelName: StateFlow<String?> = _verifiedDiscordChannelName.asStateFlow()

    private val _discordErrorMessage = MutableStateFlow<String?>(null)
    val discordErrorMessage: StateFlow<String?> = _discordErrorMessage.asStateFlow()

    private val _isVerifyingDiscord = MutableStateFlow(false)
    val isVerifyingDiscord: StateFlow<Boolean> = _isVerifyingDiscord.asStateFlow()

    private val _isSyncingActivityCheckId = MutableStateFlow<String?>(null)
    val isSyncingActivityCheckId: StateFlow<String?> = _isSyncingActivityCheckId.asStateFlow()

    fun clearDiscordError() {
        _discordErrorMessage.value = null
    }

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    // Transient feedback snackbar
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            prefs.selectedTeamId.collect { savedId ->
                if (_selectedTeamId.value == null && !savedId.isNullOrBlank()) {
                    _selectedTeamId.value = savedId
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    // --- ADMIN & ACCESS GATE ACTIONS ---

    fun adminCreateMainAccount(
        username: String,
        password: String,
        displayLabel: String,
        note: String,
        onSuccess: (AccessAccount) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.adminCreateMainAccount(username, password, displayLabel, note)
            _isSaving.value = false
            result.onSuccess { acc ->
                _snackbarMessage.value = "Main account '${acc.username}' created!"
                onSuccess(acc)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not create account."
            }
        }
    }

    fun adminSetAccountStatus(account: AccessAccount, newStatus: AccessStatus) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.adminSetAccountStatus(account, newStatus)
            _isSaving.value = false
            result.onSuccess {
                val scopeMsg = if (account.isMainAccount()) {
                    " (cascades to all attached War Leaders & Submitters)"
                } else ""
                _snackbarMessage.value = "${account.username} is now ${newStatus.displayName}$scopeMsg."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update status."
            }
        }
    }

    fun adminResetPassword(
        account: AccessAccount,
        newPassword: String,
        unbindDevice: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.adminResetPassword(account, newPassword, unbindDevice)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = "Password updated for '${account.username}'."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not reset password."
            }
        }
    }

    fun unlockWithCredentials(username: String, password: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.unlockWithCredentials(username, password, currentUserEmail)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = "Welcome to Stat War Planning!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Sign in failed."
            }
        }
    }

    fun registerWarLeaderWithCode1(
        code1: String,
        chosenUsername: String,
        chosenPassword: String,
        displayLabel: String
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.registerWarLeaderWithCode1(
                rawCode = code1,
                rawUsername = chosenUsername,
                password = chosenPassword,
                displayLabel = displayLabel,
                userEmail = currentUserEmail
            )
            _isSaving.value = false
            result.onSuccess { teamId ->
                selectTeam(teamId)
                _snackbarMessage.value = "War Leader account created & joined team!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not join as War Leader."
            }
        }
    }

    fun joinAsSubmitterWithCode2(code2: String, displayName: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.joinAsSubmitterWithCode2(code2, displayName)
            _isSaving.value = false
            result.onSuccess { teamId ->
                selectTeam(teamId)
                _snackbarMessage.value = "Joined! Your stats go privately to this team's War Leaders."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not join with Code 2."
            }
        }
    }

    // --- WAR ROOM MANAGEMENT ---

    fun selectTeam(teamId: String?) {
        _selectedTeamId.value = teamId
        _inspectedMemberId.value = null
        _rosterFilterTag.value = null
        _rallyLeaderId.value = null
        _rallyJoinerIds.value = emptySet()
        _compareLeftId.value = null
        _compareRightId.value = null
        _verifiedDiscordChannelName.value = null
        viewModelScope.launch {
            prefs.setSelectedTeamId(teamId)
        }
    }

    fun createTeam(name: String, tag: String, onSuccess: (Team) -> Unit = {}) {
        val gate = accessGateState.value as? AccessGateState.Active
        val parentMain = when {
            isAdmin -> WarLedgerRepository.ADMIN_ROOT_MAIN
            gate?.access != null -> gate.access.parentMainUsername
            else -> WarLedgerRepository.ADMIN_ROOT_MAIN
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createTeam(name, tag, currentUserName, parentMain)
            _isSaving.value = false
            result.onSuccess { team ->
                selectTeam(team.id)
                _formState.update { it.copy(allegianceTag = team.allegianceTag) }
                _snackbarMessage.value = "War Room ready! Code 1: ${team.leaderInviteCode} • Code 2: ${team.submitInviteCode}"
                onSuccess(team)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not create war room."
            }
        }
    }

    fun joinTeam(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.joinTeamByInviteCode(code)
            _isSaving.value = false
            result.onSuccess { teamId ->
                selectTeam(teamId)
                _snackbarMessage.value = "Joined war room!"
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not join war room."
            }
        }
    }

    fun leaveTeam(teamId: String) {
        viewModelScope.launch {
            val result = repository.leaveTeam(teamId)
            result.onSuccess {
                if (_selectedTeamId.value == teamId) {
                    selectTeam(null)
                }
                _snackbarMessage.value = "Left war room."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not leave war room."
            }
        }
    }

    fun rotateTeamCode(inviteType: InviteType) {
        val team = activeTeam.value ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.rotateTeamInviteCode(team, inviteType)
            _isSaving.value = false
            result.onSuccess { newCode ->
                val label = if (inviteType == InviteType.WAR_LEADER) {
                    "Code 1 (T1 / War Leader)"
                } else {
                    "Code 2 (Private Stat Submit)"
                }
                _snackbarMessage.value = "$label rotated to $newCode. Old code is now disabled."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not rotate team code."
            }
        }
    }

    // --- ROSTER, SUBMIT & SCANNING ---

    fun setRosterFilterTroop(troop: MainTroop?) {
        _rosterFilterTroop.value = troop
    }

    fun setRosterFilterTag(tag: String?) {
        _rosterFilterTag.value = tag
    }

    fun setRosterSort(option: RosterSortOption) {
        _rosterSort.value = option
    }

    fun setRosterSearch(query: String) {
        _rosterSearch.value = query
    }

    fun inspectMember(memberId: String?) {
        _inspectedMemberId.value = memberId
    }

    fun updateForm(transform: (StatFormState) -> StatFormState) {
        _formState.update(transform)
    }

    fun loadProfileForEdit(profile: PlayerStatProfile) {
        _formState.value = StatFormState.fromProfile(profile)
        _scanState.value = ScanUiState.Idle
    }

    fun resetSubmitForm(defaultTag: String = "") {
        _formState.value = StatFormState(
            playerName = currentUserName,
            allegianceTag = defaultTag
        )
        _scanState.value = ScanUiState.Idle
    }

    fun setAreaScreenshots(context: Context, area: StatScreenshotArea, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val capped = uris.take(3)
        _formState.update { current ->
            val updated = current.screenshotsFor(area).toMutableList()
            if (capped.size == 3) {
                for (i in 0 until 3) updated[i] = capped[i]
            } else {
                // Fill empty slots first, then overwrite from the start if needed
                var idx = 0
                for (i in 0 until 3) {
                    if (updated[i] == null && idx < capped.size) {
                        updated[i] = capped[idx++]
                    }
                }
                var overwrite = 0
                while (idx < capped.size && overwrite < 3) {
                    updated[overwrite++] = capped[idx++]
                }
            }
            current.withScreenshotsFor(area, updated)
        }
        scanAreaScreenshots(context, area, capped)
    }

    fun setSingleSlotScreenshot(
        context: Context,
        area: StatScreenshotArea,
        slotIndex: Int,
        uri: Uri?
    ) {
        if (slotIndex !in 0..2) return
        _formState.update { current ->
            val updated = current.screenshotsFor(area).toMutableList()
            updated[slotIndex] = uri
            current.withScreenshotsFor(area, updated)
        }
        if (uri != null) {
            scanAreaScreenshots(context, area, listOf(uri))
        }
    }

    fun scanArea(context: Context, area: StatScreenshotArea) {
        val uris = _formState.value.screenshotsFor(area).filterNotNull()
        if (uris.isEmpty()) {
            _snackbarMessage.value = "Attach screenshots in ${area.shortLabel} first."
            return
        }
        scanAreaScreenshots(context, area, uris)
    }

    private fun scanAreaScreenshots(
        context: Context,
        area: StatScreenshotArea,
        uris: List<Uri>
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning(
                "Scanning ${uris.size} ${area.shortLabel} screenshot${if (uris.size > 1) "s" else ""}..."
            )
            try {
                val draft = scanner.scanAreaScreenshots(
                    context = context.applicationContext,
                    area = area,
                    uris = uris,
                    preferredTroop = _formState.value.mainTroop
                )
                _formState.update { it.applyParsedDraft(draft) }
                _scanState.value = ScanUiState.Success(
                    "${area.shortLabel}: auto-filled ${draft.fieldsExtractedCount} stat fields."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Area screenshot scan timed out", e)
                _scanState.value = ScanUiState.Error("${area.shortLabel} scan timed out. Tap Scan ${area.shortLabel} to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Area screenshot scan failed", e)
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Could not extract ${area.shortLabel} stats from screenshots."
                )
            }
        }
    }

    fun scanAllAttachedAreas(context: Context) {
        val state = _formState.value
        val areasWithImages = StatScreenshotArea.entries.mapNotNull { area ->
            val uris = state.screenshotsFor(area).filterNotNull()
            if (uris.isNotEmpty()) area to uris else null
        }
        if (areasWithImages.isEmpty()) {
            _snackbarMessage.value = "Attach screenshots first before scanning."
            return
        }
        viewModelScope.launch {
            var totalExtracted = 0
            try {
                for ((area, uris) in areasWithImages) {
                    _scanState.value = ScanUiState.Scanning("Scanning ${area.shortLabel} (${uris.size}/3)...")
                    val draft = scanner.scanAreaScreenshots(
                        context = context.applicationContext,
                        area = area,
                        uris = uris,
                        preferredTroop = _formState.value.mainTroop
                    )
                    totalExtracted += draft.fieldsExtractedCount
                    _formState.update { it.applyParsedDraft(draft) }
                }
                _scanState.value = ScanUiState.Success(
                    "Scanned all ${areasWithImages.size} areas ($totalExtracted stat fields auto-filled). Review & submit!"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scan all areas failed", e)
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Scan interrupted. You can scan each area individually."
                )
            }
        }
    }

    fun importPastedText(rawText: String, useAiAssist: Boolean) {
        if (rawText.isBlank()) {
            _scanState.value = ScanUiState.Error("Paste your stat lines first.")
            return
        }
        val localDraft = TextStatParser.parse(rawText, _formState.value.mainTroop)
        if (localDraft.fieldsExtractedCount >= 3 && !useAiAssist) {
            _formState.update { it.applyParsedDraft(localDraft) }
            _scanState.value = ScanUiState.Success(
                "Imported ${localDraft.fieldsExtractedCount} stat fields from pasted text."
            )
            return
        }

        if (!useAiAssist && localDraft.fieldsExtractedCount > 0) {
            _formState.update { it.applyParsedDraft(localDraft) }
            _scanState.value = ScanUiState.Success(
                "Imported ${localDraft.fieldsExtractedCount} fields. Tap AI Parse if lines were missed."
            )
            return
        }

        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Parsing pasted stats...")
            try {
                val aiDraft = scanner.parseUnstructuredTextWithAi(rawText, _formState.value.mainTroop)
                _formState.update {
                    it.applyParsedDraft(localDraft).applyParsedDraft(aiDraft)
                }
                val totalCount = maxOf(localDraft.fieldsExtractedCount, aiDraft.fieldsExtractedCount)
                _scanState.value = ScanUiState.Success(
                    "Parsed $totalCount stat fields from text. Review below and submit."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI text parse timed out", e)
                if (localDraft.fieldsExtractedCount > 0) {
                    _formState.update { it.applyParsedDraft(localDraft) }
                    _scanState.value = ScanUiState.Success("Imported ${localDraft.fieldsExtractedCount} fields offline.")
                } else {
                    _scanState.value = ScanUiState.Error("Text parser timed out. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI text parse failed", e)
                if (localDraft.fieldsExtractedCount > 0) {
                    _formState.update { it.applyParsedDraft(localDraft) }
                    _scanState.value = ScanUiState.Success("Imported ${localDraft.fieldsExtractedCount} fields.")
                } else {
                    _scanState.value = ScanUiState.Error(e.localizedMessage ?: "Could not parse pasted text.")
                }
            }
        }
    }

    fun submitCurrentForm(onSuccess: () -> Unit = {}) {
        val teamId = _selectedTeamId.value
        if (teamId.isNullOrBlank()) {
            _snackbarMessage.value = "Select or create a war room first."
            return
        }
        val currentForm = _formState.value
        if (currentForm.playerName.isBlank()) {
            _snackbarMessage.value = "Please enter the player's in-game name."
            return
        }
        if (!currentForm.hasAllRequiredScreenshots) {
            _snackbarMessage.value = "Attach 3 screenshots in every area first: " +
                "Capacities (${currentForm.capacitySsCount}/3), " +
                "Attack (${currentForm.attackSsCount}/3), " +
                "Defense (${currentForm.defenseSsCount}/3)."
            return
        }
        val profile = currentForm.toProfile(teamId)

        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.submitPlayerStats(
                teamId = teamId,
                draftProfile = profile,
                existingMemberId = currentForm.editingMemberId
            )
            _isSaving.value = false
            result.onSuccess { memberId ->
                _formState.update {
                    it.copy(
                        editingMemberId = memberId,
                        capacityScreenshots = listOf(null, null, null),
                        attackScreenshots = listOf(null, null, null),
                        defenseScreenshots = listOf(null, null, null)
                    )
                }
                _scanState.value = ScanUiState.Idle
                _snackbarMessage.value = if (currentForm.editingMemberId != null) {
                    "Verified stats updated (9/9 SS) & sent privately to War Leaders!"
                } else {
                    "Verified stats submitted (9/9 SS) privately to your War Leaders!"
                }
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save stats."
            }
        }
    }

    fun deleteMember(memberId: String, onSuccess: () -> Unit = {}) {
        val teamId = _selectedTeamId.value ?: return
        viewModelScope.launch {
            val result = repository.deleteMember(teamId, memberId)
            result.onSuccess {
                if (_inspectedMemberId.value == memberId) _inspectedMemberId.value = null
                _snackbarMessage.value = "Player removed from roster."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not remove player."
            }
        }
    }

    // Rally builder controls
    fun setMissionMode(mode: MissionMode) {
        _missionMode.value = mode
    }

    fun setEnemyTarget(target: EnemyTroopTarget) {
        _enemyTarget.value = target
    }

    fun setRallyLeader(memberId: String?) {
        _rallyLeaderId.value = memberId
        if (memberId != null) {
            _rallyJoinerIds.update { it - memberId }
        }
    }

    fun toggleRallyJoiner(memberId: String) {
        if (memberId == _rallyLeaderId.value) return
        _rallyJoinerIds.update { current ->
            if (memberId in current) current - memberId else current + memberId
        }
    }

    fun clearRallySquad() {
        _rallyJoinerIds.value = emptySet()
    }

    // Compare controls
    fun setCompareLeft(memberId: String?) {
        _compareLeftId.value = memberId
    }

    fun setCompareRight(memberId: String?) {
        _compareRightId.value = memberId
    }

    // --- DISCORD ACTIVITY CHECK BOT (WAR LEADERS ONLY) ---

    fun saveDiscordChannelId(channelId: String) {
        val teamId = _selectedTeamId.value ?: return
        viewModelScope.launch {
            prefs.setDiscordChannelIdForTeam(teamId, channelId)
        }
    }

    fun verifyDiscordChannel(channelId: String) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) return
        viewModelScope.launch {
            _discordErrorMessage.value = null
            _isVerifyingDiscord.value = true
            val result = discordBot.verifyChannel(channelId)
            _isVerifyingDiscord.value = false
            result.onSuccess { info ->
                prefs.setDiscordChannelIdForTeam(team.id, info.channelId)
                _verifiedDiscordChannelName.value = info.channelName
                _discordErrorMessage.value = null
                _snackbarMessage.value = "Connected to Discord #${info.channelName}!"
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Could not verify Discord channel."
                _verifiedDiscordChannelName.value = null
                _discordErrorMessage.value = msg
                _snackbarMessage.value = msg
            }
        }
    }

    fun saveTeamDiscordBotSpecs(
        channelId: String,
        defaultTitle: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        onSuccess: () -> Unit = {}
    ) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) {
            _snackbarMessage.value = "Only War Leaders can edit team Discord bot specs."
            return
        }
        val cleanSlots = slots
            .take(DiscordActivityBotService.MAX_SLOTS)
            .mapIndexed { idx, slot ->
                slot.copy(
                    emoji = slot.emoji.trim().ifBlank { "🟢" }.take(16),
                    label = slot.label.trim().ifBlank { "Slot ${idx + 1}" }.take(60)
                )
            }
        if (cleanSlots.isEmpty()) {
            _snackbarMessage.value = "Keep at least 1 reaction slot."
            return
        }
        if (cleanSlots.map { it.emoji }.distinct().size != cleanSlots.size) {
            _snackbarMessage.value = "Each reaction slot must have a unique emoji."
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val cleanChan = DiscordActivityBotService.cleanSnowflake(channelId)
            if (cleanChan.isNotBlank()) {
                prefs.setDiscordChannelIdForTeam(team.id, cleanChan)
            }
            val result = repository.saveTeamDiscordBotConfig(
                teamId = team.id,
                channelId = cleanChan,
                defaultTitle = defaultTitle,
                postMessage = postMessage,
                slots = cleanSlots
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = "Saved ${team.name}'s Discord Bot specs (${cleanSlots.size} slots)!"
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not save team Discord bot specs."
            }
        }
    }

    fun postDiscordActivityCheck(
        channelId: String,
        title: String,
        notes: String,
        slots: List<ActivityTimeSlot>,
        onSuccess: () -> Unit = {}
    ) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) {
            _snackbarMessage.value = "Only War Leaders can post Discord activity checks."
            return
        }
        val cleanSlots = slots
            .take(DiscordActivityBotService.MAX_SLOTS)
            .mapIndexed { idx, slot ->
                slot.copy(
                    emoji = slot.emoji.trim().ifBlank { "🟢" }.take(16),
                    label = slot.label.trim().ifBlank { "Slot ${idx + 1}" }.take(60)
                )
            }
        if (cleanSlots.isEmpty()) {
            _snackbarMessage.value = "Add at least 1 reaction slot before posting."
            return
        }
        if (cleanSlots.map { it.emoji }.distinct().size != cleanSlots.size) {
            _snackbarMessage.value = "Each reaction slot must have a unique emoji."
            return
        }
        viewModelScope.launch {
            _discordErrorMessage.value = null
            _isSaving.value = true
            val cleanChannelId = DiscordActivityBotService.cleanSnowflake(channelId)
            val postResult = discordBot.postActivityCheck(
                rawChannelId = cleanChannelId,
                teamName = team.name,
                allegianceTag = team.allegianceTag,
                title = title,
                notes = notes,
                slots = cleanSlots,
                postedByName = currentUserName.ifBlank { "War Leader" }
            )
            postResult.onSuccess { messageId ->
                prefs.setDiscordChannelIdForTeam(team.id, cleanChannelId)
                // Also persist the team's latest specs so all War Leaders reuse them
                repository.saveTeamDiscordBotConfig(
                    teamId = team.id,
                    channelId = cleanChannelId,
                    defaultTitle = title,
                    postMessage = notes,
                    slots = cleanSlots
                )
                val saveResult = repository.savePostedActivityCheck(
                    teamId = team.id,
                    title = title,
                    notes = notes,
                    channelId = cleanChannelId,
                    messageId = messageId,
                    slots = cleanSlots,
                    createdByName = currentUserName.ifBlank { "War Leader" }
                )
                _isSaving.value = false
                saveResult.onSuccess {
                    _discordErrorMessage.value = null
                    _snackbarMessage.value = "Activity check posted to Discord with ${cleanSlots.size} reaction slots!"
                    onSuccess()
                }.onFailure { err ->
                    val msg = err.localizedMessage
                        ?: "Posted to Discord, but failed to save roll call in Stat War Planning."
                    _discordErrorMessage.value = msg
                    _snackbarMessage.value = msg
                }
            }.onFailure { err ->
                _isSaving.value = false
                val msg = err.localizedMessage ?: "Could not post activity check to Discord."
                _discordErrorMessage.value = msg
                _snackbarMessage.value = msg
            }
        }
    }

    fun editPostedActivityCheck(
        check: ActivityCheck,
        title: String,
        postMessage: String,
        updatedSlots: List<ActivityTimeSlot>,
        onSuccess: () -> Unit = {}
    ) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) {
            _snackbarMessage.value = "Only War Leaders can edit posted activity checks."
            return
        }
        val cleanSlots = updatedSlots
            .take(DiscordActivityBotService.MAX_SLOTS)
            .mapIndexed { idx, slot ->
                slot.copy(
                    emoji = slot.emoji.trim().ifBlank { "🟢" }.take(16),
                    label = slot.label.trim().ifBlank { "Slot ${idx + 1}" }.take(60)
                )
            }
        if (cleanSlots.isEmpty()) {
            _snackbarMessage.value = "Keep at least 1 reaction slot."
            return
        }
        if (cleanSlots.map { it.emoji }.distinct().size != cleanSlots.size) {
            _snackbarMessage.value = "Each reaction slot must have a unique emoji."
            return
        }
        viewModelScope.launch {
            _discordErrorMessage.value = null
            _isSaving.value = true
            val editResult = discordBot.editActivityCheckMessage(
                rawChannelId = check.channelId,
                rawMessageId = check.messageId,
                teamName = team.name,
                allegianceTag = team.allegianceTag,
                title = title,
                notes = postMessage,
                previousEmojis = check.slotEmojis,
                updatedSlots = cleanSlots,
                editedByName = currentUserName.ifBlank { "War Leader" }
            )
            editResult.onSuccess {
                // Preserve existing responders mapped by emoji to the updated slot indices
                val previousByEmoji = check.slotEmojis.mapIndexed { idx, emoji ->
                    emoji to check.checkInsForSlot(idx)
                }.toMap()
                val remapped = cleanSlots.mapIndexed { idx, slot ->
                    idx.toString() to (previousByEmoji[slot.emoji] ?: emptyList())
                }.toMap()
                val uniqueCount = remapped.values.flatten().distinct().size

                val updateResult = repository.updateActivityCheckSpec(
                    teamId = team.id,
                    checkId = check.id,
                    title = title,
                    notes = postMessage,
                    slots = cleanSlots,
                    remappedCheckIns = remapped,
                    totalUniqueResponders = uniqueCount
                )
                _isSaving.value = false
                updateResult.onSuccess {
                    _discordErrorMessage.value = null
                    _snackbarMessage.value = "Updated live Discord post & reaction slots!"
                    onSuccess()
                }.onFailure { err ->
                    val msg = err.localizedMessage
                        ?: "Updated Discord message, but failed to save changes in Stat War Planning."
                    _discordErrorMessage.value = msg
                    _snackbarMessage.value = msg
                }
            }.onFailure { err ->
                _isSaving.value = false
                val msg = err.localizedMessage ?: "Could not edit Discord message."
                _discordErrorMessage.value = msg
                _snackbarMessage.value = msg
            }
        }
    }

    fun syncDiscordActivityCheck(check: ActivityCheck) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) return
        viewModelScope.launch {
            _discordErrorMessage.value = null
            _isSyncingActivityCheckId.value = check.id
            val syncResult = discordBot.syncReactions(
                rawChannelId = check.channelId,
                rawMessageId = check.messageId,
                slotEmojis = check.slotEmojis
            )
            syncResult.onSuccess { result ->
                val updateResult = repository.updateActivityCheckReactions(
                    teamId = team.id,
                    checkId = check.id,
                    slotCheckIns = result.slotCheckIns,
                    totalUniqueResponders = result.totalUniqueResponders,
                    status = check.statusEnum()
                )
                _isSyncingActivityCheckId.value = null
                updateResult.onSuccess {
                    _discordErrorMessage.value = null
                    val count = result.totalUniqueResponders
                    _snackbarMessage.value = if (count == 1) {
                        "Synced 1 Discord check-in!"
                    } else {
                        "Synced $count unique Discord check-ins!"
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to save synced reactions."
                    _discordErrorMessage.value = msg
                    _snackbarMessage.value = msg
                }
            }.onFailure { err ->
                _isSyncingActivityCheckId.value = null
                val msg = err.localizedMessage ?: "Could not read reactions from Discord."
                _discordErrorMessage.value = msg
                _snackbarMessage.value = msg
            }
        }
    }

    fun toggleActivityCheckStatus(check: ActivityCheck) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) return
        val nextStatus = if (check.statusEnum() == ActivityCheckStatus.OPEN) {
            ActivityCheckStatus.CLOSED
        } else {
            ActivityCheckStatus.OPEN
        }
        viewModelScope.launch {
            val result = repository.updateActivityCheckReactions(
                teamId = team.id,
                checkId = check.id,
                slotCheckIns = check.slotCheckIns,
                totalUniqueResponders = check.totalUniqueResponders,
                status = nextStatus
            )
            result.onSuccess {
                _snackbarMessage.value = "Roll call marked ${nextStatus.displayName}."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update roll-call status."
            }
        }
    }

    fun deleteActivityCheck(checkId: String) {
        val team = activeTeam.value ?: return
        if (!team.isUserWarLeader(currentUserId)) return
        viewModelScope.launch {
            val result = repository.deleteActivityCheck(team.id, checkId)
            result.onSuccess {
                _snackbarMessage.value = "Activity check deleted from Stat War Planning."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not delete activity check."
            }
        }
    }

    // --- WORLDWIDE AI TRANSLATION ---

    fun translateDiscordPostDraft(
        title: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        targetLanguage: AppLanguage,
        bilingual: Boolean,
        onResult: (TranslatedDiscordPost) -> Unit
    ) {
        viewModelScope.launch {
            _isTranslating.value = true
            val result = translationService.translateDiscordPost(
                title = title,
                postMessage = postMessage,
                slots = slots,
                targetLanguage = targetLanguage,
                bilingual = bilingual
            )
            _isTranslating.value = false
            result.onSuccess { translated ->
                onResult(translated)
                _snackbarMessage.value = if (bilingual) {
                    "Bilingual post ready (${targetLanguage.nativeName})!"
                } else {
                    "Translated post & slots to ${targetLanguage.nativeName}!"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not translate post."
            }
        }
    }

    fun translateFreeText(
        sourceText: String,
        targetLanguage: AppLanguage,
        onResult: (String) -> Unit
    ) {
        if (sourceText.isBlank()) return
        viewModelScope.launch {
            _isTranslating.value = true
            val result = translationService.translateText(sourceText, targetLanguage)
            _isTranslating.value = false
            result.onSuccess { translated ->
                onResult(translated)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not translate note."
            }
        }
    }
}
