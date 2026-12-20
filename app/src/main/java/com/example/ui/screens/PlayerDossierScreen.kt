package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.GotBattleEngine
import com.example.model.EnemyTroopTarget
import com.example.model.PlayerStatProfile
import com.example.model.StatHistoryEntry
import com.example.ui.components.ExpandableStatSection
import com.example.ui.components.GrowthTrendChart
import com.example.ui.components.StatMetricPill
import com.example.ui.components.TroopBadge
import com.example.ui.components.WarFormatters
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.theme.StatNumberLarge
import com.example.ui.theme.StatNumberSmall
import com.example.ui.viewmodel.UiState

private enum class GrowthChartMetric(val label: String) {
    MARCH_POWER("March Power"),
    MARCH_SIZE("PvP March"),
    MARCHING_ATK("Marching Atk %"),
    RALLY_CAP("Rally Cap")
}

@Composable
fun PlayerDossierScreen(
    member: PlayerStatProfile,
    historyState: UiState<List<StatHistoryEntry>>,
    canEditOrDelete: Boolean,
    isTranslating: Boolean = false,
    onTranslateNote: (noteText: String, targetLanguage: AppLanguage, onResult: (String) -> Unit) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val ext = LocalWarLedgerColors.current
    val currentLanguage = LocalAppLanguage.current
    val strings = LocalWarStrings.current
    var enemyMatchup by remember { mutableStateOf(EnemyTroopTarget.NONE) }
    var chartMetric by remember { mutableStateOf(GrowthChartMetric.MARCH_POWER) }
    var sec1Open by remember { mutableStateOf(true) }
    var sec2Open by remember { mutableStateOf(true) }
    var sec3Open by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var translatedNote by remember(member.id, member.loadoutNote, currentLanguage) { mutableStateOf<String?>(null) }

    val battle = remember(member, enemyMatchup) {
        GotBattleEngine.calculate(member, enemyMatchup)
    }
    val troopName = member.troopEnum().displayName

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("dossier_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to roster")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.playerName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = buildString {
                                append("Keep ${member.keepLevel}")
                                if (member.dragonLevel > 0) {
                                    append(" • Dragon Lv ${member.dragonLevel}")
                                    when {
                                        member.isDragonCombatActive -> append(" (Active)")
                                        member.trackDragonGrowth -> append(" (Growth)")
                                    }
                                }
                                if (member.allegianceTag.isNotBlank()) append(" • [${member.allegianceTag}]")
                                append(" • Power ${WarFormatters.integer(member.accountPower)}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canEditOrDelete) {
                        IconButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.testTag("dossier_delete_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove player",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Action Buttons & Troop Identity
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TroopBadge(troop = member.troopEnum(), tier = member.troopTier)
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onCompare,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dossier_compare_button")
                    ) {
                        Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(strings.compare)
                    }
                    if (canEditOrDelete) {
                        Button(
                            onClick = onEdit,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dossier_edit_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.update)
                        }
                    }
                }
            }

            // GoT Battle Power Breakdown Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.battlePowerCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EnemyTroopTarget.entries.forEach { target ->
                                FilterChip(
                                    selected = enemyMatchup == target,
                                    onClick = { enemyMatchup = target },
                                    label = { Text(target.label) }
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ext.amberBg.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Effective Combat March Power",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.amberFg
                                    )
                                    Text(
                                        text = "Raw T${member.troopTier} Power ${WarFormatters.compact(battle.rawTroopMarchPower)} × ${"%.2f".format(battle.combatStatMultiplier)}x stat multiplier",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = WarFormatters.compact(battle.effectiveMarchPower),
                                    style = StatNumberLarge,
                                    color = ext.amberFg
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricPill(
                                label = "March Size vs. Player",
                                value = WarFormatters.integer(battle.effectivePvpMarchSize),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "March Size vs. SoP",
                                value = WarFormatters.integer(battle.effectivePlayerSopMarchSize),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricPill(
                                label = "Stacked Attack Atk",
                                value = WarFormatters.percent(battle.stackedMarchingAttack),
                                accentColor = ext.troopForeground(member.troopEnum()),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Stacked Attack Def",
                                value = WarFormatters.percent(battle.stackedMarchingDefense),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Stacked Attack HP",
                                value = WarFormatters.percent(battle.stackedMarchingHealth),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricPill(
                                label = "Raw Outgoing Dmg",
                                value = WarFormatters.compact(battle.attackRawOutgoingDamage.toLong()),
                                accentColor = ext.amberFg,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Atk Dmg Mitigated",
                                value = "${"%.1f".format(java.util.Locale.US, battle.attackDamageMitigationPercent)}%",
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Triangle × Range",
                                value = "${"%.2f".format(java.util.Locale.US, battle.triangleMultiplier)}×${"%.2f".format(java.util.Locale.US, battle.attackRangeModifier)}",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = "Attack Per Troop (Area 2): Atk ${"%.1f".format(java.util.Locale.US, battle.attackEffectiveAtkPerTroop)} • Def ${"%.1f".format(java.util.Locale.US, battle.attackEffectiveDefPerTroop)} • HP ${"%.1f".format(java.util.Locale.US, battle.attackEffectiveHpPerTroop)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricPill(
                                label = "Defense Power",
                                value = WarFormatters.compact(battle.defendingEffectivePower),
                                accentColor = ext.gainFg,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Wall Outgoing Dmg",
                                value = WarFormatters.compact(battle.defenseRawOutgoingDamage.toLong()),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Wall Dmg Mitigated",
                                value = "${"%.1f".format(java.util.Locale.US, battle.defenseDamageMitigationPercent)}%",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = "Area 3 Defense (Defense stats only): Atk ${WarFormatters.percent(battle.stackedDefendingAttack)} • Def ${WarFormatters.percent(battle.stackedDefendingDefense)} • HP ${WarFormatters.percent(battle.stackedDefendingHealth)} | Per Troop: ${"%.1f".format(java.util.Locale.US, battle.defenseEffectiveAtkPerTroop)} / ${"%.1f".format(java.util.Locale.US, battle.defenseEffectiveDefPerTroop)} / ${"%.1f".format(java.util.Locale.US, battle.defenseEffectiveHpPerTroop)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Growth History Over Time Card
            item {
                val historyEntries = (historyState as? UiState.Success)?.data ?: emptyList()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = ext.gainFg
                            )
                            Text(
                                text = strings.growthHistoryTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (historyEntries.isEmpty()) {
                            Text(
                                text = "Future stat updates will automatically plot progression here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GrowthChartMetric.entries.forEach { m ->
                                    FilterChip(
                                        selected = chartMetric == m,
                                        onClick = { chartMetric = m },
                                        label = { Text(m.label) }
                                    )
                                }
                            }

                            GrowthTrendChart(
                                entries = historyEntries,
                                valueSelector = { entry ->
                                    when (chartMetric) {
                                        GrowthChartMetric.MARCH_POWER -> entry.effectiveMarchPower.toDouble()
                                        GrowthChartMetric.MARCH_SIZE -> entry.effectivePvpMarchSize.toDouble()
                                        GrowthChartMetric.MARCHING_ATK -> entry.stackedMarchingAttack
                                        GrowthChartMetric.RALLY_CAP -> entry.rallyCapacity.toDouble()
                                    }
                                },
                                valueFormatter = { v ->
                                    when (chartMetric) {
                                        GrowthChartMetric.MARCH_POWER -> WarFormatters.compact(v.toLong())
                                        GrowthChartMetric.MARCH_SIZE -> WarFormatters.integer(v.toLong())
                                        GrowthChartMetric.MARCHING_ATK -> WarFormatters.percent(v)
                                        GrowthChartMetric.RALLY_CAP -> WarFormatters.compact(v.toLong())
                                    }
                                },
                                lineColor = ext.gainFg
                            )

                            val recent = historyEntries.asReversed().take(5)
                            recent.forEachIndexed { idx, entry ->
                                val prev = recent.getOrNull(idx + 1)
                                val powerDelta = if (prev != null) entry.effectiveMarchPower - prev.effectiveMarchPower else 0L
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = WarFormatters.dateShort(entry.recordedAt),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "K${entry.keepLevel} • T${entry.troopTier} • Atk ${WarFormatters.percent(entry.stackedMarchingAttack)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = WarFormatters.compact(entry.effectiveMarchPower),
                                            style = StatNumberSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (prev != null && powerDelta != 0L) {
                                            Text(
                                                text = "${if (powerDelta > 0) "+" else ""}${WarFormatters.compact(powerDelta)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (powerDelta > 0) ext.gainFg else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                if (idx < recent.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Section 1 Details — Capacities & Auto-Calculated GoT:C March Sizes
            item {
                ExpandableStatSection(
                    sectionNumber = "1",
                    title = strings.areaCapacitiesTitle,
                    subtitle = "Auto-calculated GoT:C march sizes, rally & reinforcement caps",
                    expanded = sec1Open,
                    onToggle = { sec1Open = !sec1Open }
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dossier_auto_march_summary"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Auto-Calculated GoT:C March Sizes",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            DossierStatRow("March Size vs. Player", WarFormatters.integer(battle.effectivePvpMarchSize))
                            DossierStatRow("March Size vs. Player Owned Seat of Power", WarFormatters.integer(battle.effectivePlayerSopMarchSize))
                            DossierStatRow("March Size vs. Neutral Seat of Power", WarFormatters.integer(battle.effectiveUnownedSopMarchSize))
                            DossierStatRow("March Size Reinforcing Own Seat of Power", WarFormatters.integer(battle.effectiveSopReinforceSize))
                            if (member.marchSizeVsStrategicTerrain > 0L) {
                                DossierStatRow("March Size vs. Strategic Terrain", WarFormatters.integer(battle.effectiveStrategicTerrainMarchSize))
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Rally Capacity", WarFormatters.integer(member.rallyCapacity))
                    DossierStatRow("Reinforcement Capacity", WarFormatters.integer(member.reinforcementCapacity))
                    DossierStatRow("March Slots", "+${member.marchSlots}")
                    DossierStatRow("March Size", "+${WarFormatters.integer(member.marchSize)}")
                    DossierStatRow("Single March Size vs. Player", "+${WarFormatters.integer(member.singleMarchSizeVsPlayer)}")
                    DossierStatRow("March Size vs. Seats of Power", "+${WarFormatters.integer(member.marchSizeVsSop)}")
                    DossierStatRow("March Size vs. Player Owned Seat of Power", "+${WarFormatters.integer(member.marchSizeVsPlayerOwnedSop)}")
                    DossierStatRow("March Size Reinforcing Seats of Power", "+${WarFormatters.integer(member.marchSizeReinforcingSop)}")
                    DossierStatRow("March Size Reinforcing Own Seat of Power", "+${WarFormatters.integer(member.marchSizeReinforcingOwnSop)}")
                    DossierStatRow("March Size vs. Strategic Terrain", "+${WarFormatters.integer(member.marchSizeVsStrategicTerrain)}")
                    DossierStatRow("Percent Increase to Maximum March Size", WarFormatters.percent(member.percentMaxMarchSize))
                }
            }

            // Section 2 Details — Authentic GoT:C PvP Attack Stat Sheet (Atk / Def / HP + Dragon PvP)
            item {
                ExpandableStatSection(
                    sectionNumber = "2",
                    title = "$troopName — ${strings.areaAttackTitle} (PvP)",
                    subtitle = "Base, vs. Player, While Marching, Seat of Power, Rally, Terrain, Counters & Dragon PvP",
                    expanded = sec2Open,
                    onToggle = { sec2Open = !sec2Open }
                ) {
                    DossierStatRow("$troopName Attack", WarFormatters.percent(member.troopAttack))
                    DossierStatRow("$troopName Defense", WarFormatters.percent(member.troopDefense))
                    DossierStatRow("$troopName Health", WarFormatters.percent(member.troopHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack vs. Player", WarFormatters.percent(member.troopAttackVsPlayer))
                    DossierStatRow("$troopName Defense vs. Player", WarFormatters.percent(member.troopDefenseVsPlayer))
                    DossierStatRow("$troopName Health vs. Player", WarFormatters.percent(member.troopHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack While Marching vs. Player", WarFormatters.percent(member.marchingAttackVsPlayer))
                    DossierStatRow("$troopName Defense While Marching vs. Player", WarFormatters.percent(member.marchingDefenseVsPlayer))
                    DossierStatRow("$troopName Health While Marching vs. Player", WarFormatters.percent(member.marchingHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack vs. Player at Seat of Power", WarFormatters.percent(member.attackVsPlayerAtSop))
                    DossierStatRow("$troopName Attack While Marching vs. Player at Seat of Power", WarFormatters.percent(member.marchingAttackVsPlayerAtSop))
                    DossierStatRow("$troopName Defense While Marching vs. Player at Seat of Power", WarFormatters.percent(member.marchingDefenseVsPlayerAtSop))
                    DossierStatRow("$troopName Health While Marching vs. Player at Seat of Power", WarFormatters.percent(member.marchingHealthVsPlayerAtSop))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Rally $troopName Attack", WarFormatters.percent(member.rallyAttack))
                    DossierStatRow("Rally $troopName Defense", WarFormatters.percent(member.rallyDefense))
                    DossierStatRow("Rally $troopName Health", WarFormatters.percent(member.rallyHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack vs. Player at Strategic Terrain", WarFormatters.percent(member.attackVsStrategicTerrain))
                    DossierStatRow("$troopName Defense vs. Player at Strategic Terrain", WarFormatters.percent(member.defenseVsStrategicTerrain))
                    DossierStatRow("$troopName Health vs. Player at Strategic Terrain", WarFormatters.percent(member.healthVsStrategicTerrain))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName vs. Player's Infantry (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsInfantry)} / ${WarFormatters.percent(member.defenseVsInfantry)} / ${WarFormatters.percent(member.healthVsInfantry)}")
                    DossierStatRow("$troopName vs. Player's Ranged (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsRanged)} / ${WarFormatters.percent(member.defenseVsRanged)} / ${WarFormatters.percent(member.healthVsRanged)}")
                    DossierStatRow("$troopName vs. Player's Cavalry (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsCavalry)} / ${WarFormatters.percent(member.defenseVsCavalry)} / ${WarFormatters.percent(member.healthVsCavalry)}")
                    DossierStatRow("$troopName vs. Player's Siege (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsSiege)} / ${WarFormatters.percent(member.defenseVsSiege)} / ${WarFormatters.percent(member.healthVsSiege)}")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (!member.shouldShowDragonStats) {
                        DossierStatRow(
                            label = "Dragon PvP Stats",
                            value = "N/A",
                            modifier = Modifier.testTag("dossier_attack_dragon_na")
                        )
                    } else {
                        Text(
                            text = if (member.isDragonCombatActive) {
                                "Dragon PvP Attack Stats — Active (Dragon Lv ${member.dragonLevel} + Gear)"
                            } else {
                                "Dragon PvP Attack Stats — Growth Tracking (Dragon Lv ${member.dragonLevel})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.amberFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        DossierStatRow("Dragon Attack", WarFormatters.percent(member.dragonAttack))
                        DossierStatRow("Dragon Defense", WarFormatters.percent(member.dragonDefense))
                        DossierStatRow("Dragon Health", WarFormatters.percent(member.dragonHealth))
                        DossierStatRow("Dragon Attack vs. Player", WarFormatters.percent(member.dragonAttackVsPlayer))
                        DossierStatRow("Dragon Defense vs. Player", WarFormatters.percent(member.dragonDefenseVsPlayer))
                        DossierStatRow("Dragon Health vs. Player", WarFormatters.percent(member.dragonHealthVsPlayer))
                        DossierStatRow("Dragon Attack While Marching vs. Player", WarFormatters.percent(member.dragonMarchingAttackVsPlayer))
                        DossierStatRow("Dragon Defense While Marching vs. Player", WarFormatters.percent(member.dragonMarchingDefenseVsPlayer))
                        DossierStatRow("Dragon Health While Marching vs. Player", WarFormatters.percent(member.dragonMarchingHealthVsPlayer))
                        DossierStatRow("Dragon Attack vs. Player at Seat of Power", WarFormatters.percent(member.dragonAttackVsPlayerAtSop))
                        DossierStatRow("Dragon Defense vs. Player at Seat of Power", WarFormatters.percent(member.dragonDefenseVsPlayerAtSop))
                        DossierStatRow("Dragon Health vs. Player at Seat of Power", WarFormatters.percent(member.dragonHealthVsPlayerAtSop))
                    }
                }
            }

            // Section 3 Details — Authentic GoT:C PvP Defense Stat Sheet (Defender, SoP Hold, Debuffs & Dragon PvP)
            item {
                ExpandableStatSection(
                    sectionNumber = "3",
                    title = "$troopName — ${strings.areaDefenseTitle} (PvP)",
                    subtitle = "Defense Loadout, vs. Player, Seat of Power Hold, Defender, Enemy Debuffs & Dragon PvP",
                    expanded = sec3Open,
                    onToggle = { sec3Open = !sec3Open }
                ) {
                    DossierStatRow("$troopName Attack (Defense Loadout)", WarFormatters.percent(member.defBaseAttack))
                    DossierStatRow("$troopName Defense (Defense Loadout)", WarFormatters.percent(member.defBaseDefense))
                    DossierStatRow("$troopName Health (Defense Loadout)", WarFormatters.percent(member.defBaseHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack vs. Player (Defense Loadout)", WarFormatters.percent(member.defAttackVsPlayer))
                    DossierStatRow("$troopName Defense vs. Player (Defense Loadout)", WarFormatters.percent(member.defDefenseVsPlayer))
                    DossierStatRow("$troopName Health vs. Player (Defense Loadout)", WarFormatters.percent(member.defHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Defense vs. Player at Seat of Power", WarFormatters.percent(member.defenseVsPlayerAtSop))
                    DossierStatRow("$troopName Health vs. Player at Seat of Power", WarFormatters.percent(member.healthVsPlayerAtSop))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Defender Attack", WarFormatters.percent(member.defenderAttack))
                    DossierStatRow("Defender Defense", WarFormatters.percent(member.defenderDefense))
                    DossierStatRow("Defender Health", WarFormatters.percent(member.defenderHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Attack While Defending Seat of Power", WarFormatters.percent(member.sopDefenderAttack))
                    DossierStatRow("$troopName Defense While Defending Seat of Power", WarFormatters.percent(member.sopDefenderDefense))
                    DossierStatRow("$troopName Health While Defending Seat of Power", WarFormatters.percent(member.sopDefenderHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Enemy Troop Attack Reduction vs. Player", WarFormatters.percent(member.enemyAttackReduction))
                    DossierStatRow("Enemy Troop Defense Reduction vs. Player", WarFormatters.percent(member.enemyDefenseReduction))
                    DossierStatRow("Enemy Troop Health Reduction vs. Player", WarFormatters.percent(member.enemyHealthReduction))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (!member.shouldShowDragonStats) {
                        DossierStatRow(
                            label = "Dragon PvP Stats",
                            value = "N/A",
                            modifier = Modifier.testTag("dossier_defense_dragon_na")
                        )
                    } else {
                        Text(
                            text = if (member.isDragonCombatActive) {
                                "Dragon PvP Defense Stats — Active (Dragon Lv ${member.dragonLevel} + Gear)"
                            } else {
                                "Dragon PvP Defense Stats — Growth Tracking (Dragon Lv ${member.dragonLevel})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.gainFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        DossierStatRow("Dragon Defender Attack", WarFormatters.percent(member.dragonDefenderAttack))
                        DossierStatRow("Dragon Defender Defense", WarFormatters.percent(member.dragonDefenderDefense))
                        DossierStatRow("Dragon Defender Health", WarFormatters.percent(member.dragonDefenderHealth))
                        DossierStatRow("Dragon Attack While Defending Seat of Power", WarFormatters.percent(member.dragonSopDefenderAttack))
                        DossierStatRow("Dragon Defense While Defending Seat of Power", WarFormatters.percent(member.dragonSopDefenderDefense))
                        DossierStatRow("Dragon Health While Defending Seat of Power", WarFormatters.percent(member.dragonSopDefenderHealth))
                    }
                    if (member.loadoutNote.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Loadout Note: ${member.loadoutNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        onTranslateNote(member.loadoutNote, currentLanguage) { translated ->
                                            translatedNote = translated
                                        }
                                    },
                                    enabled = !isTranslating,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("translate_dossier_note_button")
                                ) {
                                    if (isTranslating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = strings.translateNoteAction,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(strings.translateNoteAction)
                                    }
                                }
                            }
                            if (!translatedNote.isNullOrBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = "${currentLanguage.nativeName}: ${translatedNote.orEmpty()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(48.dp)) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove ${member.playerName}?") },
            text = { Text("This removes their current stat profile from the war room roster.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DossierStatRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = StatNumberSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}
