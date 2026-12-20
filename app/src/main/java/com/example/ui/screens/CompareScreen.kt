package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.GotBattleEngine
import com.example.model.PlayerStatProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TroopBadge
import com.example.ui.components.WarFormatters
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.theme.StatNumberSmall

@Composable
fun CompareScreen(
    members: List<PlayerStatProfile>,
    leftMemberId: String?,
    rightMemberId: String?,
    onSelectLeft: (String) -> Unit,
    onSelectRight: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalWarStrings.current
    val sorted = remember(members) { members.sortedByDescending { it.effectiveMarchPower } }
    val leftMember = remember(sorted, leftMemberId) {
        sorted.firstOrNull { it.id == leftMemberId } ?: sorted.firstOrNull()
    }
    val rightMember = remember(sorted, rightMemberId, leftMember) {
        sorted.firstOrNull { it.id == rightMemberId }
            ?: sorted.firstOrNull { it.id != leftMember?.id }
            ?: leftMember
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (sorted.size < 2 || leftMember == null || rightMember == null) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.CompareArrows,
                    title = "Need At Least 2 Players",
                    body = "Submit stats for at least two players in this War Room to compare March Power, Rally Capacity, and combat stats side-by-side."
                )
            }
            return@Box
        }

        val leftBattle = remember(leftMember) { GotBattleEngine.calculate(leftMember) }
        val rightBattle = remember(rightMember) { GotBattleEngine.calculate(rightMember) }
        val leftAttacksRight = remember(leftMember, rightMember) {
            GotBattleEngine.simulateCombatRound(attacker = leftMember, defender = rightMember)
        }
        val rightAttacksLeft = remember(leftMember, rightMember) {
            GotBattleEngine.simulateCombatRound(attacker = rightMember, defender = leftMember)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Player Selector Header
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
                            text = strings.compareTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlayerPickerDropdown(
                                selected = leftMember,
                                options = sorted,
                                onSelect = onSelectLeft,
                                tag = "compare_left_picker",
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onSelectLeft(rightMember.id)
                                    onSelectRight(leftMember.id)
                                },
                                modifier = Modifier.testTag("compare_swap_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Swap compared players",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            PlayerPickerDropdown(
                                selected = rightMember,
                                options = sorted,
                                onSelect = onSelectRight,
                                tag = "compare_right_picker",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TroopBadge(troop = leftMember.troopEnum(), tier = leftMember.troopTier)
                            TroopBadge(troop = rightMember.troopEnum(), tier = rightMember.troopTier)
                        }
                    }
                }
            }

            // Headline Combat Power & Capacities
            item {
                ComparisonSectionCard(title = "Battle Power & Capacities") {
                    CompareLongRow("Effective Attack March Power", leftBattle.effectiveMarchPower, rightBattle.effectiveMarchPower, compact = true)
                    CompareLongRow("Effective Defense Power", leftBattle.defendingEffectivePower, rightBattle.defendingEffectivePower, compact = true)
                    CompareLongRow("March Size vs. Player", leftBattle.effectivePvpMarchSize, rightBattle.effectivePvpMarchSize, compact = false)
                    CompareLongRow("March Size vs. Player Owned SoP", leftBattle.effectivePlayerSopMarchSize, rightBattle.effectivePlayerSopMarchSize, compact = false)
                    CompareLongRow("March Size vs. Neutral SoP", leftBattle.effectiveUnownedSopMarchSize, rightBattle.effectiveUnownedSopMarchSize, compact = false)
                    CompareLongRow("Rally Capacity", leftMember.rallyCapacity, rightMember.rallyCapacity, compact = false)
                    CompareLongRow("Reinforcement Capacity", leftMember.reinforcementCapacity, rightMember.reinforcementCapacity, compact = false)
                    CompareLongRow("Keep Level", leftMember.keepLevel.toLong(), rightMember.keepLevel.toLong(), compact = false)
                    CompareLongRow("Dragon Level", leftMember.dragonLevel.toLong(), rightMember.dragonLevel.toLong(), compact = false)
                    CompareLongRow("Total Account Power", leftMember.accountPower, rightMember.accountPower, compact = true)
                }
            }

            // Head-to-Head Combat Resolution & Damage (Exact GoT:C Round Formula)
            item {
                ComparisonSectionCard(title = "Combat Resolution (Per Round)") {
                    CompareLongRow(
                        label = "Raw Outgoing Damage",
                        left = leftAttacksRight.rawOutgoingDamage.toLong(),
                        right = rightAttacksLeft.rawOutgoingDamage.toLong(),
                        compact = true
                    )
                    CompareLongRow(
                        label = "Mitigated Dmg Inflicted",
                        left = leftAttacksRight.mitigatedDamageTaken.toLong(),
                        right = rightAttacksLeft.mitigatedDamageTaken.toLong(),
                        compact = true
                    )
                    CompareLongRow(
                        label = "Enemy Troops Lost / Rd",
                        left = leftAttacksRight.defenderTroopsLostPerRound,
                        right = rightAttacksLeft.defenderTroopsLostPerRound,
                        compact = false
                    )
                    ComparePercentRow(
                        label = "Wall Dmg Mitigated",
                        left = rightAttacksLeft.defenseMitigationPercent,
                        right = leftAttacksRight.defenseMitigationPercent
                    )
                    Text(
                        text = "${leftMember.playerName} (${leftAttacksRight.triangleMultiplier}× tri) vs ${rightMember.playerName} (${rightAttacksLeft.triangleMultiplier}× tri) • Attack uses Area 2, Defense uses Area 3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Stacked Offensive & Defensive Stats
            item {
                ComparisonSectionCard(title = "Stacked Combat Multipliers (%)") {
                    ComparePercentRow("Attack Area Stacked Atk", leftBattle.stackedMarchingAttack, rightBattle.stackedMarchingAttack)
                    ComparePercentRow("Attack Area Stacked Def", leftBattle.stackedMarchingDefense, rightBattle.stackedMarchingDefense)
                    ComparePercentRow("Attack Area Stacked HP", leftBattle.stackedMarchingHealth, rightBattle.stackedMarchingHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Defense Area Stacked Atk", leftBattle.stackedDefendingAttack, rightBattle.stackedDefendingAttack)
                    ComparePercentRow("Defense Area Stacked Def", leftBattle.stackedDefendingDefense, rightBattle.stackedDefendingDefense)
                    ComparePercentRow("Defense Area Stacked HP", leftBattle.stackedDefendingHealth, rightBattle.stackedDefendingHealth)
                }
            }

            // Area 2: Authentic GoT:C PvP Attack Comparison (Atk / Def / HP + Dragon PvP)
            item {
                ComparisonSectionCard(title = "${strings.areaAttackTitle} — PvP (%)") {
                    ComparePercentRow("Troop Attack", leftMember.troopAttack, rightMember.troopAttack)
                    ComparePercentRow("Troop Defense", leftMember.troopDefense, rightMember.troopDefense)
                    ComparePercentRow("Troop Health", leftMember.troopHealth, rightMember.troopHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack vs. Player", leftMember.troopAttackVsPlayer, rightMember.troopAttackVsPlayer)
                    ComparePercentRow("Defense vs. Player", leftMember.troopDefenseVsPlayer, rightMember.troopDefenseVsPlayer)
                    ComparePercentRow("Health vs. Player", leftMember.troopHealthVsPlayer, rightMember.troopHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack While Marching vs. Player", leftMember.marchingAttackVsPlayer, rightMember.marchingAttackVsPlayer)
                    ComparePercentRow("Defense While Marching vs. Player", leftMember.marchingDefenseVsPlayer, rightMember.marchingDefenseVsPlayer)
                    ComparePercentRow("Health While Marching vs. Player", leftMember.marchingHealthVsPlayer, rightMember.marchingHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack vs. Player at Seat of Power", leftMember.attackVsPlayerAtSop, rightMember.attackVsPlayerAtSop)
                    ComparePercentRow("Attack While Marching vs. Player at SoP", leftMember.marchingAttackVsPlayerAtSop, rightMember.marchingAttackVsPlayerAtSop)
                    ComparePercentRow("Defense While Marching vs. Player at SoP", leftMember.marchingDefenseVsPlayerAtSop, rightMember.marchingDefenseVsPlayerAtSop)
                    ComparePercentRow("Health While Marching vs. Player at SoP", leftMember.marchingHealthVsPlayerAtSop, rightMember.marchingHealthVsPlayerAtSop)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Rally Troop Attack", leftMember.rallyAttack, rightMember.rallyAttack)
                    ComparePercentRow("Rally Troop Defense", leftMember.rallyDefense, rightMember.rallyDefense)
                    ComparePercentRow("Rally Troop Health", leftMember.rallyHealth, rightMember.rallyHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack vs. Player at Strategic Terrain", leftMember.attackVsStrategicTerrain, rightMember.attackVsStrategicTerrain)
                    ComparePercentRow("Defense vs. Player at Strategic Terrain", leftMember.defenseVsStrategicTerrain, rightMember.defenseVsStrategicTerrain)
                    ComparePercentRow("Health vs. Player at Strategic Terrain", leftMember.healthVsStrategicTerrain, rightMember.healthVsStrategicTerrain)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (!leftMember.shouldShowDragonStats && !rightMember.shouldShowDragonStats) {
                        CompareRowVisual(
                            label = "Dragon PvP Stats",
                            leftText = "N/A",
                            rightText = "N/A",
                            leftWins = false,
                            rightWins = false
                        )
                    } else {
                        CompareDragonPercentRow("Dragon Attack", leftMember.shouldShowDragonStats, leftMember.dragonAttack, rightMember.shouldShowDragonStats, rightMember.dragonAttack)
                        CompareDragonPercentRow("Dragon Defense", leftMember.shouldShowDragonStats, leftMember.dragonDefense, rightMember.shouldShowDragonStats, rightMember.dragonDefense)
                        CompareDragonPercentRow("Dragon Health", leftMember.shouldShowDragonStats, leftMember.dragonHealth, rightMember.shouldShowDragonStats, rightMember.dragonHealth)
                        CompareDragonPercentRow("Dragon Attack vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonAttackVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonAttackVsPlayer)
                        CompareDragonPercentRow("Dragon Defense vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonDefenseVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonDefenseVsPlayer)
                        CompareDragonPercentRow("Dragon Health vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonHealthVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonHealthVsPlayer)
                        CompareDragonPercentRow("Dragon Attack While Marching vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonMarchingAttackVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonMarchingAttackVsPlayer)
                        CompareDragonPercentRow("Dragon Defense While Marching vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonMarchingDefenseVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonMarchingDefenseVsPlayer)
                        CompareDragonPercentRow("Dragon Health While Marching vs. Player", leftMember.shouldShowDragonStats, leftMember.dragonMarchingHealthVsPlayer, rightMember.shouldShowDragonStats, rightMember.dragonMarchingHealthVsPlayer)
                        CompareDragonPercentRow("Dragon Attack vs. Player at SoP", leftMember.shouldShowDragonStats, leftMember.dragonAttackVsPlayerAtSop, rightMember.shouldShowDragonStats, rightMember.dragonAttackVsPlayerAtSop)
                        CompareDragonPercentRow("Dragon Defense vs. Player at SoP", leftMember.shouldShowDragonStats, leftMember.dragonDefenseVsPlayerAtSop, rightMember.shouldShowDragonStats, rightMember.dragonDefenseVsPlayerAtSop)
                        CompareDragonPercentRow("Dragon Health vs. Player at SoP", leftMember.shouldShowDragonStats, leftMember.dragonHealthVsPlayerAtSop, rightMember.shouldShowDragonStats, rightMember.dragonHealthVsPlayerAtSop)
                    }
                }
            }

            // Area 3: Authentic GoT:C PvP Defense Comparison (Defender, SoP Hold, Debuffs & Dragon PvP)
            item {
                ComparisonSectionCard(title = "${strings.areaDefenseTitle} — PvP (%)") {
                    ComparePercentRow("Troop Attack (Defense)", leftMember.defBaseAttack, rightMember.defBaseAttack)
                    ComparePercentRow("Troop Defense (Defense)", leftMember.defBaseDefense, rightMember.defBaseDefense)
                    ComparePercentRow("Troop Health (Defense)", leftMember.defBaseHealth, rightMember.defBaseHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack vs. Player (Defense)", leftMember.defAttackVsPlayer, rightMember.defAttackVsPlayer)
                    ComparePercentRow("Defense vs. Player (Defense)", leftMember.defDefenseVsPlayer, rightMember.defDefenseVsPlayer)
                    ComparePercentRow("Health vs. Player (Defense)", leftMember.defHealthVsPlayer, rightMember.defHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Defense vs. Player at Seat of Power", leftMember.defenseVsPlayerAtSop, rightMember.defenseVsPlayerAtSop)
                    ComparePercentRow("Health vs. Player at Seat of Power", leftMember.healthVsPlayerAtSop, rightMember.healthVsPlayerAtSop)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Defender Attack", leftMember.defenderAttack, rightMember.defenderAttack)
                    ComparePercentRow("Defender Defense", leftMember.defenderDefense, rightMember.defenderDefense)
                    ComparePercentRow("Defender Health", leftMember.defenderHealth, rightMember.defenderHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack While Defending Seat of Power", leftMember.sopDefenderAttack, rightMember.sopDefenderAttack)
                    ComparePercentRow("Defense While Defending Seat of Power", leftMember.sopDefenderDefense, rightMember.sopDefenderDefense)
                    ComparePercentRow("Health While Defending Seat of Power", leftMember.sopDefenderHealth, rightMember.sopDefenderHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Enemy Troop Attack Reduction vs. Player", leftMember.enemyAttackReduction, rightMember.enemyAttackReduction)
                    ComparePercentRow("Enemy Troop Defense Reduction vs. Player", leftMember.enemyDefenseReduction, rightMember.enemyDefenseReduction)
                    ComparePercentRow("Enemy Troop Health Reduction vs. Player", leftMember.enemyHealthReduction, rightMember.enemyHealthReduction)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (!leftMember.shouldShowDragonStats && !rightMember.shouldShowDragonStats) {
                        CompareRowVisual(
                            label = "Dragon PvP Stats",
                            leftText = "N/A",
                            rightText = "N/A",
                            leftWins = false,
                            rightWins = false
                        )
                    } else {
                        CompareDragonPercentRow("Dragon Defender Attack", leftMember.shouldShowDragonStats, leftMember.dragonDefenderAttack, rightMember.shouldShowDragonStats, rightMember.dragonDefenderAttack)
                        CompareDragonPercentRow("Dragon Defender Defense", leftMember.shouldShowDragonStats, leftMember.dragonDefenderDefense, rightMember.shouldShowDragonStats, rightMember.dragonDefenderDefense)
                        CompareDragonPercentRow("Dragon Defender Health", leftMember.shouldShowDragonStats, leftMember.dragonDefenderHealth, rightMember.shouldShowDragonStats, rightMember.dragonDefenderHealth)
                        CompareDragonPercentRow("Dragon Attack Defending SoP", leftMember.shouldShowDragonStats, leftMember.dragonSopDefenderAttack, rightMember.shouldShowDragonStats, rightMember.dragonSopDefenderAttack)
                        CompareDragonPercentRow("Dragon Defense Defending SoP", leftMember.shouldShowDragonStats, leftMember.dragonSopDefenderDefense, rightMember.shouldShowDragonStats, rightMember.dragonSopDefenderDefense)
                        CompareDragonPercentRow("Dragon Health Defending SoP", leftMember.shouldShowDragonStats, leftMember.dragonSopDefenderHealth, rightMember.shouldShowDragonStats, rightMember.dragonSopDefenderHealth)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun PlayerPickerDropdown(
    selected: PlayerStatProfile,
    options: List<PlayerStatProfile>,
    onSelect: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(tag)
        ) {
            Text(
                text = selected.playerName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { player ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(player.playerName, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "K${player.keepLevel} • ${player.troopEnum().shortLabel} T${player.troopTier} • ${WarFormatters.compact(player.effectiveMarchPower)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onSelect(player.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ComparisonSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun CompareLongRow(label: String, left: Long, right: Long, compact: Boolean) {
    val leftStr = if (compact) WarFormatters.compact(left) else WarFormatters.integer(left)
    val rightStr = if (compact) WarFormatters.compact(right) else WarFormatters.integer(right)
    CompareRowVisual(
        label = label,
        leftText = leftStr,
        rightText = rightStr,
        leftWins = left > right,
        rightWins = right > left
    )
}

@Composable
private fun ComparePercentRow(label: String, left: Double, right: Double) {
    CompareRowVisual(
        label = label,
        leftText = WarFormatters.percent(left),
        rightText = WarFormatters.percent(right),
        leftWins = left > right + 0.001,
        rightWins = right > left + 0.001
    )
}

@Composable
private fun CompareDragonPercentRow(
    label: String,
    leftEnabled: Boolean,
    leftValue: Double,
    rightEnabled: Boolean,
    rightValue: Double
) {
    val leftEffective = if (leftEnabled) leftValue else -1.0
    val rightEffective = if (rightEnabled) rightValue else -1.0
    CompareRowVisual(
        label = label,
        leftText = if (leftEnabled) WarFormatters.percent(leftValue) else "N/A",
        rightText = if (rightEnabled) WarFormatters.percent(rightValue) else "N/A",
        leftWins = leftEnabled && (!rightEnabled || leftEffective > rightEffective + 0.001),
        rightWins = rightEnabled && (!leftEnabled || rightEffective > leftEffective + 0.001)
    )
}

@Composable
private fun CompareRowVisual(
    label: String,
    leftText: String,
    rightText: String,
    leftWins: Boolean,
    rightWins: Boolean
) {
    val ext = LocalWarLedgerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            color = if (leftWins) ext.gainBg else MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Text(
                text = leftText,
                style = StatNumberSmall,
                color = if (leftWins) ext.gainFg else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (leftWins) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.weight(1.1f)
        )

        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            color = if (rightWins) ext.gainBg else MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Text(
                text = rightText,
                style = StatNumberSmall,
                color = if (rightWins) ext.gainFg else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (rightWins) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}
