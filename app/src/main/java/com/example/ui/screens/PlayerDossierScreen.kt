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
                                label = "PvP Solo March",
                                value = WarFormatters.integer(battle.effectivePvpMarchSize),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricPill(
                                label = "Player SoP March",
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

            // Section 1 Details
            item {
                ExpandableStatSection(
                    sectionNumber = "1",
                    title = strings.areaCapacitiesTitle,
                    subtitle = "Deployment caps & Seat of Power bonuses",
                    expanded = sec1Open,
                    onToggle = { sec1Open = !sec1Open }
                ) {
                    DossierStatRow("Rally Capacity (Great Hall + Gear)", WarFormatters.integer(member.rallyCapacity))
                    DossierStatRow("Reinforcement Capacity (Rookery + Gear)", WarFormatters.integer(member.reinforcementCapacity))
                    DossierStatRow("March Slots", "+${member.marchSlots}")
                    DossierStatRow("Base March Size", "+${WarFormatters.integer(member.marchSize)}")
                    DossierStatRow("Single March Size vs. Player", "+${WarFormatters.integer(member.singleMarchSizeVsPlayer)}")
                    DossierStatRow("March Size vs. Player Owned SoP", "+${WarFormatters.integer(member.marchSizeVsPlayerOwnedSop)}")
                    DossierStatRow("March Size vs. Seats of Power", "+${WarFormatters.integer(member.marchSizeVsSop)}")
                    DossierStatRow("March Size Reinforcing SoP", "+${WarFormatters.integer(member.marchSizeReinforcingSop)}")
                    DossierStatRow("March Size Reinforcing Own SoP", "+${WarFormatters.integer(member.marchSizeReinforcingOwnSop)}")
                    DossierStatRow("March Size vs. Strategic Terrain", "+${WarFormatters.integer(member.marchSizeVsStrategicTerrain)}")
                    DossierStatRow("Percent Increase to Max March Size", WarFormatters.percent(member.percentMaxMarchSize))
                }
            }

            // Section 2 Details — Complete Attack / Offensive Combat Stats (Atk / Def / HP)
            item {
                ExpandableStatSection(
                    sectionNumber = "2",
                    title = "$troopName — ${strings.areaAttackTitle} (Atk / Def / HP)",
                    subtitle = "Base, vs. Player, While Marching, SoP, Rally, Terrain & Counters",
                    expanded = sec2Open,
                    onToggle = { sec2Open = !sec2Open }
                ) {
                    DossierStatRow("$troopName ${strings.baseAttack}", WarFormatters.percent(member.troopAttack))
                    DossierStatRow("$troopName ${strings.baseDefense}", WarFormatters.percent(member.troopDefense))
                    DossierStatRow("$troopName ${strings.baseHealth}", WarFormatters.percent(member.troopHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName ${strings.attackVsPlayer}", WarFormatters.percent(member.troopAttackVsPlayer))
                    DossierStatRow("$troopName ${strings.defenseVsPlayer}", WarFormatters.percent(member.troopDefenseVsPlayer))
                    DossierStatRow("$troopName ${strings.healthVsPlayer}", WarFormatters.percent(member.troopHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Attack While Marching vs. Player", WarFormatters.percent(member.marchingAttackVsPlayer))
                    DossierStatRow("Defense While Marching vs. Player", WarFormatters.percent(member.marchingDefenseVsPlayer))
                    DossierStatRow("Health While Marching vs. Player", WarFormatters.percent(member.marchingHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Attack vs. Player at SoP", WarFormatters.percent(member.attackVsPlayerAtSop))
                    DossierStatRow("Attack While Marching vs. Player at SoP", WarFormatters.percent(member.marchingAttackVsPlayerAtSop))
                    DossierStatRow("Defense While Marching vs. Player at SoP", WarFormatters.percent(member.marchingDefenseVsPlayerAtSop))
                    DossierStatRow("Health While Marching vs. Player at SoP", WarFormatters.percent(member.marchingHealthVsPlayerAtSop))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Rally Attack", WarFormatters.percent(member.rallyAttack))
                    DossierStatRow("Rally Defense", WarFormatters.percent(member.rallyDefense))
                    DossierStatRow("Rally Health", WarFormatters.percent(member.rallyHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Attack vs. Strategic Terrain", WarFormatters.percent(member.attackVsStrategicTerrain))
                    DossierStatRow("Defense vs. Strategic Terrain", WarFormatters.percent(member.defenseVsStrategicTerrain))
                    DossierStatRow("Health vs. Strategic Terrain", WarFormatters.percent(member.healthVsStrategicTerrain))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("vs. Infantry (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsInfantry)} / ${WarFormatters.percent(member.defenseVsInfantry)} / ${WarFormatters.percent(member.healthVsInfantry)}")
                    DossierStatRow("vs. Ranged (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsRanged)} / ${WarFormatters.percent(member.defenseVsRanged)} / ${WarFormatters.percent(member.healthVsRanged)}")
                    DossierStatRow("vs. Cavalry (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsCavalry)} / ${WarFormatters.percent(member.defenseVsCavalry)} / ${WarFormatters.percent(member.healthVsCavalry)}")
                    DossierStatRow("vs. Siege (Atk / Def / HP)", "${WarFormatters.percent(member.attackVsSiege)} / ${WarFormatters.percent(member.defenseVsSiege)} / ${WarFormatters.percent(member.healthVsSiege)}")
                }
            }

            // Section 3 Details — Dedicated Defense, SoP Hold, Defender & Debuff Stats Area
            item {
                ExpandableStatSection(
                    sectionNumber = "3",
                    title = "$troopName — ${strings.areaDefenseTitle}",
                    subtitle = "Base Defense, vs. Player, SoP Hold, Keep Defender, Reinforcing SoP & Enemy Debuffs",
                    expanded = sec3Open,
                    onToggle = { sec3Open = !sec3Open }
                ) {
                    DossierStatRow("$troopName Defense Base Attack", WarFormatters.percent(member.defBaseAttack))
                    DossierStatRow("$troopName Defense Base Defense", WarFormatters.percent(member.defBaseDefense))
                    DossierStatRow("$troopName Defense Base Health", WarFormatters.percent(member.defBaseHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName Defense Atk vs. Player", WarFormatters.percent(member.defAttackVsPlayer))
                    DossierStatRow("$troopName Defense Def vs. Player", WarFormatters.percent(member.defDefenseVsPlayer))
                    DossierStatRow("$troopName Defense HP vs. Player", WarFormatters.percent(member.defHealthVsPlayer))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("$troopName ${strings.defenseVsPlayerSop}", WarFormatters.percent(member.defenseVsPlayerAtSop))
                    DossierStatRow("$troopName ${strings.healthVsPlayerSop}", WarFormatters.percent(member.healthVsPlayerAtSop))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow(strings.defenderAttack, WarFormatters.percent(member.defenderAttack))
                    DossierStatRow(strings.defenderDefense, WarFormatters.percent(member.defenderDefense))
                    DossierStatRow(strings.defenderHealth, WarFormatters.percent(member.defenderHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Attack Defending / Reinforcing SoP", WarFormatters.percent(member.sopDefenderAttack))
                    DossierStatRow("Defense Defending / Reinforcing SoP", WarFormatters.percent(member.sopDefenderDefense))
                    DossierStatRow("Health Defending / Reinforcing SoP", WarFormatters.percent(member.sopDefenderHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DossierStatRow("Enemy Attack Reduction", WarFormatters.percent(member.enemyAttackReduction))
                    DossierStatRow("Enemy Defense Reduction", WarFormatters.percent(member.enemyDefenseReduction))
                    DossierStatRow("Enemy Health Reduction", WarFormatters.percent(member.enemyHealthReduction))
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
private fun DossierStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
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
