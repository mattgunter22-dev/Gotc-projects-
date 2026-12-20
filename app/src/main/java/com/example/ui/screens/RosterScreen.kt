package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.InviteType
import com.example.model.MainTroop
import com.example.model.PlayerStatProfile
import com.example.model.RosterSortOption
import com.example.model.Team
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatMetricPill
import com.example.ui.components.TroopBadge
import com.example.ui.components.WarFormatters
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.theme.StatNumberLarge
import com.example.ui.theme.StatNumberSmall
import com.example.ui.viewmodel.UiState

@Composable
fun RosterScreen(
    team: Team,
    isWarLeader: Boolean,
    isTeamCreator: Boolean,
    isSaving: Boolean,
    membersState: UiState<List<PlayerStatProfile>>,
    filterTroop: MainTroop?,
    filterTag: String?,
    sortOption: RosterSortOption,
    searchQuery: String,
    onFilterTroopChange: (MainTroop?) -> Unit,
    onFilterTagChange: (String?) -> Unit,
    onSortChange: (RosterSortOption) -> Unit,
    onSearchChange: (String) -> Unit,
    onInspectMember: (PlayerStatProfile) -> Unit,
    onNavigateToSubmit: () -> Unit,
    onCopyCode: (label: String, code: String) -> Unit,
    onRotateCode: (InviteType) -> Unit,
    onLeaveTeam: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showPrivacyCodesDialog by remember { mutableStateOf(false) }
    val ext = LocalWarLedgerColors.current

    val allMembers = (membersState as? UiState.Success)?.data ?: emptyList()
    val distinctTags = remember(allMembers) {
        allMembers.mapNotNull { it.allegianceTag.trim().takeIf { tag -> tag.isNotBlank() } }
            .distinct()
            .sorted()
    }

    val filteredAndSorted by remember(allMembers, filterTroop, filterTag, sortOption, searchQuery) {
        derivedStateOf {
            allMembers
                .filter { member ->
                    (filterTroop == null || member.troopEnum() == filterTroop) &&
                        (filterTag == null || member.allegianceTag.equals(filterTag, ignoreCase = true)) &&
                        (searchQuery.isBlank() ||
                            member.playerName.contains(searchQuery, ignoreCase = true) ||
                            member.allegianceTag.contains(searchQuery, ignoreCase = true))
                }
                .sortedByDescending { m ->
                    when (sortOption) {
                        RosterSortOption.EFFECTIVE_MARCH_POWER -> m.effectiveMarchPower.toDouble()
                        RosterSortOption.PVP_MARCH_SIZE -> m.effectivePvpMarchSize.toDouble()
                        RosterSortOption.RALLY_CAPACITY -> m.rallyCapacity.toDouble()
                        RosterSortOption.REINFORCEMENT_CAPACITY -> m.reinforcementCapacity.toDouble()
                        RosterSortOption.STACKED_MARCHING_ATTACK -> m.stackedMarchingAttack
                        RosterSortOption.KEEP_LEVEL -> m.keepLevel.toDouble()
                        RosterSortOption.ACCOUNT_POWER -> m.accountPower.toDouble()
                    }
                }
        }
    }

    val topRallyLeader = remember(allMembers) { allMembers.maxByOrNull { it.rallyCapacity } }
    val top5MarchPower = remember(allMembers) {
        allMembers.sortedByDescending { it.effectiveMarchPower }.take(5).sumOf { it.effectiveMarchPower }
    }
    val infCount = remember(allMembers) { allMembers.count { it.troopEnum() == MainTroop.INFANTRY } }
    val rngCount = remember(allMembers) { allMembers.count { it.troopEnum() == MainTroop.RANGED } }
    val cavCount = remember(allMembers) { allMembers.count { it.troopEnum() == MainTroop.CAVALRY } }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // War Room Summary Banner (Role-Aware: Leader gets 2-Code Strip; Submitter gets Private Vault Notice)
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (team.allegianceTag.isNotBlank()) "[${team.allegianceTag}] ${team.name}" else team.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isWarLeader) {
                                        "Private Team Vault • ${allMembers.size} profile${if (allMembers.size == 1) "" else "s"} (INF $infCount / RNG $rngCount / CAV $cavCount)"
                                    } else {
                                        "Private Submissions • Sent only to ${team.name} War Leaders"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showPrivacyCodesDialog = true },
                                modifier = Modifier.testTag("team_privacy_codes_button")
                            ) {
                                Icon(
                                    imageVector = if (isWarLeader) Icons.Rounded.VpnKey else Icons.Rounded.Shield,
                                    contentDescription = "Team Privacy and Codes",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (isWarLeader) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(team.leaderInviteCode))
                                        onCopyCode("Code 1 (T1 / War Leader)", team.leaderInviteCode)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_code1_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.size(5.dp))
                                    Column {
                                        Text("Code 1 • T1 / Lead", style = MaterialTheme.typography.labelSmall)
                                        Text(team.leaderInviteCode, style = StatNumberSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(team.submitInviteCode))
                                        onCopyCode("Code 2 (Stat Submit)", team.submitInviteCode)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_code2_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.size(5.dp))
                                    Column {
                                        Text("Code 2 • Submit", style = MaterialTheme.typography.labelSmall)
                                        Text(team.submitInviteCode, style = StatNumberSmall, color = ext.amberFg)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatMetricPill(
                                    label = "Top-5 March Power",
                                    value = WarFormatters.compact(top5MarchPower),
                                    accentColor = ext.amberFg,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMetricPill(
                                    label = "Top Rally Leader",
                                    value = if (topRallyLeader != null && topRallyLeader.rallyCapacity > 0L) {
                                        "${WarFormatters.compact(topRallyLeader.rallyCapacity)} (${topRallyLeader.playerName.take(8)})"
                                    } else {
                                        "—"
                                    },
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Private Vault: Only you and ${team.name}'s War Leaders can view your stats. No other team can access this data.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search + Sort + Troop & Allegiance Tag Filter Controls (shown for War Leaders)
            if (isWarLeader) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = { Text("Search player or tag...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("roster_search_input")
                            )
                            Box {
                                OutlinedButton(
                                    onClick = { sortMenuOpen = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(56.dp)
                                        .testTag("roster_sort_button")
                                ) {
                                    Icon(Icons.Rounded.Sort, contentDescription = "Sort roster", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Sort", maxLines = 1)
                                }
                                DropdownMenu(
                                    expanded = sortMenuOpen,
                                    onDismissRequest = { sortMenuOpen = false }
                                ) {
                                    RosterSortOption.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = option.label,
                                                    fontWeight = if (option == sortOption) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (option == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                onSortChange(option)
                                                sortMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = filterTroop == null,
                                onClick = { onFilterTroopChange(null) },
                                label = { Text("All (${allMembers.size})") },
                                modifier = Modifier.testTag("filter_troop_all")
                            )
                            MainTroop.entries.forEach { troop ->
                                val count = when (troop) {
                                    MainTroop.INFANTRY -> infCount
                                    MainTroop.RANGED -> rngCount
                                    MainTroop.CAVALRY -> cavCount
                                }
                                FilterChip(
                                    selected = filterTroop == troop,
                                    onClick = {
                                        onFilterTroopChange(if (filterTroop == troop) null else troop)
                                    },
                                    label = { Text("${troop.displayName} ($count)") },
                                    modifier = Modifier.testTag("filter_troop_${troop.name.lowercase()}")
                                )
                            }
                        }

                        // Multi-team allegiance tag filter if sister teams share 1 War Room
                        if (distinctTags.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = filterTag == null,
                                    onClick = { onFilterTagChange(null) },
                                    label = { Text("All Tags") }
                                )
                                distinctTags.forEach { tag ->
                                    FilterChip(
                                        selected = filterTag.equals(tag, ignoreCase = true),
                                        onClick = {
                                            onFilterTagChange(if (filterTag.equals(tag, ignoreCase = true)) null else tag)
                                        },
                                        label = { Text("[$tag]") }
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Ranked by ${sortOption.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            when (membersState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = membersState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredAndSorted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Groups,
                                title = if (allMembers.isEmpty()) {
                                    if (isWarLeader) "Roster Ready for Stats" else "No Stats Submitted Yet"
                                } else "No Matching Players",
                                body = if (allMembers.isEmpty()) {
                                    if (isWarLeader) {
                                        "Share Code 2 (${team.submitInviteCode}) with your members, or submit your own stats by scanning screenshots."
                                    } else {
                                        "Tap below to scan your GoT: Conquest screenshots or paste stats. Only your War Leaders will see them."
                                    }
                                } else {
                                    "Try clearing your troop, tag, or search filter."
                                },
                                action = if (allMembers.isEmpty()) {
                                    {
                                        Button(
                                            onClick = onNavigateToSubmit,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("empty_roster_submit_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text("Submit Stats")
                                        }
                                    }
                                } else null
                            )
                        }
                    } else {
                        itemsIndexed(filteredAndSorted, key = { _, item -> item.id }) { idx, member ->
                            RosterMemberCard(
                                rank = idx + 1,
                                member = member,
                                onClick = { onInspectMember(member) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showPrivacyCodesDialog) {
        TeamPrivacyAndCodesDialog(
            team = team,
            isWarLeader = isWarLeader,
            isTeamCreator = isTeamCreator,
            isSaving = isSaving,
            onCopyCode = { label, code ->
                clipboard.setText(AnnotatedString(code))
                onCopyCode(label, code)
            },
            onRotateCode = onRotateCode,
            onLeaveTeam = {
                showPrivacyCodesDialog = false
                onLeaveTeam()
            },
            onDismiss = { showPrivacyCodesDialog = false }
        )
    }
}

@Composable
private fun TeamPrivacyAndCodesDialog(
    team: Team,
    isWarLeader: Boolean,
    isTeamCreator: Boolean,
    isSaving: Boolean,
    onCopyCode: (label: String, code: String) -> Unit,
    onRotateCode: (InviteType) -> Unit,
    onLeaveTeam: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalWarLedgerColors.current
    var pendingRotateType by remember { mutableStateOf<InviteType?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Team Privacy & Codes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Strictly private to ${team.name}. Other teams using Stat War Planning with their own T1 / Leader Codes cannot see your roster, stats, or rally plans.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (isWarLeader) {
                    Text(
                        text = "Leaders: ${team.leaderUids.size} • Total Members: ${team.memberUids.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Code 1: T1 / War Leader Code
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Code 1 • T1 / War Leaders",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Lets trusted T1 / War Leaders create their own login and view this team's full stats & rally tools.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = team.leaderInviteCode,
                                    style = StatNumberLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = { onCopyCode("Code 1 (T1 / War Leader)", team.leaderInviteCode) },
                                        modifier = Modifier.testTag("dialog_copy_code1_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code 1")
                                    }
                                    if (isTeamCreator) {
                                        IconButton(
                                            onClick = { pendingRotateType = InviteType.WAR_LEADER },
                                            enabled = !isSaving,
                                            modifier = Modifier.testTag("rotate_code1_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Refresh,
                                                contentDescription = "Rotate Code 1",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Code 2: Private Stat Submitter Code
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Code 2 • Private Stat Submission",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.amberFg
                            )
                            Text(
                                text = "Share with allegiance members so they can submit stats directly to your War Leaders without seeing anyone else's stats.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = team.submitInviteCode,
                                    style = StatNumberLarge,
                                    color = ext.amberFg
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = { onCopyCode("Code 2 (Stat Submit)", team.submitInviteCode) },
                                        modifier = Modifier.testTag("dialog_copy_code2_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code 2")
                                    }
                                    if (isTeamCreator) {
                                        IconButton(
                                            onClick = { pendingRotateType = InviteType.SUBMITTER },
                                            enabled = !isSaving,
                                            modifier = Modifier.testTag("rotate_code2_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Refresh,
                                                contentDescription = "Rotate Code 2",
                                                tint = ext.amberFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (pendingRotateType != null) {
                        val isCode1 = pendingRotateType == InviteType.WAR_LEADER
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isCode1) {
                                        "Generate a new Code 1 (T1 / War Leader)? The old code will stop working immediately for new signups."
                                    } else {
                                        "Generate a new Code 2 (Stat Submit)? The old code will stop working immediately for new members."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { pendingRotateType = null }) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        onClick = {
                                            val type = pendingRotateType!!
                                            pendingRotateType = null
                                            onRotateCode(type)
                                        },
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("confirm_rotate_code_button")
                                    ) {
                                        Text("Rotate Now")
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isTeamCreator) {
                    OutlinedButton(
                        onClick = onLeaveTeam,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("leave_team_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Leave War Room")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun RosterMemberCard(
    rank: Int,
    member: PlayerStatProfile,
    onClick: () -> Unit
) {
    val ext = LocalWarLedgerColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("roster_member_card_${member.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (rank <= 3) ext.amberBg else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "#$rank",
                        style = StatNumberSmall,
                        color = if (rank <= 3) ext.amberFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = member.playerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (member.allegianceTag.isNotBlank()) {
                            Text(
                                text = "[${member.allegianceTag}]",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("Keep ${member.keepLevel}")
                            if (member.dragonLevel > 0) {
                                append(" • Dragon Lv ${member.dragonLevel}")
                            }
                            append(" • Power ${WarFormatters.compact(member.accountPower)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TroopBadge(troop = member.troopEnum(), tier = member.troopTier)
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = ext.amberBg.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Effective March Power",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.amberFg
                        )
                        Text(
                            text = "vs. Player ${WarFormatters.integer(member.effectivePvpMarchSize)} • vs. SoP ${WarFormatters.integer(member.effectiveSopMarchSize)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = WarFormatters.compact(member.effectiveMarchPower),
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
                    label = "Marching Atk",
                    value = WarFormatters.percent(member.stackedMarchingAttack),
                    accentColor = ext.troopForeground(member.troopEnum()),
                    modifier = Modifier.weight(1f)
                )
                StatMetricPill(
                    label = "Rally Cap",
                    value = if (member.rallyCapacity > 0L) WarFormatters.compact(member.rallyCapacity) else "—",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricPill(
                    label = "Reinforce Cap",
                    value = if (member.reinforcementCapacity > 0L) WarFormatters.compact(member.reinforcementCapacity) else "—",
                    accentColor = ext.gainFg,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
