package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.GotBattleEngine
import com.example.model.CounterRelation
import com.example.model.EnemyTroopTarget
import com.example.model.MainTroop
import com.example.model.MissionMode
import com.example.model.PlayerStatProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatMetricPill
import com.example.ui.components.TroopBadge
import com.example.ui.components.WarFormatters
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.theme.StatNumberLarge
import com.example.ui.theme.StatNumberSmall

@Composable
fun RallyBuilderScreen(
    members: List<PlayerStatProfile>,
    missionMode: MissionMode,
    enemyTarget: EnemyTroopTarget,
    selectedLeaderId: String?,
    selectedJoinerIds: Set<String>,
    onMissionModeChange: (MissionMode) -> Unit,
    onEnemyTargetChange: (EnemyTroopTarget) -> Unit,
    onSelectLeader: (String) -> Unit,
    onToggleJoiner: (String) -> Unit,
    onClearJoiners: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalWarLedgerColors.current
    val strings = LocalWarStrings.current

    val leaderCandidates = remember(members, missionMode) {
        if (missionMode == MissionMode.SOP_DEFENSE) {
            members.sortedByDescending { it.reinforcementCapacity }
        } else {
            members.sortedByDescending { it.rallyCapacity }
        }
    }

    val activeLeader = remember(leaderCandidates, selectedLeaderId) {
        leaderCandidates.firstOrNull { it.id == selectedLeaderId } ?: leaderCandidates.firstOrNull()
    }

    val joinerMembers = remember(members, activeLeader, selectedJoinerIds) {
        members.filter { it.id != activeLeader?.id && it.id in selectedJoinerIds }
    }

    val squad = remember(missionMode, enemyTarget, activeLeader, joinerMembers) {
        GotBattleEngine.buildRallySquad(
            missionMode = missionMode,
            enemyTarget = enemyTarget,
            leader = activeLeader,
            joiners = joinerMembers
        )
    }

    val availableJoiners = remember(members, activeLeader) {
        members.filter { it.id != activeLeader?.id }
            .sortedByDescending { it.effectiveMarchPower }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (members.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.MilitaryTech,
                    title = "Add Players to Plan Rallies",
                    body = "Once your team submits stats, pick a Rally or Wall Leader and tap joiners to see live troop cap fill and combined Effective Rally Power."
                )
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mission Mode & Enemy Matchup Controls
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.rallyBuilderTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Mission Type",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MissionMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = missionMode == mode,
                                    onClick = { onMissionModeChange(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("mission_${mode.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = missionMode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "Enemy Frontline Troop (Counter Triangle)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EnemyTroopTarget.entries.forEach { target ->
                                FilterChip(
                                    selected = enemyTarget == target,
                                    onClick = { onEnemyTargetChange(target) },
                                    label = { Text(target.label) },
                                    modifier = Modifier.testTag("enemy_${target.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Combined Rally Power & Capacity Fill Summary Card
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
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ext.amberBg.copy(alpha = 0.72f)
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
                                        text = if (missionMode == MissionMode.SOP_DEFENSE) "Combined Wall Defense Power" else "Combined Effective Rally Power",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.amberFg
                                    )
                                    Text(
                                        text = "${squad.participants.size} player${if (squad.participants.size == 1) "" else "s"} • Raw ${WarFormatters.compact(squad.totalRawPower)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = WarFormatters.compact(squad.totalEffectivePower),
                                    style = StatNumberLarge,
                                    color = ext.amberFg,
                                    modifier = Modifier.testTag("rally_total_effective_power")
                                )
                            }
                        }

                        // Capacity Bar
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (missionMode == MissionMode.SOP_DEFENSE) "Reinforcement Wall Fill" else "Rally Capacity Fill",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = "${WarFormatters.integer(squad.totalEffectiveTroops)} / ${WarFormatters.integer(squad.capacityLimit)}",
                                    style = StatNumberSmall,
                                    color = if (squad.overflowTroops > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { squad.fillFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                                color = if (squad.overflowTroops > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        }

                        if (squad.overflowTroops > 0L) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Overflow: ${WarFormatters.integer(squad.overflowTroops)} excess troops truncated by leader's cap.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        // Troop Composition Bar
                        if (squad.totalEffectiveTroops > 0L) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Troop Composition", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "INF ${(squad.infantryShare * 100).toInt()}% • RNG ${(squad.rangedShare * 100).toInt()}% • CAV ${(squad.cavalryShare * 100).toInt()}%",
                                        style = StatNumberSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                ) {
                                    if (squad.infantryShare > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(squad.infantryShare)
                                                .height(8.dp)
                                                .background(ext.troopForeground(MainTroop.INFANTRY))
                                        )
                                    }
                                    if (squad.rangedShare > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(squad.rangedShare)
                                                .height(8.dp)
                                                .background(ext.troopForeground(MainTroop.RANGED))
                                        )
                                    }
                                    if (squad.cavalryShare > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(squad.cavalryShare)
                                                .height(8.dp)
                                                .background(ext.troopForeground(MainTroop.CAVALRY))
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = squad.tacticalNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Leader Selector (Sorted by Rally Cap or Reinforce Cap)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (missionMode == MissionMode.SOP_DEFENSE) "1. Select Wall Holder (Ranked by Reinforce Cap)" else "1. Select Rally Leader (Ranked by Rally Cap)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        leaderCandidates.forEach { candidate ->
                            val isSelected = candidate.id == activeLeader?.id
                            val capValue = if (missionMode == MissionMode.SOP_DEFENSE) {
                                candidate.reinforcementCapacity
                            } else {
                                candidate.rallyCapacity
                            }
                            Card(
                                modifier = Modifier
                                    .width(196.dp)
                                    .clickable { onSelectLeader(candidate.id) }
                                    .testTag("rally_leader_${candidate.id}"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = candidate.playerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TroopBadge(troop = candidate.troopEnum(), tier = candidate.troopTier)
                                    Text(
                                        text = if (capValue > 0L) "Cap: ${WarFormatters.integer(capValue)}" else "Est. Cap (set Great Hall)",
                                        style = StatNumberSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Joiner Checklist Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "2. Tap Joiners (${joinerMembers.size} selected)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (joinerMembers.isNotEmpty()) {
                        TextButton(
                            onClick = onClearJoiners,
                            modifier = Modifier.testTag("clear_rally_joiners_button")
                        ) {
                            Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            // Joiner Cards
            items(availableJoiners, key = { it.id }) { member ->
                val isSelected = member.id in selectedJoinerIds
                val calc = remember(member, missionMode, enemyTarget) {
                    GotBattleEngine.calculate(member, enemyTarget)
                }
                val missionMarch = when (missionMode) {
                    MissionMode.PVP_KEEP -> calc.effectivePvpMarchSize
                    MissionMode.PLAYER_SOP -> calc.effectivePlayerSopMarchSize
                    MissionMode.UNOWNED_SOP -> calc.effectiveUnownedSopMarchSize
                    MissionMode.SOP_DEFENSE -> calc.effectiveSopReinforceSize
                }
                val relation = GotBattleEngine.counterRelation(member.troopEnum(), enemyTarget)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleJoiner(member.id) }
                        .testTag("rally_joiner_${member.id}"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleJoiner(member.id) }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = member.playerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TroopBadge(troop = member.troopEnum(), tier = member.troopTier)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "March ${WarFormatters.integer(missionMarch)} • Power ${WarFormatters.compact(if (missionMode == MissionMode.SOP_DEFENSE) calc.defendingEffectivePower else calc.effectiveMarchPower)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (enemyTarget != EnemyTroopTarget.NONE && relation != CounterRelation.NEUTRAL) {
                                Text(
                                    text = relation.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (relation == CounterRelation.STRONG) ext.gainFg else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}
