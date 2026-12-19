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
                    CompareLongRow("PvP Solo March Size", leftBattle.effectivePvpMarchSize, rightBattle.effectivePvpMarchSize, compact = false)
                    CompareLongRow("Player-Owned SoP March", leftBattle.effectivePlayerSopMarchSize, rightBattle.effectivePlayerSopMarchSize, compact = false)
                    CompareLongRow("Rally Capacity", leftMember.rallyCapacity, rightMember.rallyCapacity, compact = false)
                    CompareLongRow("Reinforcement Capacity", leftMember.reinforcementCapacity, rightMember.reinforcementCapacity, compact = false)
                    CompareLongRow("Keep Level", leftMember.keepLevel.toLong(), rightMember.keepLevel.toLong(), compact = false)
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

            // Area 2: Complete Attack / Offensive Combat Comparison (Atk / Def / HP)
            item {
                ComparisonSectionCard(title = "${strings.areaAttackTitle} — Atk / Def / HP (%)") {
                    ComparePercentRow(strings.baseAttack, leftMember.troopAttack, rightMember.troopAttack)
                    ComparePercentRow(strings.baseDefense, leftMember.troopDefense, rightMember.troopDefense)
                    ComparePercentRow(strings.baseHealth, leftMember.troopHealth, rightMember.troopHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow(strings.attackVsPlayer, leftMember.troopAttackVsPlayer, rightMember.troopAttackVsPlayer)
                    ComparePercentRow(strings.defenseVsPlayer, leftMember.troopDefenseVsPlayer, rightMember.troopDefenseVsPlayer)
                    ComparePercentRow(strings.healthVsPlayer, leftMember.troopHealthVsPlayer, rightMember.troopHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Marching Atk vs. Player", leftMember.marchingAttackVsPlayer, rightMember.marchingAttackVsPlayer)
                    ComparePercentRow("Marching Def vs. Player", leftMember.marchingDefenseVsPlayer, rightMember.marchingDefenseVsPlayer)
                    ComparePercentRow("Marching HP vs. Player", leftMember.marchingHealthVsPlayer, rightMember.marchingHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Attack vs. Player at SoP", leftMember.attackVsPlayerAtSop, rightMember.attackVsPlayerAtSop)
                    ComparePercentRow("Marching Atk at SoP", leftMember.marchingAttackVsPlayerAtSop, rightMember.marchingAttackVsPlayerAtSop)
                    ComparePercentRow("Marching Def at SoP", leftMember.marchingDefenseVsPlayerAtSop, rightMember.marchingDefenseVsPlayerAtSop)
                    ComparePercentRow("Marching HP at SoP", leftMember.marchingHealthVsPlayerAtSop, rightMember.marchingHealthVsPlayerAtSop)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Rally Attack", leftMember.rallyAttack, rightMember.rallyAttack)
                    ComparePercentRow("Rally Defense", leftMember.rallyDefense, rightMember.rallyDefense)
                    ComparePercentRow("Rally Health", leftMember.rallyHealth, rightMember.rallyHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Strategic Terrain Atk", leftMember.attackVsStrategicTerrain, rightMember.attackVsStrategicTerrain)
                    ComparePercentRow("Strategic Terrain Def", leftMember.defenseVsStrategicTerrain, rightMember.defenseVsStrategicTerrain)
                    ComparePercentRow("Strategic Terrain HP", leftMember.healthVsStrategicTerrain, rightMember.healthVsStrategicTerrain)
                }
            }

            // Area 3: Dedicated Defense, SoP Hold, Defender & Debuff Comparison
            item {
                ComparisonSectionCard(title = "${strings.areaDefenseTitle} (%)") {
                    ComparePercentRow("Defense Base Attack", leftMember.defBaseAttack, rightMember.defBaseAttack)
                    ComparePercentRow("Defense Base Defense", leftMember.defBaseDefense, rightMember.defBaseDefense)
                    ComparePercentRow("Defense Base Health", leftMember.defBaseHealth, rightMember.defBaseHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Defense Atk vs. Player", leftMember.defAttackVsPlayer, rightMember.defAttackVsPlayer)
                    ComparePercentRow("Defense Def vs. Player", leftMember.defDefenseVsPlayer, rightMember.defDefenseVsPlayer)
                    ComparePercentRow("Defense HP vs. Player", leftMember.defHealthVsPlayer, rightMember.defHealthVsPlayer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow(strings.defenseVsPlayerSop, leftMember.defenseVsPlayerAtSop, rightMember.defenseVsPlayerAtSop)
                    ComparePercentRow(strings.healthVsPlayerSop, leftMember.healthVsPlayerAtSop, rightMember.healthVsPlayerAtSop)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow(strings.defenderAttack, leftMember.defenderAttack, rightMember.defenderAttack)
                    ComparePercentRow(strings.defenderDefense, leftMember.defenderDefense, rightMember.defenderDefense)
                    ComparePercentRow(strings.defenderHealth, leftMember.defenderHealth, rightMember.defenderHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("SoP Defend Attack", leftMember.sopDefenderAttack, rightMember.sopDefenderAttack)
                    ComparePercentRow("SoP Defend Defense", leftMember.sopDefenderDefense, rightMember.sopDefenderDefense)
                    ComparePercentRow("SoP Defend Health", leftMember.sopDefenderHealth, rightMember.sopDefenderHealth)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparePercentRow("Enemy Atk Reduction", leftMember.enemyAttackReduction, rightMember.enemyAttackReduction)
                    ComparePercentRow("Enemy Def Reduction", leftMember.enemyDefenseReduction, rightMember.enemyDefenseReduction)
                    ComparePercentRow("Enemy HP Reduction", leftMember.enemyHealthReduction, rightMember.enemyHealthReduction)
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
